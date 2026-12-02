package com.adamfoerster.mdhabits

import com.adamfoerster.mdhabits.core.data.repo.InMemoryHealthLogRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryPenaltyRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryPointsLedgerRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryRewardRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryTaskRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryThemeRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryValueRepository
import com.adamfoerster.mdhabits.core.domain.model.DailyHealth
import com.adamfoerster.mdhabits.core.domain.model.HealthComparison
import com.adamfoerster.mdhabits.core.domain.model.HealthGoal
import com.adamfoerster.mdhabits.core.domain.model.HealthMetric
import com.adamfoerster.mdhabits.core.domain.model.Penalty
import com.adamfoerster.mdhabits.core.domain.model.PointsEvent
import com.adamfoerster.mdhabits.core.domain.model.PointsSource
import com.adamfoerster.mdhabits.core.domain.model.Reward
import com.adamfoerster.mdhabits.core.domain.model.PersonalValue
import com.adamfoerster.mdhabits.core.domain.model.Recurrence
import com.adamfoerster.mdhabits.core.domain.model.Task
import com.adamfoerster.mdhabits.core.domain.usecase.ApplyPenaltyUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.CompleteTaskUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.RedeemRewardUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.SyncHealthUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.SyncMdPrayerUseCase
import com.adamfoerster.mdhabits.core.domain.repository.MdPrayerRepository
import com.adamfoerster.mdhabits.core.domain.repository.PenaltyRepository
import com.adamfoerster.mdhabits.core.domain.repository.PointsLedgerRepository
import com.adamfoerster.mdhabits.core.domain.datetime.WeekRange
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import com.adamfoerster.mdhabits.core.data.repo.InMemoryWeeklyReviewRepository
import com.adamfoerster.mdhabits.core.domain.model.WeeklyReview
import com.adamfoerster.mdhabits.core.domain.usecase.ObserveWeeklyReviewDueUseCase
import com.adamfoerster.mdhabits.feature.home.HomeAction
import com.adamfoerster.mdhabits.feature.home.HomeEvent
import com.adamfoerster.mdhabits.feature.home.HomeState
import com.adamfoerster.mdhabits.feature.home.HomeViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

private class PrayedMdPrayerRepository(private val dates: Set<LocalDate>) : MdPrayerRepository {
    override suspend fun looksLikeMdPrayerVault(ref: String): Boolean = true
    override suspend fun completedDates(ref: String, range: WeekRange): Set<LocalDate> = dates
}

private class NeverEmittingPenalties : PenaltyRepository {
    override fun observePenalties(): Flow<List<Penalty>> = flow { awaitCancellation() }
    override suspend fun getPenalty(id: String): Penalty? = null
    override suspend fun upsert(penalty: Penalty) {}
    override suspend fun delete(id: String) {}
}

/** A ledger whose append never finishes: anything emitted after the use case would never be seen. */
private class HangingAppendLedger(
    private val delegate: InMemoryPointsLedgerRepository = InMemoryPointsLedgerRepository(),
) : PointsLedgerRepository by delegate {
    override suspend fun append(event: PointsEvent) = awaitCancellation()
}

class HomeViewModelTest : MainDispatcherTest() {

    @Test
    fun toastEventsAreEmittedBeforeTheLedgerWriteFinishes() = runTest {
        val tasks = InMemoryTaskRepository()
        val meditate = Task("t1", "Meditate", points = 5)
        tasks.upsert(meditate)
        val vm = newViewModel(tasks = tasks, ledger = HangingAppendLedger())
        val events = mutableListOf<HomeEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }

        vm.onAction(HomeAction.OnToggleTask(meditate, true))
        vm.onAction(HomeAction.OnApplyPenalty(Penalty("p1", "Skipped", pointCost = 8)))

        assertEquals(
            listOf(HomeEvent.PointsEarned("Meditate", 5), HomeEvent.PenaltyApplied("Skipped", 8)),
            events,
        )
    }

    @Test
    fun reviewDueMirrorsUseCase() = runTest {
        val ledger = InMemoryPointsLedgerRepository()
        val reviews = InMemoryWeeklyReviewRepository()
        // Clock is Thu 2026-07-02 (W27); the previous week W26 has a record.
        ledger.append(PointsEvent("e1", Instant.parse("2026-06-24T10:00:00Z"), "2026-W26", PointsSource.TASK, "t1", "A", 5))
        val vm = newViewModel(ledger = ledger, reviews = reviews)
        keepHot(vm.state)
        assertTrue(vm.state.value.reviewDue)
        assertFalse(vm.state.value.showReviewCta)

        reviews.upsert(WeeklyReview("2026-W26", submittedAt = Instant.parse("2026-07-01T10:00:00Z")))
        assertFalse(vm.state.value.reviewDue)
    }

    @Test
    fun reviewIsNotDueWithoutARecordedPreviousWeek() = runTest {
        val vm = newViewModel()
        keepHot(vm.state)
        assertFalse(vm.state.value.reviewDue)
    }

    private fun newViewModel(
        tasks: InMemoryTaskRepository = InMemoryTaskRepository(),
        ledger: PointsLedgerRepository = InMemoryPointsLedgerRepository(),
        values: InMemoryValueRepository = InMemoryValueRepository(),
        penalties: PenaltyRepository = InMemoryPenaltyRepository(),
        healthLog: InMemoryHealthLogRepository = InMemoryHealthLogRepository(),
        syncHealth: SyncHealthUseCase? = null,
        syncMdPrayer: SyncMdPrayerUseCase? = null,
        reviews: InMemoryWeeklyReviewRepository = InMemoryWeeklyReviewRepository(),
    ): HomeViewModel {
        val theme = InMemoryThemeRepository()
        val wc = fixedWeekCalculator()
        return HomeViewModel(
            taskRepository = tasks,
            themeRepository = theme,
            ledgerRepository = ledger,
            penaltyRepository = penalties,
            valueRepository = values,
            completeTask = CompleteTaskUseCase(tasks, ledger, fixedClock(), TimeZone.UTC),
            applyPenalty = ApplyPenaltyUseCase(ledger),
            weekCalculator = wc,
            syncMdPrayer = syncMdPrayer ?: disabledMdPrayerSync(wc),
            penalizeMissedHabits = habitSweep(tasks, ledger),
            syncHealth = syncHealth ?: disabledHealthSync(wc),
            healthLogRepository = healthLog,
            reviewDue = ObserveWeeklyReviewDueUseCase(reviews, ledger, wc),
        )
    }

    @Test
    fun rowResolvesLinkedValueNames() = runTest {
        val tasks = InMemoryTaskRepository()
        val values = InMemoryValueRepository()
        values.upsert(PersonalValue("v1", "Moderation"))
        tasks.upsert(Task("t1", "Meditate", points = 5, linkedValueIds = listOf("v1")))

        val vm = newViewModel(tasks = tasks, values = values)
        keepHot(vm.state)

        val row = vm.state.value.allTasks.first { it.task.id == "t1" }
        assertEquals(listOf("Moderation"), row.linkedNames)
        assertFalse(row.completed)
    }

    @Test
    fun completingTaskCreditsBalanceAndMarksRowDone() = runTest {
        val tasks = InMemoryTaskRepository()
        val ledger = InMemoryPointsLedgerRepository()
        tasks.upsert(Task("t1", "Meditate", points = 5))

        val vm = newViewModel(tasks = tasks, ledger = ledger)
        keepHot(vm.state)

        vm.onAction(HomeAction.OnToggleTask(Task("t1", "Meditate", points = 5), true))

        assertEquals(5, ledger.currentBalance())
        assertEquals(5, vm.state.value.balance)
        assertTrue(vm.state.value.allTasks.first { it.task.id == "t1" }.completed)
    }

    @Test
    fun applyingPenaltyDeductsBalance() = runTest {
        val tasks = InMemoryTaskRepository()
        val ledger = InMemoryPointsLedgerRepository()
        tasks.upsert(Task("t1", "Meditate", points = 20))

        val vm = newViewModel(tasks = tasks, ledger = ledger)
        keepHot(vm.state)

        vm.onAction(HomeAction.OnToggleTask(Task("t1", "Meditate", points = 20), true))
        vm.onAction(HomeAction.OnApplyPenalty(Penalty("p1", "Skipped", pointCost = 8)))

        assertEquals(12, vm.state.value.balance)
    }

    @Test
    fun completedAdhocTaskStaysListedAsDoneAfterThePendingOnes() = runTest {
        val tasks = InMemoryTaskRepository()
        val ledger = InMemoryPointsLedgerRepository()
        val adhoc = Task("t1", "Fix bike", points = 5, recurrence = Recurrence.ADHOC)
        tasks.upsert(adhoc)
        tasks.upsert(Task("t2", "Zzz call bank", points = 3, recurrence = Recurrence.ADHOC))

        val vm = newViewModel(tasks = tasks, ledger = ledger)
        keepHot(vm.state)

        assertFalse(vm.state.value.visibleAdhocTasks.first { it.task.id == "t1" }.completed)

        vm.onAction(HomeAction.OnToggleTask(adhoc, true))

        val listed = vm.state.value.visibleAdhocTasks
        assertEquals(listOf("t2", "t1"), listed.map { it.task.id })
        assertTrue(listed.last().completed)
        assertTrue(vm.state.value.allTasks.first { it.task.id == "t1" }.completed)
    }

    @Test
    fun rewardsRedeemedTodayAreListedButEarlierDaysAreNot() = runTest {
        val rewards = InMemoryRewardRepository()
        val ledger = InMemoryPointsLedgerRepository()
        val wc = fixedWeekCalculator()
        rewards.upsert(Reward("r1", "Cinema", pointCost = 10))
        ledger.append(PointsEvent("e0", Instant.parse("2026-07-01T12:00:00Z"), wc.weekId(), PointsSource.TASK, "t", "Work", 50))
        val redeem = RedeemRewardUseCase(rewards, ledger, fixedClock())
        redeem(wc.weekId(), rewards.getReward("r1")!!)
        ledger.append(PointsEvent("e1", Instant.parse("2026-07-01T09:00:00Z"), wc.weekId(), PointsSource.REWARD, "r1", "Yesterday", -5))

        val vm = newViewModel(ledger = ledger)
        keepHot(vm.state)

        val listed = vm.state.value.todayRedemptions
        assertEquals(listOf("Cinema"), listed.map { it.label })
        assertEquals(-10, listed.single().delta)
    }

    @Test
    fun appliedPenaltiesAreListedNewestFirstWithTheirCost() = runTest {
        val ledger = InMemoryPointsLedgerRepository()
        val vm = newViewModel(ledger = ledger)
        keepHot(vm.state)

        assertTrue(vm.state.value.appliedPenalties.isEmpty())

        vm.onAction(HomeAction.OnApplyPenalty(Penalty("p1", "Skipped", pointCost = 8)))
        vm.onAction(HomeAction.OnApplyPenalty(Penalty("p2", "Sugar", pointCost = 3)))

        val listed = vm.state.value.appliedPenalties
        assertEquals(setOf("Skipped", "Sugar"), listed.map { it.label }.toSet())
        assertEquals(listOf(-8, -3), listed.map { it.delta }.sorted())
        assertTrue(listed.all { it.source == PointsSource.PENALTY })
    }

    @Test
    fun adhocTaskCompletedInAnEarlierWeekNeverComesBack() = runTest {
        val tasks = InMemoryTaskRepository()
        val ledger = InMemoryPointsLedgerRepository()
        val wc = fixedWeekCalculator()
        val adhoc = Task("t1", "Fix bike", points = 5, recurrence = Recurrence.ADHOC)
        tasks.upsert(adhoc)
        CompleteTaskUseCase(tasks, ledger)(adhoc, wc.previousWeekId(), nowCompleted = true)

        val vm = newViewModel(tasks = tasks, ledger = ledger)
        keepHot(vm.state)

        assertFalse(vm.state.value.visibleAdhocTasks.any { it.task.id == "t1" })
        assertFalse(vm.state.value.adhocTasks.any { it.task.id == "t1" })
        assertFalse(vm.state.value.allTasks.any { it.task.id == "t1" })
    }

    @Test
    fun completingAnAdhocTaskTwiceCreditsItsPointsOnce() = runTest {
        val tasks = InMemoryTaskRepository()
        val ledger = InMemoryPointsLedgerRepository()
        val wc = fixedWeekCalculator()
        val adhoc = Task("t1", "Fix bike", points = 5, recurrence = Recurrence.ADHOC)
        tasks.upsert(adhoc)
        val complete = CompleteTaskUseCase(tasks, ledger)

        complete(adhoc, wc.previousWeekId(), nowCompleted = true)
        complete(adhoc, wc.weekId(), nowCompleted = true)

        assertEquals(5, ledger.currentBalance())
        assertTrue(tasks.observeInstances(wc.weekId()).first().isEmpty())
    }

    @Test
    fun aHealthGoalRowCarriesTodaysValue() = runTest {
        val tasks = InMemoryTaskRepository()
        val healthLog = InMemoryHealthLogRepository()
        val wc = fixedWeekCalculator()
        val goal = HealthGoal(HealthMetric.STEPS, HealthComparison.AT_LEAST, 8000.0)
        tasks.upsert(Task("t1", "Walk", points = 5, recurrence = Recurrence.DAILY, healthGoal = goal))
        tasks.upsert(Task("t2", "Read", points = 5, recurrence = Recurrence.DAILY))
        healthLog.record(wc.weekId(), listOf(DailyHealth(wc.today(), steps = 6240)))

        val vm = newViewModel(tasks = tasks, healthLog = healthLog)
        keepHot(vm.state)

        val rows = vm.state.value.todayTasks.associateBy { it.task.id }
        assertEquals(6240.0, rows.getValue("t1").healthToday)
        assertEquals(null, rows.getValue("t2").healthToday)
        // Health values alone don't start the week: the review call to action stays.
        assertTrue(vm.state.value.showReviewCta)
    }

    @Test
    fun openingHomeSyncsHealthBeforeChargingMissedHabits() = runTest {
        val tasks = InMemoryTaskRepository()
        val ledger = InMemoryPointsLedgerRepository()
        val healthLog = InMemoryHealthLogRepository()
        val wc = fixedWeekCalculator()
        val wednesday = LocalDate(2026, 7, 1)
        val goal = HealthGoal(HealthMetric.STEPS, HealthComparison.AT_LEAST, 8000.0)
        tasks.upsert(
            Task("h1", "Walk", points = 5, recurrence = Recurrence.HABIT, habitSince = wednesday, healthGoal = goal),
        )
        val settings = FakeAppSettings().apply { healthConnectEnabled = true }
        val sync = SyncHealthUseCase(
            settings, FakeHealthDataSource(listOf(DailyHealth(wednesday, steps = 9000))), healthLog, tasks, ledger,
            CompleteTaskUseCase(tasks, ledger, fixedClock(), TimeZone.UTC), wc,
        )

        newViewModel(tasks = tasks, ledger = ledger, healthLog = healthLog, syncHealth = sync)

        assertEquals(listOf(wednesday), tasks.observeInstances(wc.weekId()).first().single().completedDates)
        assertTrue(ledger.eventsForWeek(wc.weekId()).none { it.source == PointsSource.HABIT_MISS })
    }

    /** p1 (mdPrayer-linked), w1 (health-goal) and h1 (habit since Wed) with all three syncs wired. */
    private class SweepFixture(
        val tasks: InMemoryTaskRepository,
        val ledger: InMemoryPointsLedgerRepository,
        val mdPrayer: SyncMdPrayerUseCase,
        val health: SyncHealthUseCase,
    )

    private suspend fun sweepFixture(): SweepFixture {
        val tasks = InMemoryTaskRepository()
        val ledger = InMemoryPointsLedgerRepository()
        val healthLog = InMemoryHealthLogRepository()
        val wc = fixedWeekCalculator()
        val wednesday = LocalDate(2026, 7, 1)
        val thursday = LocalDate(2026, 7, 2)
        tasks.upsert(Task("p1", "Pray", points = 3, recurrence = Recurrence.DAILY))
        tasks.upsert(
            Task(
                "w1", "Walk", points = 4, recurrence = Recurrence.DAILY,
                healthGoal = HealthGoal(HealthMetric.STEPS, HealthComparison.AT_LEAST, 8000.0),
            ),
        )
        tasks.upsert(Task("h1", "Floss", points = 2, recurrence = Recurrence.HABIT, habitSince = wednesday))
        val complete = CompleteTaskUseCase(tasks, ledger, fixedClock(), TimeZone.UTC)
        val mdSettings = FakeAppSettings().apply {
            mdPrayerEnabled = true
            mdPrayerFolderRef = "f"
            mdPrayerLinkedTaskId = "p1"
        }
        val mdPrayer = SyncMdPrayerUseCase(mdSettings, PrayedMdPrayerRepository(setOf(thursday)), tasks, complete, wc)
        val healthSettings = FakeAppSettings().apply { healthConnectEnabled = true }
        val health = SyncHealthUseCase(
            healthSettings, FakeHealthDataSource(listOf(DailyHealth(thursday, steps = 9000))), healthLog, tasks, ledger,
            complete, wc,
        )
        return SweepFixture(tasks, ledger, mdPrayer, health)
    }

    @Test
    fun openSweepRunsMdPrayerThenHealthThenTheHabitCharge() = runTest {
        val f = sweepFixture()

        newViewModel(tasks = f.tasks, ledger = f.ledger, syncHealth = f.health, syncMdPrayer = f.mdPrayer)

        assertEquals(
            listOf(
                PointsSource.TASK to "p1",
                PointsSource.TASK to "w1",
                PointsSource.HABIT_MISS to "h1@2026-07-01",
            ),
            f.ledger.eventsForWeek("2026-W27").map { it.source to it.refId },
        )
        assertEquals(5, f.ledger.currentBalance())
    }

    @Test
    fun openSweepRunsOncePerViewModelEvenWithNothingCollectingState() = runTest {
        val f = sweepFixture()
        val vm = newViewModel(tasks = f.tasks, ledger = f.ledger, syncHealth = f.health, syncMdPrayer = f.mdPrayer)
        assertEquals(3, f.ledger.eventsForWeek("2026-W27").size)

        val first = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        first.cancel()
        advanceTimeBy(6_000)
        keepHot(vm.state)

        assertEquals(3, f.ledger.eventsForWeek("2026-W27").size)
        assertEquals(5, f.ledger.currentBalance())
    }

    @Test
    fun togglingATaskOnAndOffMovesTheBalanceAndAPenaltyIsListedWithItsCost() = runTest {
        val tasks = InMemoryTaskRepository()
        val ledger = InMemoryPointsLedgerRepository()
        tasks.upsert(Task("t1", "Meditate", points = 5))
        val vm = newViewModel(tasks = tasks, ledger = ledger)
        keepHot(vm.state)

        vm.onAction(HomeAction.OnToggleTask(Task("t1", "Meditate", points = 5), true))
        assertEquals(5, ledger.currentBalance())
        vm.onAction(HomeAction.OnToggleTask(Task("t1", "Meditate", points = 5), false))
        assertEquals(0, ledger.currentBalance())

        vm.onAction(HomeAction.OnApplyPenalty(Penalty("p1", "Skipped", pointCost = 8)))
        val applied = vm.state.value.appliedPenalties.single()
        assertEquals("Skipped", applied.label)
        assertEquals(-8, applied.delta)
    }

    @Test
    fun slowPenaltiesDoNotGateTheContent() = runTest {
        val tasks = InMemoryTaskRepository()
        tasks.upsert(Task("t1", "Meditate", points = 5))
        val vm = newViewModel(tasks = tasks, penalties = NeverEmittingPenalties())
        keepHot(vm.state)

        assertFalse(vm.state.value.loading)
        assertEquals(listOf("t1"), vm.state.value.allTasks.map { it.task.id })
    }

    @Test
    fun penaltyListReachesTheUi() = runTest {
        val penalties = InMemoryPenaltyRepository()
        penalties.upsert(Penalty("p1", "Skipped", pointCost = 8))
        penalties.upsert(Penalty("p2", "Sugar", pointCost = 3))
        val vm = newViewModel(penalties = penalties)
        keepHot(vm.state)

        assertEquals(setOf("Skipped", "Sugar"), vm.state.value.penalties.map { it.name }.toSet())
    }

    @Test
    fun defaultStateHasNoPenaltiesAndNoWeekPicker() {
        val state = HomeState()
        assertEquals(emptyList(), state.penalties)
        assertEquals(null, state.weekPicker)
        assertTrue(state.loading)
    }

    @Test
    fun actionsEmitTheToastEventsFirstAndUncheckingEmitsNothing() = runTest {
        val tasks = InMemoryTaskRepository()
        val ledger = InMemoryPointsLedgerRepository()
        val floss = Task("f1", "Floss", points = 2, recurrence = Recurrence.DAILY)
        tasks.upsert(Task("t1", "Meditate", points = 5))
        tasks.upsert(floss)
        val vm = newViewModel(tasks = tasks, ledger = ledger)
        val events = mutableListOf<HomeEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }

        vm.onAction(HomeAction.OnToggleTask(Task("t1", "Meditate", points = 5), true))
        vm.onAction(HomeAction.OnToggleTask(Task("t1", "Meditate", points = 5), false))
        vm.onAction(HomeAction.OnTogglePastDay(floss, LocalDate(2026, 7, 1), true))
        vm.onAction(HomeAction.OnApplyPenalty(Penalty("p1", "Skipped", pointCost = 8)))

        assertEquals(
            listOf(
                HomeEvent.PointsEarned("Meditate", 5),
                HomeEvent.PointsEarned("Floss", 2),
                HomeEvent.PenaltyApplied("Skipped", 8),
            ),
            events,
        )
    }

    @Test
    fun checkingOffAnAlreadyDoneAdhocTaskStillEmitsOnceAndLeavesTheBalance() = runTest {
        val tasks = InMemoryTaskRepository()
        val ledger = InMemoryPointsLedgerRepository()
        val adhoc = Task("t1", "Fix bike", points = 5, recurrence = Recurrence.ADHOC)
        tasks.upsert(adhoc)
        val vm = newViewModel(tasks = tasks, ledger = ledger)
        keepHot(vm.state)
        vm.onAction(HomeAction.OnToggleTask(adhoc, true))
        assertEquals(5, ledger.currentBalance())

        val events = mutableListOf<HomeEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }
        vm.onAction(HomeAction.OnToggleTask(adhoc, true))

        assertEquals(listOf<HomeEvent>(HomeEvent.PointsEarned("Fix bike", 5)), events)
        assertEquals(5, ledger.currentBalance())
    }

    @Test
    fun eventsEmittedWithNoCollectorAreDropped() = runTest {
        val tasks = InMemoryTaskRepository()
        tasks.upsert(Task("t1", "Meditate", points = 5))
        val vm = newViewModel(tasks = tasks)
        vm.onAction(HomeAction.OnToggleTask(Task("t1", "Meditate", points = 5), true))

        val events = mutableListOf<HomeEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }

        assertTrue(events.isEmpty())
    }
}
