package com.adamfoerster.mdhabits

import androidx.lifecycle.viewModelScope
import com.adamfoerster.mdhabits.core.i18n.LocaleController
import com.adamfoerster.mdhabits.core.data.repo.InMemoryTaskRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryThemeRepository
import com.adamfoerster.mdhabits.core.domain.model.AnnualTheme
import com.adamfoerster.mdhabits.core.domain.model.Task
import com.adamfoerster.mdhabits.core.domain.repository.HealthDataSource
import com.adamfoerster.mdhabits.core.domain.repository.UnsupportedHealthDataSource
import com.adamfoerster.mdhabits.core.data.storage.VaultMigrator
import com.adamfoerster.mdhabits.core.presentation.VaultPicker
import com.adamfoerster.mdhabits.core.domain.model.VaultSelection
import com.adamfoerster.mdhabits.feature.settings.HealthEnableResult
import com.adamfoerster.mdhabits.feature.settings.MdPrayerFolderResult
import com.adamfoerster.mdhabits.feature.settings.SettingsAction
import com.adamfoerster.mdhabits.feature.settings.SettingsEvent
import com.adamfoerster.mdhabits.feature.settings.SettingsViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Starts collecting [SettingsViewModel.events] right away; call it BEFORE the action that produces them. */
@OptIn(ExperimentalCoroutinesApi::class)
fun TestScope.collectSettingsEvents(vm: SettingsViewModel): List<SettingsEvent> {
    val events = mutableListOf<SettingsEvent>()
    backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }
    return events
}

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest : MainDispatcherTest() {

    private fun newViewModel(
        settings: FakeAppSettings = FakeAppSettings(),
        themes: InMemoryThemeRepository = InMemoryThemeRepository(),
        tasks: InMemoryTaskRepository = InMemoryTaskRepository(),
        health: HealthDataSource = UnsupportedHealthDataSource,
        picker: VaultPicker = FakeVaultPicker(),
    ) = SettingsViewModel(
        settings, picker, VaultMigrator(FakeVaultFileSystem(), settings),
        themes, fixedWeekCalculator(), LocaleController(settings), FakeAppInfo(),
        NoopMdPrayerRepository(), tasks, disabledMdPrayerSync(),
        health, disabledHealthSync(),
    )

    @Test
    fun exposesTheCurrentYearsThemeName() = runTest {
        val themes = InMemoryThemeRepository()
        themes.upsertTheme(AnnualTheme("th", 2026, "Year of Health"))
        val viewModel = newViewModel(themes = themes)
        keepHot(viewModel.state)

        assertEquals("Year of Health", viewModel.state.value.themeName)
    }

    @Test
    fun themeNameIsEmptyWithoutATheme() = runTest {
        val viewModel = newViewModel()
        keepHot(viewModel.state)

        assertEquals("", viewModel.state.value.themeName)
    }

    @Test
    fun initialValuesComeFromSettings() = runTest {
        val settings = FakeAppSettings().apply {
            vaultDisplayName = "MyVault"
            mdPrayerEnabled = true
            mdPrayerFolderDisplayName = "Prayer"
            mdPrayerLinkedTaskId = "t1"
            healthConnectEnabled = true
        }
        val tasks = InMemoryTaskRepository()
        tasks.upsert(Task("t1", "Oração matinal", 5))
        val viewModel = newViewModel(settings = settings, tasks = tasks)
        keepHot(viewModel.state)

        val state = viewModel.state.value
        assertEquals("MyVault", state.vaultName)
        assertTrue(state.mdPrayerEnabled)
        assertEquals("Prayer", state.mdPrayerFolderName)
        assertEquals("t1", state.mdPrayerLinkedTaskId)
        assertEquals("Oração matinal", state.mdPrayerLinkedTaskTitle)
        assertTrue(state.healthEnabled)
        assertEquals(listOf("t1"), state.mdPrayerTasks.map { it.id })
    }

    @Test
    fun healthIsUnsupportedWithTheUnsupportedSource() = runTest {
        assertFalse(newViewModel(health = UnsupportedHealthDataSource).state.value.healthSupported)
    }

    @Test
    fun healthIsSupportedWithARealSource() = runTest {
        assertTrue(newViewModel(health = FakeHealthDataSource()).state.value.healthSupported)
    }

    @Test
    fun pickingAFolderSetsTheVaultName() = runTest {
        val viewModel = newViewModel(picker = FixedVaultPicker(VaultSelection("MyVault", "picked-vault")))
        keepHot(viewModel.state)

        viewModel.onAction(SettingsAction.OnDataFolderClick)

        assertEquals("MyVault", viewModel.state.value.vaultName)
    }

    @Test
    fun cancellingTheFolderPickerChangesNothing() = runTest {
        val settings = FakeAppSettings()
        val viewModel = newViewModel(settings = settings, picker = FixedVaultPicker(null))
        keepHot(viewModel.state)

        viewModel.onAction(SettingsAction.OnDataFolderClick)

        assertNull(viewModel.state.value.vaultName)
        assertNull(settings.vaultRef)
    }

    // ---- events wait for a collector (they are never dropped, never stored) ----

    private fun deniedHealth() = FakeHealthDataSource(granted = false, grantOnRequest = false)

    @Test
    fun eventEmittedBeforeAnyCollectorIsDeliveredOnceCollectionStarts() = runTest {
        val viewModel = newViewModel(health = deniedHealth())

        viewModel.onAction(SettingsAction.OnHealthEnabledChange(true))
        runCurrent()

        val events = collectSettingsEvents(viewModel)
        runCurrent()

        assertEquals(listOf<SettingsEvent>(SettingsEvent.HealthToggled(HealthEnableResult.Denied)), events)
        advanceUntilIdle()
        assertEquals(1, events.size)
    }

    @Test
    fun otherEventsAreAlsoHeldUntilACollectorAppears() = runTest {
        val viewModel = newViewModel(
            picker = FixedVaultPicker(VaultSelection("Prayer", "prayer-ref")),
        )

        viewModel.onAction(SettingsAction.OnMdPrayerFolderClick) // NoopMdPrayerRepository: not an mdPrayer vault
        viewModel.onAction(SettingsAction.OnMdPrayerSyncClick)
        runCurrent()

        val events = collectSettingsEvents(viewModel)
        runCurrent()

        assertEquals(
            listOf(
                SettingsEvent.MdPrayerFolderPicked(MdPrayerFolderResult.NotFound),
                SettingsEvent.MdPrayerSynced,
            ).toSet(),
            events.toSet(),
        )
        assertEquals(2, events.size)
    }

    @Test
    fun noCollectorEverDoesNotLeak() = runTest {
        val viewModel = newViewModel(health = deniedHealth())
        val scopeJob = viewModel.viewModelScope.coroutineContext[Job]!!

        viewModel.onAction(SettingsAction.OnHealthEnabledChange(true))
        runCurrent()
        assertTrue(scopeJob.children.any { it.isActive }) // parked, waiting for a collector

        viewModel.viewModelScope.cancel() // what clearing the ViewModel does
        advanceUntilIdle()

        assertTrue(scopeJob.children.none { it.isActive })
        val events = collectSettingsEvents(viewModel)
        advanceUntilIdle()
        assertEquals(emptyList<SettingsEvent>(), events)
    }

    @Test
    fun stateIsUpdatedBeforeWaitingForACollector() = runTest {
        val settings = FakeAppSettings()
        val viewModel = newViewModel(
            settings = settings,
            health = FakeHealthDataSource(),
            picker = FixedVaultPicker(VaultSelection("Prayer", "prayer-ref")),
        )
        keepHot(viewModel.state)

        viewModel.onAction(SettingsAction.OnHealthEnabledChange(true))
        runCurrent()

        // No collector yet: the Enabled event is parked, yet the state is already applied.
        assertTrue(viewModel.state.value.healthEnabled)
        assertTrue(settings.healthConnectEnabled)
    }

    @Test
    fun pickedFolderIsInTheStateBeforeAnyCollector() = runTest {
        val settings = FakeAppSettings()
        val mdPrayer = object : com.adamfoerster.mdhabits.core.domain.repository.MdPrayerRepository {
            override suspend fun looksLikeMdPrayerVault(ref: String) = true
            override suspend fun completedDates(ref: String, range: com.adamfoerster.mdhabits.core.domain.datetime.WeekRange) =
                emptySet<kotlinx.datetime.LocalDate>()
        }
        val viewModel = SettingsViewModel(
            settings, FixedVaultPicker(VaultSelection("Prayer", "prayer-ref")),
            VaultMigrator(FakeVaultFileSystem(), settings),
            InMemoryThemeRepository(), fixedWeekCalculator(), LocaleController(settings), FakeAppInfo(),
            mdPrayer, InMemoryTaskRepository(), disabledMdPrayerSync(),
            UnsupportedHealthDataSource, disabledHealthSync(),
        )
        keepHot(viewModel.state)

        viewModel.onAction(SettingsAction.OnMdPrayerFolderClick)
        runCurrent()

        assertEquals("Prayer", viewModel.state.value.mdPrayerFolderName)
        assertEquals("prayer-ref", settings.mdPrayerFolderRef)
    }

    @Test
    fun twoEventsWithoutACollectorAreBothDeliveredInOrder() = runTest {
        val viewModel = newViewModel(health = FakeHealthDataSource())

        viewModel.onAction(SettingsAction.OnMdPrayerSyncClick)
        viewModel.onAction(SettingsAction.OnHealthSyncClick)
        runCurrent()

        val events = collectSettingsEvents(viewModel)
        runCurrent()
        advanceUntilIdle()

        assertEquals(listOf(SettingsEvent.MdPrayerSynced, SettingsEvent.HealthSynced), events)
    }
}
