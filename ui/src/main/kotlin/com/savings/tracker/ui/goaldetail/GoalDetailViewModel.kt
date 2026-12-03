package com.savings.tracker.ui.goaldetail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.domain.model.Transaction
import com.savings.tracker.domain.result.DomainResult
import com.savings.tracker.domain.usecase.ObserveGoalDetailUseCase
import com.savings.tracker.domain.usecase.ReverseTransactionUseCase
import com.savings.tracker.domain.usecase.SetGoalArchivedUseCase
import com.savings.tracker.ui.navigation.GoalDetailRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface GoalDetailUiState {
    data object Loading : GoalDetailUiState
    data class Content(
        val goal: SavingsGoal,
        val transactions: List<Transaction>,
    ) : GoalDetailUiState

    data class Error(val error: DomainError) : GoalDetailUiState
}

sealed interface GoalDetailMessage {
    data class Error(val error: DomainError) : GoalDetailMessage
    data object TransactionReversed : GoalDetailMessage
    data object Archived : GoalDetailMessage
    data object Unarchived : GoalDetailMessage
}

@HiltViewModel
class GoalDetailViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    observeGoalDetail: ObserveGoalDetailUseCase,
    private val reverseTransaction: ReverseTransactionUseCase,
    private val setGoalArchived: SetGoalArchivedUseCase,
) : ViewModel() {
    private val goalId: String = savedStateHandle.toRoute<GoalDetailRoute>().goalId

    val state: StateFlow<GoalDetailUiState> = observeGoalDetail(goalId)
        .map<com.savings.tracker.domain.model.GoalDetail?, GoalDetailUiState> { detail ->
            if (detail == null) {
                GoalDetailUiState.Error(DomainError.GoalNotFound)
            } else {
                GoalDetailUiState.Content(
                    goal = detail.goal,
                    transactions = detail.transactions,
                )
            }
        }
        .catch { emit(GoalDetailUiState.Error(DomainError.StorageFailure)) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = GoalDetailUiState.Loading,
        )

    private val _message = MutableStateFlow<GoalDetailMessage?>(null)
    val message: StateFlow<GoalDetailMessage?> = _message.asStateFlow()

    fun reverse(transactionId: String) {
        viewModelScope.launch {
            _message.value = when (val result = reverseTransaction(transactionId)) {
                is DomainResult.Success -> GoalDetailMessage.TransactionReversed
                is DomainResult.Failure -> GoalDetailMessage.Error(result.error)
            }
        }
    }

    fun setArchived(archived: Boolean) {
        viewModelScope.launch {
            _message.value = when (val result = setGoalArchived(goalId, archived)) {
                is DomainResult.Success -> if (archived) {
                    GoalDetailMessage.Archived
                } else {
                    GoalDetailMessage.Unarchived
                }
                is DomainResult.Failure -> GoalDetailMessage.Error(result.error)
            }
        }
    }

    fun clearMessage() {
        _message.value = null
    }
}
