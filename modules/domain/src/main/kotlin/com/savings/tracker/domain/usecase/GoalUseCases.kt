package com.savings.tracker.domain.usecase

import com.savings.tracker.domain.error.DomainError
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
    ): DomainResult<SavingsGoal> {
        val name = when (val result = GoalValidator.validateName(name)) {
            is DomainResult.Success -> result.value
            is DomainResult.Failure -> return result
        }

        val target = when (val result = GoalValidator.validateTarget(targetAmount)) {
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
    ): DomainResult<SavingsGoal> {
        val goal = repository.getGoal(goalId)
            ?: return DomainResult.Failure(DomainError.GoalNotFound)
        if (goal.isArchived) {
            return DomainResult.Failure(DomainError.GoalArchived)
        }

        val name = when (val result = GoalValidator.validateName(name)) {
            is DomainResult.Success -> result.value
            is DomainResult.Failure -> return result
        }

        val target = when (val result = GoalValidator.validateTarget(targetAmount)) {
            is DomainResult.Success -> result.value
            is DomainResult.Failure -> return result
        }

        val deadline = when (
            val result = GoalValidator.validateDeadline(deadlineEpochDay, timeProvider.todayEpochDay())
        ) {
            is DomainResult.Success -> result.value
            is DomainResult.Failure -> return result
        }

        return repository.updateGoal(
            goalId = goalId,
            name = name,
            targetAmount = target,
            deadlineEpochDay = deadline,
            now = timeProvider.nowMillis(),
        )
    }
}

class SetGoalArchivedUseCase @Inject constructor(
    private val repository: SavingsRepository,
    private val timeProvider: TimeProvider,
) {
    suspend operator fun invoke(goalId: String, archived: Boolean): DomainResult<Unit> {
        repository.getGoal(goalId)
            ?: return DomainResult.Failure(DomainError.GoalNotFound)
        return repository.setArchived(goalId, archived, timeProvider.nowMillis())
    }
}
