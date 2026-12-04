package com.savings.tracker.data.repository

import androidx.room.withTransaction
import com.savings.tracker.data.db.SavingsDatabase
import com.savings.tracker.data.db.dao.SavingsGoalDao
import com.savings.tracker.data.db.dao.TransactionDao
import com.savings.tracker.data.db.entity.SavingsGoalEntity
import com.savings.tracker.data.db.entity.TransactionEntity
import com.savings.tracker.data.db.toDomain
import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.ledger.LedgerMath
import com.savings.tracker.domain.model.LedgerMismatch
import com.savings.tracker.domain.model.Money
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.domain.model.Transaction
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.domain.repository.SavingsRepository
import com.savings.tracker.domain.result.DomainResult
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Single write-through path. Each mutation either inserts the ledger row and
 * updates the cached balance together, or rolls back completely.
 */
class SavingsRepositoryImpl(
    private val database: SavingsDatabase,
    private val goalDao: SavingsGoalDao,
    private val transactionDao: TransactionDao,
) : SavingsRepository {

    override fun observeGoals(): Flow<List<SavingsGoal>> =
        goalDao.observeAll().map { goals -> goals.map { it.toDomain() } }

    override fun observeGoal(goalId: String): Flow<SavingsGoal?> =
        goalDao.observeById(goalId).map { it?.toDomain() }

    override fun observeTransactions(goalId: String?): Flow<List<Transaction>> {
        val source = if (goalId == null) {
            transactionDao.observeAll()
        } else {
            transactionDao.observeByGoal(goalId)
        }
        return source.map { transactions -> transactions.map { it.toDomain() } }
    }

    // Summed in Kotlin so an extreme aggregate saturates instead of making
    // SQLite's SUM() raise an integer-overflow error.
    override fun observeArchivedFunds(): Flow<Long> =
        goalDao.observeAll().map { goals ->
            Money.sumSaturating(goals.filter { it.isArchived }.map { it.currentAmount })
        }

    override suspend fun getGoal(goalId: String): SavingsGoal? =
        goalDao.getById(goalId)?.toDomain()

    override suspend fun getTransaction(transactionId: String): Transaction? =
        transactionDao.getById(transactionId)?.toDomain()

    override suspend fun findReversal(originalTransactionId: String): Transaction? =
        transactionDao.findReversal(originalTransactionId)?.toDomain()

    override suspend fun createGoal(
        name: String,
        targetAmount: Long,
        deadlineEpochDay: Long?,
        now: Long,
    ): DomainResult<SavingsGoal> = catching {
        val entity = SavingsGoalEntity(
            id = UUID.randomUUID().toString(),
            name = name,
            targetAmount = targetAmount,
            currentAmount = 0L,
            deadlineEpochDay = deadlineEpochDay,
            isArchived = false,
            createdAt = now,
            updatedAt = now,
        )
        database.withTransaction {
            goalDao.insert(entity)
        }
        DomainResult.Success(entity.toDomain())
    }

    override suspend fun updateGoal(
        goalId: String,
        name: String,
        targetAmount: Long,
        deadlineEpochDay: Long?,
        now: Long,
    ): DomainResult<SavingsGoal> = catching {
        database.withTransaction {
            val existing = goalDao.getById(goalId)
                ?: return@withTransaction DomainResult.Failure(DomainError.GoalNotFound)
            if (existing.isArchived) {
                return@withTransaction DomainResult.Failure(DomainError.GoalArchived)
            }

            val rows = goalDao.updateDetails(
                goalId = goalId,
                name = name,
                targetAmount = targetAmount,
                deadlineEpochDay = deadlineEpochDay,
                now = now,
            )
            check(rows == 1) { "goal update affected $rows rows" }

            val updated = goalDao.getById(goalId)
                ?: error("goal disappeared after update")
            DomainResult.Success(updated.toDomain())
        }
    }

    override suspend fun recordTransaction(
        goalId: String,
        type: TransactionType,
        amount: Long,
        note: String?,
        occurredAt: Long,
        now: Long,
    ): DomainResult<Transaction> = catching {
        database.withTransaction {
            val goal = goalDao.getById(goalId)
                ?: return@withTransaction DomainResult.Failure(DomainError.GoalNotFound)
            if (goal.isArchived) {
                return@withTransaction DomainResult.Failure(DomainError.GoalArchived)
            }

            val newBalance = try {
                LedgerMath.applyToBalance(goal.currentAmount, type, amount)
            } catch (_: ArithmeticException) {
                return@withTransaction DomainResult.Failure(DomainError.Overflow)
            }
            if (newBalance < 0L) {
                return@withTransaction DomainResult.Failure(DomainError.InsufficientBalance)
            }

            val entity = TransactionEntity(
                id = UUID.randomUUID().toString(),
                goalId = goalId,
                type = type.name,
                amount = amount,
                note = note,
                occurredAt = occurredAt,
                createdAt = now,
                reversalOfId = null,
            )
            transactionDao.insert(entity)

            val rows = goalDao.updateBalance(goalId, newBalance, now)
            check(rows == 1) { "balance update affected $rows rows" }

            DomainResult.Success(entity.toDomain())
        }
    }

    override suspend fun reverseTransaction(
        originalTransactionId: String,
        occurredAt: Long,
        now: Long,
    ): DomainResult<Transaction> = catching {
        database.withTransaction {
            val original = transactionDao.getById(originalTransactionId)
                ?: return@withTransaction DomainResult.Failure(DomainError.TransactionNotFound)
            if (original.reversalOfId != null) {
                return@withTransaction DomainResult.Failure(DomainError.CannotReverseReversal)
            }
            val goal = goalDao.getById(original.goalId)
                ?: return@withTransaction DomainResult.Failure(DomainError.GoalNotFound)
            if (goal.isArchived) {
                return@withTransaction DomainResult.Failure(DomainError.GoalArchived)
            }
            if (transactionDao.findReversal(original.id) != null) {
                return@withTransaction DomainResult.Failure(DomainError.AlreadyReversed)
            }

            val reversalType = LedgerMath.reversalType(TransactionType.valueOf(original.type))
            val newBalance = try {
                LedgerMath.applyToBalance(goal.currentAmount, reversalType, original.amount)
            } catch (_: ArithmeticException) {
                return@withTransaction DomainResult.Failure(DomainError.Overflow)
            }
            if (newBalance < 0L) {
                return@withTransaction DomainResult.Failure(DomainError.InsufficientBalance)
            }

            val reversal = TransactionEntity(
                id = UUID.randomUUID().toString(),
                goalId = original.goalId,
                type = reversalType.name,
                amount = original.amount,
                note = null,
                occurredAt = occurredAt,
                createdAt = now,
                reversalOfId = original.id,
            )
            transactionDao.insert(reversal)

            val rows = goalDao.updateBalance(original.goalId, newBalance, now)
            check(rows == 1) { "balance update affected $rows rows" }

            DomainResult.Success(reversal.toDomain())
        }
    }

    override suspend fun setArchived(
        goalId: String,
        archived: Boolean,
        now: Long,
    ): DomainResult<Unit> = catching {
        val rows = goalDao.setArchived(goalId, archived, now)
        if (rows == 1) {
            DomainResult.Success(Unit)
        } else {
            DomainResult.Failure(DomainError.GoalNotFound)
        }
    }

    override suspend fun verifyLedger(): List<LedgerMismatch> = goalDao.getAll().mapNotNull { goal ->
        val ledgerAmount = transactionDao.ledgerBalance(goal.id)
        if (ledgerAmount == goal.currentAmount) {
            null
        } else {
            LedgerMismatch(
                goalId = goal.id,
                goalName = goal.name,
                cachedAmount = goal.currentAmount,
                ledgerAmount = ledgerAmount,
            )
        }
    }

    private suspend fun <T> catching(block: suspend () -> DomainResult<T>): DomainResult<T> = try {
        block()
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (_: ArithmeticException) {
        DomainResult.Failure(DomainError.Overflow)
    } catch (_: Exception) {
        DomainResult.Failure(DomainError.StorageFailure)
    }
}
