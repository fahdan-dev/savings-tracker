package com.savings.tracker.data.db

import com.savings.tracker.data.db.dao.Entry
import com.savings.tracker.data.db.entity.SavingsGoalEntity
import com.savings.tracker.data.db.entity.TransactionEntity
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.domain.model.Transaction
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.domain.validation.GoalValidator

internal fun SavingsGoalEntity.toDomain(): SavingsGoal {
    check(currentAmount >= 0 && targetAmount > 0)
    check(deadlineEpochDay == null || GoalValidator.validDay(deadlineEpochDay))
    return SavingsGoal(
        id = id,
        name = name,
        targetAmount = targetAmount,
        currentAmount = currentAmount,
        deadlineEpochDay = deadlineEpochDay,
        isArchived = isArchived,
        createdAt = createdAt,
        updatedAt = updatedAt,
        currency = currency?.let(Currency::valueOf),
    )
}

internal fun Entry.toDomain(): Transaction {
    val currency = unitCode?.let(Currency::valueOf)
    check(row.calendarDay == null || GoalValidator.validDay(row.calendarDay))
    val legacyUsd = currency == Currency.USD && row.calendarDay == null
    check(if (legacyUsd) cents == Math.multiplyExact(row.amount, 100L) else cents == null)
    val effective = cents ?: row.amount
    check(effective in 1..(currency ?: Currency.IDR).maxMinor)
    return row.toDomain(currency, effective)
}

internal fun TransactionEntity.toDomain(currency: Currency?, minor: Long = amount): Transaction = Transaction(
    id = id,
    goalId = goalId,
    type = TransactionType.valueOf(type),
    amount = minor,
    calendarDay = calendarDay,
    currency = currency,
    note = note,
    occurredAt = occurredAt,
    createdAt = createdAt,
    reversalOfId = reversalOfId,
)
