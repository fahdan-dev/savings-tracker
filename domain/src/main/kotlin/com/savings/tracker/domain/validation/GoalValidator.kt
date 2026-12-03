package com.savings.tracker.domain.validation

import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.Money
import com.savings.tracker.domain.result.DomainResult

object GoalValidator {
    const val NAME_MAX_LENGTH = 60

    fun validateName(rawName: String): DomainResult<String> {
        val name = rawName.trim()
        return when {
            name.isEmpty() -> DomainResult.Failure(DomainError.NameBlank)
            name.length > NAME_MAX_LENGTH -> DomainResult.Failure(DomainError.NameTooLong)
            else -> DomainResult.Success(name)
        }
    }

    fun validateTarget(targetAmount: Long): DomainResult<Long> = when {
        targetAmount <= 0L -> DomainResult.Failure(DomainError.TargetNotPositive)
        targetAmount > Money.MAX_AMOUNT -> DomainResult.Failure(DomainError.TargetTooLarge)
        else -> DomainResult.Success(targetAmount)
    }

    fun validateDeadline(deadlineEpochDay: Long?, todayEpochDay: Long): DomainResult<Long?> = when {
        deadlineEpochDay != null && deadlineEpochDay < todayEpochDay ->
            DomainResult.Failure(DomainError.DeadlineInPast)
        else -> DomainResult.Success(deadlineEpochDay)
    }
}
