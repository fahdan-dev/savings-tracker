package com.savings.tracker.domain

import com.savings.tracker.domain.time.TimeProvider

class FakeTimeProvider(
    var now: Long = 1_700_000_000_000L,
    var today: Long = 20_000L,
) : TimeProvider {
    override fun nowMillis(): Long = now
    override fun todayEpochDay(): Long = today
}
