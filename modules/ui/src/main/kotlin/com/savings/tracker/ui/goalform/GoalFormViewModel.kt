package com.savings.tracker.ui.goalform

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.AppLanguage
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.result.DomainResult
import com.savings.tracker.domain.result.errorOrNull
import com.savings.tracker.domain.result.valueOrNull
import com.savings.tracker.domain.time.TimeProvider
import com.savings.tracker.domain.usecase.CreateGoalUseCase
import com.savings.tracker.domain.usecase.GetGoalUseCase
import com.savings.tracker.domain.usecase.ObserveCurrencyUseCase
import com.savings.tracker.domain.usecase.ObserveLanguageUseCase
import com.savings.tracker.domain.usecase.UpdateGoalUseCase
import com.savings.tracker.domain.validation.GoalValidator
import com.savings.tracker.domain.validation.MoneyInput
import com.savings.tracker.ui.format.AppFormatters
import com.savings.tracker.ui.navigation.GoalFormRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class GoalFormUiState(
    val currency: Currency = Currency.IDR,
    val language: AppLanguage = AppLanguage.INDONESIAN,
    val unavailable: Boolean = false,
    val loading: Boolean = false,
    val isEditing: Boolean = false,
    val isArchived: Boolean = false,
    val name: String = "",
    val targetDigits: String = "",
    val originalDeadline: Long? = null,
    val hasDeadline: Boolean = false,
    val deadlineEpochDay: Long? = null,
    val nameError: DomainError? = null,
    val targetError: DomainError? = null,
    val deadlineError: DomainError? = null,
    val isSaving: Boolean = false,
    val submitError: DomainError? = null,
    val saved: Boolean = false,
) {
    private fun parsed() = MoneyInput.parse(targetDigits, currency, language, target = true)
    val targetAmount: Long? get() = parsed().valueOrNull()?.minor

    val canSubmit: Boolean
        get() = !loading && !unavailable && !saved &&
            !isSaving &&
            !isArchived &&
            name.isNotBlank() &&
            nameError == null &&
            targetDigits.isNotEmpty() &&
            targetAmount != null &&
            targetError == null &&
            (!hasDeadline || (deadlineEpochDay != null && deadlineError == null))

    internal fun validate(today: Long): GoalFormUiState {
        val nameError = if (name.isBlank()) null else {
            GoalValidator.validateName(name).errorOrNull()
        }
        val targetError = parsed().errorOrNull()
        val deadlineError = if (!hasDeadline) {
            null
        } else {
            GoalValidator.validateDeadline(deadlineEpochDay, today, originalDeadline).errorOrNull()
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
    private val savedStateHandle: SavedStateHandle,
    private val language: ObserveLanguageUseCase,
    private val defaultCurrency: ObserveCurrencyUseCase,
    private val createGoal: CreateGoalUseCase,
    private val updateGoal: UpdateGoalUseCase,
    private val getGoal: GetGoalUseCase,
    private val timeProvider: TimeProvider,
) : ViewModel() {
    private val route = savedStateHandle.toRoute<GoalFormRoute>()
    private val goalId: String? = route.goalId
    private val _state = MutableStateFlow(GoalFormUiState(loading = true, isEditing = goalId != null))
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                val goal = goalId?.let { getGoal(it) }
                val blocked = when {
                    goalId != null && goal == null -> DomainError.GoalNotFound
                    goal?.isArchived == true -> DomainError.GoalArchived
                    goal != null && goal.currency == null -> DomainError.CurrencyRequired
                    else -> null
                }
                val unit = goal?.currency ?: savedStateHandle.get<String>("unit")?.let(Currency::valueOf)
                    ?: defaultCurrency().first()
                val lang = language().first()
                val deadline = goal?.deadlineEpochDay
                _state.value = GoalFormUiState(
                    isEditing = goalId != null,
                    isArchived = goal?.isArchived == true,
                    unavailable = blocked != null,
                    submitError = blocked,
                    currency = unit, language = lang,
                    name = savedStateHandle["draftName"] ?: goal?.name.orEmpty(),
                    targetDigits = savedStateHandle["draftTarget"] ?: goal?.let {
                        AppFormatters.editable(it.targetAmount, unit, lang)
                    }.orEmpty(),
                    originalDeadline = deadline,
                    hasDeadline = savedStateHandle["hasDate"] ?: (deadline != null),
                    deadlineEpochDay = savedStateHandle["deadline"] ?: deadline,
                ).validate(timeProvider.todayEpochDay())
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.value = GoalFormUiState(unavailable = true, submitError = DomainError.StorageFailure)
            }
        }
    }

    private fun change(transform: (GoalFormUiState) -> GoalFormUiState) {
        val old = state.value
        if (old.loading || old.unavailable || old.isSaving || old.saved) return
        val next = transform(old).copy(submitError = null).validate(timeProvider.todayEpochDay())
        _state.value = next
        savedStateHandle["unit"] = next.currency.name
        savedStateHandle["draftName"] = next.name.takeIf { it.length <= 256 }.orEmpty()
        savedStateHandle["draftTarget"] = next.targetDigits.takeIf { it.length <= 4096 }.orEmpty()
        savedStateHandle["hasDate"] = next.hasDeadline
        savedStateHandle["deadline"] = next.deadlineEpochDay
    }

    fun onNameChange(value: String) = change { it.copy(name = value) }
    fun onTargetChange(raw: String) = change { it.copy(targetDigits = raw) }
    fun selectCurrency(unit: Currency) {
        if (goalId == null) change { it.copy(currency = unit) }
    }

    fun onDeadlineToggle(enabled: Boolean) = change {
        it.copy(
            hasDeadline = enabled,
            deadlineEpochDay = if (enabled) it.deadlineEpochDay ?: timeProvider.todayEpochDay() else null,
        )
    }

    fun onDeadlineSelected(epochDay: Long) = change { it.copy(hasDeadline = true, deadlineEpochDay = epochDay) }
    fun refreshDate() = _state.update { it.validate(timeProvider.todayEpochDay()) }

    fun save() {
        refreshDate()
        val current = state.value
        if (!current.canSubmit) return
        val target = current.targetAmount ?: return
        val deadline = current.deadlineEpochDay.takeIf { current.hasDeadline }
        if (!_state.compareAndSet(current, current.copy(isSaving = true, submitError = null))) return
        viewModelScope.launch {
            try {
                val result = if (goalId == null) {
                    createGoal(current.name, target, deadline, current.currency)
                } else {
                    updateGoal(goalId, current.name, target, deadline, current.currency)
                }
                _state.update { it.copy(saved = result is DomainResult.Success, submitError = result.errorOrNull()) }
            } finally {
                _state.update { it.copy(isSaving = false) }
            }
        }
    }
}
