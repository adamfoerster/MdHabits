package com.adamfoerster.mdhabits

import com.adamfoerster.mdhabits.core.data.repo.InMemoryPointsLedgerRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryTaskRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryThemeRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryWeeklyReviewRepository
import com.adamfoerster.mdhabits.core.domain.model.AnnualTheme
import com.adamfoerster.mdhabits.core.domain.model.Objective
import com.adamfoerster.mdhabits.core.domain.model.ObjectiveProgress
import com.adamfoerster.mdhabits.core.domain.model.Recurrence
import com.adamfoerster.mdhabits.core.domain.model.Task
import com.adamfoerster.mdhabits.core.domain.model.WeeklyReview
import com.adamfoerster.mdhabits.core.domain.usecase.BuildWeekSummaryUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.CompleteTaskUseCase
import com.adamfoerster.mdhabits.feature.review.ReviewAction
import com.adamfoerster.mdhabits.feature.review.ReviewEvent
import com.adamfoerster.mdhabits.feature.review.ReviewViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ReviewViewModelTest : MainDispatcherTest() {

    @Test
    fun reportSummarizesThePreviousWeek() = runTest {
        val tasks = InMemoryTaskRepository()
        val ledger = InMemoryPointsLedgerRepository()
        val wc = fixedWeekCalculator()
        val complete = CompleteTaskUseCase(tasks, ledger)
        tasks.upsert(Task("t1", "A", points = 30))
        // The review looks back: the completion happened in the week that just ended.
        complete(Task("t1", "A", points = 30), wc.previousWeekId(), nowCompleted = true)

        val vm = ReviewViewModel(
            tasks, ledger, InMemoryWeeklyReviewRepository(), InMemoryThemeRepository(), wc,
            BuildWeekSummaryUseCase(tasks, ledger),
        )
        keepHot(vm.state)

        assertEquals(wc.previousWeekId(), vm.reviewWeekId)
        assertEquals(30, vm.state.value.summary?.stats?.pointsEarned)
        assertEquals(1, vm.state.value.summary?.stats?.tasksCompleted)
    }

    @Test
    fun commitmentsStartWithEveryTaskAndCanBeToggledOff() = runTest {
        val tasks = InMemoryTaskRepository()
        tasks.upsert(Task("t1", "A", points = 10))
        tasks.upsert(Task("t2", "B", points = 5))
        val wc = fixedWeekCalculator()

        val vm = newVm(tasks = tasks)
        keepHot(vm.state)

        assertEquals(setOf("t1", "t2"), vm.state.value.commitIds)
        vm.onAction(ReviewAction.OnCommitToggle("t2"))
        assertEquals(setOf("t1"), vm.state.value.commitIds)
    }

    @Test
    fun submitWritesReviewIntoPreviousWeekAndPlansTheNewWeek() = runTest {
        val tasks = InMemoryTaskRepository()
        tasks.upsert(Task("t1", "A", points = 10))
        tasks.upsert(Task("t2", "B", points = 5))
        val reviews = InMemoryWeeklyReviewRepository()
        val theme = InMemoryThemeRepository()
        theme.upsertTheme(AnnualTheme("th", 2026, "Year", objectives = listOf(Objective("o1", "Read", 80))))
        val wc = fixedWeekCalculator()

        val vm = newVm(tasks = tasks, reviews = reviews, theme = theme)
        keepHot(vm.state)

        vm.onAction(ReviewAction.OnCommitToggle("t2")) // drop t2 from the new week
        vm.onAction(ReviewAction.OnFeelingChange("Solid week"))
        vm.onAction(ReviewAction.OnObjectiveProgress("o1", ObjectiveProgress.PROGRESSED))

        val events = collectEvents(vm, reviews, tasks)
        vm.onAction(ReviewAction.OnStartWeekClick)
        assertEquals<List<ReviewEvent>>(listOf(ReviewEvent.Submitted), events.received)
        assertTrue(events.reviewSavedAtEvent.single())
        assertTrue(events.plannedAtEvent.single())

        // The journal lands on the week being reviewed (the previous one)…
        assertEquals(wc.previousWeekId(), vm.reviewWeekId)
        val saved = reviews.getReview(vm.reviewWeekId)!!
        assertEquals("Solid week", saved.feeling)
        assertEquals(setOf("t1"), saved.plannedTaskIds.toSet())
        assertEquals(mapOf("o1" to ObjectiveProgress.PROGRESSED), saved.objectiveProgress)

        // …and the commitments start the current week.
        assertEquals(wc.weekId(), vm.planWeekId)
        val planned = tasks.observeInstances(vm.planWeekId).first()
            .filter { it.planned }
            .map { it.taskId }
            .toSet()
        assertEquals(setOf("t1"), planned)
        assertTrue(tasks.observeWeekStarted(vm.planWeekId).first())
    }

    private class EventLog {
        val received = mutableListOf<ReviewEvent>()
        val reviewSavedAtEvent = mutableListOf<Boolean>()
        val plannedAtEvent = mutableListOf<Boolean>()
    }

    private fun TestScope.collectEvents(
        vm: ReviewViewModel,
        reviews: InMemoryWeeklyReviewRepository,
        tasks: InMemoryTaskRepository? = null,
    ): EventLog {
        val log = EventLog()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.events.collect {
                log.received += it
                log.reviewSavedAtEvent += (reviews.getReview("2026-W26") != null)
                if (tasks != null) {
                    log.plannedAtEvent += tasks.observeInstances("2026-W27").first().any { it.planned }
                }
            }
        }
        return log
    }

    private fun newVm(
        tasks: InMemoryTaskRepository = InMemoryTaskRepository(),
        reviews: InMemoryWeeklyReviewRepository = InMemoryWeeklyReviewRepository(),
        theme: InMemoryThemeRepository = InMemoryThemeRepository(),
        ledger: InMemoryPointsLedgerRepository = InMemoryPointsLedgerRepository(),
    ) = ReviewViewModel(
        tasks, ledger, reviews, theme, fixedWeekCalculator(),
        BuildWeekSummaryUseCase(tasks, ledger), fixedClock(),
    )

    private suspend fun themeWith(vararg ids: String) = InMemoryThemeRepository().also { theme ->
        theme.upsertTheme(
            AnnualTheme("th", 2026, "Year", objectives = ids.map { Objective(it, "Obj " + it, 80) }),
        )
    }

    @Test
    fun exposesWeekHeaderDataForReviewAndPlanWeeks() = runTest {
        val vm = newVm()
        assertEquals("2026-W26", vm.reviewWeekId)
        assertEquals(26, vm.state.value.reviewWeekNumber)
        assertEquals("2026-W27", vm.planWeekId)
        assertEquals(27, vm.state.value.planWeekNumber)
        assertEquals(LocalDate(2026, 6, 29), vm.state.value.planWeekRange!!.start)
        assertEquals(LocalDate(2026, 7, 5), vm.state.value.planWeekRange!!.endInclusive)
    }

    @Test
    fun startsAtStepOneWithNothingAnswered() = runTest {
        val vm = newVm(theme = themeWith("o1"))
        keepHot(vm.state)
        assertEquals(1, vm.state.value.step)
        assertEquals("", vm.state.value.feeling)
        assertEquals(emptyMap(), vm.state.value.progress)
        assertEquals(listOf("o1"), vm.state.value.objectives.map { it.id })
        assertFalse(vm.state.value.canContinue)
    }

    @Test
    fun restoresDraftFeelingAndProgress() = runTest {
        val reviews = InMemoryWeeklyReviewRepository()
        reviews.upsert(
            WeeklyReview("2026-W26", feeling = "meh", objectiveProgress = mapOf("o1" to ObjectiveProgress.SAME)),
        )
        val vm = newVm(reviews = reviews, theme = themeWith("o1"))
        keepHot(vm.state)
        assertEquals("meh", vm.state.value.feeling)
        assertEquals(mapOf("o1" to ObjectiveProgress.SAME), vm.state.value.progress)
    }

    @Test
    fun feelingIsASingleLineCutAt140Characters() = runTest {
        val vm = newVm()
        keepHot(vm.state)
        vm.onAction(ReviewAction.OnFeelingChange("a".repeat(150)))
        assertEquals(140, vm.state.value.feeling.length)
        vm.onAction(ReviewAction.OnFeelingChange("ok\nfine"))
        assertEquals("ok fine", vm.state.value.feeling)
    }

    @Test
    fun cannotContinueUntilFeelingAndEveryObjectiveAreAnswered() = runTest {
        val reviews = InMemoryWeeklyReviewRepository()
        val vm = newVm(reviews = reviews, theme = themeWith("o1", "o2", "o3"))
        keepHot(vm.state)
        val events = collectEvents(vm, reviews)

        // Blocked: no step change, no write, no event.
        vm.onAction(ReviewAction.OnNextClick)
        assertEquals(1, vm.state.value.step)
        vm.onAction(ReviewAction.OnStartWeekClick)
        assertEquals(null, reviews.getReview("2026-W26")?.submittedAt)
        assertEquals(emptyList(), events.received)

        vm.onAction(ReviewAction.OnFeelingChange("tired"))
        assertFalse(vm.state.value.canContinue)
        vm.onAction(ReviewAction.OnObjectiveProgress("o1", ObjectiveProgress.SAME))
        vm.onAction(ReviewAction.OnObjectiveProgress("o2", ObjectiveProgress.SAME))
        assertFalse(vm.state.value.canContinue)
        vm.onAction(ReviewAction.OnObjectiveProgress("o3", ObjectiveProgress.REGRESSED))
        assertTrue(vm.state.value.canContinue)

        vm.onAction(ReviewAction.OnNextClick)
        assertEquals(2, vm.state.value.step)
    }

    @Test
    fun withoutAThemeOnlyTheFeelingIsRequired() = runTest {
        val vm = newVm()
        keepHot(vm.state)
        assertFalse(vm.state.value.canContinue)
        vm.onAction(ReviewAction.OnFeelingChange("fine"))
        assertTrue(vm.state.value.canContinue)
    }

    @Test
    fun navigatesBetweenStepsAndTogglingTwiceRestoresCommitment() = runTest {
        val tasks = InMemoryTaskRepository()
        tasks.upsert(Task("t1", "A", points = 10))
        tasks.upsert(Task("t2", "B", points = 5))
        val vm = newVm(tasks = tasks)
        keepHot(vm.state)

        vm.onAction(ReviewAction.OnFeelingChange("x"))
        vm.onAction(ReviewAction.OnNextClick)
        assertEquals(2, vm.state.value.step)
        vm.onAction(ReviewAction.OnBackToStep1Click)
        assertEquals(1, vm.state.value.step)

        vm.onAction(ReviewAction.OnCommitToggle("t2"))
        vm.onAction(ReviewAction.OnCommitToggle("t2"))
        assertEquals(setOf("t1", "t2"), vm.state.value.commitIds)
    }

    @Test
    fun submitStoresFeelingProgressStatsAndKeepsTheLegacyDraftFields() = runTest {
        val tasks = InMemoryTaskRepository()
        tasks.upsert(Task("t1", "Read", points = 10, recurrence = Recurrence.DAILY))
        tasks.setCompleted("t1", "2026-W26", true, LocalDate(2026, 6, 23))
        tasks.setCompleted("t1", "2026-W26", true, LocalDate(2026, 6, 24))
        val reviews = InMemoryWeeklyReviewRepository()
        reviews.upsert(WeeklyReview("2026-W26", journal = "old", objectiveRatings = mapOf("o1" to 4)))
        val vm = newVm(tasks = tasks, reviews = reviews, theme = themeWith("o1", "o2", "o3"))
        keepHot(vm.state)

        vm.onAction(ReviewAction.OnFeelingChange("Good"))
        vm.onAction(ReviewAction.OnObjectiveProgress("o1", ObjectiveProgress.PROGRESSED))
        vm.onAction(ReviewAction.OnObjectiveProgress("o2", ObjectiveProgress.SAME))
        vm.onAction(ReviewAction.OnObjectiveProgress("o3", ObjectiveProgress.REGRESSED))

        val events = collectEvents(vm, reviews, tasks)
        vm.onAction(ReviewAction.OnStartWeekClick)
        assertEquals<List<ReviewEvent>>(listOf(ReviewEvent.Submitted), events.received)
        assertTrue(events.reviewSavedAtEvent.single())
        assertTrue(events.plannedAtEvent.single())

        val saved = reviews.getReview("2026-W26")!!
        assertEquals("Good", saved.feeling)
        assertEquals(
            mapOf(
                "o1" to ObjectiveProgress.PROGRESSED,
                "o2" to ObjectiveProgress.SAME,
                "o3" to ObjectiveProgress.REGRESSED,
            ),
            saved.objectiveProgress,
        )
        assertEquals(2, saved.stats?.completions)
        assertEquals("old", saved.journal)
        assertEquals(mapOf("o1" to 4), saved.objectiveRatings)
        assertEquals(Instant.parse("2026-07-02T12:00:00Z"), saved.submittedAt)
        assertEquals(setOf("t1"), saved.plannedTaskIds.toSet())
    }

    @Test
    fun finishedAdhocTasksAreNotOfferedForPlanning() = runTest {
        val tasks = InMemoryTaskRepository()
        val ledger = InMemoryPointsLedgerRepository()
        val wc = fixedWeekCalculator()
        val done = Task("t1", "Fix bike", points = 10, recurrence = Recurrence.ADHOC)
        tasks.upsert(done)
        tasks.upsert(Task("t2", "Pay rent", points = 5, recurrence = Recurrence.ADHOC))
        CompleteTaskUseCase(tasks, ledger)(done, wc.previousWeekId(), nowCompleted = true)

        val vm = ReviewViewModel(
            tasks, ledger, InMemoryWeeklyReviewRepository(), InMemoryThemeRepository(), wc,
            BuildWeekSummaryUseCase(tasks, ledger),
        )
        keepHot(vm.state)

        assertEquals(listOf("t2"), vm.state.value.tasks.map { it.id })
        assertEquals(setOf("t2"), vm.state.value.commitIds)
    }
}
