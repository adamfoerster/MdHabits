package com.adamfoerster.mdhabits.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.adamfoerster.mdhabits.core.domain.datetime.WeekCalculator
import com.adamfoerster.mdhabits.core.i18n.Lang
import com.adamfoerster.mdhabits.core.i18n.LocaleController
import com.adamfoerster.mdhabits.core.platform.AppInfo
import com.adamfoerster.mdhabits.core.settings.AppSettings
import com.adamfoerster.mdhabits.core.domain.model.Task
import com.adamfoerster.mdhabits.core.domain.repository.HealthAvailability
import com.adamfoerster.mdhabits.core.domain.repository.HealthDataSource
import com.adamfoerster.mdhabits.core.domain.repository.MdPrayerRepository
import com.adamfoerster.mdhabits.core.domain.repository.TaskRepository
import com.adamfoerster.mdhabits.core.domain.repository.ThemeRepository
import com.adamfoerster.mdhabits.core.domain.usecase.SyncHealthUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.SyncMdPrayerUseCase
import com.adamfoerster.mdhabits.core.domain.repository.VaultMigration
import com.adamfoerster.mdhabits.core.presentation.VaultPicker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Outcome of [SettingsAction.OnMdPrayerFolderClick], for the screen to react to (e.g. a toast). */
sealed interface MdPrayerFolderResult {
    data class Linked(val displayName: String) : MdPrayerFolderResult
    data object NotFound : MdPrayerFolderResult
    data object Cancelled : MdPrayerFolderResult
}

/** Outcome of turning the health integration on, for the screen to react to (e.g. a toast). */
sealed interface HealthEnableResult {
    data object Enabled : HealthEnableResult
    data object NotInstalled : HealthEnableResult
    data object Denied : HealthEnableResult
}

data class SettingsState(
    val version: String = "",
    val vaultName: String? = null,
    val lang: Lang = Lang.EN,
    val themeName: String = "",
    val mdPrayerEnabled: Boolean = false,
    val mdPrayerFolderName: String? = null,
    /** Active tasks the user can link mdPrayer completions to. */
    val mdPrayerTasks: List<Task> = emptyList(),
    val mdPrayerLinkedTaskId: String? = null,
    val mdPrayerLinkedTaskTitle: String? = null,
    /** False where the platform has no health store: the whole section stays hidden. */
    val healthSupported: Boolean = false,
    val healthEnabled: Boolean = false,
)

sealed interface SettingsAction {
    data object OnDataFolderClick : SettingsAction
    data class OnMdPrayerEnabledChange(val enabled: Boolean) : SettingsAction
    data object OnMdPrayerFolderClick : SettingsAction
    data class OnMdPrayerTaskSelect(val task: Task) : SettingsAction
    data object OnMdPrayerSyncClick : SettingsAction
    data class OnHealthEnabledChange(val enabled: Boolean) : SettingsAction
    data object OnHealthSyncClick : SettingsAction
    data class OnLanguageSelect(val lang: Lang) : SettingsAction
    data object OnThemeClick : SettingsAction
    data object OnPointsReportClick : SettingsAction
}

sealed interface SettingsEvent {
    data class MdPrayerFolderPicked(val result: MdPrayerFolderResult) : SettingsEvent
    data object MdPrayerSynced : SettingsEvent
    data class HealthToggled(val result: HealthEnableResult) : SettingsEvent
    data object HealthSynced : SettingsEvent
}

class SettingsViewModel(
    private val settings: AppSettings,
    private val vaultPicker: VaultPicker,
    private val vaultMigrator: VaultMigration,
    themeRepository: ThemeRepository,
    weekCalculator: WeekCalculator,
    private val localeController: LocaleController,
    appInfo: AppInfo,
    private val mdPrayerRepository: MdPrayerRepository,
    taskRepository: TaskRepository,
    private val syncMdPrayerUseCase: SyncMdPrayerUseCase,
    private val healthDataSource: HealthDataSource,
    private val syncHealthUseCase: SyncHealthUseCase,
) : ViewModel() {

    private val local = MutableStateFlow(
        SettingsState(
            version = appInfo.version,
            vaultName = settings.vaultDisplayName,
            lang = localeController.lang.value,
            mdPrayerEnabled = settings.mdPrayerEnabled,
            mdPrayerFolderName = settings.mdPrayerFolderDisplayName,
            mdPrayerLinkedTaskId = settings.mdPrayerLinkedTaskId,
            healthSupported = healthDataSource.isSupported,
            healthEnabled = settings.healthConnectEnabled,
        ),
    )

    val state: StateFlow<SettingsState> = combine(
        local,
        themeRepository.observeTheme(weekCalculator.today().year).map { it?.name.orEmpty() },
        taskRepository.observeTasks(),
        localeController.lang,
    ) { s, theme, tasks, lang ->
        s.copy(
            themeName = theme,
            mdPrayerTasks = tasks,
            mdPrayerLinkedTaskTitle = tasks.find { it.id == s.mdPrayerLinkedTaskId }?.title,
            lang = lang,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), local.value)

    // No replay and no buffer, so nothing is stored; instead [emitEvent] waits for a collector. The screen
    // can be stopped behind an external activity (folder picker, permissions) when a result is ready.
    private val _events = MutableSharedFlow<SettingsEvent>()
    val events: Flow<SettingsEvent> = _events

    /** Callers update state first; this only suspends (cancellably, with the viewModelScope) until someone listens. */
    private suspend fun emitEvent(event: SettingsEvent) {
        _events.subscriptionCount.first { it > 0 }
        _events.emit(event)
    }

    fun onAction(action: SettingsAction) {
        when (action) {
            SettingsAction.OnDataFolderClick -> viewModelScope.launch {
                val selection = vaultPicker.pickVault() ?: return@launch
                // Copies the existing notes into the new folder besides persisting the selection.
                vaultMigrator.migrateTo(selection)
                local.update { it.copy(vaultName = selection.displayName) }
            }
            // The effective UI language; changes apply app-wide immediately and are persisted.
            is SettingsAction.OnLanguageSelect -> localeController.setLanguage(action.lang.tag)
            is SettingsAction.OnMdPrayerEnabledChange -> {
                settings.mdPrayerEnabled = action.enabled
                local.update { it.copy(mdPrayerEnabled = action.enabled) }
            }
            // Launches the folder picker and, if the folder looks like an mdPrayer vault, persists it.
            SettingsAction.OnMdPrayerFolderClick -> viewModelScope.launch {
                val selection = vaultPicker.pickVault() ?: run {
                    emitEvent(SettingsEvent.MdPrayerFolderPicked(MdPrayerFolderResult.Cancelled))
                    return@launch
                }
                if (mdPrayerRepository.looksLikeMdPrayerVault(selection.ref)) {
                    settings.mdPrayerFolderRef = selection.ref
                    settings.mdPrayerFolderDisplayName = selection.displayName
                    local.update { it.copy(mdPrayerFolderName = selection.displayName) }
                    emitEvent(SettingsEvent.MdPrayerFolderPicked(MdPrayerFolderResult.Linked(selection.displayName)))
                } else {
                    emitEvent(SettingsEvent.MdPrayerFolderPicked(MdPrayerFolderResult.NotFound))
                }
            }
            is SettingsAction.OnMdPrayerTaskSelect -> {
                settings.mdPrayerLinkedTaskId = action.task.id
                local.update { it.copy(mdPrayerLinkedTaskId = action.task.id) }
            }
            // Runs the sync immediately instead of waiting for the next app open.
            SettingsAction.OnMdPrayerSyncClick -> viewModelScope.launch {
                syncMdPrayerUseCase()
                emitEvent(SettingsEvent.MdPrayerSynced)
            }
            is SettingsAction.OnHealthEnabledChange -> viewModelScope.launch { setHealthEnabled(action.enabled) }
            // Runs the health sync immediately instead of waiting for the next app open.
            SettingsAction.OnHealthSyncClick -> viewModelScope.launch {
                syncHealthUseCase()
                emitEvent(SettingsEvent.HealthSynced)
            }
            SettingsAction.OnThemeClick -> Unit // handled by the Root (navigation)
            SettingsAction.OnPointsReportClick -> Unit // handled by the Root (DiagnosticsViewModel)
        }
    }

    /**
     * Turning it on asks for Health Connect access first and only sticks once every permission was
     * granted; it then syncs right away so the user sees their goals checked off. Turning it off
     * just stops reading (the permissions are the user's to revoke in Health Connect).
     */
    private suspend fun setHealthEnabled(enabled: Boolean) {
        if (!enabled) {
            settings.healthConnectEnabled = false
            local.update { it.copy(healthEnabled = false) }
            return
        }
        if (healthDataSource.availability() == HealthAvailability.NOT_INSTALLED) {
            emitEvent(SettingsEvent.HealthToggled(HealthEnableResult.NotInstalled))
            return
        }
        if (!healthDataSource.requestPermissions()) {
            emitEvent(SettingsEvent.HealthToggled(HealthEnableResult.Denied))
            return
        }
        settings.healthConnectEnabled = true
        local.update { it.copy(healthEnabled = true) }
        syncHealthUseCase()
        emitEvent(SettingsEvent.HealthToggled(HealthEnableResult.Enabled))
    }
}
