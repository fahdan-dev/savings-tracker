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
        if (currentAmount < 0 || targetAmount <= currentAmount) 0L else Money.subtract(targetAmount, currentAmount)

    fun progress(targetAmount: Long, currentAmount: Long): Float {
        if (targetAmount <= 0 || currentAmount <= 0) return 0f
        if (currentAmount >= targetAmount) return 1f
        // Only the bounded display fraction is converted to a Compose Float.
        return currentAmount.toBigDecimal().divide(targetAmount.toBigDecimal(), 6, java.math.RoundingMode.DOWN).toFloat()
    }

    fun signedAmount(type: TransactionType, amount: Long): Long = when (type) {
        TransactionType.DEPOSIT -> amount
        TransactionType.WITHDRAWAL -> Math.negateExact(amount)
    }
}
