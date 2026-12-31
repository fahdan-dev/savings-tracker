package com.savings.tracker.data

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.savings.tracker.data.db.SavingsDatabase
import com.savings.tracker.data.repository.SavingsRepositoryImpl
import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.domain.result.DomainResult
import com.savings.tracker.domain.result.errorOrNull
import com.savings.tracker.domain.result.valueOrNull
import com.savings.tracker.domain.usecase.ObserveDashboardUseCase
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random
import kotlin.system.measureTimeMillis

/** The shared device run stays small. Only the host entry point runs the larger grid. */
@RunWith(AndroidJUnit4::class)
class FinancialStabilityTest {
    @Test fun boundedMixedWrites() = runBlocking { exerciseLedger(10, 41) }

    @Test fun serializeArchiveEditAndReversalRaces() = runBlocking {
        withTestLedger { db, repo ->
            val g = repo.createGoal("Race", 999, null, 1).valueOrNull()!!
            suspend fun add(n: Long) = repo.recordTransaction(g.id, TransactionType.DEPOSIT, n, null, 3, 3)
            val prior = add(24).valueOrNull()!!
            val reversals = List(8) { async(Dispatchers.Default) { repo.reverseTransaction(prior.id, 4, 4) } }.awaitAll()
            assertEquals(1, reversals.count { it is DomainResult.Success })
            assertEquals(7, reversals.count { it.errorOrNull() == DomainError.AlreadyReversed })

            val write = async(Dispatchers.Default) { add(35) }
            val archive = async(Dispatchers.Default) { repo.setArchived(g.id, true, 5) }
            val result = write.await()
            check(result is DomainResult.Success || result.errorOrNull() == DomainError.GoalArchived)
            check(archive.await() is DomainResult.Success)
            assertEquals(DomainError.GoalArchived, add(42).errorOrNull())
            assertEquals(DomainError.GoalArchived, repo.updateGoal(g.id, "No", 100, null, 6).errorOrNull())
            check(repo.setArchived(g.id, false, 7) is DomainResult.Success)
            val record = async(Dispatchers.Default) { add(40) }
            val edits = (1..6).map { i ->
                async(Dispatchers.Default) { repo.updateGoal(g.id, "Edit$i", 100L + i, null, 8) }
            }
            check(edits.awaitAll().all { it is DomainResult.Success })
            check(record.await() is DomainResult.Success)
            val end = repo.getGoal(g.id)!!
            assertEquals("Edit" + (end.targetAmount - 100), end.name)
            assertEquals(if (result is DomainResult.Success) 75L else 40L, end.currentAmount)
            assertHealthy(db, repo)
        }
    }

    @Test fun cancelBetweenInsertionAndCommitThenReopen() = runBlocking {
        withTestLedger { db, repo ->
            val g = repo.createGoal("Before", 400, null, 1).valueOrNull()!!
            val original = repo.recordTransaction(g.id, TransactionType.DEPOSIT, 90, null, 2, 2).valueOrNull()!!
            val checkpoint = CompletableDeferred<Unit>()
            val pending = launch(Dispatchers.IO) {
                db.withTransaction {
                    check(repo.createGoal("Transient", 100, null, 3) is DomainResult.Success)
                    check(repo.updateGoal(g.id, "Updated", 300, null, 4) is DomainResult.Success)
                    check(repo.reverseTransaction(original.id, 5, 5) is DomainResult.Success)
                    check(repo.setArchived(g.id, true, 6) is DomainResult.Success)
                    checkpoint.complete(Unit)
                    awaitCancellation()
                }
            }
            checkpoint.await()
            pending.cancelAndJoin()
            assertTrue(pending.isCancelled)
            val retained = repo.observeGoals().first().single()
            assertEquals("Before", retained.name)
            assertFalse(retained.isArchived)
            assertEquals(90L, retained.currentAmount)
            assertNull(repo.findReversal(original.id))
            check(repo.setArchived(g.id, true, 7) is DomainResult.Success)
            runCatching {
                db.withTransaction {
                    check(repo.setArchived(g.id, false, 8) is DomainResult.Success)
                    check(repo.recordTransaction(g.id, TransactionType.WITHDRAWAL, 10, null, 9, 9) is DomainResult.Success)
                    error("precommit")
                }
            }.onSuccess { fail("missing fault") }.onFailure { assertEquals("precommit", it.message) }
            assertTrue(repo.getGoal(g.id)!!.isArchived)
            assertEquals(original.id, repo.observeTransactions().first().single().id)
            assertHealthy(db, repo)
        }
    }

    @Test fun abortAtInsertionAndCacheBoundaries() = runBlocking {
        withTestLedger { db, repo ->
            val g = repo.createGoal("Trigger", 400, null, 1).valueOrNull()!!
            val sql = db.openHelper.writableDatabase
            for (event in listOf("BEFORE INSERT ON transactions", "AFTER INSERT ON transactions",
                    "BEFORE UPDATE OF current_amount ON savings_goals", "AFTER UPDATE OF current_amount ON savings_goals")) {
                sql.execSQL("CREATE TRIGGER probe $event BEGIN SELECT RAISE(ABORT,'injected'); END")
                assertEquals(DomainError.StorageFailure, repo.recordTransaction(
                    g.id, TransactionType.DEPOSIT, 1, null, 2, 2,
                ).errorOrNull())
                sql.execSQL("DROP TRIGGER probe")
                assertTrue(repo.observeTransactions().first().isEmpty())
                assertEquals(0L, repo.getGoal(g.id)!!.currentAmount)
                assertHealthy(db, repo)
            }
        }
    }
}

private suspend fun assertHealthy(db: SavingsDatabase, repo: SavingsRepositoryImpl) {
    assertTrue(repo.verifyLedger().isEmpty())
    val sql = db.openHelper.readableDatabase
    sql.query("PRAGMA foreign_key_check").use { check(!it.moveToFirst()) }
    sql.query("PRAGMA integrity_check").use { check(it.moveToFirst() && it.getString(0) == "ok") }
}

private suspend fun withTestLedger(action: suspend (SavingsDatabase, SavingsRepositoryImpl) -> Unit) {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val name = "stability-" + UUID.randomUUID()
    fun open() = Room.databaseBuilder(context, SavingsDatabase::class.java, name)
        .addCallback(SavingsDatabase.CALLBACK).build()
    fun repository(db: SavingsDatabase) = SavingsRepositoryImpl(db, db.savingsGoalDao(), db.transactionDao()) { 100 }
    suspend fun <T> session(block: suspend (SavingsDatabase) -> T): T {
        val db = open()
        return try { block(db) } finally { db.close() }
    }
    try {
        withTimeout(120_000) {
            val prior = session { db ->
                val repo = repository(db)
                action(db, repo)
                repo.observeHistory().first()
            }
            session { db ->
                val repo = repository(db)
                assertHealthy(db, repo)
                assertEquals(prior, repo.observeHistory().first())
            }
        }
    } finally {
        context.deleteDatabase(name)
    }
}

internal suspend fun exerciseLedger(count: Int, seed: Int) = withTestLedger { db, repo ->
    val random = Random(seed)
    val goals = Currency.entries.map { repo.createGoal(it.name, 50000, null, 1, it).valueOrNull()!! }
    val inputs = List(count) { i ->
        val unit = if (i % 4 == 0) 1 else 0
        val delta = when {
            i % 17 == 0 -> -9999999L
            i % 3 == 0 -> -random.nextLong(1, 20)
            else -> random.nextLong(20, 100)
        }
        unit to delta
    }
    val history = AtomicInteger()
    val dashboard = AtomicInteger()
    val expected = longArrayOf(0, 0)
    val accepted = mutableSetOf<String>()
    var rejected = 0
    var cancelled = 0
    val duration = measureTimeMillis {
        coroutineScope {
            val chartsReady = CompletableDeferred<Unit>()
            val historyReady = CompletableDeferred<Unit>()
            val chartsChanged = CompletableDeferred<Unit>()
            val historyChanged = CompletableDeferred<Unit>()
            val charts = launch {
                ObserveDashboardUseCase(repo)().collect { snap ->
                    snap.activeGoals.forEach { g ->
                        check(g.currentAmount >= 0 && snap.totalSavings[g.currency] == g.currentAmount.toBigInteger())
                    }
                    dashboard.incrementAndGet()
                    chartsReady.complete(Unit)
                    if (snap.activeGoals.any { it.currentAmount > 0 }) chartsChanged.complete(Unit)
                }
            }
            val events = launch {
                repo.observeHistory().collect { snap ->
                    for (g in snap.goals) {
                        val sum = snap.transactions.filter { it.goalId == g.id }.sumOf {
                            check(it.currency == g.currency)
                            if (it.type == TransactionType.DEPOSIT) it.amount else -it.amount
                        }
                        check(sum == g.currentAmount)
                    }
                    history.incrementAndGet()
                    historyReady.complete(Unit)
                    if (snap.transactions.isNotEmpty()) historyChanged.complete(Unit)
                }
            }
            try {
                chartsReady.await()
                historyReady.await()
                inputs.indices.chunked(20).forEach { chunk ->
                    val jobs = chunk.map { i ->
                        async(Dispatchers.Default) {
                            val (index, delta) = inputs[i]
                            val goal = goals[index]
                            val type = if (delta > 0) TransactionType.DEPOSIT else TransactionType.WITHDRAWAL
                            suspend fun record() = repo.recordTransaction(
                                goal.id, type, kotlin.math.abs(delta), "entry$i", 2, 2, goal.currency!!, 100,
                            )
                            if (i % 47 == 1 && delta > 0) {
                                db.withTransaction {
                                    check(record() is DomainResult.Success)
                                    throw CancellationException("discard")
                                }
                            }
                            record()
                        }
                    }
                    assertTrue(repo.verifyLedger().isEmpty())
                    jobs.forEachIndexed { offset, job ->
                        val (index, delta) = inputs[chunk[offset]]
                        val result = try { job.await() } catch (e: CancellationException) {
                            currentCoroutineContext().ensureActive()
                            check(e.message == "discard")
                            cancelled++
                            return@forEachIndexed
                        }
                        when (result) {
                            is DomainResult.Success -> {
                                check(accepted.add(result.value.id))
                                expected[index] += delta
                            }
                            is DomainResult.Failure -> {
                                check(delta < 0 && result.error == DomainError.InsufficientBalance)
                                rejected++
                            }
                        }
                    }
                }
                chartsChanged.await()
                historyChanged.await()
            } finally {
                charts.cancelAndJoin()
                events.cancelAndJoin()
            }
        }
    }
    val actual = goals.map { repo.getGoal(it.id)!!.currentAmount }
    assertEquals(count, accepted.size + rejected + cancelled)
    assertTrue(rejected > 0 && dashboard.get() >= 2 && history.get() >= 2)
    assertEquals(expected.toList(), actual)
    assertEquals(accepted, repo.observeTransactions().first().map { it.id }.toSet())
    assertHealthy(db, repo)
    println("WORKLOAD $seed,$count," + accepted.size + ",$rejected,$cancelled," +
        expected.joinToString(",") + "," + actual.joinToString(",") + ",$duration,ok")
}
