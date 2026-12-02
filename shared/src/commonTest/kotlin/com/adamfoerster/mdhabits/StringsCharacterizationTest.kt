package com.adamfoerster.mdhabits

import com.adamfoerster.mdhabits.core.designsystem.components.frequencyLabel
import com.adamfoerster.mdhabits.core.designsystem.components.healthMetricName
import com.adamfoerster.mdhabits.core.designsystem.components.healthProgressLabel
import com.adamfoerster.mdhabits.core.i18n.Lang
import com.adamfoerster.mdhabits.core.i18n.Strings
import com.adamfoerster.mdhabits.core.i18n.stringsFor
import com.adamfoerster.mdhabits.core.domain.model.HealthComparison
import com.adamfoerster.mdhabits.core.domain.model.HealthGoal
import com.adamfoerster.mdhabits.core.domain.model.HealthMetric
import com.adamfoerster.mdhabits.core.domain.model.Recurrence
import com.adamfoerster.mdhabits.core.domain.model.Task
import kotlinx.datetime.DayOfWeek
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * One entry per kept string leaf, keyed by its pre-refactor flat name. During the Strings split
 * change only the accessor (right-hand side) of an entry, never a key.
 * The 19 removed strings (see plan) are deliberately absent.
 */
internal fun flattenStrings(s: Strings): Map<String, String> {
    val m = linkedMapOf<String, String>()
    m["appName"] = s.common.appName
    m["tabHome"] = s.tabs.home
    m["tabRedeem"] = s.tabs.redeem
    m["tabRegister"] = s.tabs.register
    m["tabSettings"] = s.tabs.settings
    m["remove"] = s.common.remove
    m["save"] = s.common.save
    m["cancel"] = s.common.cancel
    m["close"] = s.common.close
    m["back"] = s.common.back
    m["pointsSuffix"] = s.common.pointsSuffix
    m["pointsWord"] = s.common.pointsWord
    m["saved"] = s.common.saved
    s.common.monthsShort.forEachIndexed { i, v -> m["monthsShort[$i]"] = v }
    s.common.daysShort.forEachIndexed { i, v -> m["daysShort[$i]"] = v }
    s.onboarding.kickers.forEachIndexed { i, v -> m["onbKickers[$i]"] = v }
    m["onbContinue"] = s.onboarding.continueLabel
    m["onbEnterApp"] = s.onboarding.enterApp
    m["onbWelcomeTitle"] = s.onboarding.welcomeTitle
    m["onbWelcomeBody"] = s.onboarding.welcomeBody
    m["onbWhereData"] = s.onboarding.whereData
    m["onbChooseFolder"] = s.onboarding.chooseFolder
    m["onbFolderTapHint"] = s.onboarding.folderTapHint
    m["onbFolderSavedHint"] = s.onboarding.folderSavedHint
    m["onbExistingVaultHint"] = s.onboarding.existingVaultHint
    m["onbOpen"] = s.onboarding.open
    m["onbSwap"] = s.onboarding.swap
    m["onbValuesTitle"] = s.onboarding.valuesTitle
    m["onbValuesBody"] = s.onboarding.valuesBody
    m["addValueCta"] = s.onboarding.addValueCta
    m["addRewardCta"] = s.onboarding.addRewardCta
    m["onbThemeTitle"] = s.onboarding.themeTitle
    m["onbThemeBody"] = s.onboarding.themeBody
    m["onbThemeName"] = s.onboarding.themeName
    m["onbThemeNamePh"] = s.onboarding.themeNamePh
    m["onbThemeDescription"] = s.onboarding.themeDescription
    m["onbThemeDescPh"] = s.onboarding.themeDescPh
    m["onbObjectivesTitle"] = s.onboarding.objectivesTitle
    m["onbTasksTitle"] = s.onboarding.tasksTitle
    m["onbTasksBody"] = s.onboarding.tasksBody
    m["onbPenaltiesTitle"] = s.onboarding.penaltiesTitle
    m["onbRewardsTitle"] = s.onboarding.rewardsTitle
    m["onbRewardsBody"] = s.onboarding.rewardsBody
    m["onbDoneTitle"] = s.onboarding.doneTitle
    m["onbDoneBody"] = s.onboarding.doneBody
    m["weekPrefix"] = s.common.weekPrefix
    m["noTheme"] = s.themeScreen.noTheme
    m["seeTheme"] = s.home.seeTheme
    m["penaltyCta"] = s.home.penaltyCta
    m["redeemCta"] = s.home.redeemCta
    m["tasksHand"] = s.home.tasksHand
    m["doneOfTemplate"] = s.home.doneOfTemplate
    m["recurrentSection"] = s.home.recurrentSection
    m["todaySection"] = s.home.todaySection
    m["weeklySection"] = s.home.weeklySection
    m["adhocSection"] = s.home.adhocSection
    m["penaltiesSection"] = s.home.penaltiesSection
    m["weeklyReviewTitle"] = s.home.weeklyReviewTitle
    m["weeklyReviewSub"] = s.home.weeklyReviewSub
    m["emptyTasks"] = s.home.emptyTasks
    m["redeemTitle"] = s.redeemScreen.title
    m["currentBalance"] = s.redeemScreen.currentBalance
    m["availableNow"] = s.redeemScreen.availableNow
    m["missingTemplate"] = s.redeemScreen.missingTemplate
    m["tradeLabel"] = s.redeemScreen.tradeLabel
    m["redeemedToast"] = s.redeemScreen.redeemedToast
    m["insufficientBalance"] = s.redeemScreen.insufficientBalance
    m["cadTitle"] = s.cad.title
    m["cadTasks"] = s.cad.tasks
    m["cadObjectives"] = s.cad.objectives
    m["cadValues"] = s.cad.values
    m["cadPenalties"] = s.cad.penalties
    m["cadRewards"] = s.cad.rewards
    m["filterAll"] = s.cad.filterAll
    m["deleteTask"] = s.cad.deleteTask
    m["deleteTaskConfirm"] = s.cad.deleteTaskConfirm
    m["metaPenalty"] = s.cad.metaPenalty
    m["metaReward"] = s.cad.metaReward
    m["recurWeekly"] = s.taskForm.recurWeekly
    m["recurDaily"] = s.taskForm.recurDaily
    m["recurDaysOfWeek"] = s.taskForm.recurDaysOfWeek
    m["recurAdhoc"] = s.taskForm.recurAdhoc
    m["recurHabit"] = s.taskForm.recurHabit
    m["recurHabitHint"] = s.taskForm.recurHabitHint
    m["linkLabel"] = s.sheets.linkLabel
    m["sheetValueTitle"] = s.sheets.valueTitle
    m["sheetValueSub"] = s.sheets.valueSub
    m["sheetValueName"] = s.sheets.valueName
    m["sheetValuePh"] = s.sheets.valuePh
    m["sheetObjectiveTitle"] = s.sheets.objectiveTitle
    m["sheetObjectiveSub"] = s.sheets.objectiveSub
    m["sheetObjectiveName"] = s.sheets.objectiveName
    m["sheetObjectivePh"] = s.sheets.objectivePh
    m["sheetObjectivePts"] = s.sheets.objectivePts
    m["sheetTaskTitle"] = s.sheets.taskTitle
    m["sheetTaskSub"] = s.sheets.taskSub
    m["sheetTaskName"] = s.sheets.taskName
    m["sheetTaskPh"] = s.sheets.taskPh
    m["sheetTaskPts"] = s.sheets.taskPts
    m["sheetPenaltyTitle"] = s.sheets.penaltyTitle
    m["sheetPenaltySub"] = s.sheets.penaltySub
    m["sheetPenaltyName"] = s.sheets.penaltyName
    m["sheetPenaltyPh"] = s.sheets.penaltyPh
    m["sheetPenaltyPts"] = s.sheets.penaltyPts
    m["sheetRewardTitle"] = s.sheets.rewardTitle
    m["sheetRewardSub"] = s.sheets.rewardSub
    m["sheetRewardName"] = s.sheets.rewardName
    m["sheetRewardPh"] = s.sheets.rewardPh
    m["sheetRewardPts"] = s.sheets.rewardPts
    m["sheetValueEditTitle"] = s.sheets.valueEditTitle
    m["sheetObjectiveEditTitle"] = s.sheets.objectiveEditTitle
    m["sheetTaskEditTitle"] = s.sheets.taskEditTitle
    m["sheetPenaltyEditTitle"] = s.sheets.penaltyEditTitle
    m["sheetRewardEditTitle"] = s.sheets.rewardEditTitle
    m["penaltySheetTitle"] = s.sheets.penaltySheetTitle
    m["penaltySheetSub"] = s.sheets.penaltySheetSub
    m["cfgTitle"] = s.settings.title
    m["cfgData"] = s.settings.data
    m["cfgDataFolder"] = s.settings.dataFolder
    m["cfgChange"] = s.settings.change
    m["cfgExport"] = s.settings.export
    m["cfgExportSub"] = s.settings.exportSub
    m["cfgWeek"] = s.settings.week
    m["cfgWeekStart"] = s.settings.weekStart
    m["cfgMonday"] = s.settings.monday
    m["cfgReminder"] = s.settings.reminder
    m["cfgReminderSub"] = s.settings.reminderSub
    m["cfgActive"] = s.settings.active
    m["cfgYear"] = s.settings.year
    m["cfgAnnualTheme"] = s.settings.annualTheme
    m["cfgLanguage"] = s.settings.language
    m["cfgAbout"] = s.settings.about
    m["cfgVersion"] = s.settings.version
    m["cfgPointsReport"] = s.settings.pointsReport
    m["cfgPointsReportSub"] = s.settings.pointsReportSub
    m["cfgPointsReportDone"] = s.settings.pointsReportDone
    m["cfgPointsReportFailed"] = s.settings.pointsReportFailed
    m["cfgMdPrayer"] = s.settings.mdPrayer
    m["cfgMdPrayerEnable"] = s.settings.mdPrayerEnable
    m["cfgMdPrayerHelp"] = s.settings.mdPrayerHelp
    m["cfgMdPrayerPickFolder"] = s.settings.mdPrayerPickFolder
    m["cfgMdPrayerNoFolder"] = s.settings.mdPrayerNoFolder
    m["cfgMdPrayerNotFound"] = s.settings.mdPrayerNotFound
    m["cfgMdPrayerTask"] = s.settings.mdPrayerTask
    m["cfgMdPrayerNoTask"] = s.settings.mdPrayerNoTask
    m["cfgMdPrayerPickTaskTitle"] = s.settings.mdPrayerPickTaskTitle
    m["cfgMdPrayerPickTaskSub"] = s.settings.mdPrayerPickTaskSub
    m["cfgMdPrayerSyncNow"] = s.settings.mdPrayerSyncNow
    m["cfgMdPrayerSyncSuccess"] = s.settings.mdPrayerSyncSuccess
    m["cfgHealth"] = s.settings.health
    m["cfgHealthEnable"] = s.settings.healthEnable
    m["cfgHealthHelp"] = s.settings.healthHelp
    m["cfgHealthNotInstalled"] = s.settings.healthNotInstalled
    m["cfgHealthDenied"] = s.settings.healthDenied
    m["cfgHealthSyncNow"] = s.settings.healthSyncNow
    m["cfgHealthSyncSuccess"] = s.settings.healthSyncSuccess
    m["healthGoal"] = s.health.goal
    m["healthGoalNone"] = s.health.goalNone
    m["healthGoalHint"] = s.health.goalHint
    m["healthSteps"] = s.health.steps
    m["healthSleep"] = s.health.sleep
    m["healthWeight"] = s.health.weight
    m["healthAtLeast"] = s.health.atLeast
    m["healthAtMost"] = s.health.atMost
    m["healthTargetSteps"] = s.health.targetSteps
    m["healthTargetSleep"] = s.health.targetSleep
    m["healthTargetWeight"] = s.health.targetWeight
    m["formSectionWhen"] = s.taskForm.formSectionWhen
    m["formSectionMore"] = s.taskForm.formSectionMore
    m["recurDailyHint"] = s.taskForm.recurDailyHint
    m["recurWeeklyHint"] = s.taskForm.recurWeeklyHint
    m["recurDaysOfWeekHint"] = s.taskForm.recurDaysOfWeekHint
    m["recurAdhocHint"] = s.taskForm.recurAdhocHint
    m["reminderLabel"] = s.taskForm.reminderLabel
    m["reminderOff"] = s.taskForm.reminderOff
    m["reminderTimeTemplate"] = s.taskForm.reminderTimeTemplate
    m["reminderHint"] = s.taskForm.reminderHint
    m["reminderUnavailable"] = s.taskForm.reminderUnavailable
    m["reminderDenied"] = s.taskForm.reminderDenied
    m["reminderBody"] = s.taskForm.reminderBody
    m["linksNone"] = s.sheets.linksNone
    m["healthPrivacyTitle"] = s.health.privacyTitle
    m["healthPrivacyBody"] = s.health.privacyBody
    m["themeKickerTemplate"] = s.themeScreen.kickerTemplate
    m["threeObjectivesHand"] = s.themeScreen.threeObjectivesHand
    m["statusDone"] = s.themeScreen.statusDone
    m["progressTemplate"] = s.themeScreen.progressTemplate
    m["revKickerTemplate"] = s.review.kickerTemplate
    m["revTitle1"] = s.review.title1
    m["revTitle2"] = s.review.title2
    m["revStep1"] = s.review.step1
    m["revStep2"] = s.review.step2
    m["revReport"] = s.review.report
    m["statTasksDone"] = s.review.statTasksDone
    m["statPointsEarned"] = s.review.statPointsEarned
    m["statPenalties"] = s.review.statPenalties
    m["statBalance"] = s.review.statBalance
    m["revJournal"] = s.review.journal
    m["revStatCompletions"] = s.review.statCompletions
    m["revStatActiveDaysTemplate"] = s.review.statActiveDaysTemplate
    m["revStatPointsLost"] = s.review.statPointsLost
    m["revStatPointsSpent"] = s.review.statPointsSpent
    m["revStatHabitMisses"] = s.review.statHabitMisses
    m["revStatDeadlines"] = s.review.statDeadlines
    m["revDoneTitle"] = s.review.doneTitle
    m["revDoneEmpty"] = s.review.doneEmpty
    m["revTimesTemplate"] = s.review.timesTemplate
    m["revObjectivesAchievedLabel"] = s.review.objectivesAchievedLabel
    m["revRewardsLabel"] = s.review.rewardsLabel
    m["revSlipsLabel"] = s.review.slipsLabel
    m["revFeelingQ"] = s.review.feelingQ
    m["revFeelingPh"] = s.review.feelingPh
    m["revProgressQ"] = s.review.progressQ
    s.review.progressLabels.forEachIndexed { i, v -> m["progressLabels[$i]"] = v }
    m["revAnswerAllHint"] = s.review.answerAllHint
    m["revPlanNext"] = s.review.planNext
    m["revCommitIntroTemplate"] = s.review.commitIntroTemplate
    m["revCommitSummaryTemplate"] = s.review.commitSummaryTemplate
    m["revStartWeek"] = s.review.startWeek
    m["seeWeeks"] = s.home.seeWeeks
    m["weekPickerTitle"] = s.report.weekPickerTitle
    m["adhocDueSection"] = s.home.adhocDueSection
    m["pastDaysSection"] = s.home.pastDaysSection
    m["weekPickerSub"] = s.report.weekPickerSub
    m["weekPickerEmpty"] = s.report.weekPickerEmpty
    m["repReadOnly"] = s.report.readOnly
    m["repCompleted"] = s.report.completed
    m["repSlips"] = s.report.slips
    m["repRedemptions"] = s.report.redemptions
    m["repObjectives"] = s.report.objectives
    m["repEmpty"] = s.report.empty
    m["repJournalEmpty"] = s.report.journalEmpty
    m["cad.newTask"] = s.cad.newTask
    m["cad.newObjective"] = s.cad.newObjective
    m["cad.newValue"] = s.cad.newValue
    m["cad.newPenalty"] = s.cad.newPenalty
    m["cad.newReward"] = s.cad.newReward
    m["cad.searchTemplate"] = s.cad.searchTemplate
    m["cad.clearSearch"] = s.cad.clearSearch
    m["cad.showingTemplate"] = s.cad.showingTemplate
    m["cad.linkedOne"] = s.cad.linkedOne
    m["cad.linkedManyTemplate"] = s.cad.linkedManyTemplate
    m["cad.linkedNone"] = s.cad.linkedNone
    m["cad.emptyTitle"] = s.cad.emptyTitle
    m["cad.emptyQueryTemplate"] = s.cad.emptyQueryTemplate
    m["cad.emptyFilter"] = s.cad.emptyFilter
    m["cad.emptyList"] = s.cad.emptyList
    m["cad.resetAll"] = s.cad.resetAll
    m["cad.dueLabel"] = s.cad.dueLabel
    m["cad.dueOff"] = s.cad.dueOff
    m["cad.dueTemplate"] = s.cad.dueTemplate
    m["cad.dueHint"] = s.cad.dueHint
    m["cad.recurMonthly"] = s.cad.recurMonthly
    m["cad.recurMonthlyHint"] = s.cad.recurMonthlyHint
    m["cad.monthlySection"] = s.cad.monthlySection
    m["fn:week(27)"] = s.common.week(27)
    m["fn:shortDate(29,6)"] = s.common.shortDate(29, 6)
    m["fn:doneOf(1,3)"] = s.home.doneOf(1, 3)
    m["fn:missing(5)"] = s.redeemScreen.missing(5)
    m["fn:redeemed(Dinner)"] = s.redeemScreen.redeemed("Dinner")
    m["fn:reminderTime(08:00)"] = s.taskForm.reminderTime("08:00")
    m["fn:themeKicker(2026)"] = s.themeScreen.kicker(2026)
    m["fn:progressOf(10,50)"] = s.themeScreen.progressOf(10, 50)
    m["fn:revKicker(27)"] = s.review.kicker(27)
    m["fn:revCommitIntro(27)"] = s.review.commitIntro(27, "29 jun – 5 jul")
    m["fn:revCommitSummary(3,40)"] = s.review.commitSummary(3, 40)
    m["fn:cad.due"] = s.cad.due("2026-12-01")
    m["fn:cad.search"] = s.cad.search("tasks")
    m["fn:cad.showing"] = s.cad.showing(3, 12, "tasks")
    for (n in 0..2) m["fn:cad.linkedTasks($n)"] = s.cad.linkedTasks(n)
    m["fn:cad.emptyQuery"] = s.cad.emptyQuery("x")
    for (r in Recurrence.entries) {
        if (r == Recurrence.DAYS_OF_WEEK) continue
        m["fn:frequencyLabel($r)"] = s.frequencyLabel(Task(id = "t", title = "T", points = 1, recurrence = r))
    }
    m["fn:frequencyLabel(DOW MWF)"] = s.frequencyLabel(
        Task(id = "t", title = "T", points = 1, recurrence = Recurrence.DAYS_OF_WEEK,
            daysOfWeek = listOf(DayOfWeek.FRIDAY, DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)),
    )
    m["fn:frequencyLabel(DOW empty)"] = s.frequencyLabel(
        Task(id = "t", title = "T", points = 1, recurrence = Recurrence.DAYS_OF_WEEK),
    )
    for (metric in HealthMetric.entries) m["fn:healthMetricName($metric)"] = s.healthMetricName(metric)
    val steps = HealthGoal(HealthMetric.STEPS, HealthComparison.AT_LEAST, 8000.0)
    m["fn:healthProgressLabel(6240)"] = s.healthProgressLabel(steps, 6240.0)
    m["fn:healthProgressLabel(null)"] = s.healthProgressLabel(steps, null)
    return m
}

class StringsCharacterizationTest {
    private fun check(golden: Map<String, String>, lang: Lang) {
        val actual = flattenStrings(stringsFor(lang))
        assertEquals(golden.keys, actual.keys, "leaf key set for $lang")
        for ((k, v) in golden) assertEquals(v, actual[k], "$lang $k")
    }

    @Test fun english_strings_are_unchanged() = check(goldenEn, Lang.EN)
    @Test fun portuguese_strings_are_unchanged() = check(goldenPt, Lang.PT)
    @Test fun spanish_strings_are_unchanged() = check(goldenEs, Lang.ES)

    @Test fun spot_checks_are_hand_typed() {
        assertEquals("Settings", flattenStrings(stringsFor(Lang.EN)).getValue("tabSettings"))
        assertEquals("Config.", flattenStrings(stringsFor(Lang.PT)).getValue("tabSettings"))
        assertEquals("1 tarefa ligada", flattenStrings(stringsFor(Lang.PT)).getValue("fn:cad.linkedTasks(1)"))
        assertEquals("1 of 3 done", flattenStrings(stringsFor(Lang.EN)).getValue("fn:doneOf(1,3)"))
        assertEquals("2 tareas vinculadas", flattenStrings(stringsFor(Lang.ES)).getValue("fn:cad.linkedTasks(2)"))
    }
}
