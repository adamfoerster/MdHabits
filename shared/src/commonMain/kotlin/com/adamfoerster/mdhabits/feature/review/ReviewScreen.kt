package com.adamfoerster.mdhabits.feature.review

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.adamfoerster.mdhabits.core.i18n.LocalStrings
import com.adamfoerster.mdhabits.core.i18n.Strings
import com.adamfoerster.mdhabits.core.presentation.ObserveAsEvents
import com.adamfoerster.mdhabits.core.domain.model.Recurrence
import com.adamfoerster.mdhabits.core.domain.model.Task
import com.adamfoerster.mdhabits.core.designsystem.components.BackSquareButton
import com.adamfoerster.mdhabits.core.designsystem.components.Chevron
import com.adamfoerster.mdhabits.core.designsystem.components.CommitCheckbox
import com.adamfoerster.mdhabits.core.designsystem.components.Kicker
import com.adamfoerster.mdhabits.core.designsystem.components.PaperTextField
import com.adamfoerster.mdhabits.core.designsystem.components.PrimaryButton
import com.adamfoerster.mdhabits.core.designsystem.components.SectionLabel
import com.adamfoerster.mdhabits.core.designsystem.components.dashedBorder
import com.adamfoerster.mdhabits.core.designsystem.components.frequencyLabel
import com.adamfoerster.mdhabits.core.designsystem.components.handStyle
import com.adamfoerster.mdhabits.core.designsystem.components.paperCard
import com.adamfoerster.mdhabits.core.designsystem.components.paperClick
import com.adamfoerster.mdhabits.core.designsystem.components.sansStyle
import com.adamfoerster.mdhabits.core.designsystem.theme.Paper
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun ReviewRoot(
    onBack: () -> Unit,
    viewModel: ReviewViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            ReviewEvent.Submitted -> onBack()
        }
    }

    ReviewScreen(state) { action ->
        when (action) {
            ReviewAction.OnBackClick -> onBack()
            else -> viewModel.onAction(action)
        }
    }
}

@Composable
fun ReviewScreen(
    state: ReviewState,
    onAction: (ReviewAction) -> Unit,
) {
    val strings = LocalStrings.current

    Box(Modifier.fillMaxSize().background(Paper.bg)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            // Back link.
            Row(
                Modifier
                    .padding(start = 20.dp, top = 6.dp, bottom = 8.dp)
                    .paperClick { onAction(ReviewAction.OnBackClick) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Chevron(left = true, color = Paper.subtle, size = 16.dp)
                Text(strings.common.back, style = sansStyle(13.sp, Paper.subtle, FontWeight.SemiBold))
            }

            // Header with two-step progress.
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 8.dp)) {
                Kicker(strings.review.kicker(state.reviewWeekNumber))
                Text(
                    if (state.step == 1) strings.review.title1 else strings.review.title2,
                    Modifier.padding(top = 2.dp),
                    style = handStyle(34.sp),
                )
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StepBar(Paper.accent, Modifier.weight(1f))
                    StepBar(
                        if (state.step == 2) Paper.accent else Paper.marginRed.copy(alpha = 0.22f),
                        Modifier.weight(1f),
                    )
                }
                Text(
                    if (state.step == 1) strings.review.step1 else strings.review.step2,
                    Modifier.padding(top = 6.dp),
                    style = sansStyle(11.5.sp, Paper.muted, FontWeight.Medium),
                )
            }

            if (state.step == 1) {
                RetrospectiveStep(strings, state, onAction)
            } else {
                CommitStep(strings, state, onAction)
            }
        }
    }
}

@Composable
private fun StepBar(color: Color, modifier: Modifier) {
    Box(modifier.height(4.dp).clip(RoundedCornerShape(2.dp)).background(color))
}

@Composable
private fun RetrospectiveStep(
    strings: Strings,
    state: ReviewState,
    onAction: (ReviewAction) -> Unit,
) {
    val journal = state.journal
    val proximity = state.proximity
    Column(
        Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Report stats 2x2.
        Column {
            SectionLabel(strings.review.report, Modifier.padding(bottom = 10.dp))
            val report = state.report
            val stats = listOf(
                Triple("${report?.completedTasks?.size ?: state.completedCount}/${state.tasks.size}", strings.review.statTasksDone, Paper.green),
                Triple("+${report?.earned ?: 0}", strings.review.statPointsEarned, Paper.ink),
                Triple("${report?.penalties?.size ?: 0}", strings.review.statPenalties, Paper.danger),
                Triple("${report?.endingBalance ?: 0}", strings.review.statBalance, Paper.accent),
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                stats.chunked(2).forEach { rowStats ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowStats.forEach { (value, label, color) ->
                            Column(
                                Modifier
                                    .weight(1f)
                                    .paperCard(radius = 14)
                                    .padding(horizontal = 16.dp, vertical = 15.dp),
                            ) {
                                Text(value, style = handStyle(30.sp, color))
                                Text(label, Modifier.padding(top = 3.dp), style = sansStyle(12.sp, Paper.muted))
                            }
                        }
                    }
                }
            }
        }

        // Journal.
        Column {
            SectionLabel(strings.review.journal, Modifier.padding(bottom = 10.dp))
            PaperTextField(
                value = journal,
                onValueChange = { onAction(ReviewAction.OnJournalChange(it)) },
                placeholder = strings.review.journalPh,
                bold = false,
                singleLine = false,
                minHeight = 130.dp,
            )
        }

        // Proximity 1..5.
        Column {
            SectionLabel(strings.review.proximityQ, Modifier.padding(bottom = 4.dp))
            Text(
                strings.review.proxLabels[proximity - 1],
                Modifier.padding(bottom = 12.dp),
                style = sansStyle(13.sp, Paper.muted),
            )
            val icons = listOf("↓↓", "↓", "→", "↑", "↑↑")
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                icons.forEachIndexed { index, icon ->
                    val selected = proximity == index + 1
                    Box(
                        Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(if (selected) Paper.ink else Paper.card)
                            .border(
                                1.5.dp,
                                if (selected) Paper.ink else Paper.borderStrong,
                                RoundedCornerShape(11.dp),
                            )
                            .paperClick { onAction(ReviewAction.OnProximityClick(index + 1)) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            icon,
                            style = sansStyle(16.sp, if (selected) Paper.onDark else Paper.muted, FontWeight.Bold),
                        )
                    }
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            PrimaryButton(strings.review.planNext, Modifier.weight(1f)) { onAction(ReviewAction.OnNextClick) }
        }
    }
}

@Composable
private fun CommitStep(
    strings: Strings,
    state: ReviewState,
    onAction: (ReviewAction) -> Unit,
) {
    val range = state.planWeekRange ?: return
    val rangeLabel = "${strings.common.shortDate(range.start.dayOfMonth, range.start.monthNumber)} – " +
        strings.common.shortDate(range.endInclusive.dayOfMonth, range.endInclusive.monthNumber)

    Column(
        Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            strings.review.commitIntro(state.planWeekNumber, rangeLabel),
            style = sansStyle(14.sp, Paper.body, lineHeight = 22.sp),
        )

        val groups = listOf(
            strings.home.recurrentSection to state.tasks.filter { it.recurrence != Recurrence.ADHOC },
            strings.home.adhocSection to state.tasks.filter { it.recurrence == Recurrence.ADHOC },
        ).filter { it.second.isNotEmpty() }

        groups.forEach { (title, tasks) ->
            Column {
                SectionLabel(title, Modifier.padding(bottom = 8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    tasks.forEach { task ->
                        CommitRow(
                            task = task,
                            selected = task.id in state.commitIds,
                            recurrenceLabel = strings.frequencyLabel(task),
                        ) { onAction(ReviewAction.OnCommitToggle(task.id)) }
                    }
                }
            }
        }

        // Summary.
        val committed = state.tasks.filter { it.id in state.commitIds }
        Box(
            Modifier
                .fillMaxWidth()
                .dashedBorder(radius = 13)
                .clip(RoundedCornerShape(13.dp))
                .background(Paper.inset)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Text(
                strings.review.commitSummary(committed.size, committed.sumOf { it.points }),
                style = sansStyle(14.sp, Paper.ink, FontWeight.SemiBold),
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            BackSquareButton { onAction(ReviewAction.OnBackToStep1Click) }
            PrimaryButton(strings.review.startWeek, Modifier.weight(1f)) {
                onAction(ReviewAction.OnStartWeekClick)
            }
        }
    }
}

@Composable
private fun CommitRow(task: Task, selected: Boolean, recurrenceLabel: String, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(if (selected) Paper.inset else Paper.card)
            .border(
                1.5.dp,
                if (selected) Paper.selectedBorder else Paper.border,
                RoundedCornerShape(13.dp),
            )
            .paperClick(onClick = onToggle)
            .padding(horizontal = 15.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CommitCheckbox(checked = selected)
        Column(Modifier.weight(1f)) {
            Text(task.title, style = sansStyle(15.sp, Paper.ink, FontWeight.SemiBold))
            Text(recurrenceLabel, style = sansStyle(11.5.sp, Paper.muted))
        }
        Text("+${task.points}", style = handStyle(16.sp, Paper.subtle))
    }
}
