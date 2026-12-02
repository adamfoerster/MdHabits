package com.adamfoerster.mdhabits.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.adamfoerster.mdhabits.core.domain.datetime.WeekCalculator
import com.adamfoerster.mdhabits.core.i18n.Lang
import com.adamfoerster.mdhabits.core.i18n.LocaleController
import com.adamfoerster.mdhabits.core.domain.newId
import com.adamfoerster.mdhabits.core.settings.AppSettings
import com.adamfoerster.mdhabits.core.domain.model.AnnualTheme
import com.adamfoerster.mdhabits.core.domain.model.Objective
import com.adamfoerster.mdhabits.core.domain.model.Penalty
import com.adamfoerster.mdhabits.core.domain.model.PersonalValue
import com.adamfoerster.mdhabits.core.domain.model.Recurrence
import com.adamfoerster.mdhabits.core.domain.model.Reward
import com.adamfoerster.mdhabits.core.domain.model.Task
import com.adamfoerster.mdhabits.core.domain.model.stampHabitSince
import com.adamfoerster.mdhabits.core.domain.repository.PenaltyRepository
import com.adamfoerster.mdhabits.core.domain.repository.RewardRepository
import com.adamfoerster.mdhabits.core.domain.repository.TaskRepository
import com.adamfoerster.mdhabits.core.domain.repository.ThemeRepository
import com.adamfoerster.mdhabits.core.domain.repository.VaultInspection
import com.adamfoerster.mdhabits.core.domain.repository.ValueRepository
import com.adamfoerster.mdhabits.core.domain.repository.VaultMigration
import com.adamfoerster.mdhabits.core.presentation.VaultPicker
import com.adamfoerster.mdhabits.core.domain.model.VaultSelection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.DayOfWeek

/** Draft accumulated across the onboarding steps before it is persisted on finish. */
data class OnboardingState(
    val vault: VaultSelection? = null,
    /** The picked folder already holds an annual theme note, so the setup steps are skipped. */
    val vaultHasTheme: Boolean = false,
    val values: List<PersonalValue> = emptyList(),
    val themeName: String = "",
    val themeDescription: String = "",
    val objectives: List<Objective> = emptyList(),
    val tasks: List<Task> = emptyList(),
    val penalties: List<Penalty> = emptyList(),
    val rewards: List<Reward> = emptyList(),
    val pickingFolder: Boolean = false,
    val finished: Boolean = false,
    /** The effective UI language; the welcome step's selector applies changes app-wide. */
    val lang: Lang = Lang.EN,
)

sealed interface OnboardingAction {
    data class OnLanguageSelect(val lang: Lang) : OnboardingAction
    data object OnFolderClick : OnboardingAction
    data class OnAddValue(val name: String, val description: String = "") : OnboardingAction
    data class OnRemoveValue(val id: String) : OnboardingAction
    data class OnThemeNameChange(val name: String) : OnboardingAction
    data class OnThemeDescriptionChange(val text: String) : OnboardingAction
    data class OnAddObjective(val title: String, val points: Int) : OnboardingAction
    data class OnRemoveObjective(val id: String) : OnboardingAction
    data class OnAddTask(
        val title: String,
        val points: Int,
        val recurrence: Recurrence = Recurrence.WEEKLY,
        val daysOfWeek: List<DayOfWeek> = emptyList(),
        val valueIds: List<String> = emptyList(),
        val objectiveIds: List<String> = emptyList(),
    ) : OnboardingAction
    data class OnRemoveTask(val id: String) : OnboardingAction
    data class OnAddPenalty(val name: String, val cost: Int) : OnboardingAction
    data class OnRemovePenalty(val id: String) : OnboardingAction
    data class OnAddReward(val name: String, val cost: Int) : OnboardingAction
    data class OnRemoveReward(val id: String) : OnboardingAction
    data object OnFinishClick : OnboardingAction
}

class OnboardingViewModel(
    private val valueRepository: ValueRepository,
    private val themeRepository: ThemeRepository,
    private val taskRepository: TaskRepository,
    private val penaltyRepository: PenaltyRepository,
    private val rewardRepository: RewardRepository,
    private val settings: AppSettings,
    private val vaultPicker: VaultPicker,
    private val vaultMigrator: VaultMigration,
    private val vaultInspector: VaultInspection,
    private val weekCalculator: WeekCalculator,
    private val localeController: LocaleController,
) : ViewModel() {

    private val _draft = MutableStateFlow(OnboardingState(lang = localeController.lang.value))
    val state = _draft.asStateFlow()

    init {
        viewModelScope.launch {
            localeController.lang.collect { l -> _draft.update { it.copy(lang = l) } }
        }
    }

    fun onAction(action: OnboardingAction) {
        when (action) {
            is OnboardingAction.OnLanguageSelect -> setLanguage(action.lang)
            OnboardingAction.OnFolderClick -> pickFolder()
            is OnboardingAction.OnAddValue -> addValue(action.name, action.description)
            is OnboardingAction.OnRemoveValue -> removeValue(action.id)
            is OnboardingAction.OnThemeNameChange -> setThemeName(action.name)
            is OnboardingAction.OnThemeDescriptionChange -> setThemeDescription(action.text)
            is OnboardingAction.OnAddObjective -> addObjective(action.title, action.points)
            is OnboardingAction.OnRemoveObjective -> removeObjective(action.id)
            is OnboardingAction.OnAddTask -> addTask(
                action.title, action.points, action.recurrence, action.daysOfWeek,
                action.valueIds, action.objectiveIds,
            )
            is OnboardingAction.OnRemoveTask -> removeTask(action.id)
            is OnboardingAction.OnAddPenalty -> addPenalty(action.name, action.cost)
            is OnboardingAction.OnRemovePenalty -> removePenalty(action.id)
            is OnboardingAction.OnAddReward -> addReward(action.name, action.cost)
            is OnboardingAction.OnRemoveReward -> removeReward(action.id)
            OnboardingAction.OnFinishClick -> finish()
        }
    }

    private fun setLanguage(lang: Lang) = localeController.setLanguage(lang.tag)

    private fun pickFolder() {
        if (_draft.value.pickingFolder) return
        _draft.update { it.copy(pickingFolder = true) }
        viewModelScope.launch {
            val selection = vaultPicker.pickVault()
            if (selection == null) {
                _draft.update { it.copy(pickingFolder = false) }
            } else {
                val hasTheme = vaultInspector.hasAnnualTheme(selection)
                _draft.update {
                    it.copy(vault = selection, vaultHasTheme = hasTheme, pickingFolder = false)
                }
            }
        }
    }

    private fun addValue(name: String, description: String) = _draft.update {
        it.copy(values = it.values + PersonalValue(newId("v"), name.trim(), description.trim()))
    }

    private fun removeValue(id: String) = _draft.update { it.copy(values = it.values.filterNot { v -> v.id == id }) }

    private fun setThemeName(name: String) = _draft.update { it.copy(themeName = name) }
    private fun setThemeDescription(text: String) = _draft.update { it.copy(themeDescription = text) }

    private fun addObjective(title: String, points: Int) = _draft.update {
        it.copy(objectives = it.objectives + Objective(newId("obj"), title.trim(), points))
    }

    private fun removeObjective(id: String) =
        _draft.update { it.copy(objectives = it.objectives.filterNot { o -> o.id == id }) }

    private fun addTask(
        title: String,
        points: Int,
        recurrence: Recurrence = Recurrence.WEEKLY,
        daysOfWeek: List<DayOfWeek> = emptyList(),
        valueIds: List<String> = emptyList(),
        objectiveIds: List<String> = emptyList(),
    ) = _draft.update {
        it.copy(
            tasks = it.tasks + Task(
                id = newId("t"),
                title = title.trim(),
                points = points,
                recurrence = recurrence,
                daysOfWeek = daysOfWeek,
                linkedValueIds = valueIds,
                linkedObjectiveIds = objectiveIds,
            ).stampHabitSince(weekCalculator.today()),
        )
    }

    private fun removeTask(id: String) = _draft.update { it.copy(tasks = it.tasks.filterNot { t -> t.id == id }) }

    private fun addPenalty(name: String, cost: Int) = _draft.update {
        it.copy(penalties = it.penalties + Penalty(newId("p"), name.trim(), cost))
    }

    private fun removePenalty(id: String) =
        _draft.update { it.copy(penalties = it.penalties.filterNot { p -> p.id == id }) }

    private fun addReward(name: String, cost: Int) = _draft.update {
        it.copy(rewards = it.rewards + Reward(newId("r"), name.trim(), cost))
    }

    private fun removeReward(id: String) =
        _draft.update { it.copy(rewards = it.rewards.filterNot { r -> r.id == id }) }

    private fun finish() {
        val d = _draft.value
        viewModelScope.launch {
            // The vault choice must be persisted before anything is written: repositories write
            // through VaultFileSystem, which resolves the folder from settings on every call.
            d.vault?.let { vaultMigrator.migrateTo(it) }

            // An existing vault (it already holds an annual theme) is the source of truth: the
            // setup steps were skipped, so nothing may be seeded over its notes.
            if (!d.vaultHasTheme) {
                d.values.forEach { valueRepository.upsert(it) }
                themeRepository.upsertTheme(
                    AnnualTheme(
                        id = newId("theme"),
                        year = weekCalculator.today().year,
                        name = d.themeName.trim(),
                        description = d.themeDescription.trim(),
                        objectives = d.objectives,
                    ),
                )
                d.tasks.forEach { taskRepository.upsert(it) }
                d.penalties.forEach { penaltyRepository.upsert(it) }
                d.rewards.forEach { rewardRepository.upsert(it) }

                // Plan the created weekly tasks for the current week so Home shows them immediately.
                taskRepository.setPlanned(weekCalculator.weekId(), d.tasks.map { it.id })
            }

            settings.onboardingComplete = true
            _draft.update { it.copy(finished = true) }
        }
    }
}
