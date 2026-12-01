package com.adamfoerster.mdhabits

import com.adamfoerster.mdhabits.core.data.repo.InMemoryPointsLedgerRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryRewardRepository
import com.adamfoerster.mdhabits.core.data.repo.InMemoryTaskRepository
import com.adamfoerster.mdhabits.core.domain.model.PointsEvent
import com.adamfoerster.mdhabits.core.domain.model.PointsSource
import com.adamfoerster.mdhabits.core.domain.model.Reward
import com.adamfoerster.mdhabits.core.domain.model.Task
import com.adamfoerster.mdhabits.core.domain.usecase.CompleteTaskUseCase
import com.adamfoerster.mdhabits.core.domain.usecase.RedeemRewardUseCase
import com.adamfoerster.mdhabits.feature.redeem.RedeemAction
import com.adamfoerster.mdhabits.feature.redeem.RedeemEvent
import com.adamfoerster.mdhabits.feature.redeem.RedeemViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class RedeemViewModelTest : MainDispatcherTest() {

    private fun TestScope.collectEvents(vm: RedeemViewModel): MutableList<RedeemEvent> {
        val events = mutableListOf<RedeemEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.collect { events += it } }
        return events
    }

    @Test
    fun redeemingAffordableRewardDeductsBalance() = runTest {
        val rewards = InMemoryRewardRepository()
        val ledger = InMemoryPointsLedgerRepository()
        val tasks = InMemoryTaskRepository()
        val complete = CompleteTaskUseCase(tasks, ledger)
        val wc = fixedWeekCalculator()
        rewards.upsert(Reward("r1", "Cinema", pointCost = 50))
        complete(Task("t1", "A", points = 60), wc.weekId(), nowCompleted = true)

        val vm = RedeemViewModel(rewards, ledger, RedeemRewardUseCase(rewards, ledger), wc)
        keepHot(vm.state)

        val events = collectEvents(vm)
        vm.onAction(RedeemAction.OnRedeemClick(rewards.getReward("r1")!!))

        assertEquals(listOf<RedeemEvent>(RedeemEvent.Redeemed("Cinema")), events)
        assertEquals(10, vm.state.value.balance)

        val redeems = ledger.eventsForWeek(wc.weekId()).filter { it.source == PointsSource.REWARD }
        assertEquals(1, redeems.size)
        assertEquals("r1", redeems[0].refId)
        assertEquals("Cinema", redeems[0].label)
        assertEquals(-50, redeems[0].delta)
        assertEquals(wc.weekId(), redeems[0].weekId)
    }

    @Test
    fun redeemingUnaffordableRewardIsBlocked() = runTest {
        val rewards = InMemoryRewardRepository()
        val ledger = InMemoryPointsLedgerRepository()
        val wc = fixedWeekCalculator()
        rewards.upsert(Reward("r1", "Trip", pointCost = 500))

        val vm = RedeemViewModel(rewards, ledger, RedeemRewardUseCase(rewards, ledger), wc)
        keepHot(vm.state)

        val events = collectEvents(vm)
        vm.onAction(RedeemAction.OnRedeemClick(rewards.getReward("r1")!!))

        assertEquals(listOf<RedeemEvent>(RedeemEvent.InsufficientBalance), events)
        assertEquals(0, vm.state.value.balance)
        assertEquals(0, ledger.eventsForWeek(wc.weekId()).size)
    }

    @Test
    fun stateExposesRewardsAndBalance() = runTest {
        val rewards = InMemoryRewardRepository()
        val ledger = InMemoryPointsLedgerRepository()
        val wc = fixedWeekCalculator()
        rewards.upsert(Reward("r1", "Cinema", pointCost = 50))
        rewards.upsert(Reward("r2", "Dinner", pointCost = 120))

        val vm = RedeemViewModel(rewards, ledger, RedeemRewardUseCase(rewards, ledger), wc)
        keepHot(vm.state)

        assertEquals(listOf("Cinema", "Dinner"), vm.state.value.rewards.map { it.name })
        assertEquals(0, vm.state.value.balance)
    }

    @Test
    fun stateReactsToExternalLedgerChange() = runTest {
        val rewards = InMemoryRewardRepository()
        val ledger = InMemoryPointsLedgerRepository()
        val wc = fixedWeekCalculator()

        val vm = RedeemViewModel(rewards, ledger, RedeemRewardUseCase(rewards, ledger), wc)
        keepHot(vm.state)
        assertEquals(0, vm.state.value.balance)

        ledger.append(
            PointsEvent(
                "L-1", Instant.parse("2026-07-01T10:00:00Z"), wc.weekId(),
                PointsSource.ADJUSTMENT, "adj", "Bonus", 30,
            ),
        )

        assertEquals(30, vm.state.value.balance)
    }

    @Test
    fun redeemingTwiceThenRunningOutIsBlocked() = runTest {
        val rewards = InMemoryRewardRepository()
        val ledger = InMemoryPointsLedgerRepository()
        val wc = fixedWeekCalculator()
        rewards.upsert(Reward("r1", "Cinema", pointCost = 50))
        ledger.append(
            PointsEvent(
                "L-1", Instant.parse("2026-07-01T10:00:00Z"), wc.weekId(),
                PointsSource.ADJUSTMENT, "adj", "Bonus", 120,
            ),
        )

        val vm = RedeemViewModel(rewards, ledger, RedeemRewardUseCase(rewards, ledger), wc)
        keepHot(vm.state)
        val cinema = rewards.getReward("r1")!!

        val events = collectEvents(vm)
        vm.onAction(RedeemAction.OnRedeemClick(cinema))
        vm.onAction(RedeemAction.OnRedeemClick(cinema))
        assertEquals(listOf<RedeemEvent>(RedeemEvent.Redeemed("Cinema"), RedeemEvent.Redeemed("Cinema")), events)
        assertEquals(20, vm.state.value.balance)

        vm.onAction(RedeemAction.OnRedeemClick(cinema))
        assertEquals(RedeemEvent.InsufficientBalance, events[2])
        assertEquals(3, events.size)
        assertEquals(20, vm.state.value.balance)
    }
}
