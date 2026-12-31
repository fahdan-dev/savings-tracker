package com.savings.tracker.data

import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class HeavyLedgerTest {
    @Test fun graduatedWorkloads() = runBlocking {
        for (seed in listOf(41, 73)) {
            for (count in listOf(10, 100, 500, 1000)) exerciseLedger(count, seed)
        }
    }
}
