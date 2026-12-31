package com.savings.tracker.domain.usecase

import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.Transaction
import com.savings.tracker.domain.repository.SavingsRepository
import com.savings.tracker.domain.result.DomainResult
import com.savings.tracker.domain.time.TimeProvider
import com.savings.tracker.domain.validation.TransactionValidator
import javax.inject.Inject

class ReverseTransactionUseCase @Inject constructor(
    private val repository: SavingsRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(
        originalTransactionId: String,
        occurredAt: Long? = null,
    ): DomainResult<Transaction> = withStorageErrors {
        val original = repository.getTransaction(originalTransactionId)
            ?: return@withStorageErrors DomainResult.Failure(DomainError.TransactionNotFound)
        val goal = repository.getGoal(original.goalId)
            ?: return@withStorageErrors DomainResult.Failure(DomainError.GoalNotFound)

        val alreadyReversed = repository.findReversal(original.id) != null
        val validation = TransactionValidator.validateReversal(goal, original, alreadyReversed)
        if (validation is DomainResult.Failure) return@withStorageErrors validation

        val now = timeProvider.nowMillis()
        repository.reverseTransaction(
            originalTransactionId = original.id,
            occurredAt = occurredAt ?: now,
            now = now,
            calendarDay = timeProvider.todayEpochDay(),
        )
    }
}
