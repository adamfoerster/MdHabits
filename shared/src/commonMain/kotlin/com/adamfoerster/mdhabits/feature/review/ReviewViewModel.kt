package com.adamfoerster.mdhabits.feature.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.adamfoerster.mdhabits.core.domain.datetime.WeekCalculator
import com.adamfoerster.mdhabits.core.domain.datetime.WeekRange
import com.adamfoerster.mdhabits.core.domain.model.Objective
import com.adamfoerster.mdhabits.core.domain.model.ObjectiveProgress
import com.adamfoerster.mdhabits.core.domain.model.Recurrence
import com.adamfoerster.mdhabits.core.domain.model.Task
import com.adamfoerster.mdhabits.core.domain.model.WeekSummary
import com.adamfoerster.mdhabits.core.domain.model.WeeklyReview
import com.adamfoerster.mdhabits.core.domain.usecase.BuildWeekSummaryUseCase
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

const val FEELING_MAX = 140

data class ReviewState(
    val step: Int = 1,
    val tasks: List<Task> = emptyList(),
    val summary: WeekSummary? = null,
    val commitIds: Set<String> = emptySet(),
    val feeling: String = "",
    /** The objectives of the theme of the reviewed week's year. */
    val objectives: List<Objective> = emptyList(),
    val progress: Map<String, ObjectiveProgress> = emptyMap(),
    val reviewWeekNumber: Int = 0,
    val planWeekNumber: Int = 0,
    val planWeekRange: WeekRange? = null,
) {
    val canContinue: Boolean
        get() = feeling.isNotBlank() && objectives.all { it.id in progress }
}

sealed interface ReviewAction {
    data class OnFeelingChange(val text: String) : ReviewAction
    data class OnObjectiveProgress(val objectiveId: String, val progress: ObjectiveProgress) : ReviewAction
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
    private val buildWeekSummary: BuildWeekSummaryUseCase,
    private val clock: Clock = Clock.System,
) : ViewModel() {

    // The draft's legacy fields are no longer asked, but a submit passes them through untouched.
    private var legacyJournal = ""
    private var legacyRatings: Map<String, Int> = emptyMap()

    // The review looks back at the week that just ended and plans the week that just started:
    // the journal/report target the previous week's note, the commitments create the new one.
    private val previousMonday = weekCalculator.rangeOf().start.minus(7, DateTimeUnit.DAY)
    val reviewWeekId: String = weekCalculator.weekId(previousMonday)

    private val reviewYear = weekCalculator.isoWeek(previousMonday).first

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
                taskRepository.observeCompletedTaskIds(),
            ) { tasks, everCompleted ->
                tasks.filterNot { it.isFinishedAdhoc(everCompleted) }
            }.collect { tasks ->
                _state.update { it.copy(tasks = tasks) }
            }
        }
        viewModelScope.launch {
            val summary = buildWeekSummary(reviewWeekId)
            _state.update { it.copy(summary = summary) }
        }
        viewModelScope.launch {
            val objectives = themeRepository.getTheme(reviewYear)?.objectives.orEmpty()
            _state.update { it.copy(objectives = objectives) }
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
                legacyJournal = existing.journal
                legacyRatings = existing.objectiveRatings
                _state.update { s ->
                    s.copy(feeling = existing.feeling, progress = existing.objectiveProgress)
                }
            }
        }
    }

    fun onAction(action: ReviewAction) {
        when (action) {
            is ReviewAction.OnFeelingChange -> _state.update {
                it.copy(feeling = action.text.replace(Regex("\\s*[\\r\\n]+\\s*"), " ").take(FEELING_MAX))
            }
            is ReviewAction.OnObjectiveProgress -> _state.update {
                it.copy(progress = it.progress + (action.objectiveId to action.progress))
            }
            ReviewAction.OnNextClick -> _state.update { if (it.canContinue) it.copy(step = 2) else it }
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
            if (!current.canContinue) return@launch
            val summary = buildWeekSummary(reviewWeekId)
            reviewRepository.upsert(
                WeeklyReview(
                    weekId = reviewWeekId,
                    journal = legacyJournal,
                    objectiveRatings = legacyRatings,
                    plannedTaskIds = current.commitIds.toList(),
                    submittedAt = clock.now(),
                    feeling = current.feeling.trim(),
                    objectiveProgress = current.progress.filterKeys { id -> current.objectives.any { it.id == id } },
                    stats = summary.stats,
                ),
            )
            taskRepository.setPlanned(planWeekId, current.commitIds.toList())
            _events.emit(ReviewEvent.Submitted)
        }
    }
}
