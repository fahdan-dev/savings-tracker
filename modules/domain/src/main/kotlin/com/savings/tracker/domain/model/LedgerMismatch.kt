package com.savings.tracker.domain.model

/** Debug-only result of recomputing a cached balance from the ledger. */
data class LedgerMismatch(
    val goalId: String,
    val goalName: String,
    val cachedAmount: Long,
    val ledgerAmount: java.math.BigInteger,
    val currency: Currency?,
)
