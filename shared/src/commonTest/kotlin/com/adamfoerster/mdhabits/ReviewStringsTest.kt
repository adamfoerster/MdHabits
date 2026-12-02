package com.adamfoerster.mdhabits

import com.adamfoerster.mdhabits.core.i18n.Lang
import com.adamfoerster.mdhabits.core.i18n.stringsFor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The strings the redesigned weekly review reads exist, and are filled, in all three languages. */
class ReviewStringsTest {

    @Test
    fun newReviewStringsAreFilledInEveryLanguage() {
        Lang.entries.forEach { lang ->
            val r = stringsFor(lang).review
            val all = listOf(
                r.statCompletions, r.statActiveDaysTemplate, r.statPointsLost, r.statPointsSpent,
                r.statHabitMisses, r.statDeadlines, r.doneTitle, r.doneEmpty, r.timesTemplate,
                r.objectivesAchievedLabel, r.rewardsLabel, r.slipsLabel, r.feelingQ, r.feelingPh,
                r.progressQ, r.answerAllHint,
            )
            all.forEach { assertTrue(it.isNotBlank(), "blank review string in $lang") }
            assertEquals(3, r.progressLabels.size, "progressLabels in $lang")
            assertTrue(r.progressLabels.all { it.isNotBlank() })
            assertTrue("%1" in r.statActiveDaysTemplate, "active days template in $lang")
            assertTrue("%1" in r.timesTemplate, "times template in $lang")
        }
    }

    @Test
    fun progressLabelsAreWordedPerLanguageRegressedSameProgressed() {
        assertEquals(
            listOf("Regredi", "Fiquei na mesma", "Progredi"),
            stringsFor(Lang.PT).review.progressLabels,
        )
        assertEquals(
            listOf("Retrocedí", "Me quedé igual", "Avancé"),
            stringsFor(Lang.ES).review.progressLabels,
        )
    }

    @Test
    fun theBalanceTileIsLabelledAsTheWeekEndBalance() {
        assertEquals("Balance at week end", stringsFor(Lang.EN).review.statBalance)
    }
}
