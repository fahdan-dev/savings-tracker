package com.savings.tracker.domain.validation

import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.Currency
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

    fun validateTarget(targetAmount: Long, currency: Currency = Currency.IDR): DomainResult<Long> = when {
        targetAmount <= 0L -> DomainResult.Failure(DomainError.TargetNotPositive)
        targetAmount > currency.maxMinor -> DomainResult.Failure(DomainError.TargetTooLarge)
        else -> DomainResult.Success(targetAmount)
    }

    fun validDay(day: Long) = day in -719162L..2932896L // years 1..9999

    fun validateDeadline(
        deadlineEpochDay: Long?,
        todayEpochDay: Long,
        original: Long? = null,
    ): DomainResult<Long?> = when {
        deadlineEpochDay != null && !validDay(deadlineEpochDay) ->
            DomainResult.Failure(DomainError.InvalidDate)
        deadlineEpochDay != original && deadlineEpochDay != null && deadlineEpochDay < todayEpochDay ->
            DomainResult.Failure(DomainError.DeadlineInPast)
        else -> DomainResult.Success(deadlineEpochDay)
    }
}
