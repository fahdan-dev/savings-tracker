package com.savings.tracker.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.savings.tracker.data.db.entity.TransactionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Insert
    suspend fun insert(transaction: TransactionEntity)

    @Query("SELECT * FROM transactions ORDER BY occurred_at DESC, created_at DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query(
        """
        SELECT * FROM transactions
        WHERE goal_id = :goalId
        ORDER BY occurred_at DESC, created_at DESC
        """,
    )
    fun observeByGoal(goalId: String): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE id = :transactionId")
    suspend fun getById(transactionId: String): TransactionEntity?

    @Query("SELECT * FROM transactions WHERE reversal_of_id = :originalId LIMIT 1")
    suspend fun findReversal(originalId: String): TransactionEntity?

    @Query(
        """
        SELECT COALESCE(SUM(CASE WHEN type = 'DEPOSIT' THEN amount ELSE -amount END), 0)
        FROM transactions
        WHERE goal_id = :goalId
        """,
    )
    suspend fun ledgerBalance(goalId: String): Long
}
