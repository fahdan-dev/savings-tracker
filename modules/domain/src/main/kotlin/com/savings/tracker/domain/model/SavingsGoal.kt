package com.savings.tracker.domain.model

import com.savings.tracker.domain.ledger.LedgerMath

/**
 * A savings goal. [currentAmount] is a cached, ledger-derived balance and is
 * always updated in the same database transaction as the ledger row.
 */
data class SavingsGoal(
    val id: String,
    val name: String,
    val targetAmount: Long,
    val currentAmount: Long,
    val deadlineEpochDay: Long?,
    val isArchived: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val currency: Currency? = Currency.IDR,
) {
    val remainingAmount: Long
        get() = LedgerMath.remaining(targetAmount, currentAmount)

    val percent: Int
        get() = when {
            targetAmount <= 0 || currentAmount <= 0 -> 0
            currentAmount >= targetAmount -> 100
            else -> (currentAmount.toBigInteger() * 100L.toBigInteger() / targetAmount.toBigInteger()).toInt()
        }

    val progress: Float
        get() = LedgerMath.progress(targetAmount, currentAmount)

    val isComplete: Boolean
        get() = targetAmount > 0 && currentAmount >= targetAmount

    val isActive: Boolean
        get() = !isArchived
}
