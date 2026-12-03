package com.savings.tracker.domain.usecase

import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.Transaction
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.domain.repository.SavingsRepository
import com.savings.tracker.domain.result.DomainResult
import com.savings.tracker.domain.time.TimeProvider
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
    ): DomainResult<Transaction> {
        val goal = repository.getGoal(goalId)
            ?: return DomainResult.Failure(DomainError.GoalNotFound)

        val validNote = when (val result = TransactionValidator.validateNote(note)) {
            is DomainResult.Success -> result.value
            is DomainResult.Failure -> return result
        }

        val validation = when (type) {
            TransactionType.DEPOSIT -> TransactionValidator.validateDeposit(goal, amount)
            TransactionType.WITHDRAWAL -> TransactionValidator.validateWithdrawal(goal, amount)
        }
        if (validation is DomainResult.Failure) return validation

        val now = timeProvider.nowMillis()
        return repository.recordTransaction(
            goalId = goalId,
            type = type,
            amount = amount,
            note = validNote,
            occurredAt = occurredAt ?: now,
            now = now,
        )
    }
}
