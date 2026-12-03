package com.savings.tracker.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.HistoryEntry
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.domain.usecase.ObserveGoalsUseCase
import com.savings.tracker.domain.usecase.ObserveHistoryUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class HistoryFilter(
    val goalId: String? = null,
    val type: TransactionType? = null,
)

sealed interface HistoryUiState {
    data object Loading : HistoryUiState
    data class Content(
        val entries: List<HistoryEntry>,
        val goals: List<SavingsGoal>,
        val filter: HistoryFilter,
    ) : HistoryUiState

    data class Error(val error: DomainError) : HistoryUiState
}

@HiltViewModel
class HistoryViewModel @Inject constructor(
    observeHistory: ObserveHistoryUseCase,
    observeGoals: ObserveGoalsUseCase,
) : ViewModel() {
    private val filter = MutableStateFlow(HistoryFilter())

    val state: StateFlow<HistoryUiState> = combine(
        observeHistory(),
        observeGoals(),
        filter,
    ) { entries, goals, selected ->
        val visible = entries.filter { entry ->
            (selected.goalId == null || entry.transaction.goalId == selected.goalId) &&
                (selected.type == null || entry.transaction.type == selected.type)
        }
        HistoryUiState.Content(
            entries = visible,
            goals = goals,
            filter = selected,
        ) as HistoryUiState
    }
        .catch { emit(HistoryUiState.Error(DomainError.StorageFailure)) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = HistoryUiState.Loading,
        )

    fun setGoalFilter(goalId: String?) {
        filter.value = filter.value.copy(goalId = goalId)
    }

    fun setTypeFilter(type: TransactionType?) {
        filter.value = filter.value.copy(type = type)
    }
}
