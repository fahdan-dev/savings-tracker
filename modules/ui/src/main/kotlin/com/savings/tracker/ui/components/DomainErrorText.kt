package com.savings.tracker.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.ui.R

@Composable
fun domainErrorText(error: DomainError): String = stringResource(
    when (error) {
        DomainError.NameBlank -> R.string.error_name_blank
        DomainError.NameTooLong -> R.string.error_name_too_long
        DomainError.TargetNotPositive -> R.string.error_target_not_positive
        DomainError.TargetTooLarge -> R.string.error_target_too_large
        DomainError.AmountNotPositive -> R.string.error_amount_not_positive
        DomainError.AmountTooLarge -> R.string.error_amount_too_large
        DomainError.NoteTooLong -> R.string.error_note_too_long
        DomainError.DeadlineInPast -> R.string.error_deadline_past
        DomainError.GoalNotFound -> R.string.error_goal_not_found
        DomainError.GoalArchived -> R.string.error_goal_archived
        DomainError.InsufficientBalance -> R.string.error_insufficient_balance
        DomainError.Overflow -> R.string.error_overflow
        DomainError.TransactionNotFound -> R.string.error_transaction_not_found
        DomainError.AlreadyReversed -> R.string.error_already_reversed
        DomainError.CannotReverseReversal -> R.string.error_cannot_reverse_reversal
        DomainError.StorageFailure -> R.string.error_storage
    },
)
