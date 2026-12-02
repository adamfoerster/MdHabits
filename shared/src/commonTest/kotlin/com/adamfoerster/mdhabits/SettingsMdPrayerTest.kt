package com.adamfoerster.mdhabits

import com.adamfoerster.mdhabits.core.domain.datetime.WeekRange
import com.adamfoerster.mdhabits.core.i18n.LocaleController
import com.adamfoerster.mdhabits.core.data.repo.InMemoryPointsLedgerRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryTaskRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryThemeRepository
import com.adamfoerster.mdhabits.core.domain.model.Recurrence
import com.adamfoerster.mdhabits.core.domain.model.Task
import com.adamfoerster.mdhabits.core.domain.repository.MdPrayerRepository
import com.adamfoerster.mdhabits.core.domain.repository.UnsupportedHealthDataSource
import com.adamfoerster.mdhabits.core.domain.usecase.CompleteTaskUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.SyncMdPrayerUseCase
import com.adamfoerster.mdhabits.core.data.storage.VaultMigrator
import com.adamfoerster.mdhabits.core.domain.model.VaultSelection
import com.adamfoerster.mdhabits.feature.settings.MdPrayerFolderResult
import com.adamfoerster.mdhabits.feature.settings.SettingsAction
import com.adamfoerster.mdhabits.feature.settings.SettingsEvent
import com.adamfoerster.mdhabits.feature.settings.SettingsViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** An [MdPrayerRepository] whose detection result is fixed for the test. */
private class StubMdPrayerRepository(private val looksValid: Boolean) : MdPrayerRepository {
    override suspend fun looksLikeMdPrayerVault(ref: String): Boolean = looksValid
    override suspend fun completedDates(ref: String, range: WeekRange): Set<LocalDate> = emptySet()
}

/** An [MdPrayerRepository] that reports 2026-07-02 as fully prayed for any folder and range. */
private class PrayedThursdayRepository : MdPrayerRepository {
    override suspend fun looksLikeMdPrayerVault(ref: String): Boolean = true
    override suspend fun completedDates(ref: String, range: WeekRange): Set<LocalDate> = setOf(LocalDate(2026, 7, 2))
}

class SettingsMdPrayerTest : MainDispatcherTest() {

    private fun newViewModel(
        settings: FakeAppSettings = FakeAppSettings(),
        mdPrayerRepository: MdPrayerRepository = StubMdPrayerRepository(true),
        tasks: InMemoryTaskRepository = InMemoryTaskRepository(),
        vaultPicker: FixedVaultPicker = FixedVaultPicker(VaultSelection("Prayer", "prayer-ref")),
        ledger: InMemoryPointsLedgerRepository = InMemoryPointsLedgerRepository(),
    ): SettingsViewModel {
        return SettingsViewModel(
            settings, vaultPicker, VaultMigrator(FakeVaultFileSystem(), settings),
            InMemoryThemeRepository(), fixedWeekCalculator(), LocaleController(settings), FakeAppInfo(),
            mdPrayerRepository, tasks,
            SyncMdPrayerUseCase(settings, mdPrayerRepository, tasks, CompleteTaskUseCase(tasks, ledger, fixedClock(), TimeZone.UTC), fixedWeekCalculator()),
            UnsupportedHealthDataSource, disabledHealthSync(),
        )
    }

    @Test
    fun pickingAFolderThatLooksLikeMdPrayerPersistsIt() = runTest {
        val settings = FakeAppSettings()
        val viewModel = newViewModel(settings = settings, mdPrayerRepository = StubMdPrayerRepository(true))
        keepHot(viewModel.state)
        val events = collectSettingsEvents(viewModel)

        viewModel.onAction(SettingsAction.OnMdPrayerFolderClick)

        assertEquals("prayer-ref", settings.mdPrayerFolderRef)
        assertEquals("Prayer", settings.mdPrayerFolderDisplayName)
        assertEquals("Prayer", viewModel.state.value.mdPrayerFolderName)
        assertEquals(listOf(SettingsEvent.MdPrayerFolderPicked(MdPrayerFolderResult.Linked("Prayer"))), events)
    }

    @Test
    fun pickingAFolderWithoutMdPrayerDataIsNotPersisted() = runTest {
        val settings = FakeAppSettings()
        val viewModel = newViewModel(settings = settings, mdPrayerRepository = StubMdPrayerRepository(false))
        keepHot(viewModel.state)
        val events = collectSettingsEvents(viewModel)

        viewModel.onAction(SettingsAction.OnMdPrayerFolderClick)

        assertNull(settings.mdPrayerFolderRef)
        assertNull(viewModel.state.value.mdPrayerFolderName)
        assertEquals(listOf(SettingsEvent.MdPrayerFolderPicked(MdPrayerFolderResult.NotFound)), events)
    }

    @Test
    fun cancellingThePickerReportsCancelledAndChangesNothing() = runTest {
        val settings = FakeAppSettings()
        val viewModel = newViewModel(settings = settings, vaultPicker = FixedVaultPicker(null))
        val events = collectSettingsEvents(viewModel)

        viewModel.onAction(SettingsAction.OnMdPrayerFolderClick)

        assertNull(settings.mdPrayerFolderRef)
        assertEquals(listOf(SettingsEvent.MdPrayerFolderPicked(MdPrayerFolderResult.Cancelled)), events)
    }

    @Test
    fun linkingATaskPersistsItsIdAndExposesItsTitle() = runTest {
        val settings = FakeAppSettings()
        val tasks = InMemoryTaskRepository()
        val task = Task("t1", "Oração matinal", points = 5)
        tasks.upsert(task)
        val viewModel = newViewModel(settings = settings, tasks = tasks)
        keepHot(viewModel.state)

        viewModel.onAction(SettingsAction.OnMdPrayerTaskSelect(task))

        assertEquals("t1", settings.mdPrayerLinkedTaskId)
        assertEquals("Oração matinal", viewModel.state.value.mdPrayerLinkedTaskTitle)
    }

    @Test
    fun togglingTheIntegrationOffKeepsTheSavedFolderAndTask() = runTest {
        val settings = FakeAppSettings().apply {
            mdPrayerFolderRef = "prayer-ref"
            mdPrayerFolderDisplayName = "Prayer"
            mdPrayerLinkedTaskId = "t1"
        }
        val viewModel = newViewModel(settings = settings)

        viewModel.onAction(SettingsAction.OnMdPrayerEnabledChange(true))
        viewModel.onAction(SettingsAction.OnMdPrayerEnabledChange(false))

        assertFalse(settings.mdPrayerEnabled)
        assertEquals("prayer-ref", settings.mdPrayerFolderRef)
        assertEquals("t1", settings.mdPrayerLinkedTaskId)
    }

    @Test
    fun syncingNowCompletesTheLinkedTaskAndCallsBackOnce() = runTest {
        val settings = FakeAppSettings().apply {
            mdPrayerEnabled = true
            mdPrayerFolderRef = "prayer-ref"
            mdPrayerLinkedTaskId = "t1"
        }
        val tasks = InMemoryTaskRepository()
        tasks.upsert(Task("t1", "Oração matinal", 5, Recurrence.DAILY))
        val ledger = InMemoryPointsLedgerRepository()
        val viewModel = newViewModel(
            settings = settings, mdPrayerRepository = PrayedThursdayRepository(), tasks = tasks, ledger = ledger,
        )
        val events = collectSettingsEvents(viewModel)

        viewModel.onAction(SettingsAction.OnMdPrayerSyncClick)

        assertEquals(listOf<SettingsEvent>(SettingsEvent.MdPrayerSynced), events)
        assertTrue(tasks.observeInstances("2026-W27").first().first { it.taskId == "t1" }.completed)
        assertEquals(5, ledger.currentBalance())
    }
}
