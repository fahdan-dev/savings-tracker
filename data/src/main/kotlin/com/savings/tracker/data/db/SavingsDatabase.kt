package com.savings.tracker.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.savings.tracker.data.db.dao.SavingsGoalDao
import com.savings.tracker.data.db.dao.TransactionDao
import com.savings.tracker.data.db.entity.SavingsGoalEntity
import com.savings.tracker.data.db.entity.TransactionEntity

@Database(
    entities = [SavingsGoalEntity::class, TransactionEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class SavingsDatabase : RoomDatabase() {
    abstract fun savingsGoalDao(): SavingsGoalDao
    abstract fun transactionDao(): TransactionDao

    companion object {
        const val NAME = "savings.db"

        /**
         * SQL backstops mirroring the domain invariants. Room cannot express
         * CHECK constraints on @Entity, so the equivalent guards are installed
         * as triggers on create. No release path writes without them.
         */
        private val TRIGGERS: List<String> = listOf(
            """
            CREATE TRIGGER IF NOT EXISTS trg_savings_goals_insert
            BEFORE INSERT ON savings_goals
            FOR EACH ROW
            WHEN length(trim(NEW.name)) < 1
              OR length(trim(NEW.name)) > 60
              OR NEW.target_amount <= 0
              OR NEW.target_amount > 999999999999
              OR NEW.current_amount < 0
              OR NEW.is_archived NOT IN (0, 1)
            BEGIN
                SELECT RAISE(ABORT, 'invalid savings goal');
            END
            """.trimIndent(),
            """
            CREATE TRIGGER IF NOT EXISTS trg_savings_goals_update
            BEFORE UPDATE ON savings_goals
            FOR EACH ROW
            WHEN length(trim(NEW.name)) < 1
              OR length(trim(NEW.name)) > 60
              OR NEW.target_amount <= 0
              OR NEW.target_amount > 999999999999
              OR NEW.current_amount < 0
              OR NEW.is_archived NOT IN (0, 1)
            BEGIN
                SELECT RAISE(ABORT, 'invalid savings goal');
            END
            """.trimIndent(),
            """
            CREATE TRIGGER IF NOT EXISTS trg_transactions_insert
            BEFORE INSERT ON transactions
            FOR EACH ROW
            WHEN NEW.amount <= 0
              OR NEW.amount > 999999999999
              OR NEW.type NOT IN ('DEPOSIT', 'WITHDRAWAL')
              OR (NEW.note IS NOT NULL AND length(trim(NEW.note)) > 200)
              OR NEW.reversal_of_id = NEW.id
            BEGIN
                SELECT RAISE(ABORT, 'invalid transaction');
            END
            """.trimIndent(),
            """
            CREATE TRIGGER IF NOT EXISTS trg_transactions_update
            BEFORE UPDATE ON transactions
            FOR EACH ROW
            WHEN NEW.amount <= 0
              OR NEW.amount > 999999999999
              OR NEW.type NOT IN ('DEPOSIT', 'WITHDRAWAL')
              OR (NEW.note IS NOT NULL AND length(trim(NEW.note)) > 200)
              OR NEW.reversal_of_id = NEW.id
            BEGIN
                SELECT RAISE(ABORT, 'invalid transaction');
            END
            """.trimIndent(),
        )

        val CALLBACK: Callback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                TRIGGERS.forEach(db::execSQL)
            }

            override fun onOpen(db: SupportSQLiteDatabase) {
                super.onOpen(db)
                // Foreign keys must be enabled on every connection.
                db.execSQL("PRAGMA foreign_keys = ON")
            }
        }

        fun create(context: Context): SavingsDatabase =
            Room.databaseBuilder(context.applicationContext, SavingsDatabase::class.java, NAME)
                .addCallback(CALLBACK)
                .build()
    }
}
