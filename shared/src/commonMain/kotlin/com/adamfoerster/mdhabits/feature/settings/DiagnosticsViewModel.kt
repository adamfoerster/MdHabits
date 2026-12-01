package com.adamfoerster.mdhabits.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.adamfoerster.mdhabits.core.domain.repository.PointsReportWriter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

sealed interface DiagnosticsAction {
    data object OnPointsReportClick : DiagnosticsAction
}

sealed interface DiagnosticsEvent {
    /** Where the report went (the vault's real location plus the path in it), or null if writing failed. */
    data class PointsReportWritten(val location: String?) : DiagnosticsEvent
}

/** Backs the Settings "points report" row: writes the diagnostic note into the vault. */
class DiagnosticsViewModel(private val pointsReport: PointsReportWriter) : ViewModel() {

    // No replay and no buffer: the event waits (cancellably) for a collector before it is emitted.
    private val _events = MutableSharedFlow<DiagnosticsEvent>()
    val events: Flow<DiagnosticsEvent> = _events

    fun onAction(action: DiagnosticsAction) {
        when (action) {
            DiagnosticsAction.OnPointsReportClick -> viewModelScope.launch {
                val location = runCatching { pointsReport.write() }.getOrNull()?.let { path ->
                    pointsReport.location.takeIf { it.isNotEmpty() }?.let { "$it\n$path" } ?: path
                }
                _events.subscriptionCount.first { it > 0 }
                _events.emit(DiagnosticsEvent.PointsReportWritten(location))
            }
        }
    }
}
