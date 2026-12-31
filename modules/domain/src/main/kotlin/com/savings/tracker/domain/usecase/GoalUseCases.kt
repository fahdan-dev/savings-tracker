package com.savings.tracker.domain.usecase

import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.domain.repository.SavingsRepository
import com.savings.tracker.domain.result.DomainResult
import com.savings.tracker.domain.time.TimeProvider
import com.savings.tracker.domain.validation.GoalValidator
import javax.inject.Inject

class CreateGoalUseCase @Inject constructor(
    private val repository: SavingsRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(
        name: String,
        targetAmount: Long,
        deadlineEpochDay: Long?,
        currency: Currency = Currency.IDR,
    ): DomainResult<SavingsGoal> {
        val name = when (val result = GoalValidator.validateName(name)) {
            is DomainResult.Success -> result.value
            is DomainResult.Failure -> return result
        }

        val target = when (val result = GoalValidator.validateTarget(targetAmount, currency)) {
            is DomainResult.Success -> result.value
            is DomainResult.Failure -> return result
        }

        val deadline = when (
            val result = GoalValidator.validateDeadline(deadlineEpochDay, timeProvider.todayEpochDay())
        ) {
            is DomainResult.Success -> result.value
            is DomainResult.Failure -> return result
        }

        return repository.createGoal(
            name = name,
            targetAmount = target,
            deadlineEpochDay = deadline,
            currency = currency,
            now = timeProvider.nowMillis(),
        )
    }
}

class UpdateGoalUseCase @Inject constructor(
    private val repository: SavingsRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(
        goalId: String,
        name: String,
        targetAmount: Long,
        deadlineEpochDay: Long?,
        currency: Currency = Currency.IDR,
    ): DomainResult<SavingsGoal> = withStorageErrors {
        val goal = repository.getGoal(goalId)
            ?: return@withStorageErrors DomainResult.Failure(DomainError.GoalNotFound)
        if (goal.currency == null) return@withStorageErrors DomainResult.Failure(DomainError.CurrencyRequired)
        if (goal.currency != currency) return@withStorageErrors DomainResult.Failure(DomainError.CurrencyMismatch)
        if (goal.isArchived) {
            return@withStorageErrors DomainResult.Failure(DomainError.GoalArchived)
        }

        val name = when (val result = GoalValidator.validateName(name)) {
            is DomainResult.Success -> result.value
            is DomainResult.Failure -> return@withStorageErrors result
        }

        val target = when (val result = GoalValidator.validateTarget(targetAmount, currency)) {
            is DomainResult.Success -> result.value
            is DomainResult.Failure -> return@withStorageErrors result
        }

        val deadline = when (
            val result = GoalValidator.validateDeadline(deadlineEpochDay, timeProvider.todayEpochDay(), goal.deadlineEpochDay)
        ) {
            is DomainResult.Success -> result.value
            is DomainResult.Failure -> return@withStorageErrors result
        }

        repository.updateGoal(
            goalId = goalId,
            name = name,
            targetAmount = target,
            deadlineEpochDay = deadline,
            currency = currency,
            now = timeProvider.nowMillis(),
        )
    }
}

class SetGoalArchivedUseCase @Inject constructor(
    private val repository: SavingsRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(goalId: String, archived: Boolean): DomainResult<Unit> = withStorageErrors {
        repository.getGoal(goalId)
            ?: return@withStorageErrors DomainResult.Failure(DomainError.GoalNotFound)
        repository.setArchived(goalId, archived, timeProvider.nowMillis())
    }
}

class ConfirmCurrencyUseCase @Inject constructor(private val repository: SavingsRepository) {
    suspend operator fun invoke(goalId: String, currency: Currency) =
        repository.confirmCurrency(goalId, currency)
}
