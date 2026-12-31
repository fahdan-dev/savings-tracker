package com.savings.tracker.ui.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.savings.tracker.ui.R
import com.savings.tracker.ui.components.AppEmptyState
import com.savings.tracker.ui.components.AppErrorState
import com.savings.tracker.ui.components.AppLoading
import com.savings.tracker.ui.components.GoalCard
import com.savings.tracker.ui.components.domainErrorText
import com.savings.tracker.ui.format.rememberAppLocale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalsScreen(
    onCreateGoal: () -> Unit,
    onGoalClick: (String) -> Unit,
    viewModel: GoalsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val locale = rememberAppLocale()

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.goals_title)) }) },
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
                GoalsUiState.Loading -> AppLoading()
                is GoalsUiState.Error -> AppErrorState(
                    title = stringResource(R.string.error_title),
                    message = domainErrorText(current.error),
                )
                is GoalsUiState.Content -> Column(modifier = Modifier.fillMaxSize()) {
                    GoalFilterRow(
                        selected = current.filter,
                        onSelected = viewModel::setFilter,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                    if (current.goals.isEmpty()) {
                        AppEmptyState(
                            title = stringResource(R.string.goals_empty_title),
                            body = stringResource(R.string.goals_empty_body),
                            actionLabel = stringResource(R.string.create_goal),
                            onAction = onCreateGoal,
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 4.dp,
                                bottom = 96.dp,
                            ),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(current.goals, key = { it.id }) { goal ->
                                GoalCard(
                                    goal = goal,
                                    locale = locale,
                                    onClick = { onGoalClick(goal.id) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GoalFilterRow(
    selected: GoalFilter,
    onSelected: (GoalFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    val filters = GoalFilter.entries
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        filters.forEachIndexed { index, filter ->
            SegmentedButton(
                selected = selected == filter,
                onClick = { onSelected(filter) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = filters.size),
                label = {
                    Text(
                        text = stringResource(
                            when (filter) {
                                GoalFilter.ALL -> R.string.filter_all
                                GoalFilter.ACTIVE -> R.string.filter_active
                                GoalFilter.ARCHIVED -> R.string.filter_archived
                            },
                        ),
                    )
                },
            )
        }
    }
}
