package com.savings.tracker.data.repository

import android.database.sqlite.SQLiteException
import androidx.room.withTransaction
import com.savings.tracker.data.db.SavingsDatabase
import com.savings.tracker.data.db.dao.Entry
import com.savings.tracker.data.db.dao.SavingsGoalDao
import com.savings.tracker.data.db.dao.TransactionDao
import com.savings.tracker.data.db.entity.LegacyUsd
import com.savings.tracker.data.db.entity.SavingsGoalEntity
import com.savings.tracker.data.db.entity.TransactionEntity
import com.savings.tracker.data.db.toDomain
import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.ledger.LedgerMath
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.GoalDetail
import com.savings.tracker.domain.model.HistorySnapshot
import com.savings.tracker.domain.model.LedgerMismatch
import com.savings.tracker.domain.model.Money
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.domain.model.Transaction
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.domain.repository.SavingsRepository
import com.savings.tracker.domain.result.DomainResult
import com.savings.tracker.domain.validation.GoalValidator
import com.savings.tracker.domain.validation.TransactionValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.math.BigInteger
import java.util.UUID

/**
 * Single write-through path. Each mutation either inserts the ledger row and
 * updates the cached balance together, or rolls back completely.
 */
class SavingsRepositoryImpl(
    private val database: SavingsDatabase,
    private val goalDao: SavingsGoalDao,
    private val transactionDao: TransactionDao,
    private val today: () -> Long = { java.time.LocalDate.now().toEpochDay() },
) : SavingsRepository {

    override fun observeGoals(): Flow<List<SavingsGoal>> =
        goalDao.observeAll().map { goals -> goals.map { it.toDomain() } }

    override fun observeGoal(goalId: String): Flow<SavingsGoal?> =
        goalDao.observeById(goalId).map { it?.toDomain() }

    private fun <T> snapshots(read: suspend () -> T): Flow<T> =
        database.invalidationTracker.createFlow("savings_goals", "transactions", "legacy_usd")
            .map { database.withTransaction { read() } }

    override fun observeTransactions(goalId: String?) = snapshots {
        (if (goalId == null) transactionDao.all() else transactionDao.forGoal(goalId)).map(Entry::toDomain)
    }

    override fun observeDetail(goalId: String) = snapshots {
        goalDao.getById(goalId)?.let {
            GoalDetail(it.toDomain(), transactionDao.forGoal(goalId).map(Entry::toDomain))
        }
    }

    override fun observeHistory() = snapshots {
        HistorySnapshot(goalDao.getAll().map { it.toDomain() }, transactionDao.all().map(Entry::toDomain))
    }

    // The original ledger remains append-only, even when a whole-dollar v1 goal is confirmed.
    override suspend fun confirmCurrency(goalId: String, currency: Currency): DomainResult<Unit> = catching {
        database.withTransaction {
            val old = goalDao.getById(goalId)
                ?: return@withTransaction DomainResult.Failure(DomainError.GoalNotFound)
            if (old.currency != null) return@withTransaction DomainResult.Failure(DomainError.CurrencyMismatch)
            val entries = transactionDao.forGoal(goalId)
            if (old.currentAmount < 0 || old.targetAmount !in 1..Money.MAX_AMOUNT ||
                entries.any { it.row.amount !in 1..Money.MAX_AMOUNT || it.row.calendarDay != null } ||
                !validReversals(entries) || exactTotal(entries) != old.currentAmount.toBigInteger()
            ) return@withTransaction DomainResult.Failure(DomainError.LedgerDrift)

            val target = Money.fromWhole(old.targetAmount, currency)
            val balance = Money.fromWhole(old.currentAmount, currency)
            check(goalDao.assign(goalId, currency.name, target.minor, balance.minor) == 1)
            if (currency == Currency.USD) {
                transactionDao.insertCents(entries.map {
                    LegacyUsd(it.row.id, Money.fromWhole(it.row.amount, currency).minor)
                })
            }
            check(exactTotal(transactionDao.forGoal(goalId)) == balance.minor.toBigInteger())
            DomainResult.Success(Unit)
        }
    }

    // A v1 foreign key only proves that the referenced entry exists. A
    // matching net balance alone cannot prove that it really was reversed.
    private suspend fun validReversals(rows: List<Entry>): Boolean {
        if (rows.none { it.row.reversalOfId != null }) return true
        val byId = rows.associateBy { it.row.id }
        return rows.all { entry ->
            currentCoroutineContext().ensureActive()
            val id = entry.row.reversalOfId ?: return@all true
            val original = byId[id] ?: return@all false
            original.row.reversalOfId == null && original.row.type != entry.row.type &&
                (original.cents ?: original.row.amount) == (entry.cents ?: entry.row.amount)
        }
    }

    private suspend fun exactTotal(rows: List<Entry>): BigInteger = rows.fold(BigInteger.ZERO) { sum, row ->
        currentCoroutineContext().ensureActive()
        val tx = row.toDomain()
        require(tx.amount > 0)
        sum + LedgerMath.signedAmount(tx.type, tx.amount).toBigInteger()
    }

    private fun validateGoal(
        name: String, target: Long, unit: Currency, day: Long?, originalDay: Long? = null,
    ): DomainResult.Failure? {
        val validName = GoalValidator.validateName(name)
        if (validName is DomainResult.Failure) return validName
        val validTarget = GoalValidator.validateTarget(target, unit)
        if (validTarget is DomainResult.Failure) return validTarget
        return GoalValidator.validateDeadline(day, today(), originalDay) as? DomainResult.Failure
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
        currency: Currency,
    ): DomainResult<SavingsGoal> = catching {
        val entity = SavingsGoalEntity(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            targetAmount = targetAmount,
            currentAmount = 0L,
            currency = currency.name,
            deadlineEpochDay = deadlineEpochDay,
            isArchived = false,
            createdAt = now,
            updatedAt = now,
        )
        database.withTransaction {
            validateGoal(name, targetAmount, currency, deadlineEpochDay)?.let { return@withTransaction it }
            goalDao.insert(entity)
            DomainResult.Success(entity.toDomain())
        }
    }

    override suspend fun updateGoal(
        goalId: String,
        name: String,
        targetAmount: Long,
        deadlineEpochDay: Long?,
        now: Long,
        currency: Currency,
    ): DomainResult<SavingsGoal> = catching {
        database.withTransaction {
            val existing = goalDao.getById(goalId)
                ?: return@withTransaction DomainResult.Failure(DomainError.GoalNotFound)
            if (existing.isArchived) {
                return@withTransaction DomainResult.Failure(DomainError.GoalArchived)
            }

            if (existing.currency == null) return@withTransaction DomainResult.Failure(DomainError.CurrencyRequired)
            if (existing.currency != currency.name) return@withTransaction DomainResult.Failure(DomainError.CurrencyMismatch)
            validateGoal(name, targetAmount, currency, deadlineEpochDay, existing.deadlineEpochDay)
                ?.let { return@withTransaction it }

            val rows = goalDao.updateDetails(
                goalId = goalId,
                name = name.trim(),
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
        currency: Currency,
        calendarDay: Long,
    ): DomainResult<Transaction> = catching {
        database.withTransaction {
            val goal = goalDao.getById(goalId)
                ?: return@withTransaction DomainResult.Failure(DomainError.GoalNotFound)
            if (goal.isArchived) {
                return@withTransaction DomainResult.Failure(DomainError.GoalArchived)
            }

            if (goal.currency == null) return@withTransaction DomainResult.Failure(DomainError.CurrencyRequired)
            if (goal.currency != currency.name) return@withTransaction DomainResult.Failure(DomainError.CurrencyMismatch)
            val text = TransactionValidator.validateNote(note)
            if (text is DomainResult.Failure) return@withTransaction text
            append(goal.toDomain(), type, amount, (text as DomainResult.Success).value, occurredAt, now, calendarDay)
        }
    }

    private suspend fun append(
        goal: SavingsGoal,
        type: TransactionType,
        amount: Long,
        note: String?,
        occurredAt: Long,
        now: Long,
        calendarDay: Long,
        reversalOf: String? = null,
    ): DomainResult<Transaction> {
        if (!GoalValidator.validDay(calendarDay)) return DomainResult.Failure(DomainError.InvalidDate)
        val valid = TransactionValidator.validateAgainstBalance(goal.currentAmount, type, amount, goal.currency)
        if (valid is DomainResult.Failure) return valid
        val newBalance = LedgerMath.applyToBalance(goal.currentAmount, type, amount)
        val entity = TransactionEntity(
            UUID.randomUUID().toString(), goal.id, type.name, amount, note, occurredAt, now, reversalOf, calendarDay,
        )
        transactionDao.insert(entity)
        check(goalDao.updateBalance(goal.id, newBalance, now) == 1)
        return DomainResult.Success(entity.toDomain(goal.currency))
    }

    override suspend fun reverseTransaction(
        originalTransactionId: String,
        occurredAt: Long,
        now: Long,
        calendarDay: Long,
    ): DomainResult<Transaction> = catching {
        database.withTransaction {
            val original = transactionDao.getById(originalTransactionId)?.toDomain()
                ?: return@withTransaction DomainResult.Failure(DomainError.TransactionNotFound)
            val goal = goalDao.getById(original.goalId)?.toDomain()
                ?: return@withTransaction DomainResult.Failure(DomainError.GoalNotFound)
            val valid = TransactionValidator.validateReversal(
                goal, original, transactionDao.findReversal(original.id) != null,
            )
            if (valid is DomainResult.Failure) return@withTransaction valid
            append(goal, LedgerMath.reversalType(original.type), original.amount, null, occurredAt, now, calendarDay, original.id)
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

    // Keep a single read snapshot even if Room refills its cursor window or SQLite
    // encounters a temporary integer overflow before offsetting withdrawals.
    override suspend fun verifyLedger(): List<LedgerMismatch> = database.withTransaction {
        val rows = try {
            transactionDao.audit()
        } catch (error: SQLiteException) {
            if (!error.message.orEmpty().contains("integer overflow", ignoreCase = true)) throw error
            return@withTransaction verifyWide()
        }
        rows.mapNotNull { row ->
            currentCoroutineContext().ensureActive()
            check(row.invalid == 0 && row.cached >= 0)
            if (row.cached == row.derived) null else LedgerMismatch(
                row.id, row.name, row.cached, row.derived.toBigInteger(), row.currency?.let(Currency::valueOf),
            )
        }
    }

    private suspend fun verifyWide(): List<LedgerMismatch> {
        val groups = transactionDao.all().groupBy { it.row.goalId }
        return goalDao.getAll().mapNotNull { goal ->
            currentCoroutineContext().ensureActive()
            val entries = groups[goal.id].orEmpty()
            check(validReversals(entries))
            val exact = exactTotal(entries)
            check(goal.currentAmount >= 0)
            if (goal.currentAmount.toBigInteger() == exact) null else LedgerMismatch(
                goal.id, goal.name, goal.currentAmount, exact, goal.currency?.let(Currency::valueOf),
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
