package com.savings.tracker.ui.transaction

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.Transaction
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.domain.result.DomainResult
import com.savings.tracker.domain.result.errorOrNull
import com.savings.tracker.domain.time.TimeProvider
import com.savings.tracker.domain.usecase.GetGoalUseCase
import com.savings.tracker.domain.usecase.RecordTransactionUseCase
import com.savings.tracker.domain.validation.TransactionValidator
import com.savings.tracker.ui.format.AppFormatters
import com.savings.tracker.ui.navigation.TransactionFormRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class TransactionFormUiState(
    val loading: Boolean = true,
    val goalName: String = "",
    val balance: Long = 0L,
    val type: TransactionType = TransactionType.DEPOSIT,
    val amountDigits: String = "",
    val note: String = "",
    val occurredAt: Long = 0L,
    val amountError: DomainError? = null,
    val noteError: DomainError? = null,
    val isSaving: Boolean = false,
    val submitError: DomainError? = null,
    val saved: Boolean = false,
) {
    val amount: Long? get() = amountDigits.toLongOrNull()

    val canSubmit: Boolean
        get() = !loading &&
            !isSaving &&
            amountDigits.isNotEmpty() &&
            amount != null &&
            amount!! > 0L &&
            amountError == null &&
            noteError == null

    internal fun validate(): TransactionFormUiState {
        val parsedAmount = amount
        val amountError = when {
            amountDigits.isEmpty() -> null
            parsedAmount == null -> DomainError.AmountNotPositive
            else -> TransactionValidator.validateAgainstBalance(balance, type, parsedAmount)
                .errorOrNull()
        }
        val noteError = TransactionValidator.validateNote(note).errorOrNull()
        return copy(amountError = amountError, noteError = noteError)
    }
}

@HiltViewModel
class TransactionFormViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val getGoal: GetGoalUseCase,
    private val recordTransaction: RecordTransactionUseCase,
    private val timeProvider: TimeProvider,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<TransactionFormRoute>()
    private val goalId: String = route.goalId
    private val initialType: TransactionType =
        runCatching { TransactionType.valueOf(route.type) }
            .getOrDefault(TransactionType.DEPOSIT)

    private val _state = MutableStateFlow(
        TransactionFormUiState(
            type = initialType,
            occurredAt = timeProvider.nowMillis(),
        ),
    )
    val state: StateFlow<TransactionFormUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val goal = getGoal(goalId)
            if (goal == null) {
                _state.update {
                    it.copy(loading = false, submitError = DomainError.GoalNotFound)
                }
            } else {
                _state.value = TransactionFormUiState(
                    loading = false,
                    goalName = goal.name,
                    balance = goal.currentAmount,
                    type = initialType,
                    occurredAt = timeProvider.nowMillis(),
                ).validate()
            }
        }
    }

    fun onTypeChange(type: TransactionType) {
        _state.update { it.copy(type = type).validate() }
    }

    fun onAmountChange(raw: String) {
        _state.update {
            it.copy(amountDigits = AppFormatters.digitsOnly(raw)).validate()
        }
    }

    fun onNoteChange(value: String) {
        _state.update { it.copy(note = value).validate() }
    }

    fun onDateSelected(epochDay: Long) {
        _state.update {
            it.copy(occurredAt = AppFormatters.millisAtStartOfLocalDay(epochDay))
        }
    }

    fun save() {
        val current = _state.value
        if (!current.canSubmit) return
        val amount = current.amount ?: return

        viewModelScope.launch {
            _state.update { it.copy(isSaving = true, submitError = null) }
            val result: DomainResult<Transaction> = recordTransaction(
                goalId = goalId,
                type = current.type,
                amount = amount,
                note = current.note,
                occurredAt = current.occurredAt,
            )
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
