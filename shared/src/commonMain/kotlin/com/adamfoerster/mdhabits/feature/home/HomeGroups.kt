package com.adamfoerster.mdhabits.feature.home

/** The collapsible groups of Home's task list, in display order. */
enum class HomeGroup {
    TODAY, WEEKLY, MONTHLY, ADHOC_DUE, ADHOC_OTHER, PAST_DAYS;

    companion object {
        /** Open on a fresh Home; the other ad-hoc tasks and the previous days start folded. */
        val defaultExpanded: Set<HomeGroup> = setOf(TODAY, WEEKLY, MONTHLY, ADHOC_DUE)
    }
}

fun Set<HomeGroup>.toggled(group: HomeGroup): Set<HomeGroup> = if (group in this) this - group else this + group

/** Rows of a flat group; [HomeGroup.PAST_DAYS] is per day, so it has none here. */
internal fun HomeState.rowsOf(group: HomeGroup): List<HomeTaskRow> = when (group) {
    HomeGroup.TODAY -> todayTasks
    HomeGroup.WEEKLY -> weeklyTasks
    HomeGroup.MONTHLY -> monthlyTasks
    HomeGroup.ADHOC_DUE -> dueAdhocTasks
    HomeGroup.ADHOC_OTHER -> otherAdhocTasks
    HomeGroup.PAST_DAYS -> emptyList()
}

/** The non-empty groups, in display order. */
val HomeState.taskGroups: List<HomeGroup>
    get() = HomeGroup.entries.filter { if (it == HomeGroup.PAST_DAYS) pastDays.isNotEmpty() else rowsOf(it).isNotEmpty() }

/** How many rows of [group] are not done yet (past days: across all days). */
fun HomeState.pendingCount(group: HomeGroup): Int =
    if (group == HomeGroup.PAST_DAYS) pastDays.sumOf { d -> d.tasks.count { !it.completed } }
    else rowsOf(group).count { !it.completed }
