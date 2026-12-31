package com.savings.tracker.data.db.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import com.savings.tracker.data.db.entity.LegacyUsd
import com.savings.tracker.data.db.entity.TransactionEntity

data class Entry(@Embedded val row: TransactionEntity, val unitCode: String?, val cents: Long?)
data class Audit(val id: String, val name: String, val currency: String?, val cached: Long, val derived: Long, val invalid: Int)

private const val ENTRIES = """
    SELECT t.*, g.currency AS unitCode, u.cents AS cents FROM transactions t
    JOIN savings_goals g ON g.id=t.goal_id LEFT JOIN legacy_usd u ON u.id=t.id
"""
// Legacy instants group by UTC, including negative timestamps.
private const val ORDER = """
    ORDER BY COALESCE(t.calendar_day, t.occurred_at / 86400000 - (t.occurred_at % 86400000 < 0)) DESC,
    t.created_at DESC, t.id DESC
"""

@Dao
interface TransactionDao {
    @Insert suspend fun insert(transaction: TransactionEntity)
    @Insert suspend fun insertCents(rows: List<LegacyUsd>)

    @Query(ENTRIES + ORDER)
    suspend fun all(): List<Entry>

    @Query(ENTRIES + " WHERE t.goal_id = :goalId " + ORDER)
    suspend fun forGoal(goalId: String): List<Entry>

    @Query(ENTRIES + " WHERE t.id = :transactionId")
    suspend fun getById(transactionId: String): Entry?

    @Query(ENTRIES + " WHERE t.reversal_of_id = :originalId")
    suspend fun findReversal(originalId: String): Entry?

    @Query("""
        SELECT g.id, g.name, g.currency, g.current_amount AS cached,
          COALESCE(SUM(CASE t.type
            WHEN 'DEPOSIT' THEN COALESCE(u.cents,t.amount)
            WHEN 'WITHDRAWAL' THEN -COALESCE(u.cents,t.amount)
          END),0) AS derived,
          MAX(CASE WHEN t.id IS NOT NULL AND (
            t.type NOT IN ('DEPOSIT','WITHDRAWAL') OR typeof(t.amount) != 'integer' OR t.amount <= 0
            OR (g.currency='USD' AND t.calendar_day IS NULL AND (u.cents IS NULL OR u.cents != t.amount*100))
            OR (u.cents IS NOT NULL AND (g.currency IS NOT 'USD' OR t.calendar_day IS NOT NULL))
            OR (t.reversal_of_id IS NOT NULL AND NOT EXISTS (
                SELECT 1 FROM transactions original
                LEFT JOIN legacy_usd mapped ON mapped.id=original.id
                WHERE original.id=t.reversal_of_id AND original.goal_id=t.goal_id
                    AND original.reversal_of_id IS NULL AND original.type!=t.type
                    AND COALESCE(mapped.cents,original.amount)=COALESCE(u.cents,t.amount)
            ))
          ) THEN 1 ELSE 0 END) AS invalid
        FROM savings_goals g
        LEFT JOIN transactions t ON g.id=t.goal_id
        LEFT JOIN legacy_usd u ON u.id=t.id
        GROUP BY g.id
    """)
    suspend fun audit(): List<Audit>
}
