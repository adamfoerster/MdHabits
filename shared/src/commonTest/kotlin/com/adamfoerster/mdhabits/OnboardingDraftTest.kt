package com.adamfoerster.mdhabits

import com.adamfoerster.mdhabits.core.i18n.Lang
import com.adamfoerster.mdhabits.core.i18n.LocaleController
import com.adamfoerster.mdhabits.core.data.markdown.VaultInspector
import com.adamfoerster.mdhabits.core.data.repo.InMemoryPenaltyRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryRewardRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryTaskRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryThemeRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryValueRepository
import com.adamfoerster.mdhabits.core.domain.model.Recurrence
import com.adamfoerster.mdhabits.core.data.storage.VaultMigrator
import com.adamfoerster.mdhabits.core.presentation.VaultPicker
import com.adamfoerster.mdhabits.core.domain.model.VaultSelection
import com.adamfoerster.mdhabits.feature.onboarding.OnboardingAction
import com.adamfoerster.mdhabits.feature.onboarding.OnboardingViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Characterization of the onboarding draft; migrated to State/Action with the same expected values. */
class OnboardingDraftTest : MainDispatcherTest() {

    private class GatedVaultPicker : VaultPicker {
        var calls = 0
        val gate = CompletableDeferred<VaultSelection?>()
        override suspend fun pickVault(): VaultSelection? {
            calls++
            return gate.await()
        }
    }

    private class Env(picker: VaultPicker = FixedVaultPicker(null), languageTag: String? = null) {
        val settings = FakeAppSettings().also { it.languageTag = languageTag }
        val values = InMemoryValueRepository()
        val themes = InMemoryThemeRepository()
        val tasks = InMemoryTaskRepository()
        val penalties = InMemoryPenaltyRepository()
        val rewards = InMemoryRewardRepository()
        val routed = RoutedFakeVaultFileSystem(settings)
        val vm = OnboardingViewModel(
            values, themes, tasks, penalties, rewards, settings, picker,
            VaultMigrator(routed, settings), VaultInspector(routed),
            fixedWeekCalculator(), LocaleController(settings),
        )
    }

    @Test
    fun starts_with_an_empty_draft_in_the_stored_language() = runTest {
        val env = Env(languageTag = "es")
        val d = env.vm.state.value
        assertEquals(Lang.ES, env.vm.state.value.lang)
        assertNull(d.vault)
        assertFalse(d.vaultHasTheme)
        assertTrue(d.values.isEmpty())
        assertTrue(d.objectives.isEmpty())
        assertTrue(d.tasks.isEmpty())
        assertTrue(d.penalties.isEmpty())
        assertTrue(d.rewards.isEmpty())
        assertEquals("", d.themeName)
        assertEquals("", d.themeDescription)
        assertFalse(d.pickingFolder)
        assertFalse(d.finished)
    }

    @Test
    fun adds_trimmed_values_and_removes_by_id() = runTest {
        val vm = Env().vm
        vm.onAction(OnboardingAction.OnAddValue("  Saúde ", "  corpo "))
        val first = vm.state.value.values.single()
        assertEquals("Saúde", first.name)
        assertEquals("corpo", first.description)

        vm.onAction(OnboardingAction.OnAddValue("B", ""))
        val second = vm.state.value.values.last()
        assertNotEquals(first.id, second.id)
        vm.onAction(OnboardingAction.OnRemoveValue(first.id))
        assertEquals(listOf("B"), vm.state.value.values.map { it.name })
    }

    @Test
    fun adds_a_trimmed_objective_and_removes_it() = runTest {
        val vm = Env().vm
        vm.onAction(OnboardingAction.OnAddObjective(" Run ", 100))
        val o = vm.state.value.objectives.single()
        assertEquals("Run", o.title)
        assertEquals(100, o.points)
        vm.onAction(OnboardingAction.OnRemoveObjective(o.id))
        assertTrue(vm.state.value.objectives.isEmpty())
    }

    @Test
    fun adds_tasks_with_defaults_links_and_habit_stamp() = runTest {
        val vm = Env().vm
        vm.onAction(
            OnboardingAction.OnAddTask(
                " Walk ", 3, Recurrence.HABIT,
                valueIds = listOf("v1"), objectiveIds = listOf("o1"),
            ),
        )
        val walk = vm.state.value.tasks.single()
        assertEquals("Walk", walk.title)
        assertEquals(3, walk.points)
        assertEquals(LocalDate(2026, 7, 2), walk.habitSince)
        assertEquals(listOf("v1"), walk.linkedValueIds)
        assertEquals(listOf("o1"), walk.linkedObjectiveIds)

        vm.onAction(OnboardingAction.OnAddTask("Read", 2))
        val read = vm.state.value.tasks.last()
        assertEquals(Recurrence.WEEKLY, read.recurrence)
        assertEquals(emptyList(), read.daysOfWeek)
        assertNull(read.habitSince)

        vm.onAction(OnboardingAction.OnAddTask("Gym", 4, Recurrence.DAYS_OF_WEEK, listOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)))
        assertEquals(
            listOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY),
            vm.state.value.tasks.last().daysOfWeek,
        )

        vm.onAction(OnboardingAction.OnRemoveTask(walk.id))
        assertEquals(listOf("Read", "Gym"), vm.state.value.tasks.map { it.title })
    }

    @Test
    fun adds_trimmed_penalty_and_reward_and_removes_them() = runTest {
        val vm = Env().vm
        vm.onAction(OnboardingAction.OnAddPenalty(" Junk ", 10))
        vm.onAction(OnboardingAction.OnAddReward(" Movie ", 50))
        val p = vm.state.value.penalties.single()
        val r = vm.state.value.rewards.single()
        assertEquals("Junk", p.name)
        assertEquals(10, p.pointCost)
        assertEquals("Movie", r.name)
        assertEquals(50, r.pointCost)
        vm.onAction(OnboardingAction.OnRemovePenalty(p.id))
        vm.onAction(OnboardingAction.OnRemoveReward(r.id))
        assertTrue(vm.state.value.penalties.isEmpty())
        assertTrue(vm.state.value.rewards.isEmpty())
    }

    @Test
    fun keeps_theme_text_raw_in_the_draft_and_trims_it_on_finish() = runTest {
        val env = Env()
        val vm = env.vm
        vm.onAction(OnboardingAction.OnThemeNameChange("  Ano  "))
        assertEquals("  Ano  ", vm.state.value.themeName)
        vm.onAction(OnboardingAction.OnThemeDescriptionChange(" a\nb "))
        vm.onAction(OnboardingAction.OnAddObjective("O1", 10))
        vm.onAction(OnboardingAction.OnFinishClick)

        val theme = env.themes.getTheme(2026)!!
        assertEquals("Ano", theme.name)
        assertEquals("a\nb", theme.description)
        assertEquals(2026, theme.year)
        assertEquals(listOf("O1"), theme.objectives.map { it.title })
    }

    @Test
    fun cancelled_folder_pick_leaves_no_vault() = runTest {
        val env = Env(FixedVaultPicker(null))
        env.vm.onAction(OnboardingAction.OnFolderClick)
        assertNull(env.vm.state.value.vault)
        assertFalse(env.vm.state.value.pickingFolder)
        assertNull(env.settings.vaultRef)
    }

    @Test
    fun picked_folder_is_kept_in_the_draft_and_not_persisted_before_finish() = runTest {
        val sel = VaultSelection("MyVault", "picked-vault")
        val env = Env(FixedVaultPicker(sel))
        env.vm.onAction(OnboardingAction.OnFolderClick)
        assertEquals(sel, env.vm.state.value.vault)
        assertFalse(env.vm.state.value.pickingFolder)
        assertNull(env.settings.vaultRef)
    }

    @Test
    fun ignores_a_second_folder_pick_while_one_is_open() = runTest {
        val picker = GatedVaultPicker()
        val env = Env(picker)
        env.vm.onAction(OnboardingAction.OnFolderClick)
        env.vm.onAction(OnboardingAction.OnFolderClick)
        assertTrue(env.vm.state.value.pickingFolder)
        assertEquals(1, picker.calls)

        picker.gate.complete(VaultSelection("V", "ref"))
        assertEquals("V", env.vm.state.value.vault?.displayName)
        assertFalse(env.vm.state.value.pickingFolder)
    }

    @Test
    fun finish_without_a_vault_seeds_the_repositories_and_plans_the_week() = runTest {
        val env = Env()
        val vm = env.vm
        vm.onAction(OnboardingAction.OnAddValue("Health", ""))
        vm.onAction(OnboardingAction.OnAddTask("Meditate", 5))
        vm.onAction(OnboardingAction.OnAddTask("Run", 3))
        vm.onAction(OnboardingAction.OnAddPenalty("Junk", 10))
        vm.onAction(OnboardingAction.OnAddReward("Movie", 50))
        val draftedIds = vm.state.value.tasks.map { it.id }
        vm.onAction(OnboardingAction.OnFinishClick)

        assertEquals(listOf("Health"), env.values.observeValues().first().map { it.name })
        assertEquals(listOf("Meditate", "Run"), env.tasks.observeTasks().first().map { it.title })
        assertEquals(listOf("Junk"), env.penalties.observePenalties().first().map { it.name })
        assertEquals(listOf("Movie"), env.rewards.observeRewards().first().map { it.name })

        val instances = env.tasks.observeInstances("2026-W27").first()
        assertEquals(draftedIds, instances.map { it.taskId })
        assertTrue(instances.all { it.planned })

        assertTrue(env.settings.onboardingComplete)
        assertTrue(vm.state.value.finished)
        assertNull(env.settings.vaultRef)
    }

    @Test
    fun set_language_applies_and_persists_it() = runTest {
        val env = Env()
        env.vm.onAction(OnboardingAction.OnLanguageSelect(Lang.PT))
        assertEquals(Lang.PT, env.vm.state.value.lang)
        assertEquals("pt", env.settings.languageTag)
    }
}
