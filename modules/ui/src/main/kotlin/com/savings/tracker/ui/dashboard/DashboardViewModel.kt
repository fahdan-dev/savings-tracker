package com.savings.tracker.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.DashboardData
import com.savings.tracker.domain.usecase.ObserveDashboardUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

sealed interface DashboardUiState {
    data object Loading : DashboardUiState
    data class Content(val data: DashboardData) : DashboardUiState
    data class Error(val error: DomainError) : DashboardUiState
}

@HiltViewModel
class DashboardViewModel @Inject constructor(
    observeDashboard: ObserveDashboardUseCase,
) : ViewModel() {
    val state: StateFlow<DashboardUiState> = observeDashboard()
        .map<DashboardData, DashboardUiState> { DashboardUiState.Content(it) }
        .catch { emit(DashboardUiState.Error(DomainError.StorageFailure)) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = DashboardUiState.Loading,
        )
}
