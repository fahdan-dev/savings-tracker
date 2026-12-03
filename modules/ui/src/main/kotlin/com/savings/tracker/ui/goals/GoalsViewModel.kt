package com.savings.tracker.ui.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.domain.usecase.ObserveGoalsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

enum class GoalFilter {
    ALL,
    ACTIVE,
    ARCHIVED,
}

sealed interface GoalsUiState {
    data object Loading : GoalsUiState
    data class Content(val goals: List<SavingsGoal>, val filter: GoalFilter) : GoalsUiState
    data class Error(val error: DomainError) : GoalsUiState
}

@HiltViewModel
class GoalsViewModel @Inject constructor(
    observeGoals: ObserveGoalsUseCase,
) : ViewModel() {
    private val filter = MutableStateFlow(GoalFilter.ALL)

    val state: StateFlow<GoalsUiState> = combine(observeGoals(), filter) { goals, selected ->
        val visible = when (selected) {
            GoalFilter.ALL -> goals
            GoalFilter.ACTIVE -> goals.filter { it.isActive }
            GoalFilter.ARCHIVED -> goals.filter { it.isArchived }
        }
        GoalsUiState.Content(goals = visible, filter = selected) as GoalsUiState
    }
        .catch { emit(GoalsUiState.Error(DomainError.StorageFailure)) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = GoalsUiState.Loading,
        )

    fun setFilter(value: GoalFilter) {
        filter.value = value
    }
}
