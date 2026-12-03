package com.savings.tracker.domain.time

interface TimeProvider {
    fun nowMillis(): Long
    fun todayEpochDay(): Long
}
