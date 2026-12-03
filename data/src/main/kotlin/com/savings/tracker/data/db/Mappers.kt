package com.savings.tracker.data.db

import com.savings.tracker.data.db.entity.SavingsGoalEntity
import com.savings.tracker.data.db.entity.TransactionEntity
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.domain.model.Transaction
import com.savings.tracker.domain.model.TransactionType

internal fun SavingsGoalEntity.toDomain(): SavingsGoal = SavingsGoal(
    id = id,
    name = name,
    targetAmount = targetAmount,
    currentAmount = currentAmount,
    deadlineEpochDay = deadlineEpochDay,
    isArchived = isArchived,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

internal fun TransactionEntity.toDomain(): Transaction = Transaction(
    id = id,
    goalId = goalId,
    type = TransactionType.valueOf(type),
    amount = amount,
    note = note,
    occurredAt = occurredAt,
    createdAt = createdAt,
    reversalOfId = reversalOfId,
)
