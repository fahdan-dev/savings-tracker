package com.savings.tracker.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.savings.tracker.data.db.entity.SavingsGoalEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SavingsGoalDao {
    @Insert
    suspend fun insert(goal: SavingsGoalEntity)

    @Query("SELECT * FROM savings_goals ORDER BY is_archived ASC, updated_at DESC, id")
    fun observeAll(): Flow<List<SavingsGoalEntity>>

    @Query("SELECT * FROM savings_goals WHERE id = :goalId")
    fun observeById(goalId: String): Flow<SavingsGoalEntity?>

    @Query("SELECT * FROM savings_goals WHERE id = :goalId")
    suspend fun getById(goalId: String): SavingsGoalEntity?

    @Query("SELECT * FROM savings_goals ORDER BY is_archived, updated_at DESC, id")
    suspend fun getAll(): List<SavingsGoalEntity>

    @Query(
        """
        UPDATE savings_goals
        SET name = :name,
            target_amount = :targetAmount,
            deadline_epoch_day = :deadlineEpochDay,
            updated_at = :now
        WHERE id = :goalId AND is_archived = 0
        """,
    )
    suspend fun updateDetails(
        goalId: String,
        name: String,
        targetAmount: Long,
        deadlineEpochDay: Long?,
        now: Long,
    ): Int

    @Query(
        """
        UPDATE savings_goals
        SET current_amount = :newBalance, updated_at = :now
        WHERE id = :goalId AND is_archived = 0
        """,
    )
    suspend fun updateBalance(goalId: String, newBalance: Long, now: Long): Int

    @Query("""
        UPDATE savings_goals SET currency = :unit, target_amount = :target, current_amount = :balance
        WHERE id = :id AND currency IS NULL
    """)
    suspend fun assign(id: String, unit: String, target: Long, balance: Long): Int

    @Query("UPDATE savings_goals SET is_archived = :archived, updated_at = :now WHERE id = :goalId")
    suspend fun setArchived(goalId: String, archived: Boolean, now: Long): Int
}
