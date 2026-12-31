package com.savings.tracker.domain.error

/**
 * Every expected failure is represented here. The UI maps each value to a
 * localized string; raw exceptions never reach the screen.
 */
sealed class DomainError {
    data object InvalidAmount : DomainError()
    data object BadGrouping : DomainError()
    data object BadPrecision : DomainError()
    data object CurrencyRequired : DomainError()
    data object CurrencyMismatch : DomainError()
    data object InvalidDate : DomainError()
    data object InvalidType : DomainError()
    data object LedgerDrift : DomainError()
    data object InvalidBalance : DomainError()
    data object NameBlank : DomainError()
    data object NameTooLong : DomainError()
    data object TargetNotPositive : DomainError()
    data object TargetTooLarge : DomainError()
    data object AmountNotPositive : DomainError()
    data object AmountTooLarge : DomainError()
    data object NoteTooLong : DomainError()
    data object DeadlineInPast : DomainError()
    data object GoalNotFound : DomainError()
    data object GoalArchived : DomainError()
    data object InsufficientBalance : DomainError()
    data object Overflow : DomainError()
    data object TransactionNotFound : DomainError()
    data object AlreadyReversed : DomainError()
    data object CannotReverseReversal : DomainError()
    data object StorageFailure : DomainError()
}
