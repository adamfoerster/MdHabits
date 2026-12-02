package com.adamfoerster.mdhabits.feature.theme

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.adamfoerster.mdhabits.core.domain.datetime.WeekCalculator
import com.adamfoerster.mdhabits.core.domain.model.AnnualTheme
import com.adamfoerster.mdhabits.core.domain.model.Objective
import com.adamfoerster.mdhabits.core.domain.repository.ThemeRepository
import com.adamfoerster.mdhabits.core.domain.usecase.AchieveObjectiveUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ThemeState(
    val year: Int = 0,
    val theme: AnnualTheme? = null,
)

sealed interface ThemeAction {
    data class OnObjectiveClick(val objective: Objective) : ThemeAction
    data object OnBackClick : ThemeAction
}

sealed interface ThemeEvent {
    data class ObjectiveAchieved(val title: String, val points: Int) : ThemeEvent
}

class ThemeViewModel(
    themeRepository: ThemeRepository,
    private val achieveObjective: AchieveObjectiveUseCase,
    private val weekCalculator: WeekCalculator,
) : ViewModel() {

    private val year = weekCalculator.today().year

    val state: StateFlow<ThemeState> = themeRepository.observeTheme(year)
        .map { ThemeState(year, it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeState(year, null))

    // No replay and no buffer: an event produced while nobody observes (screen off) is dropped.
    private val _events = MutableSharedFlow<ThemeEvent>()
    val events: Flow<ThemeEvent> = _events

    fun onAction(action: ThemeAction) {
        when (action) {
            is ThemeAction.OnObjectiveClick -> viewModelScope.launch {
                val objective = action.objective
                if (!objective.achieved) _events.emit(ThemeEvent.ObjectiveAchieved(objective.title, objective.points))
                achieveObjective(weekCalculator.weekId(), objective, !objective.achieved)
            }
            ThemeAction.OnBackClick -> Unit // handled by the Root (navigation)
        }
    }
}
