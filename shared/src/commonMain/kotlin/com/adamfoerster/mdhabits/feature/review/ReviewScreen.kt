package com.adamfoerster.mdhabits.feature.review

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.adamfoerster.mdhabits.core.designsystem.components.Chevron
import com.adamfoerster.mdhabits.core.designsystem.components.Kicker
import com.adamfoerster.mdhabits.core.designsystem.components.PaperTextField
import com.adamfoerster.mdhabits.core.designsystem.components.PrimaryButton
import com.adamfoerster.mdhabits.core.designsystem.components.SectionLabel
import com.adamfoerster.mdhabits.core.designsystem.components.handStyle
import com.adamfoerster.mdhabits.core.designsystem.components.paperCard
import com.adamfoerster.mdhabits.core.designsystem.components.paperClick
import com.adamfoerster.mdhabits.core.designsystem.components.sansStyle
import com.adamfoerster.mdhabits.core.designsystem.theme.Paper
import com.adamfoerster.mdhabits.core.domain.model.ObjectiveProgress
import com.adamfoerster.mdhabits.core.domain.model.PointsEvent
import com.adamfoerster.mdhabits.core.domain.model.displayLabel
import com.adamfoerster.mdhabits.core.i18n.LocalStrings
import com.adamfoerster.mdhabits.core.i18n.Strings
import com.adamfoerster.mdhabits.core.presentation.ObserveAsEvents
import org.koin.compose.viewmodel.koinViewModel

/**
 * [blocking] is the review Home shows while it is due: there is nowhere to go back to, so the back
 * link is hidden and finishing it just lets Home appear.
 */
@Composable
fun ReviewRoot(
    onBack: () -> Unit,
    blocking: Boolean = false,
    viewModel: ReviewViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            ReviewEvent.Submitted -> onBack()
        }
    }

    ReviewScreen(state, showBack = !blocking) { action ->
        when (action) {
            ReviewAction.OnBackClick -> onBack()
            else -> viewModel.onAction(action)
        }
    }
}

@Composable
fun ReviewScreen(
    state: ReviewState,
    showBack: Boolean = true,
    onAction: (ReviewAction) -> Unit,
) {
    val strings = LocalStrings.current

    Box(Modifier.fillMaxSize().background(Paper.bg)) {
        val scroll = rememberScrollState()
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            // Back link.
            if (showBack) {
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
            }

            // Header with two-step progress.
            Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 8.dp)) {
                Kicker(strings.review.kicker(state.reviewWeekNumber))
                Text(
                    strings.review.title1,
                    Modifier.padding(top = 2.dp),
                    style = handStyle(34.sp),
                )
            }

            RetrospectiveStep(strings, state, onAction)
        }
    }
}

@Composable
private fun RetrospectiveStep(
    strings: Strings,
    state: ReviewState,
    onAction: (ReviewAction) -> Unit,
) {
    val review = strings.review
    val summary = state.summary
    val stats = summary?.stats
    Column(
        Modifier.padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        // Week stats, two tiles per row.
        Column {
            SectionLabel(review.report, Modifier.padding(bottom = 10.dp))
            val tiles = listOf(
                Triple("${stats?.completions ?: 0}", review.statCompletions, Paper.green),
                Triple("${stats?.tasksCompleted ?: 0}", review.statTasksDone, Paper.ink),
                Triple("+${stats?.pointsEarned ?: 0}", review.statPointsEarned, Paper.ink),
                Triple(review.pointsLost(stats?.pointsLost ?: 0), review.statPointsLost, Paper.danger),
                Triple("${stats?.pointsSpent ?: 0}", review.statPointsSpent, Paper.muted),
                Triple("${stats?.endingBalance ?: 0}", review.statBalance, Paper.accent),
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                tiles.chunked(2).forEach { rowTiles ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        rowTiles.forEach { (value, label, color) ->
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
            if (stats != null) {
                Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(review.activeDays(stats.activeDays), style = sansStyle(11.5.sp, Paper.muted, FontWeight.Medium))
                    SmallStat(review.statLine(review.statHabitMisses, stats.habitDaysMissed))
                    SmallStat(review.statLine(review.statDeadlines, stats.deadlinesMissed))
                    SmallStat(review.statLine(review.statPenalties, stats.penalties))
                }
            }
        }

        // What you did.
        Column {
            SectionLabel(review.doneTitle, Modifier.padding(bottom = 10.dp))
            val hasAnything = summary != null && (
                summary.doneTasks.isNotEmpty() || summary.objectivesAchieved.isNotEmpty() ||
                    summary.redemptions.isNotEmpty() || summary.slips.isNotEmpty()
                )
            if (!hasAnything) {
                Text(review.doneEmpty, style = sansStyle(13.sp, Paper.muted))
            } else if (summary != null) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    summary.doneTasks.forEach { task ->
                        DoneRow(task.title, review.times(task.count), Paper.ink)
                    }
                    EventGroup(review.objectivesAchievedLabel, summary.objectivesAchieved, Paper.green)
                    EventGroup(review.rewardsLabel, summary.redemptions, Paper.accent)
                    EventGroup(review.slipsLabel, summary.slips, Paper.danger)
                }
            }
        }

        // The feeling, in one line.
        Column {
            SectionLabel(review.feelingQ, Modifier.padding(bottom = 10.dp))
            PaperTextField(
                value = state.feeling,
                onValueChange = { onAction(ReviewAction.OnFeelingChange(it)) },
                placeholder = review.feelingPh,
                bold = false,
            )
        }

        // Per-objective progress.
        if (state.objectives.isNotEmpty()) {
            Column {
                SectionLabel(review.progressQ, Modifier.padding(bottom = 10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    state.objectives.forEach { objective ->
                        Column {
                            Text(
                                objective.title,
                                Modifier.padding(bottom = 8.dp),
                                style = sansStyle(14.sp, Paper.ink, FontWeight.SemiBold),
                            )
                            ProgressChips(
                                selected = state.progress[objective.id],
                                labels = review.progressLabels,
                            ) { onAction(ReviewAction.OnObjectiveProgress(objective.id, it)) }
                        }
                    }
                }
            }
        }

        if (!state.canContinue) {
            Text(review.answerAllHint, style = sansStyle(12.sp, Paper.muted))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            PrimaryButton(review.startWeek, Modifier.weight(1f), enabled = state.canContinue) {
                onAction(ReviewAction.OnStartWeekClick)
            }
        }
    }
}

@Composable
private fun SmallStat(label: String) {
    Text(label, style = sansStyle(11.5.sp, Paper.muted, FontWeight.Medium))
}

@Composable
private fun DoneRow(title: String, trailing: String, color: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, Modifier.weight(1f), style = sansStyle(14.sp, color))
        Text(trailing, style = sansStyle(14.sp, Paper.muted, FontWeight.SemiBold))
    }
}

@Composable
private fun EventGroup(title: String, events: List<PointsEvent>, color: Color) {
    if (events.isEmpty()) return
    Text(title, Modifier.padding(top = 8.dp), style = sansStyle(12.sp, Paper.muted, FontWeight.SemiBold))
    events.forEach { event ->
        DoneRow(event.displayLabel, if (event.delta > 0) "+${event.delta}" else "${event.delta}", color)
    }
}

/** Three chips — regressed, same, progressed — styled like the old proximity row. */
@Composable
private fun ProgressChips(
    selected: ObjectiveProgress?,
    labels: List<String>,
    onSelect: (ObjectiveProgress) -> Unit,
) {
    val icons = listOf("↓", "→", "↑")
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        ObjectiveProgress.entries.forEachIndexed { index, value ->
            val isSelected = selected == value
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (isSelected) Paper.ink else Paper.card)
                    .border(
                        1.5.dp,
                        if (isSelected) Paper.ink else Paper.borderStrong,
                        RoundedCornerShape(11.dp),
                    )
                    .paperClick { onSelect(value) }
                    .padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val color = if (isSelected) Paper.onDark else Paper.muted
                Text(icons[index], style = sansStyle(16.sp, color, FontWeight.Bold))
                Text(labels[index], style = sansStyle(11.sp, color, FontWeight.Medium))
            }
        }
    }
}

