package com.savings.tracker.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.savings.tracker.domain.model.HistoryEntry
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.ui.R
import com.savings.tracker.ui.components.AppEmptyState
import com.savings.tracker.ui.components.AppErrorState
import com.savings.tracker.ui.components.AppLoading
import com.savings.tracker.ui.components.TransactionRow
import com.savings.tracker.ui.components.domainErrorText
import com.savings.tracker.ui.format.AppFormatters
import com.savings.tracker.ui.format.rememberAppLocale
import java.time.LocalDate
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    onGoalClick: (String) -> Unit,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val locale = rememberAppLocale()

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.history_title)) }) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (val current = state) {
                HistoryUiState.Loading -> AppLoading()
                is HistoryUiState.Error -> AppErrorState(
                    title = stringResource(R.string.error_title),
                    message = domainErrorText(current.error),
                )
                is HistoryUiState.Content -> HistoryContent(
                    entries = current.entries,
                    goals = current.goals,
                    filter = current.filter,
                    locale = locale,
                    onGoalFilter = viewModel::setGoalFilter,
                    onTypeFilter = viewModel::setTypeFilter,
                    onGoalClick = onGoalClick,
                )
            }
        }
    }
}

@Composable
private fun HistoryContent(
    entries: List<HistoryEntry>,
    goals: List<SavingsGoal>,
    filter: HistoryFilter,
    locale: Locale,
    onGoalFilter: (String?) -> Unit,
    onTypeFilter: (TransactionType?) -> Unit,
    onGoalClick: (String) -> Unit,
) {
    val reversedIds = remember(entries) {
        entries.mapNotNull { it.transaction.reversalOfId }.toSet()
    }
    val groups = remember(entries) {
        entries.groupBy { AppFormatters.localDate(it.transaction.occurredAt) }
            .toList()
            .sortedByDescending { it.first }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterMenu(
                label = goals.firstOrNull { it.id == filter.goalId }?.name
                    ?: stringResource(R.string.all_goals),
                options = buildList {
                    add(null to stringResource(R.string.all_goals))
                    goals.forEach { goal -> add(goal.id to goal.name) }
                },
                onSelect = onGoalFilter,
                modifier = Modifier.weight(1f),
            )
            FilterMenu(
                label = when (filter.type) {
                    null -> stringResource(R.string.all_types)
                    TransactionType.DEPOSIT -> stringResource(R.string.deposits)
                    TransactionType.WITHDRAWAL -> stringResource(R.string.withdrawals)
                },
                options = listOf(
                    null to stringResource(R.string.all_types),
                    TransactionType.DEPOSIT to stringResource(R.string.deposits),
                    TransactionType.WITHDRAWAL to stringResource(R.string.withdrawals),
                ),
                onSelect = onTypeFilter,
                modifier = Modifier.weight(1f),
            )
        }

        if (entries.isEmpty()) {
            AppEmptyState(
                title = stringResource(R.string.no_history_title),
                body = stringResource(R.string.no_history_body),
                modifier = Modifier.fillMaxSize(),
            )
            return@Column
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        ) {
            groups.forEach { (date, dayEntries) ->
                item(key = "header_$date") {
                    Text(
                        text = dateGroupLabel(date, locale),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                    )
                }
                items(dayEntries, key = { it.transaction.id }) { entry ->
                    Column {
                        TransactionRow(
                            transaction = entry.transaction,
                            locale = locale,
                            goalName = entry.goalName,
                            isReversed = entry.transaction.id in reversedIds,
                            originalLabel = entry.original?.let { original ->
                                stringResource(R.string.original_transaction) + " · " +
                                    AppFormatters.formatMillis(original.occurredAt, locale)
                            },
                            onOriginalClick = entry.original?.let {
                                { onGoalClick(entry.transaction.goalId) }
                            },
                            onClick = { onGoalClick(entry.transaction.goalId) },
                        )
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun dateGroupLabel(date: LocalDate, locale: Locale): String {
    val today = LocalDate.now()
    return when (date) {
        today -> stringResource(R.string.today)
        today.minusDays(1) -> stringResource(R.string.yesterday)
        else -> AppFormatters.formatLocalDate(date, locale)
    }
}

@Composable
private fun <T> FilterMenu(
    label: String,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = label,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (value, text) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        expanded = false
                        onSelect(value)
                    },
                )
            }
        }
    }
}
