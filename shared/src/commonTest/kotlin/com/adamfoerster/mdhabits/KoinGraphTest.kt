package com.adamfoerster.mdhabits

import com.adamfoerster.mdhabits.core.data.storage.NoNoteCacheStorage
import com.adamfoerster.mdhabits.core.data.storage.NoteCacheStorage
import com.adamfoerster.mdhabits.core.data.storage.VaultFileSystem
import com.adamfoerster.mdhabits.core.data.storage.VaultMigrator
import com.adamfoerster.mdhabits.core.presentation.VaultPicker
import com.adamfoerster.mdhabits.core.data.markdown.PointsReport
import com.adamfoerster.mdhabits.core.data.markdown.VaultInspector
import com.adamfoerster.mdhabits.core.domain.repository.HealthDataSource
import com.adamfoerster.mdhabits.core.domain.repository.PointsReportWriter
import com.adamfoerster.mdhabits.core.domain.repository.VaultInspection
import com.adamfoerster.mdhabits.core.domain.repository.VaultMigration
import com.adamfoerster.mdhabits.core.domain.repository.ReminderTexts
import com.adamfoerster.mdhabits.core.domain.repository.ReminderScheduler
import com.adamfoerster.mdhabits.core.domain.repository.UnsupportedHealthDataSource
import com.adamfoerster.mdhabits.core.domain.repository.UnsupportedReminderScheduler
import com.adamfoerster.mdhabits.core.domain.usecase.ReminderSyncer
import com.adamfoerster.mdhabits.core.domain.usecase.SyncHealthUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.SyncMdPrayerUseCase
import com.adamfoerster.mdhabits.core.i18n.LocaleController
import com.adamfoerster.mdhabits.core.platform.AppInfo
import com.adamfoerster.mdhabits.core.settings.AppSettings
import com.adamfoerster.mdhabits.di.PlatformVault
import com.adamfoerster.mdhabits.di.dataModule
import com.adamfoerster.mdhabits.di.domainModule
import com.adamfoerster.mdhabits.di.viewModelModule
import com.adamfoerster.mdhabits.feature.onboarding.OnboardingViewModel
import com.adamfoerster.mdhabits.feature.settings.DiagnosticsViewModel
import com.adamfoerster.mdhabits.feature.settings.SettingsViewModel
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import kotlin.test.Test
import kotlin.test.assertSame

// Koin bindings resolve at runtime; nothing else tests the graph. Post-port adaptation: the
// imports of VaultPicker (-> core.presentation) change; the implementer appends the identity
// asserts (get<VaultMigration>() === get<VaultMigrator>(), ...) per slice.
class KoinGraphTest : MainDispatcherTest() {

    private val testPlatformModule = module {
        single<AppSettings> { FakeAppSettings() }
        single<AppInfo> { FakeAppInfo() }
        single<VaultPicker> { FakeVaultPicker() }
        single<HealthDataSource> { UnsupportedHealthDataSource }
        single<ReminderScheduler> { UnsupportedReminderScheduler }
        single<VaultFileSystem>(PlatformVault) { FakeVaultFileSystem() }
        single<NoteCacheStorage> { NoNoteCacheStorage }
    }

    private val koin = koinApplication {
        modules(testPlatformModule, dataModule, domainModule, viewModelModule)
    }.koin

    @Test
    fun every_changed_consumer_resolves_from_the_real_modules() {
        // get() throws on a missing or mistyped binding; asserting identity of a second get() also
        // proves nothing resolved to null.
        koin.get<OnboardingViewModel>()
        koin.get<SettingsViewModel>()
        koin.get<DiagnosticsViewModel>()
        koin.get<ReminderSyncer>()
        koin.get<SyncMdPrayerUseCase>()
        koin.get<SyncHealthUseCase>()
        koin.get<PointsReport>()
        koin.get<VaultInspector>()
        koin.get<LocaleController>()
    }

    @Test
    fun migrator_and_collaborators_are_singletons() {
        assertSame(koin.get<VaultMigrator>(), koin.get<VaultMigrator>())
        assertSame(koin.get<PointsReport>(), koin.get<PointsReport>())
        assertSame(koin.get<VaultInspector>(), koin.get<VaultInspector>())
        assertSame(koin.get<LocaleController>(), koin.get<LocaleController>())

        assertSame(koin.get<PointsReportWriter>(), koin.get<PointsReport>())
        assertSame(koin.get<VaultInspection>(), koin.get<VaultInspector>())
        assertSame(koin.get<VaultMigration>(), koin.get<VaultMigrator>())
        assertSame(koin.get<ReminderTexts>(), koin.get<LocaleController>())
    }
}
