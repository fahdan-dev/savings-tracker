package com.savings.tracker.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = SavingsGoalEntity::class,
            parentColumns = ["id"],
            childColumns = ["goal_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = TransactionEntity::class,
            parentColumns = ["id"],
            childColumns = ["reversal_of_id"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["goal_id"]),
        Index(value = ["goal_id", "occurred_at"]),
        Index(value = ["occurred_at"]),
        Index(value = ["reversal_of_id"], unique = true),
    ],
)
data class TransactionEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "goal_id")
    val goalId: String,
    /** Stored as TEXT: DEPOSIT or WITHDRAWAL, backed by a SQL CHECK trigger. */
    val type: String,
    val amount: Long,
    val note: String?,
    @ColumnInfo(name = "occurred_at")
    val occurredAt: Long,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "reversal_of_id")
    val reversalOfId: String?,
    @ColumnInfo(name = "calendar_day")
    val calendarDay: Long? = Math.floorDiv(occurredAt, 86_400_000L),
)
