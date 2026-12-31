package com.savings.tracker.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.savings.tracker.data.db.dao.SavingsGoalDao
import com.savings.tracker.data.db.dao.TransactionDao
import com.savings.tracker.data.db.entity.LegacyUsd
import com.savings.tracker.data.db.entity.SavingsGoalEntity
import com.savings.tracker.data.db.entity.TransactionEntity
import com.savings.tracker.domain.model.Currency

@Database(
    entities = [SavingsGoalEntity::class, TransactionEntity::class, LegacyUsd::class],
    version = 2,
    exportSchema = true,
)
abstract class SavingsDatabase : RoomDatabase() {
    abstract fun savingsGoalDao(): SavingsGoalDao
    abstract fun transactionDao(): TransactionDao

    companion object {
        const val NAME = "savings.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // The present display preference and timezone are not historical evidence.
                db.execSQL("ALTER TABLE savings_goals ADD COLUMN currency TEXT")
                db.execSQL("ALTER TABLE transactions ADD COLUMN calendar_day INTEGER")
                db.execSQL(
                    """CREATE TABLE legacy_usd (
                        id TEXT NOT NULL PRIMARY KEY, cents INTEGER NOT NULL,
                        FOREIGN KEY(id) REFERENCES transactions(id) ON UPDATE NO ACTION ON DELETE RESTRICT
                    )""",
                )
                installTriggers(db)
            }
        }

        private val usd = Currency.USD.maxMinor
        private val idr = Currency.IDR.maxMinor
        private val invalidGoal = """
            length(trim(NEW.name)) NOT BETWEEN 1 AND 60
            OR typeof(NEW.target_amount) != 'integer' OR NEW.target_amount <= 0
            OR NEW.target_amount > CASE NEW.currency WHEN 'USD' THEN $usd ELSE $idr END
            OR typeof(NEW.current_amount) != 'integer' OR NEW.current_amount < 0
            OR NEW.is_archived NOT IN (0, 1) OR NEW.currency NOT IN ('IDR', 'USD')
        """.trimIndent()

        private val triggers = buildMap {
            fun guard(name: String, event: String, condition: String = "1") {
                put(
                    "trg_$name",
                    """CREATE TRIGGER trg_$name BEFORE $event FOR EACH ROW
                       WHEN $condition BEGIN SELECT RAISE(ABORT, 'invalid $name'); END""",
                )
            }
            guard("savings_goals_insert", "INSERT ON savings_goals", "$invalidGoal OR NEW.currency IS NULL")
            guard("savings_goals_update", "UPDATE ON savings_goals", """
                $invalidGoal OR (OLD.currency IS NOT NULL AND NEW.currency IS NOT OLD.currency)
                OR (OLD.currency IS NULL AND NEW.currency IS NULL AND
                    (NEW.target_amount != OLD.target_amount OR NEW.current_amount != OLD.current_amount))
                OR (OLD.currency IS NULL AND NEW.currency IS NOT NULL AND
                    (NEW.current_amount != OLD.current_amount * CASE NEW.currency WHEN 'USD' THEN 100 ELSE 1 END
                     OR NEW.target_amount != OLD.target_amount * CASE NEW.currency WHEN 'USD' THEN 100 ELSE 1 END))
            """)
            guard("transactions_insert", "INSERT ON transactions", """
                typeof(NEW.amount) != 'integer' OR NEW.amount <= 0
                OR typeof(NEW.calendar_day) != 'integer' OR NEW.calendar_day NOT BETWEEN -719162 AND 2932896
                OR NEW.type NOT IN ('DEPOSIT', 'WITHDRAWAL')
                OR (NEW.note IS NOT NULL AND length(trim(NEW.note)) > 200)
                OR NOT EXISTS (SELECT 1 FROM savings_goals WHERE id = NEW.goal_id
                    AND is_archived = 0 AND currency IS NOT NULL
                    AND NEW.amount <= CASE currency WHEN 'USD' THEN $usd ELSE $idr END)
                OR (NEW.reversal_of_id IS NOT NULL AND NOT EXISTS (
                    SELECT 1 FROM transactions t LEFT JOIN legacy_usd u ON u.id=t.id
                    WHERE t.id=NEW.reversal_of_id AND t.goal_id=NEW.goal_id AND t.reversal_of_id IS NULL
                    AND t.type != NEW.type AND COALESCE(u.cents,t.amount) = NEW.amount))
            """)
            guard("legacy_usd_insert", "INSERT ON legacy_usd", """
                typeof(NEW.cents) != 'integer' OR NOT EXISTS (
                    SELECT 1 FROM transactions t JOIN savings_goals g ON g.id=t.goal_id
                    WHERE t.id=NEW.id AND g.currency='USD' AND t.calendar_day IS NULL
                    AND t.amount BETWEEN 1 AND $idr AND NEW.cents=t.amount*100)
            """)
            for (table in listOf("transactions", "legacy_usd")) {
                guard(table + "_block_update", "UPDATE ON $table")
                guard(table + "_block_delete", "DELETE ON $table")
            }
        }

        // Room does not validate triggers. Compare their complete definitions so a
        // missing or stale guard is repaired without rewriting a healthy schema.
        private fun installTriggers(db: SupportSQLiteDatabase) {
            val installed = buildMap {
                db.query("SELECT name, sql FROM sqlite_master WHERE type = 'trigger'").use { cursor ->
                    while (cursor.moveToNext()) put(cursor.getString(0), cursor.getString(1))
                }
            }
            val stale = triggers.filter { (name, sql) -> installed[name] != sql }
            val obsolete = "trg_transactions_update" in installed
            if (stale.isEmpty() && !obsolete) return

            val ownTransaction = !db.inTransaction()
            if (ownTransaction) db.beginTransaction()
            try {
                if (obsolete) db.execSQL("DROP TRIGGER IF EXISTS trg_transactions_update")
                for ((name, sql) in stale) {
                    db.execSQL("DROP TRIGGER IF EXISTS $name")
                    db.execSQL(sql)
                }
                if (ownTransaction) db.setTransactionSuccessful()
            } finally {
                if (ownTransaction) db.endTransaction()
            }
        }

        val CALLBACK: Callback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                installTriggers(db)
            }

            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                // Foreign keys must be enabled on every connection.
                db.execSQL("PRAGMA foreign_keys = ON")
                installTriggers(db)
            }
        }

        fun create(context: Context): SavingsDatabase =
            Room.databaseBuilder(context.applicationContext, SavingsDatabase::class.java, NAME)
                .addMigrations(MIGRATION_1_2)
                .addCallback(CALLBACK)
                .build()
    }
}
