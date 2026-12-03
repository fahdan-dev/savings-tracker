package com.savings.tracker.domain.model

/** A global history row enriched with its goal name and original entry. */
data class HistoryEntry(
    val transaction: Transaction,
    val goalName: String,
    val original: Transaction?,
)
