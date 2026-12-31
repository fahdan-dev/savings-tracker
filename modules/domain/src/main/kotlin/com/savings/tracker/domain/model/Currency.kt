package com.savings.tracker.domain.model

enum class Currency(val precision: Int, val factor: Long) {
    IDR(0, 1),
    USD(2, 100);

    // The business ceiling is expressed in major units, including for cents.
    val maxMinor: Long get() = Math.multiplyExact(Money.MAX_AMOUNT, factor)
}
