package com.adamfoerster.mdhabits.di

import com.adamfoerster.mdhabits.core.domain.datetime.WeekCalculator
import com.adamfoerster.mdhabits.core.i18n.LocaleController
import com.adamfoerster.mdhabits.core.releasenotes.ReleaseNotesTracker
import com.adamfoerster.mdhabits.core.settings.AppSettings
import com.adamfoerster.mdhabits.core.data.markdown.MarkdownHealthLogRepository
import com.adamfoerster.mdhabits.core.data.markdown.MarkdownMdPrayerRepository
import com.adamfoerster.mdhabits.core.data.markdown.MarkdownPenaltyRepository
import com.adamfoerster.mdhabits.core.data.markdown.MarkdownPointsLedgerRepository
import com.adamfoerster.mdhabits.core.data.markdown.MarkdownRewardRepository
import com.adamfoerster.mdhabits.core.data.markdown.MarkdownTaskRepository
import com.adamfoerster.mdhabits.core.data.markdown.MarkdownThemeRepository
import com.adamfoerster.mdhabits.core.data.markdown.MarkdownValueRepository
import com.adamfoerster.mdhabits.core.data.markdown.MarkdownWeekStore
import com.adamfoerster.mdhabits.core.data.markdown.MarkdownWeeklyReviewRepository
import com.adamfoerster.mdhabits.core.data.markdown.PointsReport
import com.adamfoerster.mdhabits.core.data.markdown.VaultInspector
import com.adamfoerster.mdhabits.core.data.markdown.VaultWatcher
import com.adamfoerster.mdhabits.core.domain.repository.HealthLogRepository
import com.adamfoerster.mdhabits.core.domain.repository.MdPrayerRepository
import com.adamfoerster.mdhabits.core.domain.repository.PenaltyRepository
import com.adamfoerster.mdhabits.core.domain.repository.PointsLedgerRepository
import com.adamfoerster.mdhabits.core.domain.repository.RewardRepository
import com.adamfoerster.mdhabits.core.domain.repository.TaskRepository
import com.adamfoerster.mdhabits.core.domain.repository.ThemeRepository
import com.adamfoerster.mdhabits.core.domain.repository.ValueRepository
import com.adamfoerster.mdhabits.core.domain.repository.WeeklyReviewRepository
import com.adamfoerster.mdhabits.core.domain.usecase.AchieveObjectiveUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.ApplyPenaltyUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.CompleteTaskUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.CreateTaskUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.BuildWeekSummaryUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.ObserveWeeklyReviewDueUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.PenalizeMissedHabitsUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.RedeemRewardUseCase
import com.adamfoerster.mdhabits.core.domain.repository.PointsReportWriter
import com.adamfoerster.mdhabits.core.domain.repository.VaultInspection
import com.adamfoerster.mdhabits.core.domain.repository.VaultMigration
import com.adamfoerster.mdhabits.core.domain.repository.ReminderTexts
import com.adamfoerster.mdhabits.core.domain.usecase.ReminderSyncer
import com.adamfoerster.mdhabits.core.domain.usecase.SyncHealthUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.SyncMdPrayerUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.WidgetTasksUseCase
import com.adamfoerster.mdhabits.core.data.storage.CachedVaultFileSystem
import com.adamfoerster.mdhabits.core.data.storage.VaultFileSystem
import com.adamfoerster.mdhabits.core.data.storage.VaultMigrator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import com.adamfoerster.mdhabits.feature.onboarding.OnboardingViewModel
import com.adamfoerster.mdhabits.feature.home.HomeViewModel
import com.adamfoerster.mdhabits.feature.redeem.RedeemViewModel
import com.adamfoerster.mdhabits.feature.register.RegisterViewModel
import com.adamfoerster.mdhabits.feature.report.WeekReportViewModel
import com.adamfoerster.mdhabits.feature.review.ReviewViewModel
import com.adamfoerster.mdhabits.feature.settings.DiagnosticsViewModel
import com.adamfoerster.mdhabits.feature.settings.SettingsViewModel
import com.adamfoerster.mdhabits.feature.theme.ThemeViewModel
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.qualifier.named
import org.koin.dsl.KoinAppDeclaration
import org.koin.dsl.bind
import org.koin.dsl.module

/** Platform-provided bindings: [com.adamfoerster.mdhabits.core.settings.AppSettings],
 *  [com.adamfoerster.mdhabits.core.presentation.VaultPicker],
 *  the real-files [com.adamfoerster.mdhabits.core.data.storage.VaultFileSystem] (qualified [PlatformVault]),
 *  [com.adamfoerster.mdhabits.core.data.storage.NoteCacheStorage],
 *  [com.adamfoerster.mdhabits.core.domain.repository.HealthDataSource], and
 *  [com.adamfoerster.mdhabits.core.domain.repository.ReminderScheduler]. */
expect fun platformModule(): Module

/** Qualifies the platform's [VaultFileSystem] over the real files; everything else uses the cached one. */
val PlatformVault = named("platformVault")

val dataModule = module {
    // The vault as the app sees it: notes kept in memory (and in an app-private snapshot between
    // launches), with writes applied to the real files in the background.
    single<VaultFileSystem> {
        val settings = get<AppSettings>()
        CachedVaultFileSystem(
            delegate = get(PlatformVault),
            storage = get(),
            vaultRef = { settings.vaultRef },
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        )
    }
    // One shared store: task instances, reviews, and the ledger live in the same week notes.
    single {
        val settings = get<AppSettings>()
        // Links in the week notes start at the vault folder, as Obsidian sees it (e.g. `MdHabits`).
        MarkdownWeekStore(get(), get(), linkRoot = { settings.vaultDisplayName })
    }
    single { MarkdownValueRepository(get()) } bind ValueRepository::class
    single { MarkdownPenaltyRepository(get()) } bind PenaltyRepository::class
    single { MarkdownTaskRepository(get(), get()) } bind TaskRepository::class
    single { MarkdownRewardRepository(get()) } bind RewardRepository::class
    single { MarkdownThemeRepository(get()) } bind ThemeRepository::class
    single { MarkdownPointsLedgerRepository(get()) } bind PointsLedgerRepository::class
    single { MarkdownWeeklyReviewRepository(get()) } bind WeeklyReviewRepository::class
    single { MarkdownMdPrayerRepository(get()) } bind MdPrayerRepository::class
    single { MarkdownHealthLogRepository(get()) } bind HealthLogRepository::class
    single {
        VaultWatcher(
            listOf(
                get<MarkdownWeekStore>(),
                get<MarkdownValueRepository>(),
                get<MarkdownPenaltyRepository>(),
                get<MarkdownTaskRepository>(),
                get<MarkdownRewardRepository>(),
                get<MarkdownThemeRepository>(),
            ),
        )
    }
    single { PointsReport(get(), get(), get(), get(), get(), get()) } bind PointsReportWriter::class
    single { VaultMigrator(get(), get()) } bind VaultMigration::class
    single { VaultInspector(get()) } bind VaultInspection::class
    single { LocaleController(get()) } bind ReminderTexts::class
    single { ReleaseNotesTracker(get(), get()) }
}

val domainModule = module {
    single { WeekCalculator() }
    factory { CompleteTaskUseCase(get(), get()) }
    factory { AchieveObjectiveUseCase(get(), get()) }
    factory { ApplyPenaltyUseCase(get()) }
    factory { RedeemRewardUseCase(get(), get()) }
    factory { SyncMdPrayerUseCase(get<AppSettings>(), get(), get(), get(), get()) }
    factory { PenalizeMissedHabitsUseCase(get(), get(), get()) }
    factory { BuildWeekSummaryUseCase(get(), get()) }
    factory { ObserveWeeklyReviewDueUseCase(get(), get(), get()) }
    factory { SyncHealthUseCase(get<AppSettings>(), get(), get(), get(), get(), get(), get()) }
    factory { ReminderSyncer(get(), get(), get(), get()) }
    factory { WidgetTasksUseCase(get(), get(), get()) }
    factory { CreateTaskUseCase(get(), get()) }
}

val viewModelModule = module {
    viewModel { OnboardingViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get()) }
    viewModel { HomeViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get()) }
    viewModel { RedeemViewModel(get(), get(), get(), get()) }
    viewModel { RegisterViewModel(get(), get(), get(), get(), get(), get()) }
    viewModel { SettingsViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get(), get()) }
    viewModel { DiagnosticsViewModel(get()) }
    viewModel { ThemeViewModel(get(), get(), get()) }
    viewModel { ReviewViewModel(get(), get(), get(), get(), get(), get()) }
    viewModel { WeekReportViewModel(get(), get(), get()) }
}

/** Starts Koin with all modules. Call once from each platform entry point after platform setup. */
fun initKoin(appDeclaration: KoinAppDeclaration = {}) = startKoin {
    appDeclaration()
    modules(platformModule(), dataModule, domainModule, viewModelModule)
}

private var koinStarted = false

/** Idempotent [initKoin]; safe to call from entry points that may run more than once. */
fun initKoinOnce() {
    if (!koinStarted) {
        koinStarted = true
        initKoin()
    }
}
