package com.savings.tracker.ui.form

import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.ui.goalform.GoalFormUiState
import com.savings.tracker.ui.transaction.TransactionFormUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormStateTest {
    @Test
    fun `goal form requires a name and positive target`() {
        assertFalse(GoalFormUiState().canSubmit)
        assertFalse(GoalFormUiState(name = "Vacation").canSubmit)
        assertTrue(
            GoalFormUiState(
                name = "Vacation",
                targetDigits = "1000000",
            ).canSubmit,
        )
    }

    @Test
    fun `goal form blocks live validation errors and past deadlines`() {
        assertFalse(
            GoalFormUiState(
                name = "Vacation",
                targetDigits = "0",
                targetError = DomainError.TargetNotPositive,
            ).canSubmit,
        )
        assertFalse(
            GoalFormUiState(
                name = "Vacation",
                targetDigits = "1000",
                hasDeadline = true,
                deadlineEpochDay = null,
                deadlineError = DomainError.DeadlineInPast,
            ).canSubmit,
        )
    }

    @Test
    fun `transaction form requires a positive amount`() {
        assertFalse(TransactionFormUiState(loading = false).canSubmit)
        assertTrue(
            TransactionFormUiState(
                loading = false,
                amountDigits = "50000",
                balance = 100000L,
            ).canSubmit,
        )
    }

    @Test
    fun `goal form does not flag a positive target`() {
        val state = GoalFormUiState(
            name = "Vacation",
            targetDigits = "1000000",
        ).validate(today = 100L)

        assertNull(state.targetError)
        assertTrue(state.canSubmit)
    }

    @Test
    fun `goal form flags a zero target`() {
        val state = GoalFormUiState(
            name = "Vacation",
            targetDigits = "0",
        ).validate(today = 100L)

        assertEquals(DomainError.TargetNotPositive, state.targetError)
        assertFalse(state.canSubmit)
    }

    @Test
    fun `goal form leaves a blank target unvalidated`() {
        val state = GoalFormUiState(
            name = "Vacation",
            targetDigits = "",
        ).validate(today = 100L)

        assertNull(state.targetError)
    }

    @Test
    fun `transaction form does not flag a positive amount`() {
        val state = TransactionFormUiState(
            loading = false,
            amountDigits = "50000",
            balance = 100000L,
        ).validate()

        assertNull(state.amountError)
        assertTrue(state.canSubmit)
    }

    @Test
    fun `transaction form flags a withdrawal above the balance`() {
        val state = TransactionFormUiState(
            loading = false,
            type = TransactionType.WITHDRAWAL,
            amountDigits = "200000",
            balance = 100000L,
        ).validate()

        assertEquals(DomainError.InsufficientBalance, state.amountError)
        assertFalse(state.canSubmit)
    }

    @Test
    fun `transaction form blocks validation errors`() {
        assertFalse(
            TransactionFormUiState(
                loading = false,
                type = TransactionType.WITHDRAWAL,
                amountDigits = "200000",
                balance = 100000L,
                amountError = DomainError.InsufficientBalance,
            ).canSubmit,
        )
        assertFalse(
            TransactionFormUiState(
                loading = false,
                amountDigits = "1000",
                noteError = DomainError.NoteTooLong,
            ).canSubmit,
        )
    }
}
