package com.savings.tracker.ui.transaction

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.AppLanguage
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.domain.result.DomainResult
import com.savings.tracker.domain.result.errorOrNull
import com.savings.tracker.domain.result.valueOrNull
import com.savings.tracker.domain.time.TimeProvider
import com.savings.tracker.domain.usecase.GetGoalUseCase
import com.savings.tracker.domain.usecase.ObserveLanguageUseCase
import com.savings.tracker.domain.usecase.RecordTransactionUseCase
import com.savings.tracker.domain.validation.GoalValidator
import com.savings.tracker.domain.validation.MoneyInput
import com.savings.tracker.domain.validation.TransactionValidator
import com.savings.tracker.ui.navigation.TransactionFormRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TransactionFormUiState(
    val currency: Currency = Currency.IDR,
    val language: AppLanguage = AppLanguage.INDONESIAN,
    val unavailable: Boolean = false,
    val loading: Boolean = true,
    val goalName: String = "",
    val balance: Long = 0L,
    val type: TransactionType = TransactionType.DEPOSIT,
    val amountDigits: String = "",
    val note: String = "",
    val calendarDay: Long = 0L,
    val amountError: DomainError? = null,
    val noteError: DomainError? = null,
    val isSaving: Boolean = false,
    val submitError: DomainError? = null,
    val saved: Boolean = false,
) {
    private fun parsed() = MoneyInput.parse(amountDigits, currency, language)
    val amount: Long? get() = parsed().valueOrNull()?.minor

    val canSubmit: Boolean
        get() = !loading && !unavailable && !saved &&
            !isSaving &&
            GoalValidator.validDay(calendarDay) &&
            amountDigits.isNotEmpty() &&
            amount != null &&
            amountError == null &&
            noteError == null

    internal fun validate(): TransactionFormUiState {
        val parsedAmount = amount
        val amountError = when {
            amountDigits.isEmpty() -> null
            parsedAmount == null -> parsed().errorOrNull()
            else -> TransactionValidator.validateAgainstBalance(balance, type, parsedAmount, currency)
                .errorOrNull()
        }
        val noteError = TransactionValidator.validateNote(note).errorOrNull()
        return copy(amountError = amountError, noteError = noteError)
    }
}

@HiltViewModel
class TransactionFormViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val language: ObserveLanguageUseCase,
    private val getGoal: GetGoalUseCase,
    private val recordTransaction: RecordTransactionUseCase,
    private val timeProvider: TimeProvider,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<TransactionFormRoute>()
    private val goalId: String = route.goalId
    private val _state = MutableStateFlow(TransactionFormUiState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val goal = getGoal(goalId)
                val type = TransactionType.entries.find { it.name == (savedStateHandle["draftType"] ?: route.type) }
                val blocked = when {
                    goal == null -> DomainError.GoalNotFound
                    goal.isArchived -> DomainError.GoalArchived
                    goal.currency == null -> DomainError.CurrencyRequired
                    type == null -> DomainError.InvalidType
                    else -> null
                }
                _state.value = TransactionFormUiState(
                    loading = false,
                    goalName = goal?.name.orEmpty(),
                    balance = goal?.currentAmount ?: 0L,
                    unavailable = blocked != null,
                    submitError = blocked,
                    type = type ?: TransactionType.DEPOSIT,
                    currency = goal?.currency ?: Currency.IDR,
                    language = language().first(),
                    amountDigits = savedStateHandle["draftAmount"] ?: "",
                    note = savedStateHandle["draftNote"] ?: "",
                    calendarDay = savedStateHandle["day"] ?: timeProvider.todayEpochDay(),
                ).validate()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.value = TransactionFormUiState(
                    loading = false, unavailable = true, submitError = DomainError.StorageFailure,
                )
            }
        }
    }

    private fun change(transform: (TransactionFormUiState) -> TransactionFormUiState) {
        val old = state.value
        if (old.loading || old.unavailable || old.isSaving || old.saved) return
        val next = transform(old).copy(submitError = null).validate()
        _state.value = next
        savedStateHandle["draftAmount"] = next.amountDigits.takeIf { it.length <= 4096 }
        savedStateHandle["draftType"] = next.type.name
        savedStateHandle["draftNote"] = next.note.takeIf { it.length <= 1024 }
        savedStateHandle["day"] = next.calendarDay
    }

    fun onTypeChange(type: TransactionType) = change { it.copy(type = type) }
    fun onAmountChange(raw: String) = change { it.copy(amountDigits = raw) }
    fun onNoteChange(value: String) = change { it.copy(note = value) }
    fun onDateSelected(epochDay: Long) = change { it.copy(calendarDay = epochDay) }

    fun save() {
        val current = state.value
        if (!current.canSubmit) return
        val amount = current.amount ?: return
        if (!_state.compareAndSet(current, current.copy(isSaving = true, submitError = null))) return
        viewModelScope.launch {
            try {
                val result = recordTransaction(
                    goalId, current.type, amount, current.note,
                    currency = current.currency, calendarDay = current.calendarDay,
                )
                _state.update { it.copy(saved = result is DomainResult.Success, submitError = result.errorOrNull()) }
            } finally {
                _state.update { it.copy(isSaving = false) }
            }
        }
    }
}
