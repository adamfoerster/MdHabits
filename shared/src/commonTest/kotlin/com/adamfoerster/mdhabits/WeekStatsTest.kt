package com.adamfoerster.mdhabits

import com.adamfoerster.mdhabits.core.data.repo.InMemoryPointsLedgerRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryTaskRepository
import com.adamfoerster.mdhabits.core.domain.model.DoneTask
import com.adamfoerster.mdhabits.core.domain.model.PointsEvent
import com.adamfoerster.mdhabits.core.domain.model.PointsSource
import com.adamfoerster.mdhabits.core.domain.model.Recurrence
import com.adamfoerster.mdhabits.core.domain.model.Task
import com.adamfoerster.mdhabits.core.domain.model.TaskInstance
import com.adamfoerster.mdhabits.core.domain.model.WeekStats
import com.adamfoerster.mdhabits.core.domain.repository.TaskRepository
import com.adamfoerster.mdhabits.core.domain.usecase.BuildWeekSummaryUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.weekStatsOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** The week stats and the "what you did" summary, over one hand-computed week (2026-W48). */
class WeekStatsTest {

    private val week = "2026-W48"
    private fun d(day: Int) = LocalDate(2026, 11, day)

    private val tasks = listOf(
        Task("t1", "Read", 5, Recurrence.DAILY, linkedObjectiveIds = listOf("o1")),
        Task("t2", "Gym", 10, Recurrence.WEEKLY, linkedObjectiveIds = listOf("o2")),
        Task("t3", "No sugar", 4, Recurrence.HABIT),
        Task("t4", "Taxes", 20, Recurrence.ADHOC),
        Task("t5", "Call mom", 3, Recurrence.WEEKLY),
    )

    private val instances = listOf(
        TaskInstance("t1", week, completed = true, completedOn = d(26), completedDates = listOf(d(23), d(24), d(26)), taskTitle = "Read"),
        TaskInstance("t2", week, completed = true, completedOn = d(25), completedDates = listOf(d(25)), taskTitle = "Gym"),
        TaskInstance("t3", week, completed = true, completedOn = d(27), completedDates = listOf(d(23), d(24), d(25), d(26), d(27)), taskTitle = "No sugar"),
        TaskInstance("t4", week, planned = true, taskTitle = "Taxes"),
        TaskInstance("t5", week, completed = true, completedOn = d(24), completedDates = emptyList(), taskTitle = "Call mom"),
    )

    private fun ev(id: String, source: PointsSource, ref: String, label: String, delta: Int) =
        PointsEvent(id, Instant.parse("2026-11-24T10:00:00Z"), week, source, ref, label, delta)

    private val events = listOf(
        ev("e1", PointsSource.TASK, "t1", "Read", 5),
        ev("e2", PointsSource.TASK, "t1", "Read", 5),
        ev("e3", PointsSource.TASK, "t1", "Read", 5),
        ev("e4", PointsSource.TASK, "t1", "Read", 5),
        ev("e5", PointsSource.TASK, "t1", "Read", -5),
        ev("e6", PointsSource.TASK, "t2", "Gym", 10),
        ev("e7", PointsSource.TASK, "t5", "Call mom", 3),
        ev("e8", PointsSource.OBJECTIVE, "o1", "Run 10k", 50),
        ev("e9", PointsSource.PENALTY, "p1", "Cheat", -3),
        ev("e10", PointsSource.REWARD, "r1", "Game", -30),
        ev("e11", PointsSource.DEADLINE_MISS, "t4@2026-11-27", "Taxes", -20),
        ev("e12", PointsSource.HABIT_MISS, "t3@2026-11-28", "No sugar", -4),
        ev("e13", PointsSource.HABIT_MISS, "t3@2026-11-27", "No sugar", -4),
        ev("e14", PointsSource.HABIT_MISS, "t3@2026-11-27", "No sugar", 4),
    )

    @Test
    fun computesTheWeekStatsFromInstancesAndNetLedgerSums() {
        val stats = weekStatsOf(instances = instances, tasks = tasks, events = events, endingBalance = 221)
        assertEquals(
            WeekStats(
                completions = 10,
                tasksCompleted = 4,
                activeDays = 5,
                habitDaysMissed = 1,
                deadlinesMissed = 1,
                penalties = 1,
                rewardsRedeemed = 1,
                objectivesAchieved = 1,
                pointsEarned = 78, // TASK net 15+10+3 = 28, plus OBJECTIVE 50
                pointsLost = 27, // 4 + 20 + 3
                pointsSpent = 30,
                net = 21, // 28 + 50 - 3 - 30 - 20 - 4
                endingBalance = 221,
                byObjective = mapOf("o1" to 3, "o2" to 1),
            ),
            stats,
        )
    }

    @Test
    fun anEmptyWeekHasAllZeroStats() {
        val stats = weekStatsOf(instances = emptyList(), tasks = emptyList(), events = emptyList(), endingBalance = 0)
        assertEquals(WeekStats(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, emptyMap()), stats)
    }

    /** Serves the fixture instances and tasks, delegating everything else to the in-memory repository. */
    private class FixedTasks(
        private val taskList: List<Task>,
        private val instanceList: List<TaskInstance>,
    ) : TaskRepository by InMemoryTaskRepository() {
        override fun observeTasks(activeOnly: Boolean): Flow<List<Task>> = flowOf(taskList)
        override fun observeInstances(weekId: String): Flow<List<TaskInstance>> =
            flowOf(instanceList.filter { it.weekId == weekId })
    }

    @Test
    fun summaryListsWhatWasDoneAndTheLedgerHighlights() = runTest {
        val ledger = InMemoryPointsLedgerRepository()
        events.forEach { ledger.append(it) }

        val summary = BuildWeekSummaryUseCase(FixedTasks(tasks, instances), ledger)(week)

        assertEquals(
            listOf(
                DoneTask("t3", "No sugar", 5),
                DoneTask("t1", "Read", 3),
                DoneTask("t5", "Call mom", 1),
                DoneTask("t2", "Gym", 1),
            ),
            summary.doneTasks,
        )
        assertEquals(listOf("e8"), summary.objectivesAchieved.map { it.id })
        assertEquals(listOf("e10"), summary.redemptions.map { it.id })
        // The reversed t3@2026-11-27 charge (net 0) is not a slip.
        assertEquals(setOf("e9", "e11", "e12"), summary.slips.map { it.id }.toSet())
        assertEquals(3, summary.slips.size)
        // The ending balance is the whole ledger up to the week: 28 + 50 - 3 - 30 - 20 - 4.
        assertEquals(21, summary.stats.endingBalance)
        assertEquals(10, summary.stats.completions)
    }

    @Test
    fun aDeletedTaskKeepsItsInstanceTitleInTheDoneList() = runTest {
        val gone = TaskInstance("tx", week, completed = true, completedOn = d(25), completedDates = listOf(d(25)), taskTitle = "Old chore")
        val summary = BuildWeekSummaryUseCase(FixedTasks(emptyList(), listOf(gone)), InMemoryPointsLedgerRepository())(week)
        assertEquals(listOf(DoneTask("tx", "Old chore", 1)), summary.doneTasks)
    }
}
