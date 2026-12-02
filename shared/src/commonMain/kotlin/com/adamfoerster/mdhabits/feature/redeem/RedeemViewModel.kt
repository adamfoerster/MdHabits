package com.adamfoerster.mdhabits.feature.redeem

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.adamfoerster.mdhabits.core.domain.datetime.WeekCalculator
import com.adamfoerster.mdhabits.core.domain.model.Reward
import com.adamfoerster.mdhabits.core.domain.repository.PointsLedgerRepository
import com.adamfoerster.mdhabits.core.domain.repository.RewardRepository
import com.adamfoerster.mdhabits.core.domain.usecase.RedeemResult
import com.adamfoerster.mdhabits.core.domain.usecase.RedeemRewardUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class RedeemState(
    val balance: Int = 0,
    val rewards: List<Reward> = emptyList(),
)

sealed interface RedeemAction {
    data class OnRedeemClick(val reward: Reward) : RedeemAction
}

sealed interface RedeemEvent {
    data class Redeemed(val rewardName: String) : RedeemEvent
    data object InsufficientBalance : RedeemEvent
}

class RedeemViewModel(
    rewardRepository: RewardRepository,
    ledgerRepository: PointsLedgerRepository,
    private val redeemReward: RedeemRewardUseCase,
    weekCalculator: WeekCalculator,
) : ViewModel() {

    private val weekId = weekCalculator.weekId()

    val state: StateFlow<RedeemState> = combine(
        rewardRepository.observeRewards(),
        ledgerRepository.observeBalance(),
    ) { rewards, balance ->
        RedeemState(balance = balance, rewards = rewards)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RedeemState())

    // No replay and no buffer: an event produced while nobody observes (screen off) is dropped.
    private val _events = MutableSharedFlow<RedeemEvent>()
    val events: Flow<RedeemEvent> = _events

    fun onAction(action: RedeemAction) {
        when (action) {
            is RedeemAction.OnRedeemClick -> viewModelScope.launch {
                when (redeemReward(weekId, action.reward)) {
                    is RedeemResult.Success -> _events.emit(RedeemEvent.Redeemed(action.reward.name))
                    is RedeemResult.InsufficientBalance -> _events.emit(RedeemEvent.InsufficientBalance)
                }
            }
        }
    }
}
