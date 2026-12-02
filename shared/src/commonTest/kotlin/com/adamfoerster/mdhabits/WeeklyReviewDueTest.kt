package com.adamfoerster.mdhabits

import com.adamfoerster.mdhabits.core.data.repo.InMemoryPointsLedgerRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryWeeklyReviewRepository
import com.adamfoerster.mdhabits.core.domain.model.PointsEvent
import com.adamfoerster.mdhabits.core.domain.model.PointsSource
import com.adamfoerster.mdhabits.core.domain.model.WeeklyReview
import com.adamfoerster.mdhabits.core.domain.usecase.ObserveWeeklyReviewDueUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

/** Today is Wed 2026-12-02 (W49), so the week to review is 2026-W48. */
class WeeklyReviewDueTest {

    private val wc = fixedWeekCalculator("2026-12-02T12:00:00Z")
    private val ledger = InMemoryPointsLedgerRepository()
    private val reviews = InMemoryWeeklyReviewRepository()
    private val due = ObserveWeeklyReviewDueUseCase(reviews, ledger, wc)

    private suspend fun record(weekId: String) = ledger.append(
        PointsEvent("e-$weekId", Instant.parse("2026-11-24T10:00:00Z"), weekId, PointsSource.TASK, "t1", "A", 5),
    )

    private val submitted = Instant.parse("2026-11-30T09:00:00Z")

    @Test
    fun notDueWhenThePreviousWeekHasNoRecord() = runTest {
        assertEquals(false, due().first())
    }

    @Test
    fun dueWhenThePreviousWeekHasARecordAndNoReview() = runTest {
        record("2026-W48")
        assertEquals(true, due().first())
    }

    @Test
    fun dueWhileTheReviewIsOnlyADraft() = runTest {
        record("2026-W48")
        reviews.upsert(WeeklyReview("2026-W48", submittedAt = null))
        assertEquals(true, due().first())
    }

    @Test
    fun notDueOnceTheReviewIsSubmitted() = runTest {
        record("2026-W48")
        reviews.upsert(WeeklyReview("2026-W48", submittedAt = submitted))
        assertEquals(false, due().first())
    }

    @Test
    fun aSubmittedReviewOfAnOlderWeekDoesNotCount() = runTest {
        record("2026-W48")
        reviews.upsert(WeeklyReview("2026-W47", submittedAt = submitted))
        assertEquals(true, due().first())
    }

    @Test
    fun reEmitsFalseWhenTheReviewIsSubmitted() = runTest {
        record("2026-W48")
        val seen = mutableListOf<Boolean>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { due().collect { seen += it } }
        reviews.upsert(WeeklyReview("2026-W48", submittedAt = submitted))
        assertEquals(listOf(true, false), seen)
    }
}
