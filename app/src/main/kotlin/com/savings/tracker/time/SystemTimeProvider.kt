package com.savings.tracker.time

import com.savings.tracker.domain.time.TimeProvider
import java.time.LocalDate

class SystemTimeProvider : TimeProvider {
    override fun nowMillis(): Long = System.currentTimeMillis()

    override fun todayEpochDay(): Long = LocalDate.now().toEpochDay()
}
