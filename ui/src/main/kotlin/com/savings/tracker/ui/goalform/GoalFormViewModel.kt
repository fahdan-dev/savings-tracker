package com.savings.tracker.ui.goalform

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.domain.result.DomainResult
import com.savings.tracker.domain.result.errorOrNull
import com.savings.tracker.domain.time.TimeProvider
import com.savings.tracker.domain.usecase.CreateGoalUseCase
import com.savings.tracker.domain.usecase.GetGoalUseCase
import com.savings.tracker.domain.usecase.UpdateGoalUseCase
import com.savings.tracker.domain.validation.GoalValidator
import com.savings.tracker.ui.format.AppFormatters
import com.savings.tracker.ui.navigation.GoalFormRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class GoalFormUiState(
    val loading: Boolean = false,
    val isEditing: Boolean = false,
    val isArchived: Boolean = false,
    val name: String = "",
    val targetDigits: String = "",
    val hasDeadline: Boolean = false,
    val deadlineEpochDay: Long? = null,
    val nameError: DomainError? = null,
    val targetError: DomainError? = null,
    val deadlineError: DomainError? = null,
    val isSaving: Boolean = false,
    val submitError: DomainError? = null,
    val saved: Boolean = false,
) {
    val targetAmount: Long? get() = targetDigits.toLongOrNull()

    val canSubmit: Boolean
        get() = !loading &&
            !isSaving &&
            !isArchived &&
            name.isNotBlank() &&
            nameError == null &&
            targetDigits.isNotEmpty() &&
            targetAmount != null &&
            targetAmount!! > 0L &&
            targetError == null &&
            (!hasDeadline || (deadlineEpochDay != null && deadlineError == null))

    internal fun validate(today: Long): GoalFormUiState {
        val nameError = if (name.isBlank()) null else {
            GoalValidator.validateName(name).errorOrNull()
        }
        val parsedTarget = targetAmount
        val targetError = when {
            targetDigits.isEmpty() -> null
            parsedTarget == null -> DomainError.TargetNotPositive
            else -> GoalValidator.validateTarget(parsedTarget).errorOrNull()
        }
        val deadlineError = if (!hasDeadline) {
            null
        } else {
            GoalValidator.validateDeadline(deadlineEpochDay, today).errorOrNull()
        }
        return copy(
            nameError = nameError,
            targetError = targetError,
            deadlineError = deadlineError,
        )
    }
}

@HiltViewModel
class GoalFormViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val createGoal: CreateGoalUseCase,
    private val updateGoal: UpdateGoalUseCase,
    private val getGoal: GetGoalUseCase,
    private val timeProvider: TimeProvider,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<GoalFormRoute>()
    private val goalId: String? = route.goalId
    private val todayEpochDay: Long = timeProvider.todayEpochDay()

    private val _state = MutableStateFlow(
        GoalFormUiState(
            loading = goalId != null,
            isEditing = goalId != null,
        ),
    )
    val state: StateFlow<GoalFormUiState> = _state.asStateFlow()

    init {
        if (goalId != null) {
            viewModelScope.launch {
                val goal = getGoal(goalId)
                if (goal == null) {
                    _state.update {
                        it.copy(loading = false, submitError = DomainError.GoalNotFound)
                    }
                } else {
                    _state.value = GoalFormUiState(
                        loading = false,
                        isEditing = true,
                        isArchived = goal.isArchived,
                        name = goal.name,
                        targetDigits = goal.targetAmount.toString(),
                        hasDeadline = goal.deadlineEpochDay != null,
                        deadlineEpochDay = goal.deadlineEpochDay,
                    ).validate(todayEpochDay)
                }
            }
        }
    }

    fun onNameChange(value: String) {
        _state.update { it.copy(name = value).validate(todayEpochDay) }
    }

    fun onTargetChange(raw: String) {
        _state.update {
            it.copy(targetDigits = AppFormatters.digitsOnly(raw)).validate(todayEpochDay)
        }
    }

    fun onDeadlineToggle(enabled: Boolean) {
        _state.update {
            it.copy(
                hasDeadline = enabled,
                deadlineEpochDay = if (enabled) it.deadlineEpochDay ?: todayEpochDay else null,
            ).validate(todayEpochDay)
        }
    }

    fun onDeadlineSelected(epochDay: Long) {
        _state.update {
            it.copy(hasDeadline = true, deadlineEpochDay = epochDay).validate(todayEpochDay)
        }
    }

    fun save() {
        val current = _state.value
        if (!current.canSubmit) return
        val target = current.targetAmount ?: return
        val deadline = if (current.hasDeadline) current.deadlineEpochDay else null

        viewModelScope.launch {
            _state.update { it.copy(isSaving = true, submitError = null) }
            val result: DomainResult<SavingsGoal> = if (goalId == null) {
                createGoal(
                    name = current.name,
                    targetAmount = target,
                    deadlineEpochDay = deadline,
                )
            } else {
                updateGoal(
                    goalId = goalId,
                    name = current.name,
                    targetAmount = target,
                    deadlineEpochDay = deadline,
                )
            }
            when (result) {
                is DomainResult.Success -> _state.update {
                    it.copy(isSaving = false, saved = true)
                }
                is DomainResult.Failure -> _state.update {
                    it.copy(isSaving = false, submitError = result.error)
                }
            }
        }
    }

}
