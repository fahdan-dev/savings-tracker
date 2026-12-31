package com.savings.tracker.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.savings.tracker.domain.model.Transaction
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.ui.R
import com.savings.tracker.ui.format.AppFormatters
import com.savings.tracker.ui.format.signedMoneyText
import java.util.Locale

@Composable
fun TransactionRow(
    transaction: Transaction,
    locale: Locale,
    modifier: Modifier = Modifier,
    goalName: String? = null,
    isReversed: Boolean = false,
    originalLabel: String? = null,
    onOriginalClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val isDeposit = transaction.type == TransactionType.DEPOSIT
    val accent = if (isDeposit) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.error
    }
    val tintContainer = if (isDeposit) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val tintContent = if (isDeposit) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }

    val clickModifier = if (onClick != null) {
        Modifier.clickable(onClick = onClick)
    } else {
        Modifier
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(clickModifier)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = CircleShape,
            color = tintContainer,
            contentColor = tintContent,
            modifier = Modifier.size(40.dp),
        ) {
            Icon(
                imageVector = if (isDeposit) Icons.Filled.ArrowDownward else Icons.Filled.ArrowUpward,
                contentDescription = stringResource(
                    if (isDeposit) R.string.cd_deposit else R.string.cd_withdrawal,
                ),
                modifier = Modifier.padding(10.dp),
            )
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (isDeposit) {
                    stringResource(R.string.deposits)
                } else {
                    stringResource(R.string.withdrawals)
                },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = buildList {
                if (goalName != null) add(goalName)
                transaction.note?.takeIf { it.isNotBlank() }?.let(::add)
                val day = AppFormatters.formatEpochDay(transaction.displayDay, locale)
                add(if (transaction.calendarDay == null) stringResource(R.string.legacy_date, day) else day)
            }.joinToString(" · ")
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (originalLabel != null) {
                Text(
                    text = originalLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = if (onOriginalClick != null) {
                        Modifier.clickable(onClick = onOriginalClick)
                    } else {
                        Modifier
                    },
                )
            }
            if (transaction.isReversal || isReversed) {
                Spacer(Modifier.size(4.dp))
                StatusBadge(
                    text = if (transaction.isReversal) {
                        stringResource(R.string.reversal)
                    } else {
                        stringResource(R.string.reversed)
                    },
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
            Text(
                text = signedMoneyText(transaction.type, transaction.amount, transaction.currency),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = accent,
            )
            if (trailing != null) {
                Spacer(Modifier.size(4.dp))
                trailing()
            }
        }
    }
}
