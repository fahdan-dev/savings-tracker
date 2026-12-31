package com.savings.tracker.data

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.savings.tracker.data.db.SavingsDatabase
import com.savings.tracker.data.repository.SavingsRepositoryImpl
import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.domain.result.DomainResult
import com.savings.tracker.domain.result.errorOrNull
import com.savings.tracker.domain.result.valueOrNull
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicInteger
import kotlin.system.measureNanoTime

@RunWith(RobolectricTestRunner::class)
class LedgerIntegrityTest {
    private lateinit var db: SavingsDatabase
    private lateinit var repo: SavingsRepositoryImpl
    private val reads = AtomicInteger()
    @Volatile private var auditSql: String? = null
    private val now = 1_700_000_000_000L
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Before fun setup() {
        db = Room.inMemoryDatabaseBuilder(context, SavingsDatabase::class.java)
            .addCallback(SavingsDatabase.CALLBACK)
            .allowMainThreadQueries()
            .setQueryCallback(object : RoomDatabase.QueryCallback {
                override fun onQuery(sqlQuery: String, bindArgs: List<Any?>) {
                    val sql = sqlQuery.trimStart()
                    if (sql.startsWith("SELECT", true) && ("savings_goals" in sql || "transactions" in sql)) {
                        if (" AS derived" in sql) auditSql = sql
                        reads.incrementAndGet()
                    }
                }
            }, Executor { it.run() })
            .build()
        repo = SavingsRepositoryImpl(db, db.savingsGoalDao(), db.transactionDao()) { 100L }
    }

    @After fun close() = db.close()

    private suspend fun goal(currency: Currency = Currency.IDR) =
        repo.createGoal("Fund", 5000, 100, now, currency).valueOrNull()!!

    @Test fun emptyIdleArchivedDriftAndFailedRead() = runBlocking {
        assertTrue(repo.verifyLedger().isEmpty())
        val g = goal()
        goal()
        assertTrue(repo.verifyLedger().isEmpty())
        db.savingsGoalDao().updateBalance(g.id, 123, now)
        repo.setArchived(g.id, true, now)
        val drift = repo.verifyLedger().single()
        assertEquals(g.id, drift.goalId)
        assertEquals(123L, drift.cachedAmount)
        assertEquals(0L.toBigInteger(), drift.ledgerAmount)
        assertEquals(123L, repo.getGoal(g.id)!!.currentAmount)
        db.openHelper.writableDatabase.execSQL("DROP TABLE legacy_usd")
        val failure = runCatching { repo.verifyLedger() }.exceptionOrNull()
        assertNotNull(failure)
    }

    @Test fun staleDeadlineAndCurrencyAreCheckedInsideTheWrite() = runBlocking {
        val g = goal(Currency.USD)
        val later = SavingsRepositoryImpl(db, db.savingsGoalDao(), db.transactionDao()) { 102L }
        assertTrue(later.updateGoal(g.id, "Renamed", 6000, 100, now, Currency.USD) is DomainResult.Success)
        assertEquals(DomainError.DeadlineInPast, later.updateGoal(g.id, "Bad", 6000, 101, now, Currency.USD).errorOrNull())
        later.updateGoal(g.id, "New", 6000, null, now, Currency.USD)
        assertEquals(DomainError.DeadlineInPast, later.updateGoal(g.id, "Stale", 6000, 100, now, Currency.USD).errorOrNull())
        assertEquals(DomainError.CurrencyMismatch, repo.recordTransaction(g.id, TransactionType.DEPOSIT, 1, null, now, now).errorOrNull())
        assertEquals(DomainError.CurrencyMismatch, repo.updateGoal(g.id, "Wrong", 1, null, now).errorOrNull())
        assertEquals(DomainError.AmountTooLarge, repo.recordTransaction(g.id, TransactionType.DEPOSIT, Currency.USD.maxMinor + 1, null, now, now, Currency.USD).errorOrNull())
        val rows = db.savingsGoalDao().getAll()
        assertEquals(DomainError.TargetTooLarge, repo.createGoal("X", Currency.IDR.maxMinor + 1, null, now).errorOrNull())
        assertEquals(DomainError.NameBlank, repo.createGoal(" ", 1, null, now).errorOrNull())
        assertEquals(DomainError.DeadlineInPast, repo.createGoal("Old", 1, 99, now).errorOrNull())
        assertEquals(rows, db.savingsGoalDao().getAll())
        assertEquals(DomainError.InvalidDate, repo.recordTransaction(g.id, TransactionType.DEPOSIT, 100, null, now, now, Currency.USD, Long.MAX_VALUE).errorOrNull())
        assertTrue(repo.verifyLedger().isEmpty())
    }

    @Test fun rollbackAndCancellationDoNotLeaveEntries() = runBlocking {
        val g = goal()
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_cache BEFORE UPDATE ON savings_goals BEGIN SELECT RAISE(ABORT,'injected'); END",
        )
        assertEquals(DomainError.StorageFailure, repo.recordTransaction(g.id, TransactionType.DEPOSIT, 7, null, now, now).errorOrNull())
        assertTrue(repo.observeTransactions().first().isEmpty())
        db.openHelper.writableDatabase.execSQL("DROP TRIGGER fail_cache")
        try {
            db.withTransaction {
                check(repo.recordTransaction(g.id, TransactionType.DEPOSIT, 7, null, now, now) is DomainResult.Success)
                throw CancellationException("cancel disposable transaction")
            }
        } catch (_: CancellationException) { }
        assertEquals(0L, repo.getGoal(g.id)!!.currentAmount)
        assertTrue(repo.observeTransactions().first().isEmpty())
    }

    @Test fun simultaneousWritesReversalsAndSnapshotChecks() = runBlocking {
        val g = goal()
        val first = repo.recordTransaction(g.id, TransactionType.DEPOSIT, 1000, null, now, now).valueOrNull()!!
        val jobs = List(30) { i ->
            async(Dispatchers.Default) {
                val type = if (i % 2 == 0) TransactionType.DEPOSIT else TransactionType.WITHDRAWAL
                check(repo.recordTransaction(g.id, type, 20, null, now, now) is DomainResult.Success)
                check(repo.verifyLedger().isEmpty())
            }
        }
        jobs.awaitAll()
        val reversals = List(2) { async(Dispatchers.Default) { repo.reverseTransaction(first.id, now, now) } }.awaitAll()
        assertEquals(1, reversals.count { it is DomainResult.Success })
        assertEquals(1, reversals.count { it.errorOrNull() == DomainError.AlreadyReversed })
        val detail = repo.observeDetail(g.id).first()!!
        assertEquals(0L, detail.goal.currentAmount)
        assertEquals(32, detail.transactions.size)
        assertEquals(detail.transactions.map { it.id }.sortedDescending(), detail.transactions.map { it.id })
        for (flag in listOf(true, false)) {
            repo.setArchived(g.id, flag, now)
            assertTrue(repo.verifyLedger().isEmpty())
        }
    }

    @Test fun sqlSumOverflowUsesExactReadInSameSnapshot() = runBlocking {
        val g = goal(Currency.USD)
        val amount = Currency.USD.maxMinor
        val count = Long.MAX_VALUE / amount + 1
        val sql = db.openHelper.writableDatabase
        // Force the aggregate past Long.MAX_VALUE using valid individual amounts.
        sql.execSQL("""
            WITH RECURSIVE seq(n) AS (SELECT 1 UNION ALL SELECT n+1 FROM seq WHERE n < $count)
            INSERT INTO transactions(id,goal_id,type,amount,occurred_at,created_at,calendar_day)
            SELECT CAST(n AS TEXT), ?, 'DEPOSIT', $amount, n, n, 100 FROM seq
        """, arrayOf(g.id))
        val wide = count.toBigInteger() * amount.toBigInteger()
        assertEquals(wide, repo.verifyLedger().single().ledgerAmount)
        sql.execSQL("""
            INSERT INTO transactions(id,goal_id,type,amount,occurred_at,created_at,calendar_day)
            VALUES ('offset',?,'WITHDRAWAL',$amount,$count+1,$count+1,100)
        """, arrayOf(g.id))
        db.savingsGoalDao().updateBalance(g.id, Math.multiplyExact(count - 1, amount), now)
        assertTrue(repo.verifyLedger().isEmpty())
        assertEquals(DomainError.Overflow, repo.recordTransaction(g.id, TransactionType.DEPOSIT, amount, null, now, now, Currency.USD).errorOrNull())
    }

    @Test fun queryBudget() = runBlocking {
        var existing = 0
        for (count in listOf(1, 10, 100, 1000)) {
            db.withTransaction {
                repeat(count - existing) {
                    val g = goal()
                    check(repo.recordTransaction(g.id, TransactionType.DEPOSIT, 10, null, now, now) is DomainResult.Success)
                }
            }
            existing = count
            val sql = db.openHelper.readableDatabase
            suspend fun previous() {
                for (g in db.savingsGoalDao().getAll()) {
                    sql.query("""SELECT COALESCE(SUM(CASE WHEN type = 'DEPOSIT' THEN amount ELSE -amount END), 0)
                        FROM transactions WHERE goal_id = ?""", arrayOf(g.id)).use { c ->
                        check(c.moveToFirst() && c.getLong(0) == g.currentAmount)
                    }
                }
            }
            previous()
            repo.verifyLedger()
            fun median(samples: List<Long>) = samples.sorted()[samples.size / 2]/1_000_000.0
            val before = mutableListOf<Long>()
            val after = mutableListOf<Long>()
            repeat(3) {
                reads.set(0)
                before += measureNanoTime { previous() }
                assertEquals(count + 1, reads.get())
                reads.set(0)
                after += measureNanoTime { check(repo.verifyLedger().isEmpty()) }
                assertEquals(1, reads.get())
            }
            println("LEDGER_BENCH goals=$count oldQueries=" + (count + 1) +
                " newQueries=1 oldMs=" + median(before) + " newMs=" + median(after))
            sql.query("EXPLAIN QUERY PLAN " + checkNotNull(auditSql)).use {
                while (it.moveToNext()) println("LEDGER_PLAN "+it.getString(3))
            }
        }
    }
}
