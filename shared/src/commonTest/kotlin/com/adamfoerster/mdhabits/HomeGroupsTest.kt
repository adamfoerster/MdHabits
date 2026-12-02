package com.adamfoerster.mdhabits

import com.adamfoerster.mdhabits.core.data.repo.InMemoryHealthLogRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryPenaltyRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryPointsLedgerRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryTaskRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryThemeRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryValueRepository
import com.adamfoerster.mdhabits.core.domain.model.Recurrence
import com.adamfoerster.mdhabits.core.domain.model.Task
import com.adamfoerster.mdhabits.core.domain.usecase.ApplyPenaltyUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.CompleteTaskUseCase
import com.adamfoerster.mdhabits.feature.home.HomeAction
import com.adamfoerster.mdhabits.feature.home.HomeGroup
import com.adamfoerster.mdhabits.feature.home.HomePastDay
import com.adamfoerster.mdhabits.feature.home.HomeState
import com.adamfoerster.mdhabits.feature.home.HomeTaskRow
import com.adamfoerster.mdhabits.feature.home.HomeViewModel
import com.adamfoerster.mdhabits.feature.home.pendingCount
import com.adamfoerster.mdhabits.feature.home.taskGroups
import com.adamfoerster.mdhabits.feature.home.toggled
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HomeGroupsTest : MainDispatcherTest() {

    private fun newViewModel(tasks: InMemoryTaskRepository): HomeViewModel {
        val ledger = InMemoryPointsLedgerRepository()
        val wc = fixedWeekCalculator()
        return HomeViewModel(
            taskRepository = tasks,
            themeRepository = InMemoryThemeRepository(),
            ledgerRepository = ledger,
            penaltyRepository = InMemoryPenaltyRepository(),
            valueRepository = InMemoryValueRepository(),
            completeTask = CompleteTaskUseCase(tasks, ledger, fixedClock(), TimeZone.UTC),
            applyPenalty = ApplyPenaltyUseCase(ledger),
            weekCalculator = wc,
            syncMdPrayer = disabledMdPrayerSync(wc),
            penalizeMissedHabits = habitSweep(tasks, ledger),
            syncHealth = disabledHealthSync(wc),
            healthLogRepository = InMemoryHealthLogRepository(),
            reviewDue = noReviewDue(),
        )
    }

    private fun row(id: String, completed: Boolean = false) =
        HomeTaskRow(Task(id, id, points = 1), completed = completed, planned = true)

    @Test
    fun splitsAdhocIntoDueOrderedAndOtherLists() = runTest {
        val tasks = InMemoryTaskRepository()
        val rent = Task("a1", "Pay rent", points = 5, recurrence = Recurrence.ADHOC, dueDate = LocalDate(2026, 7, 10))
        val bank = Task("a2", "Call bank", points = 3, recurrence = Recurrence.ADHOC, dueDate = LocalDate(2026, 7, 5))
        tasks.upsert(rent)
        tasks.upsert(bank)
        tasks.upsert(Task("a3", "Read book", points = 2, recurrence = Recurrence.ADHOC))
        tasks.upsert(Task("d1", "Meditate", points = 1, recurrence = Recurrence.DAILY))

        val vm = newViewModel(tasks)
        keepHot(vm.state)

        val s = vm.state.value
        assertEquals(listOf("a2", "a1"), s.dueAdhocTasks.map { it.task.id })
        assertEquals(listOf("a3"), s.otherAdhocTasks.map { it.task.id })
        assertEquals(setOf("a1", "a2", "a3"), s.visibleAdhocTasks.map { it.task.id }.toSet())

        vm.onAction(HomeAction.OnToggleTask(bank, true))
        advanceUntilIdle()

        assertEquals(listOf("a1", "a2"), vm.state.value.dueAdhocTasks.map { it.task.id })
    }

    @Test
    fun taskGroupsListsOnlyNonEmptyGroupsInOrder() {
        val r = row("x")
        val all = HomeState(
            todayTasks = listOf(r), weeklyTasks = listOf(r), monthlyTasks = listOf(r),
            dueAdhocTasks = listOf(r), otherAdhocTasks = listOf(r),
            pastDays = listOf(HomePastDay(LocalDate(2026, 7, 1), listOf(r))),
        )
        assertEquals(
            listOf(
                HomeGroup.TODAY, HomeGroup.WEEKLY, HomeGroup.MONTHLY,
                HomeGroup.ADHOC_DUE, HomeGroup.ADHOC_OTHER, HomeGroup.PAST_DAYS,
            ),
            all.taskGroups,
        )
        val some = HomeState(
            otherAdhocTasks = listOf(r),
            pastDays = listOf(HomePastDay(LocalDate(2026, 7, 1), listOf(r))),
        )
        assertEquals(listOf(HomeGroup.ADHOC_OTHER, HomeGroup.PAST_DAYS), some.taskGroups)
        assertEquals(emptyList(), HomeState().taskGroups)
    }

    @Test
    fun defaultExpandedIsTodayWeekMonthAndDueAdhoc() {
        assertEquals(
            setOf(HomeGroup.TODAY, HomeGroup.WEEKLY, HomeGroup.MONTHLY, HomeGroup.ADHOC_DUE),
            HomeGroup.defaultExpanded,
        )
    }

    @Test
    fun toggledAddsWhenAbsentAndRemovesWhenPresent() {
        val d = HomeGroup.defaultExpanded
        val opened = d.toggled(HomeGroup.ADHOC_OTHER)
        assertTrue(HomeGroup.ADHOC_OTHER in opened)
        assertEquals(5, opened.size)
        val closed = d.toggled(HomeGroup.TODAY)
        assertFalse(HomeGroup.TODAY in closed)
        assertEquals(3, closed.size)
        assertEquals(d, d.toggled(HomeGroup.TODAY).toggled(HomeGroup.TODAY))
    }

    @Test
    fun pendingCountCountsOnlyNotCompletedRows() {
        val state = HomeState(
            todayTasks = listOf(row("a", true), row("b"), row("c")),
            pastDays = listOf(
                HomePastDay(LocalDate(2026, 6, 30), listOf(row("d", true), row("e"))),
                HomePastDay(LocalDate(2026, 7, 1), listOf(row("f"))),
            ),
        )
        assertEquals(2, state.pendingCount(HomeGroup.TODAY))
        assertEquals(2, state.pendingCount(HomeGroup.PAST_DAYS))
        assertEquals(0, state.pendingCount(HomeGroup.WEEKLY))
    }
}
