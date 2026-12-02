package com.adamfoerster.mdhabits.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.border
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.adamfoerster.mdhabits.core.domain.datetime.WeekRange
import com.adamfoerster.mdhabits.core.i18n.LocalStrings
import com.adamfoerster.mdhabits.core.i18n.Strings
import com.adamfoerster.mdhabits.core.presentation.ObserveAsEvents
import com.adamfoerster.mdhabits.core.domain.model.PointsEvent
import com.adamfoerster.mdhabits.core.domain.model.Recurrence
import com.adamfoerster.mdhabits.core.designsystem.components.Chevron
import com.adamfoerster.mdhabits.core.designsystem.components.GearIcon
import com.adamfoerster.mdhabits.core.designsystem.components.GlyphPlate
import com.adamfoerster.mdhabits.core.designsystem.components.HandCheckbox
import com.adamfoerster.mdhabits.core.designsystem.components.PaperToast
import com.adamfoerster.mdhabits.core.designsystem.components.PenaltyListSheet
import com.adamfoerster.mdhabits.core.designsystem.components.WeekPickerSheet
import com.adamfoerster.mdhabits.core.designsystem.components.dashedBorder
import com.adamfoerster.mdhabits.core.designsystem.components.frequencyLabel
import com.adamfoerster.mdhabits.core.designsystem.components.healthProgressLabel
import com.adamfoerster.mdhabits.core.designsystem.components.handStyle
import com.adamfoerster.mdhabits.core.designsystem.components.hardShadow
import com.adamfoerster.mdhabits.core.designsystem.components.paperClick
import com.adamfoerster.mdhabits.core.designsystem.components.rememberToastState
import com.adamfoerster.mdhabits.core.designsystem.components.sansStyle
import com.adamfoerster.mdhabits.core.designsystem.theme.Paper
import kotlinx.datetime.isoDayNumber
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun HomeRoot(
    onOpenTheme: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRedeem: () -> Unit,
    onOpenReview: () -> Unit,
    onOpenWeekReport: (String) -> Unit,
    /** What takes Home's place while the previous week's review is due; the features never import each other. */
    reviewGate: @Composable () -> Unit = {},
    viewModel: HomeViewModel = koinViewModel(),
) {
    val strings = LocalStrings.current
    val state by viewModel.state.collectAsStateWithLifecycle()
    val toast = rememberToastState()

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is HomeEvent.PointsEarned -> toast.show("+${event.points} ${strings.common.pointsWord} · ${event.title}")
            is HomeEvent.PenaltyApplied -> toast.show("−${event.pointCost} ${strings.common.pointsWord} · ${event.name}")
        }
    }

    if (!state.loading && state.reviewDue) {
        reviewGate()
        return
    }

    Box(Modifier.fillMaxSize()) {
        HomeScreen(state) { action ->
            when (action) {
                HomeAction.OnThemeClick -> onOpenTheme()
                HomeAction.OnSettingsClick -> onOpenSettings()
                HomeAction.OnRedeemClick -> onOpenRedeem()
                HomeAction.OnReviewClick -> onOpenReview()
                is HomeAction.OnWeekSelect -> onOpenWeekReport(action.weekId)
                else -> viewModel.onAction(action)
            }
        }
        PaperToast(toast)
    }
}

@Composable
fun HomeScreen(state: HomeState, onAction: (HomeAction) -> Unit) {
    val strings = LocalStrings.current
    var showPenalties by remember { mutableStateOf(false) }
    var showWeeks by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(HomeGroup.defaultExpanded) }

    Box(Modifier.fillMaxSize().background(Paper.bg)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                // Notebook margin: the thin terracotta line running down the page.
                .drawBehind {
                    val x = 34.dp.toPx()
                    drawLine(Paper.marginRed, Offset(x, 0f), Offset(x, size.height), 1.5.dp.toPx())
                },
        ) {
            Header(
                state = state,
                strings = strings,
                onOpenTheme = { onAction(HomeAction.OnThemeClick) },
                onOpenSettings = { onAction(HomeAction.OnSettingsClick) },
                onOpenWeeks = {
                    onAction(HomeAction.OnWeekPickerOpen)
                    showWeeks = true
                },
            )

            // Penalty / redeem actions.
            Row(
                Modifier.padding(start = 46.dp, end = 20.dp, top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .hardShadow(Paper.shadowSoft, radius = 8, dy = 2f, dx = 2f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Paper.card)
                        .border(1.5.dp, Paper.buttonBorder, RoundedCornerShape(8.dp))
                        .paperClick { showPenalties = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(strings.home.penaltyCta, style = sansStyle(13.sp, Paper.danger, FontWeight.Bold))
                }
                Box(
                    Modifier
                        .weight(1f)
                        .height(44.dp)
                        .hardShadow(Paper.shadow, radius = 8, dy = 2f, dx = 2f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Paper.ink)
                        .paperClick { onAction(HomeAction.OnRedeemClick) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "${strings.home.redeemCta} · ${state.balance}",
                        style = sansStyle(13.sp, Paper.onDark, FontWeight.Bold),
                    )
                }
            }

            // Week task list.
            Column(Modifier.padding(start = 46.dp, end = 20.dp, top = 14.dp, bottom = 20.dp)) {
                val allTasks = state.allTasks
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Text(strings.home.tasksHand, Modifier.weight(1f), style = handStyle(20.sp, Paper.subtle))
                    Text(
                        strings.home.doneOf(allTasks.count { it.completed }, allTasks.size),
                        style = sansStyle(12.sp, Paper.faded, FontWeight.Medium),
                    )
                }

                if (allTasks.isEmpty() && !state.loading) {
                    Text(strings.home.emptyTasks, Modifier.padding(top = 14.dp), style = sansStyle(14.sp, Paper.muted))
                }
                state.taskGroups.forEachIndexed { index, group ->
                    val open = group in expanded
                    GroupHeader(
                        label = when (group) {
                            HomeGroup.TODAY -> strings.home.todaySection
                            HomeGroup.WEEKLY -> strings.home.weeklySection
                            HomeGroup.MONTHLY -> strings.cad.monthlySection
                            HomeGroup.ADHOC_DUE -> strings.home.adhocDueSection
                            HomeGroup.ADHOC_OTHER -> strings.home.adhocSection
                            HomeGroup.PAST_DAYS -> strings.home.pastDaysSection
                        },
                        pending = state.pendingCount(group),
                        expanded = open,
                        topPadding = if (index == 0) 12 else 16,
                        onToggle = { expanded = expanded.toggled(group) },
                    )
                    if (!open) return@forEachIndexed
                    if (group == HomeGroup.PAST_DAYS) {
                        // A day forgotten can still be checked off until its week closes.
                        state.pastDays.forEach { pastDay ->
                            val date = pastDay.date
                            TaskSectionLabel(
                                "${strings.common.daysShort[date.dayOfWeek.isoDayNumber - 1]} · " +
                                    strings.common.shortDate(date.dayOfMonth, date.monthNumber),
                                topPadding = 12,
                            )
                            pastDay.tasks.forEach { row ->
                                TaskRow(row, strings) { toggled ->
                                    onAction(HomeAction.OnTogglePastDay(row.task, date, toggled))
                                }
                            }
                        }
                    } else {
                        state.rowsOf(group).forEach { row ->
                            TaskRow(row, strings) { toggled -> onAction(HomeAction.OnToggleTask(row.task, toggled)) }
                        }
                    }
                }

                // Penalties applied this week, in the penalty colour so they never read as tasks.
                if (state.appliedPenalties.isNotEmpty()) {
                    TaskSectionLabel(strings.home.penaltiesSection, topPadding = 16, color = Paper.danger)
                    state.appliedPenalties.forEach { PenaltyRow(it) }
                }

                // Points spent on rewards today, in the clay colour: spent, not lost like a penalty.
                if (state.todayRedemptions.isNotEmpty()) {
                    TaskSectionLabel(strings.report.redemptions, topPadding = 16, color = Paper.clay)
                    state.todayRedemptions.forEach { PenaltyRow(it, Paper.clay, Paper.claySoft) }
                }

                // Weekly review CTA — only until the review creates this week's note.
                if (state.showReviewCta) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 18.dp)
                            .dashedBorder(radius = 12)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Paper.inset)
                            .paperClick { onAction(HomeAction.OnReviewClick) }
                            .padding(horizontal = 16.dp, vertical = 15.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(13.dp),
                    ) {
                        GlyphPlate("✎", bg = Paper.card, size = 36.dp, glyphSize = 20.sp)
                        Column(Modifier.weight(1f)) {
                            Text(strings.home.weeklyReviewTitle, style = sansStyle(14.5.sp, Paper.ink, FontWeight.SemiBold))
                            Text(strings.home.weeklyReviewSub, style = sansStyle(12.sp, Paper.muted))
                        }
                        Chevron(left = false, color = Paper.accent, size = 18.dp)
                    }
                }
            }
        }
    }

    if (showWeeks) {
        state.weekPicker?.let { month ->
            WeekPickerSheet(
                grid = month.grid,
                canGoBack = month.canGoBack,
                canGoForward = month.canGoForward,
                onMonthChange = { delta -> onAction(HomeAction.OnWeekPickerMonthChange(delta)) },
                onSelectWeek = { weekId ->
                    showWeeks = false
                    onAction(HomeAction.OnWeekPickerOpen)
                    onAction(HomeAction.OnWeekSelect(weekId))
                },
                onDismiss = {
                    showWeeks = false
                    onAction(HomeAction.OnWeekPickerOpen)
                },
            )
        }
    }

    if (showPenalties) {
        PenaltyListSheet(
            penalties = state.penalties,
            onDismiss = { showPenalties = false },
            onApply = { penalty ->
                onAction(HomeAction.OnApplyPenalty(penalty))
                showPenalties = false
            },
        )
    }
}

@Composable
private fun Header(
    state: HomeState,
    strings: Strings,
    onOpenTheme: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenWeeks: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                drawLine(
                    Paper.divider,
                    Offset(0f, size.height - 1.dp.toPx()),
                    Offset(size.width, size.height - 1.dp.toPx()),
                    2.dp.toPx(),
                )
            }
            .padding(start = 46.dp, end = 20.dp, top = 6.dp, bottom = 14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
            // Hand-taped week badge, slightly rotated like in the design; it is also the way
            // into the calendar of past weeks.
            Column(
                Modifier
                    .rotate(-1.5f)
                    .dashedBorder(color = Paper.badgeBorder, radius = 6)
                    .background(Paper.card, RoundedCornerShape(6.dp))
                    .paperClick(onClick = onOpenWeeks)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    "${strings.common.weekPrefix.uppercase()} ${state.weekNumber}",
                    style = sansStyle(13.sp, Paper.body, FontWeight.Bold).copy(letterSpacing = 0.8.sp),
                )
                state.range?.let {
                    Text(formatRange(strings, it), style = sansStyle(11.5.sp, Paper.muted, FontWeight.Medium))
                }
                Text(
                    strings.home.seeWeeks,
                    Modifier.padding(top = 2.dp),
                    style = sansStyle(10.5.sp, Paper.accent, FontWeight.SemiBold)
                        .copy(textDecoration = TextDecoration.Underline),
                )
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Paper.card)
                    .border(1.5.dp, Paper.buttonBorder, RoundedCornerShape(8.dp))
                    .paperClick(onClick = onOpenSettings),
                contentAlignment = Alignment.Center,
            ) {
                GearIcon()
            }
        }
        Row(
            Modifier.padding(top = 12.dp).paperClick(onClick = onOpenTheme),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                if (state.hasTheme) state.themeName else strings.themeScreen.noTheme,
                style = handStyle(30.sp),
            )
            Text(
                strings.home.seeTheme,
                style = sansStyle(12.sp, Paper.accent, FontWeight.SemiBold)
                    .copy(textDecoration = TextDecoration.Underline),
            )
        }
    }
}

@Composable
private fun TaskSectionLabel(text: String, topPadding: Int = 12, color: Color = Paper.accent) {
    Text(
        text.uppercase(),
        Modifier.padding(top = topPadding.dp, bottom = 2.dp),
        style = sansStyle(10.sp, color.copy(alpha = 0.7f), FontWeight.Bold).copy(letterSpacing = 1.4.sp),
    )
}

/** A collapsible group's header: label, how many rows are still open, and a chevron (right folded, down open). */
@Composable
private fun GroupHeader(label: String, pending: Int, expanded: Boolean, topPadding: Int, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().paperClick(onClick = onToggle).padding(top = topPadding.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (pending > 0) "${label.uppercase()} · $pending" else label.uppercase(),
            style = sansStyle(10.sp, Paper.accent.copy(alpha = 0.7f), FontWeight.Bold).copy(letterSpacing = 1.4.sp),
        )
        Spacer(Modifier.weight(1f))
        Box(Modifier.rotate(if (expanded) 90f else 0f)) { Chevron(left = false, color = Paper.accent, size = 14.dp) }
    }
}

/** A penalty or a redemption: no checkbox (it can't be undone from here), name and cost in [color]. */
@Composable
private fun PenaltyRow(event: PointsEvent, color: Color = Paper.danger, soft: Color = Paper.dangerSoft) {
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                drawLine(
                    soft,
                    Offset(0f, size.height),
                    Offset(size.width, size.height),
                    1.5.dp.toPx(),
                )
            }
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Box(
            Modifier.size(20.dp).clip(RoundedCornerShape(5.dp)).background(soft),
            contentAlignment = Alignment.Center,
        ) {
            Text("−", style = sansStyle(14.sp, color, FontWeight.Bold))
        }
        Text(
            event.label,
            Modifier.weight(1f),
            style = sansStyle(15.sp, color, FontWeight.Medium),
        )
        Text("−${-event.delta}", style = handStyle(17.sp, color))
    }
}

@Composable
private fun TaskRow(row: HomeTaskRow, strings: Strings, onToggle: (Boolean) -> Unit) {
    val done = row.completed
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                drawLine(
                    Paper.borderStrong,
                    Offset(0f, size.height),
                    Offset(size.width, size.height),
                    1.5.dp.toPx(),
                )
            }
            .paperClick { onToggle(!done) }
            .padding(vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        HandCheckbox(checked = done)
        Column(Modifier.weight(1f)) {
            Text(
                row.task.title,
                style = sansStyle(15.sp, if (done) Paper.doneText else if (row.missed) Paper.accent else Paper.ink, FontWeight.Medium)
                    .copy(textDecoration = if (done) TextDecoration.LineThrough else TextDecoration.None),
            )
            val subtitle = (row.linkedNames + strings.frequencyLabel(row.task) + listOfNotNull(row.task.dueDate?.let { strings.cad.due(it.toString()) })).joinToString(" · ")
            Text(subtitle, style = sansStyle(11.sp, Paper.faded))
            row.task.healthGoal?.let { goal ->
                Text(
                    strings.healthProgressLabel(goal, row.healthToday),
                    style = sansStyle(11.sp, Paper.accent.copy(alpha = 0.8f), FontWeight.SemiBold),
                )
            }
        }
        // A habit's points go both ways: earned when done, charged when the day ends undone —
        // so a day that did end undone shows only the loss, in terracotta.
        val sign = row.pointsSign
        Text(
            "$sign${row.task.points}",
            style = handStyle(17.sp, if (done) Paper.donePoints else if (row.missed) Paper.accent else Paper.pointsTint),
        )
    }
}

private fun formatRange(strings: Strings, range: WeekRange): String =
    "${strings.common.shortDate(range.start.dayOfMonth, range.start.monthNumber)} – " +
        strings.common.shortDate(range.endInclusive.dayOfMonth, range.endInclusive.monthNumber)
