package com.savings.tracker.domain.usecase

import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.Transaction
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.domain.repository.SavingsRepository
import com.savings.tracker.domain.result.DomainResult
import com.savings.tracker.domain.time.TimeProvider
import com.savings.tracker.domain.validation.GoalValidator
import com.savings.tracker.domain.validation.TransactionValidator
import javax.inject.Inject

class RecordTransactionUseCase @Inject constructor(
    private val repository: SavingsRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(
        goalId: String,
        type: TransactionType,
        amount: Long,
        note: String?,
        occurredAt: Long? = null,
        currency: Currency = Currency.IDR,
        calendarDay: Long = timeProvider.todayEpochDay(),
    ): DomainResult<Transaction> = withStorageErrors {
        if (!GoalValidator.validDay(calendarDay)) return@withStorageErrors DomainResult.Failure(DomainError.InvalidDate)
        val goal = repository.getGoal(goalId)
            ?: return@withStorageErrors DomainResult.Failure(DomainError.GoalNotFound)

        if (goal.currency == null) return@withStorageErrors DomainResult.Failure(DomainError.CurrencyRequired)
        if (currency != goal.currency) return@withStorageErrors DomainResult.Failure(DomainError.CurrencyMismatch)
        val validNote = when (val result = TransactionValidator.validateNote(note)) {
            is DomainResult.Success -> result.value
            is DomainResult.Failure -> return@withStorageErrors result
        }

        val validation = when (type) {
            TransactionType.DEPOSIT -> TransactionValidator.validateDeposit(goal, amount)
            TransactionType.WITHDRAWAL -> TransactionValidator.validateWithdrawal(goal, amount)
        }
        if (validation is DomainResult.Failure) return@withStorageErrors validation

        val now = timeProvider.nowMillis()
        repository.recordTransaction(
            goalId = goalId,
            type = type,
            amount = amount,
            note = validNote,
            currency = currency,
            calendarDay = calendarDay,
            occurredAt = occurredAt ?: now,
            now = now,
        )
    }
}
