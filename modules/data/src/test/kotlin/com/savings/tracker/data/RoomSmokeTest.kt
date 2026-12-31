package com.savings.tracker.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.savings.tracker.data.db.SavingsDatabase
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomSmokeTest {
    @Test fun opensEmptyDatabase() {
        val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), SavingsDatabase::class.java)
            .addCallback(SavingsDatabase.CALLBACK).build()
        try {
            db.openHelper.writableDatabase.query("PRAGMA integrity_check").use {
                check(it.moveToFirst() && it.getString(0) == "ok")
            }
        } finally {
            db.close()
        }
    }
}
