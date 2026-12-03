package com.savings.tracker.domain

import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.result.errorOrNull
import com.savings.tracker.domain.result.valueOrNull
import com.savings.tracker.domain.validation.GoalValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GoalValidatorTest {
    @Test
    fun `name is trimmed`() {
        val result = GoalValidator.validateName("  Vacation  ")
        assertEquals("Vacation", result.valueOrNull())
    }

    @Test
    fun `blank name is rejected`() {
        assertEquals(
            DomainError.NameBlank,
            GoalValidator.validateName("   ").failureError(),
        )
    }

    @Test
    fun `name over 60 characters is rejected`() {
        val result = GoalValidator.validateName("a".repeat(61))
        assertEquals(DomainError.NameTooLong, result.failureError())
    }

    @Test
    fun `name of exactly 60 characters is accepted`() {
        val name = "a".repeat(60)
        assertEquals(name, GoalValidator.validateName(name).valueOrNull())
    }

    @Test
    fun `target must be positive`() {
        assertEquals(
            DomainError.TargetNotPositive,
            GoalValidator.validateTarget(0).failureError(),
        )
        assertEquals(
            DomainError.TargetNotPositive,
            GoalValidator.validateTarget(-1).failureError(),
        )
    }

    @Test
    fun `target cap is enforced`() {
        assertEquals(
            DomainError.TargetTooLarge,
            GoalValidator.validateTarget(1_000_000_000_000L).failureError(),
        )
        assertNull(GoalValidator.validateTarget(999_999_999_999L).errorOrNull())
    }

    @Test
    fun `deadline before today is rejected`() {
        assertEquals(
            DomainError.DeadlineInPast,
            GoalValidator.validateDeadline(99L, 100L).failureError(),
        )
    }

    @Test
    fun `deadline today and future are accepted`() {
        assertNull(GoalValidator.validateDeadline(100L, 100L).errorOrNull())
        assertNull(GoalValidator.validateDeadline(101L, 100L).errorOrNull())
        assertNull(GoalValidator.validateDeadline(null, 100L).errorOrNull())
    }
}
