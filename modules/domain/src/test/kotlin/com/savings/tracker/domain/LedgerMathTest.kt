package com.savings.tracker.domain

import com.savings.tracker.domain.ledger.LedgerMath
import com.savings.tracker.domain.model.Money
import com.savings.tracker.domain.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class LedgerMathTest {
    @Test
    fun `deposits add and withdrawals subtract`() {
        assertEquals(150L, LedgerMath.applyToBalance(100L, TransactionType.DEPOSIT, 50L))
        assertEquals(50L, LedgerMath.applyToBalance(100L, TransactionType.WITHDRAWAL, 50L))
    }

    @Test
    fun `overflow throws`() {
        assertThrows(ArithmeticException::class.java) {
            LedgerMath.applyToBalance(Long.MAX_VALUE, TransactionType.DEPOSIT, 1L)
        }
    }

    @Test
    fun `reversal flips the type`() {
        assertEquals(
            TransactionType.WITHDRAWAL,
            LedgerMath.reversalType(TransactionType.DEPOSIT),
        )
        assertEquals(
            TransactionType.DEPOSIT,
            LedgerMath.reversalType(TransactionType.WITHDRAWAL),
        )
    }

    @Test
    fun `progress clamps between zero and one`() {
        assertEquals(0f, LedgerMath.progress(1_000L, 0L), 0.0001f)
        assertEquals(0.5f, LedgerMath.progress(1_000L, 500L), 0.0001f)
        assertEquals(1f, LedgerMath.progress(1_000L, 2_000L), 0.0001f)
    }

    @Test
    fun `remaining never goes negative`() {
        assertEquals(500L, LedgerMath.remaining(1_000L, 500L))
        assertEquals(0L, LedgerMath.remaining(1_000L, 1_500L))
    }

    @Test
    fun `saturating sum keeps ordinary totals exact`() {
        assertEquals(600L, Money.sumSaturating(listOf(100L, 200L, 300L)))
        assertEquals(0L, Money.sumSaturating(emptyList()))
    }

    @Test
    fun `saturating sum clamps instead of overflowing`() {
        assertEquals(
            Long.MAX_VALUE,
            Money.sumSaturating(listOf(Long.MAX_VALUE, 1L)),
        )
        assertEquals(
            Long.MIN_VALUE,
            Money.sumSaturating(listOf(Long.MIN_VALUE, -1L)),
        )
    }
}
