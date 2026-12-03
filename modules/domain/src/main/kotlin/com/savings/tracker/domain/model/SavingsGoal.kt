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
) {
    val remainingAmount: Long
        get() = LedgerMath.remaining(targetAmount, currentAmount)

    val progress: Float
        get() = LedgerMath.progress(targetAmount, currentAmount)

    val isComplete: Boolean
        get() = currentAmount >= targetAmount

    val isActive: Boolean
        get() = !isArchived
}
