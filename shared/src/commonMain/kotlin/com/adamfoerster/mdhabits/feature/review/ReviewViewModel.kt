package com.adamfoerster.mdhabits.feature.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.adamfoerster.mdhabits.core.domain.datetime.WeekCalculator
import com.adamfoerster.mdhabits.core.domain.datetime.WeekRange
import com.adamfoerster.mdhabits.core.domain.model.Recurrence
import com.adamfoerster.mdhabits.core.domain.model.Task
import com.adamfoerster.mdhabits.core.domain.model.WeeklyReport
import com.adamfoerster.mdhabits.core.domain.model.WeeklyReview
import com.adamfoerster.mdhabits.core.domain.repository.PointsLedgerRepository
import com.adamfoerster.mdhabits.core.domain.repository.TaskRepository
import com.adamfoerster.mdhabits.core.domain.repository.ThemeRepository
import com.adamfoerster.mdhabits.core.domain.repository.WeeklyReviewRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.minus

data class ReviewState(
    val step: Int = 1,
    val tasks: List<Task> = emptyList(),
    val completedCount: Int = 0,
    val report: WeeklyReport? = null,
    val commitIds: Set<String> = emptySet(),
    val journal: String = "",
    val proximity: Int = 3,
    val reviewWeekNumber: Int = 0,
    val planWeekNumber: Int = 0,
    val planWeekRange: WeekRange? = null,
)

sealed interface ReviewAction {
    data class OnJournalChange(val text: String) : ReviewAction
    data class OnProximityClick(val value: Int) : ReviewAction
    data object OnNextClick : ReviewAction
    data object OnBackToStep1Click : ReviewAction
    data class OnCommitToggle(val taskId: String) : ReviewAction
    data object OnStartWeekClick : ReviewAction
    data object OnBackClick : ReviewAction
}

sealed interface ReviewEvent {
    data object Submitted : ReviewEvent
}

/** An ad-hoc task that was already completed, in any week — it never comes back to plan. */
private fun Task.isFinishedAdhoc(everCompleted: Set<String>) =
    recurrence == Recurrence.ADHOC && id in everCompleted

class ReviewViewModel(
    private val taskRepository: TaskRepository,
    private val ledgerRepository: PointsLedgerRepository,
    private val reviewRepository: WeeklyReviewRepository,
    private val themeRepository: ThemeRepository,
    private val weekCalculator: WeekCalculator,
    private val clock: Clock = Clock.System,
) : ViewModel() {

    // The review looks back at the week that just ended and plans the week that just started:
    // the journal/report target the previous week's note, the commitments create the new one.
    private val previousMonday = weekCalculator.rangeOf().start.minus(7, DateTimeUnit.DAY)
    val reviewWeekId: String = weekCalculator.weekId(previousMonday)

    val planWeekId: String = weekCalculator.weekId()

    private val _state = MutableStateFlow(
        ReviewState(
            reviewWeekNumber = weekCalculator.isoWeek(previousMonday).second,
            planWeekNumber = weekCalculator.isoWeek(weekCalculator.today()).second,
            planWeekRange = weekCalculator.rangeOf(),
        ),
    )
    val state: StateFlow<ReviewState> = _state.asStateFlow()

    // No replay and no buffer: an event produced while nobody observes (screen off) is dropped.
    private val _events = MutableSharedFlow<ReviewEvent>()
    val events: Flow<ReviewEvent> = _events

    init {
        viewModelScope.launch {
            combine(
                taskRepository.observeTasks(activeOnly = true),
                taskRepository.observeInstances(reviewWeekId),
                taskRepository.observeCompletedTaskIds(),
            ) { tasks, instances, everCompleted ->
                tasks.filterNot { it.isFinishedAdhoc(everCompleted) } to instances.count { it.completed }
            }.collect { (tasks, completed) ->
                _state.update { it.copy(tasks = tasks, completedCount = completed) }
            }
        }
        viewModelScope.launch {
            val report = ledgerRepository.weeklyReport(reviewWeekId)
            _state.update { it.copy(report = report) }
        }
        // Pre-select every task as a commitment for the new week; the user unchecks what's out.
        viewModelScope.launch {
            val tasks = taskRepository.observeTasks(activeOnly = true).first()
            val everCompleted = taskRepository.observeCompletedTaskIds().first()
            val ids = tasks.filterNot { it.isFinishedAdhoc(everCompleted) }.map { it.id }.toSet()
            _state.update { it.copy(commitIds = ids) }
        }
        // Restore a draft review if one exists.
        viewModelScope.launch {
            reviewRepository.getReview(reviewWeekId)?.let { existing ->
                _state.update { s ->
                    s.copy(
                        journal = existing.journal,
                        proximity = existing.objectiveRatings.values.firstOrNull() ?: s.proximity,
                    )
                }
            }
        }
    }

    fun onAction(action: ReviewAction) {
        when (action) {
            is ReviewAction.OnJournalChange -> _state.update { it.copy(journal = action.text) }
            is ReviewAction.OnProximityClick -> _state.update { it.copy(proximity = action.value) }
            ReviewAction.OnNextClick -> _state.update { it.copy(step = 2) }
            ReviewAction.OnBackToStep1Click -> _state.update { it.copy(step = 1) }
            is ReviewAction.OnCommitToggle -> _state.update {
                val ids = it.commitIds
                it.copy(commitIds = if (action.taskId in ids) ids - action.taskId else ids + action.taskId)
            }
            ReviewAction.OnStartWeekClick -> submit()
            ReviewAction.OnBackClick -> Unit // navigation is the Root's job
        }
    }

    /** Writes the review into the previous week's note and plans the new week, creating its note. */
    private fun submit() {
        viewModelScope.launch {
            val current = _state.value
            val objectives = themeRepository.getTheme(weekCalculator.today().year)?.objectives.orEmpty()
            reviewRepository.upsert(
                WeeklyReview(
                    weekId = reviewWeekId,
                    journal = current.journal,
                    objectiveRatings = objectives.associate { it.id to current.proximity },
                    plannedTaskIds = current.commitIds.toList(),
                    submittedAt = clock.now(),
                ),
            )
            taskRepository.setPlanned(planWeekId, current.commitIds.toList())
            _events.emit(ReviewEvent.Submitted)
        }
    }
}
