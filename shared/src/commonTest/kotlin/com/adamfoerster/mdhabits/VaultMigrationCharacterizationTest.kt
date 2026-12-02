package com.adamfoerster.mdhabits

import com.adamfoerster.mdhabits.core.data.markdown.MarkdownCodecs
import com.adamfoerster.mdhabits.core.data.markdown.MarkdownPenaltyRepository
import com.adamfoerster.mdhabits.core.data.markdown.MarkdownRewardRepository
import com.adamfoerster.mdhabits.core.data.markdown.MarkdownTaskRepository
import com.adamfoerster.mdhabits.core.data.markdown.MarkdownThemeRepository
import com.adamfoerster.mdhabits.core.data.markdown.MarkdownValueRepository
import com.adamfoerster.mdhabits.core.data.markdown.MarkdownWeekStore
import com.adamfoerster.mdhabits.core.data.markdown.VaultInspector
import com.adamfoerster.mdhabits.core.data.storage.VaultFileSystem
import com.adamfoerster.mdhabits.core.data.storage.VaultMigrator
import com.adamfoerster.mdhabits.core.presentation.VaultPicker
import com.adamfoerster.mdhabits.core.domain.model.VaultSelection
import com.adamfoerster.mdhabits.core.domain.model.AnnualTheme
import com.adamfoerster.mdhabits.core.domain.repository.MdPrayerRepository
import com.adamfoerster.mdhabits.core.domain.repository.UnsupportedHealthDataSource
import com.adamfoerster.mdhabits.core.domain.datetime.WeekRange
import com.adamfoerster.mdhabits.core.i18n.LocaleController
import com.adamfoerster.mdhabits.core.data.repo.InMemoryTaskRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryThemeRepository
import com.adamfoerster.mdhabits.core.settings.AppSettings
import com.adamfoerster.mdhabits.feature.onboarding.OnboardingAction
import com.adamfoerster.mdhabits.feature.onboarding.OnboardingViewModel
import com.adamfoerster.mdhabits.feature.settings.SettingsAction
import com.adamfoerster.mdhabits.feature.settings.SettingsViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

// G9 characterization: pins the call order of VaultMigrator (the 0.4.1 data-loss path) and its
// callers, so retyping the dependencies behind ports cannot change behaviour.
// Post-port adaptation: the imports of VaultPicker (-> core.presentation) and VaultSelection
// (-> core.domain.model) change; nothing else in this file.

/** [AppSettings] that logs the writes that matter to the vault ordering. */
class RecordingSettings(
    private val log: MutableList<String>,
    private val inner: FakeAppSettings = FakeAppSettings(),
) : AppSettings by inner {
    override var vaultDisplayName: String?
        get() = inner.vaultDisplayName
        set(value) {
            log += "set:vaultDisplayName=$value"
            inner.vaultDisplayName = value
        }
    override var vaultRef: String?
        get() = inner.vaultRef
        set(value) {
            log += "set:vaultRef=$value"
            inner.vaultRef = value
        }
    override var onboardingComplete: Boolean
        get() = inner.onboardingComplete
        set(value) {
            log += "set:onboardingComplete=$value"
            inner.onboardingComplete = value
        }
}

/** Logs every call as `<op>@<ref>` where ref is the root in force at call time, then delegates. */
class RecordingVault(
    private val settings: AppSettings,
    private val log: MutableList<String>,
    private val flushGate: CompletableDeferred<Unit>? = null,
    private val inner: RoutedFakeVaultFileSystem = RoutedFakeVaultFileSystem(settings),
) : VaultFileSystem {
    private var flushes = 0
    private fun ref() = settings.vaultRef ?: "fallback"

    fun root(ref: String?) = inner.root(ref)

    override suspend fun list(dir: String): List<String> {
        log += "list:$dir@${ref()}"
        return inner.list(dir)
    }

    override suspend fun listModified(dir: String): Map<String, Long>? = inner.listModified(dir)

    override suspend fun read(dir: String, name: String): String? {
        log += "read:$dir/$name@${ref()}"
        return inner.read(dir, name)
    }

    override suspend fun write(dir: String, name: String, content: String) {
        log += "write:$dir/$name@${ref()}"
        inner.write(dir, name, content)
    }

    override suspend fun delete(dir: String, name: String) = inner.delete(dir, name)

    override suspend fun listIn(ref: String, dir: String): List<String> {
        log += "listIn:$dir@$ref"
        return inner.listIn(ref, dir)
    }

    override suspend fun readIn(ref: String, dir: String, name: String): String? {
        log += "readIn:$dir/$name@$ref"
        return inner.readIn(ref, dir, name)
    }

    override suspend fun flush() {
        log += "flush@${ref()}"
        if (flushes++ == 0) flushGate?.await()
    }
}

private class PrayerStub : MdPrayerRepository {
    override suspend fun looksLikeMdPrayerVault(ref: String) = true
    override suspend fun completedDates(ref: String, range: WeekRange): Set<LocalDate> = emptySet()
}

@OptIn(ExperimentalCoroutinesApi::class)
class VaultMigrationCharacterizationTest : MainDispatcherTest() {

    private val picked = VaultSelection("MyVault", "picked-vault")

    @Test
    fun migrateTo_order_is_flush_snapshot_switch_copy_flush() = runTest {
        val log = mutableListOf<String>()
        val settings = RecordingSettings(log)
        val vault = RecordingVault(settings, log)
        // Seeded straight into the inner roots, so the setup leaves no log entries.
        vault.root(null).files["values/v1.md"] = "A"
        vault.root(null).files["theme/2026.md"] = "OLD"
        vault.root(null).files["diagnostics/r.md"] = "R"
        vault.root("picked-vault").files["theme/2026.md"] = "NEW"

        VaultMigrator(vault, settings).migrateTo(picked)

        assertEquals(
            listOf(
                "flush@fallback",
                "list:values@fallback", "read:values/v1.md@fallback",
                "list:penalties@fallback", "list:rewards@fallback", "list:tasks@fallback",
                "list:theme@fallback", "read:theme/2026.md@fallback",
                "list:weeks@fallback", "list:reviews@fallback", "list:ledger@fallback",
                "set:vaultDisplayName=MyVault", "set:vaultRef=picked-vault",
                "read:values/v1.md@picked-vault", "write:values/v1.md@picked-vault",
                "read:theme/2026.md@picked-vault",
                "flush@picked-vault",
            ),
            log,
        )
        assertEquals(
            mapOf("values/v1.md" to "A", "theme/2026.md" to "NEW"),
            vault.root("picked-vault").files.toMap(),
        )
        assertEquals(
            mapOf("values/v1.md" to "A", "theme/2026.md" to "OLD", "diagnostics/r.md" to "R"),
            vault.root(null).files.toMap(),
        )
        assertEquals("MyVault", settings.vaultDisplayName)
    }

    private fun onboarding(settings: AppSettings, vault: VaultFileSystem) = OnboardingViewModel(
        MarkdownValueRepository(vault),
        MarkdownThemeRepository(vault),
        MarkdownTaskRepository(vault, MarkdownWeekStore(vault, fixedWeekCalculator())),
        MarkdownPenaltyRepository(vault),
        MarkdownRewardRepository(vault),
        settings,
        FixedVaultPicker(picked),
        VaultMigrator(vault, settings),
        VaultInspector(vault),
        fixedWeekCalculator(),
        LocaleController(settings),
    )

    @Test
    fun onboarding_finish_switches_vault_before_any_write_and_completes_last() = runTest {
        val log = mutableListOf<String>()
        val settings = RecordingSettings(log)
        val vault = RecordingVault(settings, log)
        val viewModel = onboarding(settings, vault)

        viewModel.onAction(OnboardingAction.OnFolderClick)
        viewModel.onAction(OnboardingAction.OnAddValue("Health", ""))
        viewModel.onAction(OnboardingAction.OnThemeNameChange("Year of Health"))
        viewModel.onAction(OnboardingAction.OnAddObjective("Run a marathon", 100))
        viewModel.onAction(OnboardingAction.OnAddTask("Meditate", 5))
        viewModel.onAction(OnboardingAction.OnFinishClick)

        val writes = log.filter { it.startsWith("write:") }
        assertTrue(writes.isNotEmpty(), "finish must write the seed notes")
        assertTrue(writes.all { it.endsWith("@picked-vault") }, "writes: $writes")
        val switch = log.indexOf("set:vaultRef=picked-vault")
        assertTrue(switch >= 0, "vaultRef never persisted: $log")
        assertTrue(switch < log.indexOfFirst { it.startsWith("write:") }, "switch after a write: $log")
        val complete = log.indexOf("set:onboardingComplete=true")
        assertTrue(complete > log.indexOfLast { it.startsWith("write:") }, "completed before the last write: $log")
        assertEquals("set:onboardingComplete=true", log.last { it.startsWith("set:") })
        assertTrue(viewModel.state.value.finished)
    }

    @Test
    fun onboarding_pick_inspects_by_ref_without_touching_the_active_root() = runTest {
        val log = mutableListOf<String>()
        val settings = RecordingSettings(log)
        val vault = RecordingVault(settings, log)
        vault.root("picked-vault").files["theme/2026.md"] =
            MarkdownCodecs.encodeTheme(AnnualTheme("theme-vault", 2026, "Vault version"))
        val viewModel = onboarding(settings, vault)

        viewModel.onAction(OnboardingAction.OnFolderClick)

        assertTrue(viewModel.state.value.vaultHasTheme)
        assertTrue(log.none { it.startsWith("write:") || it.startsWith("set:") }, "log: $log")
        assertTrue(log.any { it.endsWith("@picked-vault") }, "inspection should peek by ref: $log")
        assertNull(settings.vaultRef)
    }

    private fun settingsVm(
        settings: AppSettings,
        vault: VaultFileSystem,
        picker: VaultPicker,
        mdPrayer: MdPrayerRepository = NoopMdPrayerRepository(),
    ) = SettingsViewModel(
        settings, picker, VaultMigrator(vault, settings),
        InMemoryThemeRepository(), fixedWeekCalculator(), LocaleController(settings), FakeAppInfo(),
        mdPrayer, InMemoryTaskRepository(), disabledMdPrayerSync(),
        UnsupportedHealthDataSource, disabledHealthSync(),
    )

    @Test
    fun settings_data_folder_updates_name_only_after_migration_completes() = runTest {
        val log = mutableListOf<String>()
        val settings = RecordingSettings(log)
        val gate = CompletableDeferred<Unit>()
        val vault = RecordingVault(settings, log, flushGate = gate)
        val viewModel = settingsVm(settings, vault, FixedVaultPicker(picked))
        keepHot(viewModel.state)

        viewModel.onAction(SettingsAction.OnDataFolderClick)
        runCurrent()

        assertNull(viewModel.state.value.vaultName)
        assertNull(settings.vaultRef)
        assertEquals(listOf("flush@fallback"), log)

        gate.complete(Unit)
        runCurrent()

        assertEquals("MyVault", viewModel.state.value.vaultName)
        assertEquals("picked-vault", settings.vaultRef)
        assertEquals("flush@picked-vault", log.last())
    }

    @Test
    fun settings_cancelled_data_folder_pick_touches_nothing() = runTest {
        val log = mutableListOf<String>()
        val settings = RecordingSettings(log)
        val viewModel = settingsVm(settings, RecordingVault(settings, log), FixedVaultPicker(null))
        keepHot(viewModel.state)

        viewModel.onAction(SettingsAction.OnDataFolderClick)
        runCurrent()

        assertEquals(emptyList<String>(), log)
        assertNull(viewModel.state.value.vaultName)
    }

    @Test
    fun mdprayer_folder_pick_never_migrates_the_vault() = runTest {
        val log = mutableListOf<String>()
        val settings = RecordingSettings(log)
        val vault = RecordingVault(settings, log)
        val viewModel = settingsVm(
            settings, vault, FixedVaultPicker(VaultSelection("Prayer", "prayer-ref")), PrayerStub(),
        )
        keepHot(viewModel.state)
        val events = collectSettingsEvents(viewModel)

        viewModel.onAction(SettingsAction.OnMdPrayerFolderClick)
        runCurrent()

        assertEquals(1, events.size, "the pick should have completed: $events")
        assertEquals("prayer-ref", settings.mdPrayerFolderRef)
        assertNull(settings.vaultRef)
        assertEquals(emptyList<String>(), log)
    }
}
