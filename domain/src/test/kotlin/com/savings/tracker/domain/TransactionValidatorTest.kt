package com.savings.tracker.domain

import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.domain.result.errorOrNull
import com.savings.tracker.domain.result.valueOrNull
import com.savings.tracker.domain.validation.TransactionValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TransactionValidatorTest {
    @Test
    fun `amount must be positive and capped`() {
        assertEquals(
            DomainError.AmountNotPositive,
            TransactionValidator.validateAmount(0).failureError(),
        )
        assertEquals(
            DomainError.AmountTooLarge,
            TransactionValidator.validateAmount(1_000_000_000_000L).failureError(),
        )
        assertEquals(1L, TransactionValidator.validateAmount(1L).valueOrNull())
    }

    @Test
    fun `note is trimmed and capped`() {
        assertNull(TransactionValidator.validateNote("   ").valueOrNull())
        assertNull(TransactionValidator.validateNote(null).valueOrNull())
        assertEquals(
            "salary",
            TransactionValidator.validateNote("  salary  ").valueOrNull(),
        )
        assertEquals(
            DomainError.NoteTooLong,
            TransactionValidator.validateNote("n".repeat(201)).failureError(),
        )
    }

    @Test
    fun `deposit requires an active goal`() {
        assertEquals(
            DomainError.GoalNotFound,
            TransactionValidator.validateDeposit(null, 1L).failureError(),
        )
        assertEquals(
            DomainError.GoalArchived,
            TransactionValidator.validateDeposit(goal(archived = true), 1L).failureError(),
        )
        assertNull(TransactionValidator.validateDeposit(goal(), 1L).errorOrNull())
    }

    @Test
    fun `withdrawal cannot exceed balance`() {
        assertEquals(
            DomainError.InsufficientBalance,
            TransactionValidator.validateWithdrawal(goal(current = 100L), 101L).failureError(),
        )
        assertNull(
            TransactionValidator.validateWithdrawal(goal(current = 100L), 100L).errorOrNull(),
        )
    }

    @Test
    fun `deposit overflow is reported`() {
        assertEquals(
            DomainError.Overflow,
            TransactionValidator
                .validateAgainstBalance(Long.MAX_VALUE, TransactionType.DEPOSIT, 1L)
                .failureError(),
        )
    }

    @Test
    fun `reversal rejects reversal entries and double reversal`() {
        val original = transaction()
        assertEquals(
            DomainError.CannotReverseReversal,
            TransactionValidator
                .validateReversal(goal(current = 1_000_000L), transaction(reversalOfId = "x"), false)
                .failureError(),
        )
        assertEquals(
            DomainError.AlreadyReversed,
            TransactionValidator
                .validateReversal(goal(current = 1_000_000L), original, true)
                .failureError(),
        )
    }

    @Test
    fun `reversal rejects archived goal`() {
        assertEquals(
            DomainError.GoalArchived,
            TransactionValidator
                .validateReversal(goal(current = 1_000_000L, archived = true), transaction(), false)
                .failureError(),
        )
    }

    @Test
    fun `deposit reversal requires sufficient balance`() {
        assertEquals(
            DomainError.InsufficientBalance,
            TransactionValidator
                .validateReversal(goal(current = 500L), transaction(amount = 1_000L), false)
                .failureError(),
        )
        assertNull(
            TransactionValidator
                .validateReversal(goal(current = 1_000L), transaction(amount = 1_000L), false)
                .errorOrNull(),
        )
    }
}
