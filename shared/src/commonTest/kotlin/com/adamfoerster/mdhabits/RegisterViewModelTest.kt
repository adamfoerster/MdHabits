package com.adamfoerster.mdhabits

import com.adamfoerster.mdhabits.core.data.repo.InMemoryPenaltyRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryRewardRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryTaskRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryThemeRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryValueRepository
import com.adamfoerster.mdhabits.core.domain.model.AnnualTheme
import com.adamfoerster.mdhabits.core.domain.model.HealthComparison
import com.adamfoerster.mdhabits.core.domain.model.HealthGoal
import com.adamfoerster.mdhabits.core.domain.model.HealthMetric
import com.adamfoerster.mdhabits.core.domain.model.Objective
import com.adamfoerster.mdhabits.core.domain.model.Penalty
import com.adamfoerster.mdhabits.core.domain.model.PersonalValue
import com.adamfoerster.mdhabits.core.domain.model.Recurrence
import com.adamfoerster.mdhabits.core.domain.model.ReminderTime
import com.adamfoerster.mdhabits.core.domain.model.Reward
import com.adamfoerster.mdhabits.core.domain.model.Task
import com.adamfoerster.mdhabits.core.i18n.Lang
import com.adamfoerster.mdhabits.core.i18n.stringsFor
import com.adamfoerster.mdhabits.core.designsystem.components.EntityFormInitial
import com.adamfoerster.mdhabits.core.designsystem.components.NewTaskRecurrence
import com.adamfoerster.mdhabits.feature.register.RegisterAction
import com.adamfoerster.mdhabits.feature.register.RegisterEvent
import com.adamfoerster.mdhabits.feature.register.RegisterState
import com.adamfoerster.mdhabits.feature.register.RegisterViewModel
import com.adamfoerster.mdhabits.feature.register.TaskFilter
import com.adamfoerster.mdhabits.feature.register.foldForSearch
import com.adamfoerster.mdhabits.feature.register.matchesSearch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RegisterViewModelTest : MainDispatcherTest() {

    private fun newViewModel(
        tasks: InMemoryTaskRepository = InMemoryTaskRepository(),
        theme: InMemoryThemeRepository = InMemoryThemeRepository(),
        values: InMemoryValueRepository = InMemoryValueRepository(),
        penalties: InMemoryPenaltyRepository = InMemoryPenaltyRepository(),
        rewards: InMemoryRewardRepository = InMemoryRewardRepository(),
    ) = RegisterViewModel(tasks, theme, values, penalties, rewards, fixedWeekCalculator())

    @Test
    fun addTaskPersistsPointsRecurrenceAndLinks() = runTest {
        val tasks = InMemoryTaskRepository()
        val theme = InMemoryThemeRepository()
        val values = InMemoryValueRepository()
        theme.upsertTheme(AnnualTheme("th", 2026, "Year", objectives = listOf(Objective("o1", "Read", 80))))
        values.upsert(PersonalValue("v1", "Moderation"))

        val vm = newViewModel(tasks = tasks, theme = theme, values = values)
        keepHot(vm.state)

        vm.onAction(RegisterAction.OnAddTask(
            title = "Walk 30 min",
            points = 10,
            recurrence = Recurrence.WEEKLY,
            valueIds = listOf("v1"),
            objectiveIds = listOf("o1"),
        ))

        val task = tasks.observeTasks(true).first().first { it.title == "Walk 30 min" }
        assertEquals(10, task.points)
        assertEquals(Recurrence.WEEKLY, task.recurrence)
        assertEquals(listOf("v1"), task.linkedValueIds)
        assertEquals(listOf("o1"), task.linkedObjectiveIds)
    }

    @Test
    fun completedAdhocTasksAreHiddenFromTheList() = runTest {
        val tasks = InMemoryTaskRepository()
        tasks.upsert(Task("done", "Call bank", 5, Recurrence.ADHOC))
        tasks.upsert(Task("open", "Book trip", 5, Recurrence.ADHOC))
        tasks.upsert(Task("weekly", "Walk", 10, Recurrence.WEEKLY))
        tasks.upsert(Task("weeklyDone", "Read", 10, Recurrence.WEEKLY))

        val vm = newViewModel(tasks = tasks)
        keepHot(vm.state)
        assertEquals(setOf("done", "open", "weekly", "weeklyDone"), vm.state.value.tasks.map { it.id }.toSet())

        tasks.setCompleted("done", "2026-W10", true, LocalDate(2026, 3, 4))
        tasks.setCompleted("weeklyDone", "2026-W10", true, LocalDate(2026, 3, 4))

        // Only the finished ad-hoc one leaves; completed recurring tasks stay manageable.
        assertEquals(setOf("open", "weekly", "weeklyDone"), vm.state.value.tasks.map { it.id }.toSet())
    }

    @Test
    fun deleteTaskRemovesItFromTheListAndStorage() = runTest {
        val tasks = InMemoryTaskRepository()
        tasks.upsert(Task("t1", "Walk", 10, Recurrence.WEEKLY))
        tasks.upsert(Task("t2", "Read", 10, Recurrence.DAILY))

        val vm = newViewModel(tasks = tasks)
        keepHot(vm.state)

        vm.onAction(RegisterAction.OnDeleteTask("t1"))

        assertEquals(listOf("t2"), vm.state.value.tasks.map { it.id })
        assertEquals(null, tasks.getTask("t1"))
    }

    @Test
    fun taskFilterKeepsOnlyTheChosenFrequency() {
        val tasks = Recurrence.entries.map { Task(it.name, it.name, 5, it) }

        assertEquals(tasks, tasks.filter(TaskFilter.ALL::matches))
        assertEquals(listOf("ADHOC"), tasks.filter(TaskFilter.ADHOC::matches).map { it.id })
        assertEquals(listOf("WEEKLY"), tasks.filter(TaskFilter.WEEKLY::matches).map { it.id })
        assertEquals(listOf("DAILY"), tasks.filter(TaskFilter.DAILY::matches).map { it.id })
        assertEquals(listOf("DAYS_OF_WEEK"), tasks.filter(TaskFilter.DAYS_OF_WEEK::matches).map { it.id })
        assertEquals(listOf("HABIT"), tasks.filter(TaskFilter.HABIT::matches).map { it.id })
    }

    @Test
    fun addObjectiveAppendsToCurrentTheme() = runTest {
        val theme = InMemoryThemeRepository()
        theme.upsertTheme(AnnualTheme("th", 2026, "Year", objectives = listOf(Objective("o1", "Read", 80))))

        val vm = newViewModel(theme = theme)
        keepHot(vm.state)

        vm.onAction(RegisterAction.OnAddObjective("Save 10k", 120))

        val objectives = theme.getTheme(2026)!!.objectives
        assertEquals(2, objectives.size)
        assertEquals("Save 10k", objectives.last().title)
        assertEquals(120, objectives.last().points)
    }

    @Test
    fun addValueAndRewardAppearInState() = runTest {
        val vm = newViewModel()
        keepHot(vm.state)
        val events = mutableListOf<RegisterEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }

        vm.onAction(RegisterAction.OnAddValue("Punctuality"))
        vm.onAction(RegisterAction.OnAddReward("Dinner out", 120))

        assertEquals("Punctuality", vm.state.value.values.single().name)
        assertEquals(120, vm.state.value.rewards.single().pointCost)
        assertEquals(listOf<RegisterEvent>(RegisterEvent.Saved, RegisterEvent.Saved), events)
        vm.onAction(RegisterAction.OnDeleteTask("x"))
        assertEquals(2, events.size)
    }

    @Test
    fun updateTaskEditsFieldsAndKeepsIdAndActiveFlag() = runTest {
        val tasks = InMemoryTaskRepository()
        tasks.upsert(Task("t1", "Walk", 10, Recurrence.WEEKLY, linkedValueIds = listOf("v1"), active = false))

        val vm = newViewModel(tasks = tasks)
        keepHot(vm.state)

        vm.onAction(RegisterAction.OnUpdateTask(
            id = "t1",
            title = "Walk 30 min",
            points = 15,
            recurrence = Recurrence.DAYS_OF_WEEK,
            daysOfWeek = listOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY),
        ))

        val task = tasks.getTask("t1")!!
        assertEquals("Walk 30 min", task.title)
        assertEquals(15, task.points)
        assertEquals(Recurrence.DAYS_OF_WEEK, task.recurrence)
        assertEquals(listOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY), task.daysOfWeek)
        assertEquals(emptyList(), task.linkedValueIds)
        assertEquals(false, task.active)
    }

    @Test
    fun updateObjectiveKeepsAchievedStateAndSiblings() = runTest {
        val theme = InMemoryThemeRepository()
        theme.upsertTheme(
            AnnualTheme(
                "th", 2026, "Year",
                objectives = listOf(
                    Objective("o1", "Read", 80, achieved = true, achievedOn = LocalDate(2026, 6, 1)),
                    Objective("o2", "Save", 120),
                ),
            ),
        )

        val vm = newViewModel(theme = theme)
        keepHot(vm.state)

        vm.onAction(RegisterAction.OnUpdateObjective("o1", "Read 24 books", 100))

        val objectives = theme.getTheme(2026)!!.objectives
        assertEquals("Read 24 books", objectives[0].title)
        assertEquals(100, objectives[0].points)
        assertEquals(true, objectives[0].achieved)
        assertEquals(LocalDate(2026, 6, 1), objectives[0].achievedOn)
        assertEquals("Save", objectives[1].title)
    }

    @Test
    fun updateValuePenaltyAndRewardKeepDescriptions() = runTest {
        val values = InMemoryValueRepository()
        val penalties = InMemoryPenaltyRepository()
        val rewards = InMemoryRewardRepository()
        values.upsert(PersonalValue("v1", "Moderation", "Do less, better."))
        penalties.upsert(Penalty("p1", "Junk food", 10, "Fast food counts."))
        rewards.upsert(Reward("r1", "Dinner", 50, "Somewhere nice."))

        val vm = newViewModel(values = values, penalties = penalties, rewards = rewards)
        keepHot(vm.state)

        vm.onAction(RegisterAction.OnUpdateValue("v1", "Temperance"))
        vm.onAction(RegisterAction.OnUpdatePenalty("p1", "Junk food day", 15))
        vm.onAction(RegisterAction.OnUpdateReward("r1", "Dinner out", 60))

        assertEquals(PersonalValue("v1", "Temperance", "Do less, better."), values.getValue("v1"))
        assertEquals(Penalty("p1", "Junk food day", 15, "Fast food counts."), penalties.getPenalty("p1"))
        assertEquals(Reward("r1", "Dinner out", 60, "Somewhere nice."), rewards.getReward("r1"))
    }

    private fun searchState() = RegisterState(
        tasks = listOf(
            Task("t1", "Ler a Bíblia", 10, Recurrence.DAILY, linkedValueIds = listOf("v1")),
            Task("t2", "Exercício físico", 20, Recurrence.DAYS_OF_WEEK, linkedValueIds = listOf("v1")),
            Task("t3", "Reunião caseira", 30, Recurrence.WEEKLY, linkedObjectiveIds = listOf("o1")),
            Task("t4", "Pagar seguro", 100, Recurrence.ADHOC),
        ),
        theme = AnnualTheme("th", 2026, "Year", objectives = listOf(Objective("o1", "Integridade", 80))),
        values = listOf(PersonalValue("v1", "Constância"), PersonalValue("v2", "Coragem")),
    )

    @Test
    fun searchIgnoresCaseAndAccentsAndMatchesLinkedNames() {
        val state = searchState()
        assertEquals(listOf("t1"), state.searchTasks("biblia").map { it.id })
        assertEquals(listOf("t2"), state.searchTasks("  EXERCICIO ").map { it.id })
        // A value or objective name finds the tasks linked to it.
        assertEquals(listOf("t1", "t2"), state.searchTasks("constancia").map { it.id })
        assertEquals(listOf("t3"), state.searchTasks("integridade").map { it.id })
        assertEquals(4, state.searchTasks("").size)
        assertEquals(emptyList(), state.searchTasks("xyz"))
    }

    @Test
    fun filterCountsFollowTheSearch() {
        val state = searchState()
        val all = state.filterCounts(state.tasks)
        assertEquals(4, all[TaskFilter.ALL])
        assertEquals(1, all[TaskFilter.DAILY])
        assertEquals(1, all[TaskFilter.ADHOC])
        assertEquals(0, all[TaskFilter.HABIT])

        val searched = state.filterCounts(state.searchTasks("constancia"))
        assertEquals(2, searched[TaskFilter.ALL])
        assertEquals(1, searched[TaskFilter.DAYS_OF_WEEK])
        assertEquals(0, searched[TaskFilter.WEEKLY])
    }

    @Test
    fun linkedTaskCountsPerValueAndObjective() {
        val state = searchState()
        assertEquals(2, state.tasksLinkedToValue("v1"))
        assertEquals(0, state.tasksLinkedToValue("v2"))
        assertEquals(1, state.tasksLinkedToObjective("o1"))
        assertEquals("1 tarefa ligada", stringsFor(Lang.PT).cad.linkedTasks(1))
        assertEquals("2 tareas vinculadas", stringsFor(Lang.ES).cad.linkedTasks(2))
        assertEquals("No linked tasks", stringsFor(Lang.EN).cad.linkedTasks(0))
        assertEquals("Mostrando 3 de 12 tarefas", stringsFor(Lang.PT).cad.showing(3, 12, "tarefas"))
    }

    @Test
    fun newTasksDefaultToAdhoc() {
        assertEquals(Recurrence.ADHOC, NewTaskRecurrence)
        assertEquals(Recurrence.ADHOC, EntityFormInitial().recurrence)
    }

    @Test
    fun foldForSearchStripsAccents() {
        assertEquals("diaria acao nino", foldForSearch("Diária AÇÃO Niño"))
        assertTrue(matchesSearch("cao", listOf("Penalização")))
    }

    // --- G3 characterization (Register MVI refactor): behaviour pinned before the API changes. ---

    @Test
    fun stampsHabitSinceOnlyForHabitsWhenAdding() = runTest {
        val tasks = InMemoryTaskRepository()
        val vm = newViewModel(tasks = tasks)
        keepHot(vm.state)

        vm.onAction(RegisterAction.OnAddTask("Walk", 3, Recurrence.HABIT))
        vm.onAction(RegisterAction.OnAddTask("Read", 2, Recurrence.WEEKLY))

        val all = tasks.observeTasks(true).first()
        assertEquals(LocalDate(2026, 7, 2), all.single { it.title == "Walk" }.habitSince)
        assertNull(all.single { it.title == "Read" }.habitSince)
    }

    @Test
    fun keepsDueDateOnlyForAdhocAndPersistsHealthGoalAndReminder() = runTest {
        val tasks = InMemoryTaskRepository()
        val vm = newViewModel(tasks = tasks)
        keepHot(vm.state)

        vm.onAction(RegisterAction.OnAddTask("Pay", 10, Recurrence.ADHOC, dueDate = LocalDate(2026, 7, 10)))
        vm.onAction(RegisterAction.OnAddTask("Gym", 5, Recurrence.WEEKLY, dueDate = LocalDate(2026, 7, 10)))
        vm.onAction(RegisterAction.OnAddTask(
            "Steps", 4, Recurrence.DAILY,
            healthGoal = HealthGoal(HealthMetric.STEPS, HealthComparison.AT_LEAST, 8000.0),
            reminder = ReminderTime(7, 15),
        ))

        val all = tasks.observeTasks(true).first()
        assertEquals(LocalDate(2026, 7, 10), all.single { it.title == "Pay" }.dueDate)
        assertNull(all.single { it.title == "Gym" }.dueDate)
        val steps = all.single { it.title == "Steps" }
        assertEquals(HealthGoal(HealthMetric.STEPS, HealthComparison.AT_LEAST, 8000.0), steps.healthGoal)
        assertEquals(ReminderTime(7, 15), steps.reminder)
    }

    @Test
    fun updateTaskResetsDueMissedOnOnlyWhenTheDeadlineChanges() = runTest {
        val tasks = InMemoryTaskRepository()
        tasks.upsert(
            Task("t1", "Pay", 10, Recurrence.ADHOC, dueDate = LocalDate(2026, 7, 1), dueMissedOn = LocalDate(2026, 7, 1)),
        )
        val vm = newViewModel(tasks = tasks)
        keepHot(vm.state)

        vm.onAction(RegisterAction.OnUpdateTask("t1", "Pay", 10, Recurrence.ADHOC, dueDate = LocalDate(2026, 7, 1)))
        assertEquals(LocalDate(2026, 7, 1), tasks.getTask("t1")!!.dueMissedOn)

        vm.onAction(RegisterAction.OnUpdateTask("t1", "Pay", 10, Recurrence.ADHOC, dueDate = LocalDate(2026, 7, 9)))
        assertEquals(LocalDate(2026, 7, 9), tasks.getTask("t1")!!.dueDate)
        assertNull(tasks.getTask("t1")!!.dueMissedOn)

        vm.onAction(RegisterAction.OnUpdateTask("t1", "Pay", 10, Recurrence.WEEKLY, dueDate = LocalDate(2026, 7, 9)))
        assertNull(tasks.getTask("t1")!!.dueDate)
    }

    @Test
    fun updateTaskStampsOrClearsHabitSince() = runTest {
        val tasks = InMemoryTaskRepository()
        tasks.upsert(Task("t1", "Walk", 3, Recurrence.WEEKLY))
        tasks.upsert(Task("t2", "Run", 3, Recurrence.HABIT, habitSince = LocalDate(2026, 6, 1)))
        val vm = newViewModel(tasks = tasks)
        keepHot(vm.state)

        vm.onAction(RegisterAction.OnUpdateTask("t1", "Walk", 3, Recurrence.HABIT))
        assertEquals(LocalDate(2026, 7, 2), tasks.getTask("t1")!!.habitSince)

        vm.onAction(RegisterAction.OnUpdateTask("t2", "Run", 3, Recurrence.HABIT))
        assertEquals(LocalDate(2026, 6, 1), tasks.getTask("t2")!!.habitSince)

        vm.onAction(RegisterAction.OnUpdateTask("t2", "Run", 3, Recurrence.DAILY))
        assertNull(tasks.getTask("t2")!!.habitSince)
    }

    @Test
    fun writesToMissingTargetsAreNoOps() = runTest {
        val vm = newViewModel()
        keepHot(vm.state)
        val events = mutableListOf<RegisterEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }

        vm.onAction(RegisterAction.OnAddObjective("X", 10))
        vm.onAction(RegisterAction.OnUpdateValue("nope", "A"))
        assertEquals(2, events.size) // objective + value: each add/update still emits Saved on a no-op
        vm.onAction(RegisterAction.OnUpdatePenalty("nope", "A", 1))
        vm.onAction(RegisterAction.OnUpdateReward("nope", "A", 1))
        vm.onAction(RegisterAction.OnUpdateTask("nope", "A", 1, Recurrence.WEEKLY))

        assertTrue(vm.state.value.values.isEmpty())
        assertTrue(vm.state.value.penalties.isEmpty())
        assertTrue(vm.state.value.rewards.isEmpty())
        assertTrue(vm.state.value.tasks.isEmpty())
        assertNull(vm.state.value.theme)

        val theme = InMemoryThemeRepository()
        theme.upsertTheme(AnnualTheme("th", 2026, "Year", objectives = listOf(Objective("o1", "Read", 80))))
        val vm2 = newViewModel(theme = theme)
        keepHot(vm2.state)
        vm2.onAction(RegisterAction.OnUpdateObjective("nope", "A", 1))
        assertEquals(listOf(Objective("o1", "Read", 80)), theme.getTheme(2026)!!.objectives)
    }

    @Test
    fun addPenaltyPersistsAndNewValuesGetDistinctIds() = runTest {
        val vm = newViewModel()
        keepHot(vm.state)

        vm.onAction(RegisterAction.OnAddPenalty("Junk", 10))
        vm.onAction(RegisterAction.OnAddValue("A"))
        vm.onAction(RegisterAction.OnAddValue("B"))

        assertEquals("Junk", vm.state.value.penalties.single().name)
        assertEquals(10, vm.state.value.penalties.single().pointCost)
        assertEquals(2, vm.state.value.values.map { it.id }.toSet().size)
    }

    @Test
    fun stateShowsOnlyTheCurrentYearsTheme() = runTest {
        val theme = InMemoryThemeRepository()
        theme.upsertTheme(AnnualTheme("th25", 2025, "Old year", objectives = listOf(Objective("o0", "Old", 1))))
        theme.upsertTheme(AnnualTheme("th26", 2026, "Year", objectives = listOf(Objective("o1", "New", 2))))
        val vm = newViewModel(theme = theme)
        keepHot(vm.state)

        assertEquals(2026, vm.state.value.theme?.year)
        assertEquals(listOf("New"), vm.state.value.objectives.map { it.title })
    }

    @Test
    fun linkedNamesListValuesBeforeObjectivesAndSkipUnknownIds() {
        val state = RegisterState(
            theme = AnnualTheme("th", 2026, "Year", objectives = listOf(Objective("o1", "O", 10))),
            values = listOf(PersonalValue("v1", "A"), PersonalValue("v2", "B")),
        )
        val task = Task("t", "T", 1, linkedValueIds = listOf("v2", "vX"), linkedObjectiveIds = listOf("o1"))

        assertEquals(listOf("B", "O"), state.linkedNames(task))
    }
}
