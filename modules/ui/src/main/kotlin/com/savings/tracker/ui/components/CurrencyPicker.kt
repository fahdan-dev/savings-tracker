package com.savings.tracker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.ui.R

@Composable
fun CurrencyPicker(selected: Currency?, enabled: Boolean, select: (Currency) -> Unit) {
    Text(stringResource(R.string.goal_currency))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Currency.entries.forEach { currency ->
            FilterChip(
                selected = currency == selected,
                enabled = enabled,
                onClick = { select(currency) },
                label = { Text(stringResource(if (currency == Currency.IDR) R.string.currency_idr else R.string.currency_usd)) },
            )
        }
    }
}
