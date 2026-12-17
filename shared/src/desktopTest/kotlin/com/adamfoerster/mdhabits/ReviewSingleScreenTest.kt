package com.adamfoerster.mdhabits

import com.adamfoerster.mdhabits.core.i18n.ReviewStrings
import com.adamfoerster.mdhabits.feature.review.ReviewAction
import com.adamfoerster.mdhabits.feature.review.ReviewState
import kotlin.test.Test
import kotlin.test.assertEquals

/** The weekly review is one screen: the commitments step and its state/strings are gone. */
class ReviewSingleScreenTest {

    @Test
    fun reviewStateHasNoStepOrCommitmentFields() {
        val names = ReviewState::class.java.declaredFields.map { it.name }.toSet()
        val leftovers = names intersect setOf("step", "tasks", "commitIds", "planWeekNumber", "planWeekRange")
        assertEquals(emptySet(), leftovers)
    }

    @Test
    fun reviewActionsHaveNoStepNavigationOrCommitToggle() {
        val names = ReviewAction::class.java.classes.map { it.simpleName }.toSet()
        val leftovers = names intersect setOf("OnNextClick", "OnBackToStep1Click", "OnCommitToggle")
        assertEquals(emptySet(), leftovers)
    }

    @Test
    fun reviewStringsHaveNoCommitmentsStepTexts() {
        val names = ReviewStrings::class.java.declaredFields.map { it.name }.toSet() +
            ReviewStrings::class.java.declaredMethods.map { it.name }.toSet()
        val leftovers = names.filter {
            it.startsWith("title2") || it.startsWith("step1") || it.startsWith("step2") ||
                it.startsWith("planNext") || it.contains("commitIntro", true) ||
                it.contains("commitSummary", true) || it.contains("getTitle2") ||
                it.contains("getStep") || it.contains("getPlanNext")
        }.toSet()
        assertEquals(emptySet(), leftovers)
    }
}
