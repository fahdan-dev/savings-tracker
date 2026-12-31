package com.savings.tracker.domain.model

enum class TransactionType {
    DEPOSIT,
    WITHDRAWAL,
}

/**
 * One immutable ledger entry. Transactions are never edited or deleted.
 * A reversal is a new entry with [reversalOfId] pointing at the original.
 */
data class Transaction(
    val id: String,
    val goalId: String,
    val type: TransactionType,
    val amount: Long,
    val note: String?,
    val occurredAt: Long,
    val createdAt: Long,
    val reversalOfId: String? = null,
    val currency: Currency? = Currency.IDR,
    val calendarDay: Long? = null,

) {
    // Legacy instants have no recorded zone. Label their UTC grouping explicitly.
    val displayDay: Long get() = calendarDay ?: Math.floorDiv(occurredAt, 86_400_000L)
    val isReversal: Boolean
        get() = reversalOfId != null
}
