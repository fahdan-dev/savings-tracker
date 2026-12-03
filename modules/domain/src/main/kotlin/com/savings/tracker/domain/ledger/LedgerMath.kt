package com.savings.tracker.domain.ledger

import com.savings.tracker.domain.model.Money
import com.savings.tracker.domain.model.TransactionType

/** Pure ledger and progress math, shared by domain use cases and the data layer. */
object LedgerMath {
    /**
     * Applies an entry to a balance. Throws [ArithmeticException] on overflow;
     * callers map that to [com.savings.tracker.domain.error.DomainError.Overflow].
     */
    fun applyToBalance(balance: Long, type: TransactionType, amount: Long): Long = when (type) {
        TransactionType.DEPOSIT -> Money.add(balance, amount)
        TransactionType.WITHDRAWAL -> Money.subtract(balance, amount)
    }

    fun reversalType(type: TransactionType): TransactionType = when (type) {
        TransactionType.DEPOSIT -> TransactionType.WITHDRAWAL
        TransactionType.WITHDRAWAL -> TransactionType.DEPOSIT
    }

    fun remaining(targetAmount: Long, currentAmount: Long): Long =
        (targetAmount - currentAmount).coerceAtLeast(0L)

    fun progress(targetAmount: Long, currentAmount: Long): Float {
        if (targetAmount <= 0L) return 0f
        return (currentAmount.toDouble() / targetAmount.toDouble()).coerceIn(0.0, 1.0).toFloat()
    }

    fun signedAmount(type: TransactionType, amount: Long): Long = when (type) {
        TransactionType.DEPOSIT -> amount
        TransactionType.WITHDRAWAL -> -amount
    }
}
