package com.savings.tracker.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "savings_goals",
    indices = [
        Index(value = ["is_archived"]),
        Index(value = ["updated_at"]),
    ],
)
data class SavingsGoalEntity(
    @PrimaryKey
    val id: String,
    val name: String,
    @ColumnInfo(name = "target_amount")
    val targetAmount: Long,
    /** Cached, ledger-derived balance. Never an independent truth. */
    @ColumnInfo(name = "current_amount")
    val currentAmount: Long,
    @ColumnInfo(name = "deadline_epoch_day")
    val deadlineEpochDay: Long?,
    @ColumnInfo(name = "is_archived")
    val isArchived: Boolean,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    val currency: String? = "IDR",
)
