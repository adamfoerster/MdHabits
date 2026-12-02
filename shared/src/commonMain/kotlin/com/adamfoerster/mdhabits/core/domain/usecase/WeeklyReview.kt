package com.adamfoerster.mdhabits.core.domain.usecase

import com.adamfoerster.mdhabits.core.domain.datetime.WeekCalculator
import com.adamfoerster.mdhabits.core.domain.model.DoneTask
import com.adamfoerster.mdhabits.core.domain.model.PointsEvent
import com.adamfoerster.mdhabits.core.domain.model.PointsSource
import com.adamfoerster.mdhabits.core.domain.model.SLIP_SOURCES
import com.adamfoerster.mdhabits.core.domain.model.Task
import com.adamfoerster.mdhabits.core.domain.model.TaskInstance
import com.adamfoerster.mdhabits.core.domain.model.WeekStats
import com.adamfoerster.mdhabits.core.domain.model.WeekSummary
import com.adamfoerster.mdhabits.core.domain.repository.PointsLedgerRepository
import com.adamfoerster.mdhabits.core.domain.repository.TaskRepository
import com.adamfoerster.mdhabits.core.domain.repository.WeeklyReviewRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first

/** Times the instance was done in its week: one per completed day, or one for a legacy completion. */
private fun TaskInstance.doneCount(): Int =
    if (completedDates.isNotEmpty()) completedDates.size else if (completed) 1 else 0

/** Net delta per source and reference, so undos and reversed charges cancel out. */
private fun List<PointsEvent>.netByRef(source: PointsSource): Map<String, Int> =
    filter { it.source == source }.groupBy { it.refId }.mapValues { (_, list) -> list.sumOf { it.delta } }

private fun List<PointsEvent>.netOf(source: PointsSource): Int = filter { it.source == source }.sumOf { it.delta }

/**
 * The week's numbers. Completions come from the instances (the net state); points come from net
 * ledger sums per source and reference. [endingBalance] is the balance at the end of the week.
 */
fun weekStatsOf(
    instances: List<TaskInstance>,
    tasks: List<Task>,
    events: List<PointsEvent>,
    endingBalance: Int,
): WeekStats {
    val taskById = tasks.associateBy { it.id }
    val done = instances.filter { it.doneCount() > 0 }
    val days = done.flatMap { it.completedDates.ifEmpty { listOfNotNull(it.completedOn) } }.toSet()
    val byObjective = mutableMapOf<String, Int>()
    done.forEach { instance ->
        taskById[instance.taskId]?.linkedObjectiveIds?.forEach { objectiveId ->
            byObjective[objectiveId] = (byObjective[objectiveId] ?: 0) + instance.doneCount()
        }
    }
    val habitMissNet = events.netOf(PointsSource.HABIT_MISS)
    val deadlineNet = events.netOf(PointsSource.DEADLINE_MISS)
    val penaltyNet = events.netOf(PointsSource.PENALTY)
    return WeekStats(
        completions = done.sumOf { it.doneCount() },
        tasksCompleted = done.size,
        activeDays = days.size,
        habitDaysMissed = events.netByRef(PointsSource.HABIT_MISS).count { it.value < 0 },
        deadlinesMissed = events.netByRef(PointsSource.DEADLINE_MISS).count { it.value < 0 },
        penalties = events.filter { it.source == PointsSource.PENALTY && it.delta < 0 }.size,
        rewardsRedeemed = events.filter { it.source == PointsSource.REWARD && it.delta < 0 }.size,
        objectivesAchieved = events.netByRef(PointsSource.OBJECTIVE).count { it.value > 0 },
        pointsEarned = events.netOf(PointsSource.TASK) + events.netOf(PointsSource.OBJECTIVE),
        pointsLost = -(habitMissNet + deadlineNet + penaltyNet),
        pointsSpent = -events.netOf(PointsSource.REWARD),
        net = events.sumOf { it.delta },
        endingBalance = endingBalance,
        byObjective = byObjective,
    )
}

/** Builds what the weekly review shows about a week: its stats and the lists behind them. */
class BuildWeekSummaryUseCase(
    private val taskRepository: TaskRepository,
    private val ledgerRepository: PointsLedgerRepository,
) {
    suspend operator fun invoke(weekId: String): WeekSummary {
        val instances = taskRepository.observeInstances(weekId).first()
        val tasks = taskRepository.observeTasks(activeOnly = false).first()
        val events = ledgerRepository.eventsForWeek(weekId)
        val endingBalance = ledgerRepository.weeklyReport(weekId).endingBalance

        val titles = tasks.associate { it.id to it.title }
        val doneTasks = instances.filter { it.doneCount() > 0 }
            .map { DoneTask(it.taskId, titles[it.taskId] ?: it.taskTitle, it.doneCount()) }
            .sortedWith(compareByDescending<DoneTask> { it.count }.thenBy { it.title })

        val objectiveNet = events.netByRef(PointsSource.OBJECTIVE)
        val slipNet = events.filter { it.source in SLIP_SOURCES }
            .groupBy { it.source to it.refId }
            .mapValues { (_, list) -> list.sumOf { it.delta } }
        return WeekSummary(
            stats = weekStatsOf(instances, tasks, events, endingBalance),
            doneTasks = doneTasks,
            objectivesAchieved = events.filter { it.source == PointsSource.OBJECTIVE && it.delta > 0 && (objectiveNet[it.refId] ?: 0) > 0 },
            redemptions = events.filter { it.source == PointsSource.REWARD && it.delta < 0 },
            slips = events.filter { it.source in SLIP_SOURCES && it.delta < 0 && (slipNet[it.source to it.refId] ?: 0) < 0 },
        )
    }
}

/**
 * Whether the review of the previous ISO week is due: the week has a record in the journal and its
 * review is missing or not yet submitted.
 */
class ObserveWeeklyReviewDueUseCase(
    private val reviewRepository: WeeklyReviewRepository,
    private val ledgerRepository: PointsLedgerRepository,
    private val weekCalculator: WeekCalculator,
) {
    operator fun invoke(): Flow<Boolean> {
        val previous = weekCalculator.previousWeekId()
        return combine(
            ledgerRepository.observeRecordedWeekIds(),
            reviewRepository.observeReview(previous),
        ) { recorded, review -> previous in recorded && review?.submittedAt == null }
            .distinctUntilChanged()
    }
}
