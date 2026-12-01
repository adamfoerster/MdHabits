package com.adamfoerster.mdhabits.feature.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.adamfoerster.mdhabits.core.i18n.LocalStrings
import com.adamfoerster.mdhabits.core.designsystem.components.BackSquareButton
import com.adamfoerster.mdhabits.core.designsystem.components.CheckMark
import com.adamfoerster.mdhabits.core.designsystem.components.DashedAddButton
import com.adamfoerster.mdhabits.core.designsystem.components.EntityFormSheet
import com.adamfoerster.mdhabits.core.designsystem.components.EntityKind
import com.adamfoerster.mdhabits.core.designsystem.components.frequencyLabel
import com.adamfoerster.mdhabits.core.designsystem.components.FolderIcon
import com.adamfoerster.mdhabits.core.designsystem.components.GlyphPlate
import com.adamfoerster.mdhabits.core.designsystem.components.Kicker
import com.adamfoerster.mdhabits.core.designsystem.components.LanguageSelector
import com.adamfoerster.mdhabits.core.designsystem.components.LinkOption
import com.adamfoerster.mdhabits.core.designsystem.components.NumberCircle
import com.adamfoerster.mdhabits.core.designsystem.components.PaperTextField
import com.adamfoerster.mdhabits.core.designsystem.components.PrimaryButton
import com.adamfoerster.mdhabits.core.designsystem.components.SectionLabel
import com.adamfoerster.mdhabits.core.designsystem.components.dashedBorder
import com.adamfoerster.mdhabits.core.designsystem.components.handStyle
import com.adamfoerster.mdhabits.core.designsystem.components.paperCard
import com.adamfoerster.mdhabits.core.designsystem.components.paperClick
import com.adamfoerster.mdhabits.core.designsystem.components.sansStyle
import com.adamfoerster.mdhabits.core.designsystem.theme.Paper
import org.koin.compose.viewmodel.koinViewModel

private const val STEP_COUNT = 6

@Composable
fun OnboardingRoot(
    onDone: () -> Unit,
    viewModel: OnboardingViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    if (state.finished) {
        LaunchedEffect(Unit) { onDone() }
        return
    }

    OnboardingScreen(state, viewModel::onAction)
}

@Composable
fun OnboardingScreen(
    state: OnboardingState,
    onAction: (OnboardingAction) -> Unit,
) {
    val strings = LocalStrings.current
    var step by remember { mutableStateOf(0) }
    var sheetKind by remember { mutableStateOf<EntityKind?>(null) }

    val canAdvance = when (step) {
        0 -> true
        1 -> state.values.size >= 2
        2 -> state.themeName.isNotBlank() && state.objectives.size == 3
        3 -> (state.tasks.size + state.penalties.size) >= 3
        4 -> state.rewards.size >= 2
        else -> true
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Paper.bg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Step dots + kicker.
        Column(Modifier.padding(start = 26.dp, end = 26.dp, top = 8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(STEP_COUNT) { index ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (index <= step) Paper.accent else Paper.marginRed.copy(alpha = 0.22f)),
                    )
                }
            }
            Kicker(strings.onboarding.kickers[step], Modifier.padding(top = 12.dp))
        }

        // Step content.
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 26.dp, end = 26.dp, top = 14.dp, bottom = 26.dp),
        ) {
            when (step) {
                0 -> WelcomeStep(state, onAction)
                1 -> ValuesStep(state, onAction) { sheetKind = EntityKind.VALUE }
                2 -> ThemeStep(state, onAction) { sheetKind = EntityKind.OBJECTIVE }
                3 -> TasksStep(state, onAction, onAddTask = { sheetKind = EntityKind.TASK }, onAddPenalty = { sheetKind = EntityKind.PENALTY })
                4 -> RewardsStep(state, onAction) { sheetKind = EntityKind.REWARD }
                5 -> DoneStep()
            }
        }

        // Bottom navigation.
        Row(
            Modifier.padding(start = 26.dp, end = 26.dp, top = 14.dp, bottom = 22.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // A picked folder that already holds an annual theme is an existing vault: the setup
            // steps would only duplicate its notes, so the flow jumps straight to the last step.
            if (step > 0) {
                BackSquareButton { step = if (state.vaultHasTheme) 0 else step - 1 }
            }
            PrimaryButton(
                text = if (step == STEP_COUNT - 1) strings.onboarding.enterApp else strings.onboarding.continueLabel,
                modifier = Modifier.weight(1f),
                enabled = canAdvance,
            ) {
                when {
                    step == STEP_COUNT - 1 -> onAction(OnboardingAction.OnFinishClick)
                    state.vaultHasTheme -> step = STEP_COUNT - 1
                    else -> step++
                }
            }
        }
    }

    sheetKind?.let { kind ->
        val linkOptions = state.values.map { LinkOption(it.id, it.name, isValue = true) } +
            state.objectives.map { LinkOption(it.id, it.title, isValue = false) }
        EntityFormSheet(
            kind = kind,
            linkOptions = linkOptions,
            onDismiss = { sheetKind = null },
            // Onboarding comes before the health integration is set up, so no health goal here.
            onSave = { name, points, recurrence, daysOfWeek, linkIds, _, _, _ ->
                when (kind) {
                    EntityKind.VALUE -> onAction(OnboardingAction.OnAddValue(name, ""))
                    EntityKind.OBJECTIVE -> onAction(OnboardingAction.OnAddObjective(name, points))
                    EntityKind.TASK -> onAction(
                        OnboardingAction.OnAddTask(
                            title = name,
                            points = points,
                            recurrence = recurrence,
                            daysOfWeek = daysOfWeek,
                            valueIds = linkIds.filter { id -> state.values.any { it.id == id } },
                            objectiveIds = linkIds.filter { id -> state.objectives.any { it.id == id } },
                        ),
                    )
                    EntityKind.PENALTY -> onAction(OnboardingAction.OnAddPenalty(name, points))
                    EntityKind.REWARD -> onAction(OnboardingAction.OnAddReward(name, points))
                }
                sheetKind = null
            },
        )
    }
}

/* ------------------------------------------------------------------ steps */

@Composable
private fun WelcomeStep(state: OnboardingState, onAction: (OnboardingAction) -> Unit) {
    val strings = LocalStrings.current
    Column(Modifier.fillMaxWidth()) {
        Text(strings.onboarding.welcomeTitle, Modifier.padding(top = 6.dp), style = handStyle(40.sp))
        Text(
            strings.onboarding.welcomeBody,
            Modifier.padding(top = 8.dp),
            style = sansStyle(15.sp, Paper.body, lineHeight = 23.sp),
        )
        Spacer(Modifier.height(28.dp))
        SectionLabel(strings.settings.language, Modifier.padding(bottom = 8.dp))
        LanguageSelector(selected = state.lang, onSelect = { onAction(OnboardingAction.OnLanguageSelect(it)) })
        Spacer(Modifier.height(20.dp))
        SectionLabel(strings.onboarding.whereData, Modifier.padding(bottom = 8.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .dashedBorder(radius = 14)
                .clip(RoundedCornerShape(14.dp))
                .background(Paper.card)
                .paperClick { onAction(OnboardingAction.OnFolderClick) }
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(Paper.inset),
                contentAlignment = Alignment.Center,
            ) {
                FolderIcon(size = 22.dp)
            }
            Column(Modifier.weight(1f)) {
                Text(
                    state.vault?.displayName ?: strings.onboarding.chooseFolder,
                    style = sansStyle(14.5.sp, Paper.ink, FontWeight.SemiBold),
                )
                Text(
                    when {
                        state.vaultHasTheme -> strings.onboarding.existingVaultHint
                        state.vault != null -> strings.onboarding.folderSavedHint
                        else -> strings.onboarding.folderTapHint
                    },
                    style = sansStyle(12.sp, Paper.muted),
                )
            }
            Text(
                if (state.vault != null) strings.onboarding.swap else strings.onboarding.open,
                style = sansStyle(13.sp, Paper.accent, FontWeight.SemiBold),
            )
        }
    }
}

@Composable
private fun ValuesStep(state: OnboardingState, onAction: (OnboardingAction) -> Unit, onAdd: () -> Unit) {
    val strings = LocalStrings.current
    Column(Modifier.fillMaxWidth()) {
        Text(strings.onboarding.valuesTitle, Modifier.padding(top = 6.dp), style = handStyle(36.sp))
        Text(
            strings.onboarding.valuesBody,
            Modifier.padding(top = 6.dp, bottom = 16.dp),
            style = sansStyle(14.sp, Paper.body, lineHeight = 21.sp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            state.values.forEach { value ->
                Row(
                    Modifier.fillMaxWidth().paperCard(radius = 12).padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlyphPlate(value.name.take(1), size = 30.dp, glyphSize = 16.sp, color = Paper.subtle)
                    Text(value.name, Modifier.weight(1f), style = sansStyle(15.sp, Paper.ink, FontWeight.SemiBold))
                    Text(
                        strings.common.remove,
                        Modifier.paperClick { onAction(OnboardingAction.OnRemoveValue(value.id)) },
                        style = sansStyle(13.sp, Paper.faded),
                    )
                }
            }
        }
        DashedAddButton(strings.onboarding.addValueCta, Modifier.padding(top = 12.dp), onClick = onAdd)
    }
}

@Composable
private fun ThemeStep(state: OnboardingState, onAction: (OnboardingAction) -> Unit, onAddObjective: () -> Unit) {
    val strings = LocalStrings.current
    Column(Modifier.fillMaxWidth()) {
        Text(strings.onboarding.themeTitle, Modifier.padding(top = 6.dp), style = handStyle(36.sp))
        Text(
            strings.onboarding.themeBody,
            Modifier.padding(top = 6.dp, bottom = 14.dp),
            style = sansStyle(14.sp, Paper.body, lineHeight = 21.sp),
        )
        SectionLabel(strings.onboarding.themeName, Modifier.padding(bottom = 5.dp))
        PaperTextField(
            value = state.themeName,
            onValueChange = { onAction(OnboardingAction.OnThemeNameChange(it)) },
            placeholder = strings.onboarding.themeNamePh,
        )
        Spacer(Modifier.height(12.dp))
        SectionLabel(strings.onboarding.themeDescription, Modifier.padding(bottom = 5.dp))
        PaperTextField(
            value = state.themeDescription,
            onValueChange = { onAction(OnboardingAction.OnThemeDescriptionChange(it)) },
            placeholder = strings.onboarding.themeDescPh,
            bold = false,
            singleLine = false,
            minHeight = 96.dp,
        )
        Spacer(Modifier.height(16.dp))
        SectionLabel(strings.onboarding.objectivesTitle, Modifier.padding(bottom = 8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            state.objectives.forEachIndexed { index, objective ->
                Row(
                    Modifier.fillMaxWidth().paperCard(radius = 12).padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    NumberCircle(index + 1)
                    Text(objective.title, Modifier.weight(1f), style = sansStyle(14.5.sp, Paper.ink, FontWeight.SemiBold))
                    Text("+${objective.points}", style = sansStyle(13.sp, Paper.subtle, FontWeight.Bold))
                    Text(
                        strings.common.remove,
                        Modifier.paperClick { onAction(OnboardingAction.OnRemoveObjective(objective.id)) },
                        style = sansStyle(13.sp, Paper.faded),
                    )
                }
            }
        }
        if (state.objectives.size < 3) {
            DashedAddButton("+ ${strings.sheets.objectiveTitle}", Modifier.padding(top = 12.dp), onClick = onAddObjective)
        }
    }
}

@Composable
private fun TasksStep(
    state: OnboardingState,
    onAction: (OnboardingAction) -> Unit,
    onAddTask: () -> Unit,
    onAddPenalty: () -> Unit,
) {
    val strings = LocalStrings.current
    Column(Modifier.fillMaxWidth()) {
        Text(strings.onboarding.tasksTitle, Modifier.padding(top = 6.dp), style = handStyle(36.sp))
        Text(
            strings.onboarding.tasksBody,
            Modifier.padding(top = 6.dp, bottom = 14.dp),
            style = sansStyle(14.sp, Paper.body, lineHeight = 21.sp),
        )
        SectionLabel(strings.cad.tasks, Modifier.padding(bottom = 8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.tasks.forEach { task ->
                Row(
                    Modifier.fillMaxWidth().paperCard(radius = 12).padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(task.title, Modifier.weight(1f), style = sansStyle(14.5.sp, Paper.ink, FontWeight.SemiBold))
                    Text(
                        strings.frequencyLabel(task),
                        style = sansStyle(11.sp, Paper.faded),
                    )
                    Text("+${task.points}", style = sansStyle(13.sp, Paper.green, FontWeight.Bold))
                    Text(
                        strings.common.remove,
                        Modifier.paperClick { onAction(OnboardingAction.OnRemoveTask(task.id)) },
                        style = sansStyle(13.sp, Paper.faded),
                    )
                }
            }
        }
        DashedAddButton("+ ${strings.sheets.taskTitle}", Modifier.padding(top = 10.dp), onClick = onAddTask)
        SectionLabel(strings.onboarding.penaltiesTitle, Modifier.padding(top = 16.dp, bottom = 8.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.penalties.forEach { penalty ->
                Row(
                    Modifier.fillMaxWidth().paperCard(radius = 12).padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(penalty.name, Modifier.weight(1f), style = sansStyle(14.5.sp, Paper.ink, FontWeight.SemiBold))
                    Text("−${penalty.pointCost}", style = sansStyle(13.sp, Paper.danger, FontWeight.Bold))
                    Text(
                        strings.common.remove,
                        Modifier.paperClick { onAction(OnboardingAction.OnRemovePenalty(penalty.id)) },
                        style = sansStyle(13.sp, Paper.faded),
                    )
                }
            }
        }
        DashedAddButton("+ ${strings.sheets.penaltyTitle}", Modifier.padding(top = 10.dp), onClick = onAddPenalty)
    }
}

@Composable
private fun RewardsStep(state: OnboardingState, onAction: (OnboardingAction) -> Unit, onAdd: () -> Unit) {
    val strings = LocalStrings.current
    Column(Modifier.fillMaxWidth()) {
        Text(strings.onboarding.rewardsTitle, Modifier.padding(top = 6.dp), style = handStyle(36.sp))
        Text(
            strings.onboarding.rewardsBody,
            Modifier.padding(top = 6.dp, bottom = 14.dp),
            style = sansStyle(14.sp, Paper.body, lineHeight = 21.sp),
        )
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            state.rewards.forEach { reward ->
                Row(
                    Modifier.fillMaxWidth().paperCard(radius = 12).padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    GlyphPlate("★", glyphSize = 18.sp)
                    Text(reward.name, Modifier.weight(1f), style = sansStyle(15.sp, Paper.ink, FontWeight.SemiBold))
                    Text("${reward.pointCost} ${strings.common.pointsSuffix}", style = sansStyle(14.sp, Paper.subtle, FontWeight.Bold))
                    Text(
                        strings.common.remove,
                        Modifier.paperClick { onAction(OnboardingAction.OnRemoveReward(reward.id)) },
                        style = sansStyle(13.sp, Paper.faded),
                    )
                }
            }
        }
        DashedAddButton(strings.onboarding.addRewardCta, Modifier.padding(top = 12.dp), onClick = onAdd)
    }
}

@Composable
private fun DoneStep() {
    val strings = LocalStrings.current
    Column(
        Modifier.fillMaxWidth().padding(top = 120.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(88.dp).clip(CircleShape).background(Paper.greenCircle),
            contentAlignment = Alignment.Center,
        ) {
            CheckMark(color = androidx.compose.ui.graphics.Color.White, size = 40.dp, stroke = 2.4f)
        }
        Text(strings.onboarding.doneTitle, Modifier.padding(top = 22.dp), style = handStyle(40.sp), textAlign = TextAlign.Center)
        Text(
            strings.onboarding.doneBody,
            Modifier.padding(top = 6.dp, start = 32.dp, end = 32.dp),
            style = sansStyle(15.sp, Paper.body, lineHeight = 23.sp),
            textAlign = TextAlign.Center,
        )
    }
}
