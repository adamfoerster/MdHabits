package com.adamfoerster.mdhabits.core.designsystem.components

import com.adamfoerster.mdhabits.core.i18n.Strings
import com.adamfoerster.mdhabits.core.domain.model.HealthComparison
import com.adamfoerster.mdhabits.core.domain.model.HealthGoal
import com.adamfoerster.mdhabits.core.domain.model.HealthMetric
import com.adamfoerster.mdhabits.core.domain.model.Recurrence
import com.adamfoerster.mdhabits.core.domain.model.Task
import kotlinx.datetime.isoDayNumber
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * The lowercase frequency label shown in task subtitles: "weekly", "daily", "habit", "ad-hoc", or
 * the chosen weekdays ("mon, wed, fri") for a days-of-week task.
 */
fun Strings.frequencyLabel(task: Task): String = when (task.recurrence) {
    Recurrence.ADHOC -> taskForm.recurAdhoc.lowercase()
    Recurrence.DAILY -> taskForm.recurDaily.lowercase()
    Recurrence.HABIT -> taskForm.recurHabit.lowercase()
    Recurrence.WEEKLY -> taskForm.recurWeekly.lowercase()
    Recurrence.MONTHLY -> cad.recurMonthly.lowercase()
    Recurrence.DAYS_OF_WEEK -> task.daysOfWeek
        .sortedBy { it.isoDayNumber }
        .joinToString(", ") { common.daysShort[it.isoDayNumber - 1].lowercase() }
        .ifEmpty { taskForm.recurDaysOfWeek.lowercase() }
}

/** The metric's display name: "Steps", "Sleep", "Weight". */
fun Strings.healthMetricName(metric: HealthMetric): String = when (metric) {
    HealthMetric.STEPS -> health.steps
    HealthMetric.SLEEP -> health.sleep
    HealthMetric.WEIGHT -> health.weight
}

/** A value in the metric's unit, as people read it: `8000`, `7h12` (sleep minutes), `79.4 kg`. */
fun formatHealthValue(metric: HealthMetric, value: Double): String = when (metric) {
    HealthMetric.STEPS -> value.roundToLong().toString()
    HealthMetric.SLEEP -> {
        val minutes = value.roundToLong()
        val rest = minutes % 60
        "${minutes / 60}h" + if (rest == 0L) "" else rest.toString().padStart(2, '0')
    }
    HealthMetric.WEIGHT -> "${formatDecimal(value)} kg"
}

/**
 * A health-goal task's line under its title on Home: today's value against the goal, e.g.
 * "Steps: 6240 · ≥ 8000" or "Sleep: — · ≥ 7h" when nothing was recorded yet.
 */
fun Strings.healthProgressLabel(goal: HealthGoal, today: Double?): String {
    val symbol = if (goal.comparison == HealthComparison.AT_LEAST) "≥" else "≤"
    val current = today?.let { formatHealthValue(goal.metric, it) } ?: "—"
    return "${healthMetricName(goal.metric)}: $current · $symbol ${formatHealthValue(goal.metric, goal.target)}"
}

/** One decimal at most, without a trailing `.0`: `80`, `79.4`. */
internal fun formatDecimal(value: Double): String {
    val tenths = (value * 10).roundToLong()
    return if (tenths % 10 == 0L) (tenths / 10).toString() else "${tenths / 10}.${abs(tenths % 10)}"
}
