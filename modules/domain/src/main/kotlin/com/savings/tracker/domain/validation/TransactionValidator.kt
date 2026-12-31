package com.savings.tracker.domain.validation

import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.ledger.LedgerMath
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.domain.model.Transaction
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.domain.result.DomainResult

object TransactionValidator {
    const val NOTE_MAX_LENGTH = 200

    fun validateAmount(amount: Long, currency: Currency = Currency.IDR): DomainResult<Long> = when {
        amount <= 0L -> DomainResult.Failure(DomainError.AmountNotPositive)
        amount > currency.maxMinor -> DomainResult.Failure(DomainError.AmountTooLarge)
        else -> DomainResult.Success(amount)
    }

    fun validateNote(rawNote: String?): DomainResult<String?> {
        val note = rawNote?.trim().takeUnless { it.isNullOrEmpty() }
        return when {
            note == null -> DomainResult.Success(null)
            note.length > NOTE_MAX_LENGTH -> DomainResult.Failure(DomainError.NoteTooLong)
            else -> DomainResult.Success(note)
        }
    }

    fun validateDeposit(goal: SavingsGoal?, amount: Long): DomainResult<Unit> {
        if (goal == null) return DomainResult.Failure(DomainError.GoalNotFound)
        if (goal.isArchived) return DomainResult.Failure(DomainError.GoalArchived)
        return validateAgainstBalance(goal.currentAmount, TransactionType.DEPOSIT, amount, goal.currency)
    }

    fun validateWithdrawal(goal: SavingsGoal?, amount: Long): DomainResult<Unit> {
        if (goal == null) return DomainResult.Failure(DomainError.GoalNotFound)
        if (goal.isArchived) return DomainResult.Failure(DomainError.GoalArchived)
        return validateAgainstBalance(goal.currentAmount, TransactionType.WITHDRAWAL, amount, goal.currency)
    }

    /** Validates an amount against a known balance without requiring a full goal. */
    fun validateAgainstBalance(
        balance: Long,
        type: TransactionType,
        amount: Long,
        currency: Currency? = Currency.IDR,
    ): DomainResult<Unit> {
        if (currency == null) return DomainResult.Failure(DomainError.CurrencyRequired)
        val amountResult = validateAmount(amount, currency)
        if (amountResult is DomainResult.Failure) return amountResult
        return applyChecked(balance, type, amount)
    }

    fun validateReversal(
        goal: SavingsGoal?,
        original: Transaction?,
        alreadyReversed: Boolean,
    ): DomainResult<Unit> {
        if (goal == null) return DomainResult.Failure(DomainError.GoalNotFound)
        if (original == null || original.goalId != goal.id) {
            return DomainResult.Failure(DomainError.TransactionNotFound)
        }
        if (goal.isArchived) return DomainResult.Failure(DomainError.GoalArchived)
        if (original.reversalOfId != null) {
            return DomainResult.Failure(DomainError.CannotReverseReversal)
        }
        if (alreadyReversed) return DomainResult.Failure(DomainError.AlreadyReversed)
        val currency = goal.currency ?: return DomainResult.Failure(DomainError.CurrencyRequired)
        if (currency != original.currency) return DomainResult.Failure(DomainError.CurrencyMismatch)
        val amountResult = validateAmount(original.amount, currency)
        if (amountResult is DomainResult.Failure) return amountResult
        return applyChecked(
            goal.currentAmount,
            LedgerMath.reversalType(original.type),
            original.amount,
        )
    }

    private fun applyChecked(
        balance: Long,
        type: TransactionType,
        amount: Long,
    ): DomainResult<Unit> {
        if (balance < 0) return DomainResult.Failure(DomainError.InvalidBalance)
        val newBalance = try {
            LedgerMath.applyToBalance(balance, type, amount)
        } catch (_: ArithmeticException) {
            return DomainResult.Failure(DomainError.Overflow)
        }
        if (newBalance < 0L) return DomainResult.Failure(DomainError.InsufficientBalance)
        return DomainResult.Success(Unit)
    }
}
