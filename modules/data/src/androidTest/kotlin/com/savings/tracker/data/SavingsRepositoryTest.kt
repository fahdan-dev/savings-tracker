package com.savings.tracker.data

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.savings.tracker.data.db.SavingsDatabase
import com.savings.tracker.data.db.entity.SavingsGoalEntity
import com.savings.tracker.data.db.entity.TransactionEntity
import com.savings.tracker.data.repository.SavingsRepositoryImpl
import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.domain.result.DomainResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class SavingsRepositoryTest {
    private lateinit var database: SavingsDatabase
    private lateinit var repository: SavingsRepositoryImpl

    private val now = 1_700_000_000_000L

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, SavingsDatabase::class.java)
            .addCallback(SavingsDatabase.CALLBACK)
            .allowMainThreadQueries()
            .build()
        repository = SavingsRepositoryImpl(
            database = database,
            goalDao = database.savingsGoalDao(),
            transactionDao = database.transactionDao(),
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun ledgerAndCachedBalanceStayInSync() = runBlocking {
        val goal = createGoal()

        repository.recordTransaction(goal.id, TransactionType.DEPOSIT, 500_000L, "salary", now, now)
            .successOrFail()
        repository.recordTransaction(goal.id, TransactionType.WITHDRAWAL, 200_000L, null, now, now)
            .successOrFail()

        assertEquals(300_000L, repository.getGoal(goal.id)!!.currentAmount)
        assertTrue(repository.verifyLedger().isEmpty())
        assertEquals(2, repository.observeTransactions(goal.id).first().size)
        assertEquals(0L, archivedIdr())
    }

    @Test
    fun insufficientWithdrawalRollsBackWithoutWriting() = runBlocking {
        val goal = createGoal()
        repository.recordTransaction(goal.id, TransactionType.DEPOSIT, 100_000L, null, now, now)
            .successOrFail()

        val result = repository.recordTransaction(
            goal.id,
            TransactionType.WITHDRAWAL,
            100_001L,
            null,
            now,
            now,
        )

        assertEquals(DomainError.InsufficientBalance, result.failureOrNull())
        assertEquals(100_000L, repository.getGoal(goal.id)!!.currentAmount)
        assertEquals(1, repository.observeTransactions(goal.id).first().size)
    }

    @Test
    fun archivedGoalBlocksWritesAndEdits() = runBlocking {
        val goal = createGoal()
        repository.setArchived(goal.id, true, now).successOrFail()

        assertEquals(
            DomainError.GoalArchived,
            repository.recordTransaction(goal.id, TransactionType.DEPOSIT, 1_000L, null, now, now)
                .failureOrNull(),
        )
        assertEquals(
            DomainError.GoalArchived,
            repository.updateGoal(goal.id, "Renamed", 2_000L, null, now).failureOrNull(),
        )
        assertEquals(0, repository.observeTransactions(goal.id).first().size)
    }

    @Test
    fun reversalAppendsEntryAndRestoresBalance() = runBlocking {
        val goal = createGoal()
        val original = repository.recordTransaction(
            goal.id,
            TransactionType.DEPOSIT,
            500_000L,
            null,
            now,
            now,
        ).successOrFail()

        val reversal = repository.reverseTransaction(original.id, now, now).successOrFail()

        assertEquals(TransactionType.WITHDRAWAL, reversal.type)
        assertEquals(original.id, reversal.reversalOfId)
        assertEquals(0L, repository.getGoal(goal.id)!!.currentAmount)
        assertEquals(2, repository.observeTransactions(goal.id).first().size)
        assertNotNull(repository.findReversal(original.id))
        assertTrue(repository.verifyLedger().isEmpty())
    }

    @Test
    fun doubleReversalAndReversingAReversalAreRejected() = runBlocking {
        val goal = createGoal()
        val original = repository.recordTransaction(
            goal.id,
            TransactionType.DEPOSIT,
            500_000L,
            null,
            now,
            now,
        ).successOrFail()
        val reversal = repository.reverseTransaction(original.id, now, now).successOrFail()

        assertEquals(
            DomainError.AlreadyReversed,
            repository.reverseTransaction(original.id, now, now).failureOrNull(),
        )
        assertEquals(
            DomainError.CannotReverseReversal,
            repository.reverseTransaction(reversal.id, now, now).failureOrNull(),
        )
    }

    @Test
    fun uniqueIndexPreventsTwoReversalsOfTheSameEntry() = runBlocking {
        val goal = createGoal()
        val original = repository.recordTransaction(
            goal.id,
            TransactionType.DEPOSIT,
            500_000L,
            null,
            now,
            now,
        ).successOrFail()

        val first = reversalEntity(original.id, goal.id)
        val second = reversalEntity(original.id, goal.id)
        database.transactionDao().insert(first)

        try {
            database.transactionDao().insert(second)
            fail("second reversal should violate the unique index")
        } catch (_: SQLiteException) {
            // expected
        }
    }

    @Test
    fun foreignKeysAreEnforced() = runBlocking {
        val orphan = TransactionEntity(
            id = UUID.randomUUID().toString(),
            goalId = "missing-goal",
            type = "DEPOSIT",
            amount = 1_000L,
            note = null,
            occurredAt = now,
            createdAt = now,
            reversalOfId = null,
        )

        try {
            database.transactionDao().insert(orphan)
            fail("orphan transaction should violate the foreign key")
        } catch (_: SQLiteException) {
            // expected
        }
    }

    @Test
    fun sqlBackstopRejectsInvalidGoalAmounts() = runBlocking {
        val invalid = SavingsGoalEntity(
            id = UUID.randomUUID().toString(),
            name = "Invalid",
            targetAmount = 0L,
            currentAmount = 0L,
            deadlineEpochDay = null,
            isArchived = false,
            createdAt = now,
            updatedAt = now,
        )

        try {
            database.savingsGoalDao().insert(invalid)
            fail("target amount 0 should be rejected by the SQL backstop")
        } catch (_: SQLiteException) {
            // expected
        }
    }

    @Test
    fun sqlBackstopRejectsInvalidTransactionAmount() = runBlocking {
        val goal = createGoal()
        val invalid = TransactionEntity(
            id = UUID.randomUUID().toString(),
            goalId = goal.id,
            type = "DEPOSIT",
            amount = 0L,
            note = null,
            occurredAt = now,
            createdAt = now,
            reversalOfId = null,
        )

        try {
            database.transactionDao().insert(invalid)
            fail("amount 0 should be rejected by the SQL backstop")
        } catch (_: SQLiteException) {
            // expected
        }
    }

    @Test
    fun ledgerRowsCannotBeUpdatedOrDeleted() = runBlocking {
        val goal = createGoal()
        val transaction = repository.recordTransaction(
            goal.id,
            TransactionType.DEPOSIT,
            500_000L,
            null,
            now,
            now,
        ).successOrFail()

        val writable = database.openHelper.writableDatabase

        try {
            writable.execSQL(
                "UPDATE transactions SET amount = 1 WHERE id = ?",
                arrayOf<Any>(transaction.id),
            )
            fail("ledger rows must not be updatable")
        } catch (_: SQLiteException) {
            // expected
        }

        try {
            writable.execSQL(
                "DELETE FROM transactions WHERE id = ?",
                arrayOf<Any>(transaction.id),
            )
            fail("ledger rows must not be deletable")
        } catch (_: SQLiteException) {
            // expected
        }

        assertEquals(500_000L, repository.getTransaction(transaction.id)!!.amount)
        assertEquals(1, repository.observeTransactions(goal.id).first().size)
        assertTrue(repository.verifyLedger().isEmpty())
    }

    @Test
    fun mixedSequenceKeepsLedgerConsistent() = runBlocking {
        val first = createGoal(name = "First", target = 10_000_000L)
        val second = createGoal(name = "Second", target = 5_000_000L)

        repository.recordTransaction(first.id, TransactionType.DEPOSIT, 1_000_000L, null, now, now)
            .successOrFail()
        repository.recordTransaction(second.id, TransactionType.DEPOSIT, 750_000L, null, now, now)
            .successOrFail()
        val withdrawal = repository.recordTransaction(
            first.id,
            TransactionType.WITHDRAWAL,
            250_000L,
            null,
            now,
            now,
        ).successOrFail()
        repository.reverseTransaction(withdrawal.id, now, now).successOrFail()
        repository.setArchived(second.id, true, now).successOrFail()

        assertEquals(1_000_000L, repository.getGoal(first.id)!!.currentAmount)
        assertEquals(750_000L, repository.getGoal(second.id)!!.currentAmount)
        assertTrue(repository.verifyLedger().isEmpty())
        assertEquals(750_000L, archivedIdr())
        assertNotNull(repository.findReversal(withdrawal.id))
    }

    private suspend fun archivedIdr() = com.savings.tracker.domain.model.DashboardData
        .from(repository.observeGoals().first()).archivedFunds[com.savings.tracker.domain.model.Currency.IDR]
        ?.longValueExact() ?: 0L

    private suspend fun createGoal(
        name: String = "Vacation",
        target: Long = 10_000_000L,
    ): SavingsGoal = repository.createGoal(name, target, null, now).successOrFail()

    private fun reversalEntity(originalId: String, goalId: String) = TransactionEntity(
        id = UUID.randomUUID().toString(),
        goalId = goalId,
        type = "WITHDRAWAL",
        amount = 500_000L,
        note = null,
        occurredAt = now,
        createdAt = now,
        reversalOfId = originalId,
    )
}

private fun <T> DomainResult<T>.successOrFail(): T {
    if (this is DomainResult.Failure) error("expected success but was ${error}")
    return (this as DomainResult.Success).value
}

private fun <T> DomainResult<T>.failureOrNull(): DomainError? =
    (this as? DomainResult.Failure)?.error
