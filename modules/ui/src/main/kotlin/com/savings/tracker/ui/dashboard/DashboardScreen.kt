package com.savings.tracker.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.savings.tracker.domain.model.DashboardData
import com.savings.tracker.ui.R
import com.savings.tracker.ui.components.AppEmptyState
import com.savings.tracker.ui.components.AppErrorState
import com.savings.tracker.ui.components.AppLoading
import com.savings.tracker.ui.components.GoalCard
import com.savings.tracker.ui.components.SectionHeader
import com.savings.tracker.ui.components.domainErrorText
import com.savings.tracker.ui.format.AppFormatters
import com.savings.tracker.ui.format.LocalCurrency
import com.savings.tracker.ui.format.moneyText
import com.savings.tracker.ui.format.rememberAppLocale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    onCreateGoal: () -> Unit,
    onGoalClick: (String) -> Unit,
    onSeeAllGoals: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val locale = rememberAppLocale()

    Scaffold(
        topBar = {
            TopAppBar(title = { Text(stringResource(R.string.dashboard_title)) })
        },
        floatingActionButton = {
            val label = stringResource(R.string.create_goal)
            ExtendedFloatingActionButton(
                onClick = onCreateGoal,
                modifier = Modifier.semantics { contentDescription = label },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(label) },
            )
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (val current = state) {
                DashboardUiState.Loading -> AppLoading()
                is DashboardUiState.Error -> AppErrorState(
                    title = stringResource(R.string.error_title),
                    message = domainErrorText(current.error),
                )
                is DashboardUiState.Content -> DashboardContent(
                    data = current.data,
                    locale = locale,
                    onGoalClick = onGoalClick,
                    onSeeAllGoals = onSeeAllGoals,
                    onCreateGoal = onCreateGoal,
                )
            }
        }
    }
}

@Composable
private fun DashboardContent(
    data: DashboardData,
    locale: java.util.Locale,
    onGoalClick: (String) -> Unit,
    onSeeAllGoals: () -> Unit,
    onCreateGoal: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "total") {
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = stringResource(R.string.total_savings),
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(Modifier.height(4.dp))
                    if (data.totalSavings.isEmpty() && data.unconfirmedCount == 0) {
                        Text(moneyText(0L, LocalCurrency.current), style = MaterialTheme.typography.displaySmall)
                    }
                    data.totalSavings.toSortedMap().forEach { (currency, total) ->
                        Text(
                            text = moneyText(total, currency),
                            style = MaterialTheme.typography.headlineMedium,
                        )
                    }
                    if (data.unconfirmedCount > 0) {
                        Text(stringResource(R.string.pending_totals, data.unconfirmedCount))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = pluralStringResource(R.plurals.active_goals_count, data.activeGoals.size, data.activeGoals.size),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }

        if (data.archivedFunds.values.any { it.signum() > 0 }) {
            item(key = "archived_note") {
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Filled.Info, contentDescription = null)
                        Spacer(Modifier.height(0.dp))
                        Text(
                            text = stringResource(
                                R.string.archived_funds_note,
                                data.archivedFunds.toSortedMap().entries.joinToString("\n") { (unit, total) ->
                                    AppFormatters.formatMoney(total, unit, locale)
                                },
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(start = 12.dp),
                        )
                    }
                }
            }
        }

        item(key = "active_header") {
            SectionHeader(
                title = stringResource(R.string.active_goals),
                actionLabel = stringResource(R.string.see_all),
                onAction = onSeeAllGoals,
            )
        }

        if (data.activeGoals.isEmpty()) {
            item(key = "empty") {
                AppEmptyState(
                    title = stringResource(R.string.no_active_goals_title),
                    body = stringResource(R.string.no_active_goals_body),
                    actionLabel = stringResource(R.string.create_goal),
                    onAction = onCreateGoal,
                )
            }
        } else {
            items(data.activeGoals, key = { it.id }) { goal ->
                GoalCard(
                    goal = goal,
                    locale = locale,
                    onClick = { onGoalClick(goal.id) },
                )
            }
        }
    }
}
