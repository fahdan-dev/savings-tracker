package com.savings.tracker.data

import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import com.savings.tracker.domain.model.DashboardData
import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.savings.tracker.data.db.SavingsDatabase
import com.savings.tracker.data.repository.SavingsRepositoryImpl
import com.savings.tracker.data.settings.SettingsRepositoryImpl
import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.AppLanguage
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.ThemeMode
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.domain.result.DomainResult
import com.savings.tracker.domain.result.errorOrNull
import com.savings.tracker.domain.result.valueOrNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()
    private val name = "disposable-" + UUID.randomUUID() + ".db"
    private var room: SavingsDatabase? = null

    @After fun cleanup() {
        room?.close()
        context.deleteDatabase(name)
    }

    private fun legacy(fill: Boolean = true) {
        val file = "com.savings.tracker.data.db.SavingsDatabase/1.json"
        val model = context.assets.open(file).bufferedReader().use { JSONObject(it.readText()) }
        val entities = model.getJSONObject("database").getJSONArray("entities")
        context.openOrCreateDatabase(name, 0, null).use { db ->
            db.setForeignKeyConstraintsEnabled(true)
            for (i in 0 until entities.length()) {
                val table = entities.getJSONObject(i)
                fun execute(obj: JSONObject) {
                    db.execSQL(obj.getString("createSql").replace("\${TABLE_NAME}", table.getString("tableName")))
                }
                execute(table)
                val indices = table.getJSONArray("indices")
                for (j in 0 until indices.length()) execute(indices.getJSONObject(j))
            }
            if (fill) {
                db.execSQL("INSERT INTO savings_goals VALUES('a','Complete',100,100,1,0,101,102)")
                db.execSQL("INSERT INTO savings_goals VALUES('b','Archive',999999999999,42,NULL,1,201,202)")
                db.execSQL("INSERT INTO savings_goals VALUES('c','Empty',500,0,42,0,301,302)")
                db.execSQL("INSERT INTO transactions VALUES('t1','a','DEPOSIT',100,'first',-1,130,NULL)")
                db.execSQL("INSERT INTO transactions VALUES('t2','a','WITHDRAWAL',25,'second',121,140,NULL)")
                db.execSQL("INSERT INTO transactions VALUES('t3','a','DEPOSIT',25,NULL,122,150,'t2')")
                db.execSQL("INSERT INTO transactions VALUES('t4','b','DEPOSIT',42,'last',201,230,NULL)")
                db.execSQL("CREATE TRIGGER trg_transactions_block_update BEFORE UPDATE ON transactions BEGIN SELECT RAISE(ABORT,'immutable'); END")
            }
            db.version = 1
        }
    }

    private fun originalRows(): List<List<String?>> = context.openOrCreateDatabase(name, 0, null).use { db ->
        listOf(
            "SELECT id,name,target_amount,current_amount,deadline_epoch_day,is_archived,created_at,updated_at FROM savings_goals ORDER BY id",
            "SELECT id,goal_id,type,amount,note,occurred_at,created_at,reversal_of_id FROM transactions ORDER BY id",
        ).flatMap { sql ->
            db.rawQuery(sql, null).use { c ->
                buildList {
                    while (c.moveToNext()) add(List(c.columnCount) { c.getString(it) })
                }
            }
        }
    }

    private fun open(migration: Migration = SavingsDatabase.MIGRATION_1_2): SavingsRepositoryImpl {
        val db = Room.databaseBuilder(context, SavingsDatabase::class.java, name)
            .allowMainThreadQueries().addCallback(SavingsDatabase.CALLBACK)
            .addMigrations(migration).build()
        room = db
        db.openHelper.writableDatabase
        return SavingsRepositoryImpl(db, db.savingsGoalDao(), db.transactionDao())
    }

    @Test fun wholeDollarBalanceOutsideMinorRangeCannotBeAssigned() = runBlocking {
        legacy(false)
        val max = Currency.IDR.maxMinor
        val count = (Long.MAX_VALUE / Currency.USD.maxMinor) + 1
        val balance = Math.multiplyExact(count, max)
        context.openOrCreateDatabase(name, 0, null).use { db ->
            db.execSQL("INSERT INTO savings_goals VALUES('large','Large',1,$balance,NULL,0,1,1)")
            db.execSQL("""
                WITH RECURSIVE seq(n) AS (SELECT 1 UNION ALL SELECT n+1 FROM seq WHERE n < $count)
                INSERT INTO transactions SELECT CAST(n AS TEXT),'large','DEPOSIT',$max,NULL,n,n,NULL FROM seq
            """)
        }
        val repo = open()
        assertTrue(repo.verifyLedger().isEmpty())
        assertEquals(DomainError.Overflow, repo.confirmCurrency("large", Currency.USD).errorOrNull())
        assertNull(repo.getGoal("large")!!.currency)
        assertEquals(balance, repo.getGoal("large")!!.currentAmount)
        val sql = room!!.openHelper.readableDatabase
        sql.query("SELECT COUNT(*) FROM transactions").use {
            assertTrue(it.moveToFirst())
            assertEquals(count, it.getLong(0))
        }
        sql.query("SELECT COUNT(*) FROM legacy_usd").use {
            assertTrue(it.moveToFirst())
            assertEquals(0, it.getInt(0))
        }
        assertTrue(repo.verifyLedger().isEmpty())
    }

    @Test fun matchingNetCannotHideAReversalAcrossGoals() = runBlocking {
        legacy()
        context.openOrCreateDatabase(name, 0, null).use { db ->
            // This satisfies the original FK, unique index, sign and cached balance.
            db.execSQL("INSERT INTO transactions VALUES('bad','a','WITHDRAWAL',42,NULL,250,250,'t4')")
            db.execSQL("UPDATE savings_goals SET current_amount=58 WHERE id='a'")
        }
        val before = originalRows()
        val repo = open()
        assertTrue(runCatching { repo.verifyLedger() }.exceptionOrNull() is IllegalStateException)
        assertEquals(DomainError.LedgerDrift, repo.confirmCurrency("a", Currency.USD).errorOrNull())
        assertNull(repo.getGoal("a")!!.currency)
        assertEquals(before, originalRows())
    }

    @Test fun wholeDollarMatrixSurvivesCancellationRetryAndRepeatedOpening() = runBlocking {
        legacy(false)
        val amounts = listOf(1L, 10L, 100L, 150L, 1000L, Currency.IDR.maxMinor)
        context.openOrCreateDatabase(name, 0, null).use { db ->
            amounts.forEachIndexed { i, n ->
                db.execSQL("INSERT INTO savings_goals VALUES('g$i','Item$i',$n,$n,1,${i % 2},1,2)")
                db.execSQL("INSERT INTO transactions VALUES('t$i','g$i','DEPOSIT',$n,'note',1,2,NULL)")
            }
            db.execSQL("INSERT INTO savings_goals VALUES('empty','Empty',1,0,NULL,0,2,2)")
            db.execSQL("INSERT INTO savings_goals VALUES('idr','Local',2000,10,NULL,0,3,4)")
            db.execSQL("INSERT INTO transactions VALUES('local','idr','DEPOSIT',10,NULL,4,5,NULL)")
        }
        val old = originalRows()
        val preferences = SettingsRepositoryImpl(context)
        preferences.setCurrency(Currency.USD)
        val first = open()
        assertTrue(first.observeGoals().first().all { it.currency == null })
        room!!.close()
        val repo = open()
        assertEquals(old, originalRows())
        try {
            room!!.withTransaction {
                check(repo.confirmCurrency("g0", Currency.USD) is DomainResult.Success)
                throw CancellationException("cancel conversion")
            }
        } catch (e: CancellationException) {
            assertEquals("cancel conversion", e.message)
        }
        assertNull(repo.getGoal("g0")!!.currency)
        assertEquals(1L, repo.getTransaction("t0")!!.amount)
        assertEquals(old, originalRows())
        val contenders = List(2) { async { repo.confirmCurrency("g0", Currency.USD) } }.awaitAll()
        assertEquals(1, contenders.count { it is DomainResult.Success })
        assertEquals(1, contenders.count { it.errorOrNull() == DomainError.CurrencyMismatch })
        for (i in 1..amounts.lastIndex) check(repo.confirmCurrency("g$i", Currency.USD) is DomainResult.Success)
        check(repo.confirmCurrency("empty", Currency.USD) is DomainResult.Success)
        check(repo.confirmCurrency("idr", Currency.IDR) is DomainResult.Success)
        repeat(2) {
            room!!.close()
            val reopened = open()
            assertEquals(100L, reopened.getGoal("empty")!!.targetAmount)
            assertEquals(0L, reopened.getGoal("empty")!!.currentAmount)
            assertEquals(10L, reopened.getTransaction("local")!!.amount)
            amounts.forEachIndexed { i, n ->
                val goal = reopened.getGoal("g$i")!!
                assertEquals(n * 100, goal.currentAmount)
                assertEquals(n * 100, goal.targetAmount)
                assertEquals(n * 100, reopened.getTransaction("t$i")!!.amount)
                assertEquals(i % 2 == 1, goal.isArchived)
                assertEquals(1L, goal.deadlineEpochDay)
                assertEquals(2L, goal.updatedAt)
                assertEquals(DomainError.CurrencyMismatch, reopened.confirmCurrency(goal.id, Currency.USD).errorOrNull())
                assertEquals(DomainError.CurrencyMismatch, reopened.confirmCurrency(goal.id, Currency.IDR).errorOrNull())
            }
            assertTrue(reopened.verifyLedger().isEmpty())
            val totals = DashboardData.from(reopened.observeGoals().first())
            assertEquals(110100.toBigInteger(), totals.totalSavings[Currency.USD])
            assertEquals(10.toBigInteger(), totals.totalSavings[Currency.IDR])
            assertEquals(((Currency.IDR.maxMinor + 160) * 100).toBigInteger(), totals.archivedFunds[Currency.USD])
            assertEquals(old.takeLast(7), originalRows().takeLast(7))
        }
    }

    @Test fun emptyUpgrade() = runBlocking {
        legacy(false)
        val repo = open()
        assertTrue(repo.observeGoals().first().isEmpty())
        assertTrue(repo.verifyLedger().isEmpty())
    }

    @Test fun originalRowsSettingsAndExplicitConfirmations() = runBlocking {
        legacy()
        val old = originalRows()
        val settings = SettingsRepositoryImpl(context)
        settings.setCurrency(Currency.USD)
        settings.setLanguage(AppLanguage.ENGLISH)
        settings.setThemeMode(ThemeMode.DARK)
        val repo = open()
        assertEquals(old, originalRows())
        assertEquals(3, repo.observeGoals().first().size)
        assertTrue(repo.observeGoals().first().all { it.currency == null })
        assertTrue(repo.observeTransactions().first().all { it.calendarDay == null && it.currency == null })
        assertEquals(-1L, repo.getTransaction("t1")!!.displayDay)
        assertTrue(repo.verifyLedger().isEmpty())
        assertEquals(Currency.USD, settings.currency.first())
        assertEquals(AppLanguage.ENGLISH, settings.language.first())
        assertEquals(ThemeMode.DARK, settings.themeMode.first())
        assertEquals(DomainError.CurrencyRequired, repo.recordTransaction("a", TransactionType.DEPOSIT, 1, null, 0, 0).errorOrNull())
        assertEquals(DomainError.CurrencyRequired, repo.reverseTransaction("t1", 0, 0).errorOrNull())
        assertTrue(repo.confirmCurrency("b", Currency.IDR) is DomainResult.Success)
        assertTrue(repo.confirmCurrency("a", Currency.USD) is DomainResult.Success)
        assertEquals(DomainError.CurrencyMismatch, repo.confirmCurrency("a", Currency.IDR).errorOrNull())
        assertTrue(repo.getGoal("b")!!.isArchived)
        assertEquals(42L, repo.getGoal("b")!!.currentAmount)
        assertEquals(10_000L, repo.getGoal("a")!!.targetAmount)
        assertEquals(10_000L, repo.getGoal("a")!!.currentAmount)
        assertEquals(2_500L, repo.findReversal("t2")!!.amount)
        assertEquals("t2", repo.getTransaction("t3")!!.reversalOfId)
        assertEquals(old.drop(3), originalRows().drop(3))
        assertTrue(repo.verifyLedger().isEmpty())
        room!!.close()
        val reopened = open()
        assertTrue(reopened.verifyLedger().isEmpty())
        assertEquals(10000L, reopened.reverseTransaction("t1", 500, 520, 100).valueOrNull()!!.amount)
        assertEquals(0L, reopened.getGoal("a")!!.currentAmount)
        assertTrue(reopened.verifyLedger().isEmpty())
        val sql = room!!.openHelper.readableDatabase
        sql.query("PRAGMA foreign_key_check").use { assertFalse(it.moveToFirst()) }
        sql.query("PRAGMA integrity_check").use { assertTrue(it.moveToFirst()); assertEquals("ok", it.getString(0)) }
    }

    @Test fun failedConversionRollsBackMetadataAndCents() = runBlocking {
        legacy()
        val old = originalRows()
        val repo = open()
        val sql = room!!.openHelper.writableDatabase
        sql.execSQL("CREATE TRIGGER fail_insert BEFORE INSERT ON legacy_usd WHEN NEW.id='t2' BEGIN SELECT RAISE(ABORT,'test'); END")
        assertEquals(DomainError.StorageFailure, repo.confirmCurrency("a", Currency.USD).errorOrNull())
        assertNull(repo.getGoal("a")!!.currency)
        assertEquals(old, originalRows())
        sql.query("SELECT count(*) FROM legacy_usd").use { assertTrue(it.moveToFirst()); assertEquals(0, it.getInt(0)) }
    }

    @Test fun mismatchedCacheIsPreservedAndCannotBeConverted() = runBlocking {
        legacy()
        context.openOrCreateDatabase(name, 0, null).use { it.execSQL("UPDATE savings_goals SET current_amount=1 WHERE id='a'") }
        val before = originalRows()
        val repo = open()
        assertEquals(DomainError.LedgerDrift, repo.confirmCurrency("a", Currency.USD).errorOrNull())
        assertEquals("a", repo.verifyLedger().single().goalId)
        assertEquals(before, originalRows())
    }

    @Test fun failedSchemaUpgradeLeavesVersionOneUsable() {
        legacy()
        val old = originalRows()
        val failing = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                SavingsDatabase.MIGRATION_1_2.migrate(db)
                error("Intentional rollback")
            }
        }
        assertTrue(runCatching { open(failing) }.isFailure)
        room?.close()
        assertEquals(old, originalRows())
        context.openOrCreateDatabase(name, 0, null).use { assertEquals(1, it.version) }
        open()
        assertEquals(old, originalRows())
    }
}
