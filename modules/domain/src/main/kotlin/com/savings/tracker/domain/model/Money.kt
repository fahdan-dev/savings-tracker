package com.savings.tracker.domain.model

import java.math.BigInteger

/** A stored amount carries its unit. No operation performs foreign exchange. */
data class Money(val minor: Long, val currency: Currency) {
    operator fun plus(other: Money): Money {
        require(currency == other.currency)
        return copy(minor = add(minor, other.minor))
    }

    operator fun minus(other: Money): Money {
        require(currency == other.currency)
        return copy(minor = subtract(minor, other.minor))
    }

    companion object {
        const val MAX_AMOUNT = 999_999_999_999L
        fun fromWhole(value: Long, currency: Currency) =
            Money(Math.multiplyExact(value, currency.factor), currency)

        fun add(left: Long, right: Long) = Math.addExact(left, right)
        fun subtract(left: Long, right: Long) = Math.subtractExact(left, right)
        fun sumExact(values: Iterable<Long>): BigInteger =
            values.fold(BigInteger.ZERO) { sum, n -> sum + n.toBigInteger() }
    }
}
