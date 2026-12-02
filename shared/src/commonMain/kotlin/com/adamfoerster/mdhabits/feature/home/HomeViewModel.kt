package com.adamfoerster.mdhabits.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.adamfoerster.mdhabits.core.domain.datetime.MonthGrid
import com.adamfoerster.mdhabits.core.domain.datetime.WeekCalculator
import com.adamfoerster.mdhabits.core.domain.datetime.WeekRange
import com.adamfoerster.mdhabits.core.domain.model.Penalty
import com.adamfoerster.mdhabits.core.domain.model.PointsEvent
import com.adamfoerster.mdhabits.core.domain.model.PointsSource
import com.adamfoerster.mdhabits.core.domain.model.Recurrence
import com.adamfoerster.mdhabits.core.domain.model.Task
import com.adamfoerster.mdhabits.core.domain.model.TaskInstance
import com.adamfoerster.mdhabits.core.domain.repository.HealthLogRepository
import com.adamfoerster.mdhabits.core.domain.repository.PenaltyRepository
import com.adamfoerster.mdhabits.core.domain.repository.PointsLedgerRepository
import com.adamfoerster.mdhabits.core.domain.repository.TaskRepository
import com.adamfoerster.mdhabits.core.domain.repository.ThemeRepository
import com.adamfoerster.mdhabits.core.domain.repository.ValueRepository
import com.adamfoerster.mdhabits.core.domain.usecase.ApplyPenaltyUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.CompleteTaskUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.ObserveWeeklyReviewDueUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.PenalizeMissedHabitsUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.SyncHealthUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.SyncMdPrayerUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

data class HomeTaskRow(
    val task: Task,
    val completed: Boolean,
    val planned: Boolean,
    /** Names of the values/objectives this task is linked to, for the row subtitle. */
    val linkedNames: List<String> = emptyList(),
    /** Today's value of the metric in the task's [Task.healthGoal], or null when there is none (yet). */
    val healthToday: Double? = null,
    /** A habit day that ended undone — the day it cost its points. Only set on the previous-days rows. */
    val missed: Boolean = false,
)

/**
 * The sign shown before a row's points. A habit's points go both ways, so it reads "±" while its day
 * is still open and undone, "+" once checked off, and "−" for a past day that ended undone.
 */
val HomeTaskRow.pointsSign: String
    get() = when {
        missed -> "−"
        task.recurrence == Recurrence.HABIT && !completed -> "±"
        else -> "+"
    }

/** One month of the week picker: its calendar plus which way the month arrows can still go. */
data class WeekPickerMonth(
    val grid: MonthGrid,
    val canGoBack: Boolean,
    val canGoForward: Boolean,
)

/** An ended day of a week still open, with the per-day tasks that were due on it. */
data class HomePastDay(
    val date: LocalDate,
    val tasks: List<HomeTaskRow>,
)

private data class HomeSources(
    val tasks: List<Task>,
    val instances: List<TaskInstance>,
    val previousInstances: List<TaskInstance>,
    val weekStarted: Boolean,
    val reviewDue: Boolean,
    val everCompleted: Set<String>,
)

data class HomeState(
    val weekNumber: Int = 0,
    val range: WeekRange? = null,
    val themeName: String = "",
    val hasTheme: Boolean = false,
    /** Tasks due today: daily tasks and habits, plus days-of-week tasks whose days include today. */
    val todayTasks: List<HomeTaskRow> = emptyList(),
    /** Weekly tasks, completed once per ISO week. */
    val weeklyTasks: List<HomeTaskRow> = emptyList(),
    val monthlyTasks: List<HomeTaskRow> = emptyList(),
    /** Unscheduled tasks, done whenever. */
    val adhocTasks: List<HomeTaskRow> = emptyList(),
    /**
     * What the ad-hoc section lists: the pending ad-hoc tasks, then the ones checked off this week
     * (struck through). Ones finished in an earlier week are history and stay off.
     */
    val visibleAdhocTasks: List<HomeTaskRow> = emptyList(),
    /** [visibleAdhocTasks] with a deadline: pending first, then by due date. */
    val dueAdhocTasks: List<HomeTaskRow> = emptyList(),
    /** [visibleAdhocTasks] without a deadline. */
    val otherAdhocTasks: List<HomeTaskRow> = emptyList(),
    /** The penalties applied this week by hand, newest first — each one a negative [PointsEvent]. */
    val appliedPenalties: List<PointsEvent> = emptyList(),
    /** The rewards redeemed today, newest first — points spent, each one a negative [PointsEvent]. */
    val todayRedemptions: List<PointsEvent> = emptyList(),
    val balance: Int = 0,
    /** True while the current week's note doesn't exist yet — the review is what creates it. */
    val showReviewCta: Boolean = false,
    /** The previous week has records and no submitted review: Home gives way to the review until it is done. */
    val reviewDue: Boolean = false,
    /**
     * The days before today whose week is still open, newest first — they can still be checked off
     * late. A closed week (its final balance written into its note) is settled and never listed.
     */
    val pastDays: List<HomePastDay> = emptyList(),
    /** The penalties the penalty sheet lists. */
    val penalties: List<Penalty> = emptyList(),
    /** The week picker's current month; null until the recorded weeks have been read. */
    val weekPicker: WeekPickerMonth? = null,
    val loading: Boolean = true,
) {
    val allTasks: List<HomeTaskRow> get() = todayTasks + weeklyTasks + monthlyTasks + adhocTasks
}

sealed interface HomeAction {
    data class OnToggleTask(val task: Task, val completed: Boolean) : HomeAction
    data class OnTogglePastDay(val task: Task, val day: LocalDate, val completed: Boolean) : HomeAction
    data class OnApplyPenalty(val penalty: Penalty) : HomeAction
    /** Opening the picker always starts at the current month. */
    data object OnWeekPickerOpen : HomeAction
    data class OnWeekPickerMonthChange(val delta: Int) : HomeAction

    // Navigation: intercepted by HomeRoot, no-ops in the ViewModel.
    data object OnThemeClick : HomeAction
    data object OnSettingsClick : HomeAction
    data object OnRedeemClick : HomeAction
    data object OnReviewClick : HomeAction
    data class OnWeekSelect(val weekId: String) : HomeAction
}

sealed interface HomeEvent {
    data class PointsEarned(val title: String, val points: Int) : HomeEvent
    data class PenaltyApplied(val name: String, val pointCost: Int) : HomeEvent
}

class HomeViewModel(
    private val taskRepository: TaskRepository,
    private val themeRepository: ThemeRepository,
    private val ledgerRepository: PointsLedgerRepository,
    private val penaltyRepository: PenaltyRepository,
    private val valueRepository: ValueRepository,
    private val completeTask: CompleteTaskUseCase,
    private val applyPenalty: ApplyPenaltyUseCase,
    private val weekCalculator: WeekCalculator,
    private val syncMdPrayer: SyncMdPrayerUseCase,
    private val penalizeMissedHabits: PenalizeMissedHabitsUseCase,
    private val syncHealth: SyncHealthUseCase,
    healthLogRepository: HealthLogRepository,
    private val reviewDue: ObserveWeeklyReviewDueUseCase,
) : ViewModel() {

    private val weekId: String = weekCalculator.weekId()
    private val previousWeekId: String = weekCalculator.previousWeekId()
    private val year = weekCalculator.today().year

    init {
        // The app has no background-sync infra, so opening Home is the trigger for every sweep.
        // The mdPrayer and health syncs are no-op early-returns unless their integration is enabled
        // (and, for mdPrayer, fully configured); the habit sweep, unless a habit missed a day that
        // has already ended. The syncs complete days first, so a day they fill is never charged.
        viewModelScope.launch {
            syncMdPrayer()
            syncHealth()
            penalizeMissedHabits()
        }
    }

    private val content: Flow<HomeState> = combine(
        combine(
            taskRepository.observeTasks(activeOnly = true),
            taskRepository.observeInstances(weekId),
            taskRepository.observeInstances(previousWeekId),
            combine(taskRepository.observeWeekStarted(weekId), reviewDue()) { started, due -> started to due },
            taskRepository.observeCompletedTaskIds(),
        ) { tasks, instances, previousInstances, (weekStarted, due), everCompleted ->
            HomeSources(tasks, instances, previousInstances, weekStarted, due, everCompleted)
        },
        themeRepository.observeTheme(year),
        ledgerRepository.observeBalance(),
        valueRepository.observeValues(),
        combine(healthLogRepository.observeWeek(weekId), healthLogRepository.observeWeek(previousWeekId)) { current, previous ->
            previous + current
        },
    ) { (tasks, instances, previousInstances, weekStarted, reviewIsDue, everCompleted), theme, balance, values, health ->
        val today = weekCalculator.today()
        val healthToday = health.find { it.date == today }
        val (_, weekNumber) = weekCalculator.isoWeek(today)
        val instanceByTask = instances.associateBy { it.taskId }
        val valueNames = values.associate { it.id to it.name }
        val objectiveNames = theme?.objectives?.associate { it.id to it.title }.orEmpty()
        val rows = tasks.map { task ->
            val instance = instanceByTask[task.id]
            // Daily, habit, and days-of-week tasks are due again every scheduled day, so a
            // completion only counts on the day it was made; weekly ones hold for the week, ad-hoc ones forever.
            val completed = if (task.isPerDay) {
                today in instance?.completedDates.orEmpty()
            } else if (task.recurrence == Recurrence.MONTHLY) {
                task.isDoneInMonthOf(today)
            } else if (task.recurrence == Recurrence.ADHOC) {
                // Done once, in any week, and never back on the list.
                task.id in everCompleted
            } else {
                instance?.completed == true
            }
            HomeTaskRow(
                task = task,
                completed = completed,
                planned = instance?.planned == true,
                linkedNames = task.linkedValueIds.mapNotNull(valueNames::get) +
                    task.linkedObjectiveIds.mapNotNull(objectiveNames::get),
                healthToday = task.healthGoal?.let { goal -> healthToday?.valueOf(goal.metric) },
            )
        }.sortedWith(compareBy({ it.completed }, { it.task.title }))
        val instancesByWeek = mapOf(weekId to instanceByTask, previousWeekId to previousInstances.associateBy { it.taskId })
        val pastDays = openPastDays(today).mapNotNull { day ->
            val dayInstances = instancesByWeek[weekCalculator.weekId(day)].orEmpty()
            val dayHealth = health.find { it.date == day }
            val dayRows = tasks
                .filter { it.isDueOn(day.dayOfWeek) && it.habitSince.let { since -> since == null || day >= since } }
                .map { task ->
                    val done = day in dayInstances[task.id]?.completedDates.orEmpty()
                    HomeTaskRow(
                        task = task,
                        completed = done,
                        missed = !done && task.recurrence == Recurrence.HABIT,
                        planned = dayInstances[task.id]?.planned == true,
                        linkedNames = task.linkedValueIds.mapNotNull(valueNames::get) +
                            task.linkedObjectiveIds.mapNotNull(objectiveNames::get),
                        healthToday = task.healthGoal?.let { goal -> dayHealth?.valueOf(goal.metric) },
                    )
                }
                .sortedWith(compareBy({ it.completed }, { it.task.title }))
            dayRows.takeIf { it.isNotEmpty() }?.let { HomePastDay(day, it) }
        }
        // Ones finished in an earlier week are history, not this week's work: off the list and the count.
        val adhocRows = rows.filter {
            it.task.recurrence == Recurrence.ADHOC && (!it.completed || instanceByTask[it.task.id]?.completed == true)
        }
        val weekEvents = ledgerRepository.eventsForWeek(weekId)
        HomeState(
            weekNumber = weekNumber,
            range = weekCalculator.rangeOf(),
            themeName = theme?.name.orEmpty(),
            hasTheme = theme != null,
            todayTasks = rows.filter { it.task.isDueOn(today.dayOfWeek) },
            weeklyTasks = rows.filter { it.task.recurrence == Recurrence.WEEKLY },
            monthlyTasks = rows.filter { it.task.recurrence == Recurrence.MONTHLY },
            adhocTasks = adhocRows,
            visibleAdhocTasks = adhocRows,
            dueAdhocTasks = adhocRows.filter { it.task.dueDate != null }
                .sortedWith(compareBy({ it.completed }, { it.task.dueDate }, { it.task.title })),
            otherAdhocTasks = adhocRows.filter { it.task.dueDate == null },
            // The ledger has no change feed of its own, but every entry moves the balance this
            // combine already watches, so reading the week here keeps the list current.
            appliedPenalties = weekEvents
                .filter { it.source == PointsSource.PENALTY }
                .sortedByDescending { it.timestamp },
            todayRedemptions = weekEvents
                .filter { it.source == PointsSource.REWARD && weekCalculator.dateOf(it.timestamp) == today }
                .sortedByDescending { it.timestamp },
            balance = balance,
            showReviewCta = !weekStarted && !reviewIsDue,
            reviewDue = reviewIsDue,
            pastDays = pastDays,
            loading = false,
        )
    }

    private val penalties: Flow<List<Penalty>> = penaltyRepository.observePenalties()

    /** The weeks the journal has a note for — the only ones the week picker lets through. */
    private val recordedWeekIds: Flow<List<String>> = ledgerRepository.observeRecordedWeekIds()

    private val monthsAgo = MutableStateFlow(0)

    private val pickerFlow: Flow<WeekPickerMonth> = combine(
        recordedWeekIds.onStart { emit(emptyList()) },
        monthsAgo,
    ) { recorded, months -> weekPickerMonth(recorded.toSet(), months) }

    val state: StateFlow<HomeState> = combine(
        content.onStart { emit(HomeState()) },
        penalties.onStart { emit(emptyList()) },
        pickerFlow,
    ) { s, p, w -> s.copy(penalties = p, weekPicker = w) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    private val _events = MutableSharedFlow<HomeEvent>()
    val events: Flow<HomeEvent> = _events

    /**
     * The picker's calendar for the month [monthsAgo] months back. Forward stops at the current
     * month, back at the oldest recorded week, so the arrows never wander into empty calendars.
     */
    private fun weekPickerMonth(recorded: Set<String>, monthsAgo: Int): WeekPickerMonth {
        val grid = weekCalculator.monthGrid(monthsAgo, recorded)
        val firstShownWeekId = grid.weeks.firstOrNull()?.weekId
        return WeekPickerMonth(
            grid = grid,
            // weekIds sort chronologically, so "older than the first row" is a string compare.
            canGoBack = firstShownWeekId != null && recorded.any { it < firstShownWeekId },
            canGoForward = monthsAgo > 0,
        )
    }

    /**
     * The days from yesterday back to the previous week's Monday, newest first, minus those of a
     * closed week. Weeks close [WeekCalculator.CLOSE_AFTER_DAYS] days after their Sunday, so the
     * previous week is normally still open; it is checked anyway, since a note can arrive closed.
     */
    private suspend fun openPastDays(today: LocalDate): List<LocalDate> {
        val firstDay = weekCalculator.rangeOf(today).start.minus(7, DateTimeUnit.DAY)
        val openWeeks = setOf(weekId, previousWeekId).filterTo(mutableSetOf()) {
            !weekCalculator.isPastClosing(it, today) && !ledgerRepository.isWeekClosed(it)
        }
        return generateSequence(today.minus(1, DateTimeUnit.DAY)) { it.minus(1, DateTimeUnit.DAY) }
            .takeWhile { it >= firstDay }
            .filter { weekCalculator.weekId(it) in openWeeks }
            .toList()
    }

    fun onAction(action: HomeAction) {
        when (action) {
            is HomeAction.OnToggleTask -> onToggleComplete(action.task, action.completed)
            is HomeAction.OnTogglePastDay -> onTogglePastDay(action.task, action.day, action.completed)
            is HomeAction.OnApplyPenalty -> onApplyPenalty(action.penalty)
            HomeAction.OnWeekPickerOpen -> monthsAgo.value = 0
            is HomeAction.OnWeekPickerMonthChange ->
                monthsAgo.value = (monthsAgo.value + action.delta).coerceAtLeast(0)
            HomeAction.OnThemeClick,
            HomeAction.OnSettingsClick,
            HomeAction.OnRedeemClick,
            HomeAction.OnReviewClick,
            is HomeAction.OnWeekSelect -> Unit
        }
    }

    private fun onToggleComplete(task: Task, completed: Boolean) = viewModelScope.launch {
        if (completed) _events.emit(HomeEvent.PointsEarned(task.title, task.points))
        completeTask(task, weekId, completed)
    }

    /** Checks off (or undoes) a per-day task for an earlier day of a week still open. */
    private fun onTogglePastDay(task: Task, day: LocalDate, completed: Boolean) = viewModelScope.launch {
        if (completed) _events.emit(HomeEvent.PointsEarned(task.title, task.points))
        completeTask(task, weekCalculator.weekId(day), completed, on = day)
    }

    private fun onApplyPenalty(penalty: Penalty) = viewModelScope.launch {
        _events.emit(HomeEvent.PenaltyApplied(penalty.name, penalty.pointCost))
        applyPenalty(weekId, penalty)
    }
}
