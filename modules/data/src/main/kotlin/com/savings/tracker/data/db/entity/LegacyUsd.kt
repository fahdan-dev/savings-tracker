package com.savings.tracker.data.db.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/** Confirmed cents for v1 USD entries. The original ledger rows stay immutable. */
@Entity(
    tableName = "legacy_usd",
    foreignKeys = [ForeignKey(
        entity = TransactionEntity::class,
        parentColumns = ["id"], childColumns = ["id"],
        onDelete = ForeignKey.RESTRICT,
    )],
)
data class LegacyUsd(@PrimaryKey val id: String, val cents: Long)
