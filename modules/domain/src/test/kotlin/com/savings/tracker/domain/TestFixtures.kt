package com.savings.tracker.domain

import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.domain.model.Transaction
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.domain.result.DomainResult
import com.savings.tracker.domain.result.errorOrNull
import com.savings.tracker.domain.result.valueOrNull

fun goal(
    id: String = "goal-1",
    name: String = "Vacation",
    target: Long = 10_000_000L,
    current: Long = 0L,
    archived: Boolean = false,
    deadline: Long? = null,
) = SavingsGoal(
    id = id,
    name = name,
    targetAmount = target,
    currentAmount = current,
    deadlineEpochDay = deadline,
    isArchived = archived,
    createdAt = 1L,
    updatedAt = 1L,
)

fun transaction(
    id: String = "tx-1",
    goalId: String = "goal-1",
    type: TransactionType = TransactionType.DEPOSIT,
    amount: Long = 1_000_000L,
    reversalOfId: String? = null,
) = Transaction(
    id = id,
    goalId = goalId,
    type = type,
    amount = amount,
    note = null,
    occurredAt = 1L,
    createdAt = 1L,
    reversalOfId = reversalOfId,
)

fun <T> DomainResult<T>.successOrFail(): T {
    val error = errorOrNull()
    if (error != null) error("expected success but was $error")
    return valueOrNull() ?: error("success without value")
}

fun DomainResult<*>.failureError(): DomainError {
    val error = errorOrNull() ?: error("expected failure")
    return error
}
