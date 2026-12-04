package com.savings.tracker.domain.model

/**
 * Money is always whole Indonesian rupiah (IDR) stored as [Long].
 * Every arithmetic operation is overflow-checked.
 */
object Money {
    /** Hard upper bound for any single goal target or transaction amount. */
    const val MAX_AMOUNT: Long = 999_999_999_999L

    fun add(left: Long, right: Long): Long = Math.addExact(left, right)

    fun subtract(left: Long, right: Long): Long = Math.subtractExact(left, right)

    fun sumExact(values: Iterable<Long>): Long {
        var total = 0L
        for (value in values) {
            total = add(total, value)
        }
        return total
    }

    /**
     * Sums display aggregates without throwing. If the total would overflow,
     * it clamps to [Long.MAX_VALUE] (or [Long.MIN_VALUE] for a negative sum).
     * A clamped dashboard total is preferable to crashing the UI; individual
     * goal balances remain exact and overflow-checked.
     */
    fun sumSaturating(values: Iterable<Long>): Long {
        var total = 0L
        for (value in values) {
            total = try {
                add(total, value)
            } catch (_: ArithmeticException) {
                return if (value >= 0L) Long.MAX_VALUE else Long.MIN_VALUE
            }
        }
        return total
    }
}
