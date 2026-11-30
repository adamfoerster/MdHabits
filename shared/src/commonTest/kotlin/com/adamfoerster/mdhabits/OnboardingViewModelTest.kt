package com.adamfoerster.mdhabits

import com.adamfoerster.mdhabits.feature.onboarding.OnboardingAction
import com.adamfoerster.mdhabits.core.i18n.LocaleController
import com.adamfoerster.mdhabits.core.data.repo.InMemoryPenaltyRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryRewardRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryTaskRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryThemeRepository
import com.adamfoerster.mdhabits.core.data.markdown.VaultInspector
import com.adamfoerster.mdhabits.core.data.repo.InMemoryValueRepository
import com.adamfoerster.mdhabits.core.data.storage.VaultMigrator
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class OnboardingViewModelTest : MainDispatcherTest() {

    @Test
    fun finishPersistsMultilineThemeDescription() = runTest {
        val themes = InMemoryThemeRepository()
        val settings = FakeAppSettings()
        val fileSystem = FakeVaultFileSystem()
        val viewModel = com.adamfoerster.mdhabits.feature.onboarding.OnboardingViewModel(
            InMemoryValueRepository(),
            themes,
            InMemoryTaskRepository(),
            InMemoryPenaltyRepository(),
            InMemoryRewardRepository(),
            settings,
            FakeVaultPicker(),
            VaultMigrator(fileSystem, settings),
            VaultInspector(fileSystem),
            fixedWeekCalculator(),
            LocaleController(settings),
        )
        val description = "Um ano de saúde.\nCorpo são,\nmente sã."

        viewModel.onAction(OnboardingAction.OnThemeNameChange("Ano da Saúde"))
        viewModel.onAction(OnboardingAction.OnThemeDescriptionChange(description))
        viewModel.onAction(OnboardingAction.OnFinishClick)

        assertEquals(description, themes.getTheme(2026)?.description)
    }
}
