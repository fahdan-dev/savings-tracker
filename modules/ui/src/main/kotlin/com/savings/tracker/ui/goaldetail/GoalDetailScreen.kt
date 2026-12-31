package com.savings.tracker.ui.goaldetail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.Money
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.domain.model.Transaction
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.ui.R
import com.savings.tracker.ui.components.AppEmptyState
import com.savings.tracker.ui.components.AppErrorState
import com.savings.tracker.ui.components.AppLoading
import com.savings.tracker.ui.components.ConfirmDialog
import com.savings.tracker.ui.components.CurrencyPicker
import com.savings.tracker.ui.components.SectionHeader
import com.savings.tracker.ui.components.StatusBadge
import com.savings.tracker.ui.components.TransactionRow
import com.savings.tracker.ui.components.domainErrorText
import com.savings.tracker.ui.format.AppFormatters
import com.savings.tracker.ui.format.moneyText
import com.savings.tracker.ui.format.rememberAppLocale
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalDetailScreen(
    onBack: () -> Unit,
    onEdit: (String) -> Unit,
    onDeposit: (String) -> Unit,
    onWithdraw: (String) -> Unit,
    viewModel: GoalDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val locale = rememberAppLocale()
    val snackbarHostState = remember { SnackbarHostState() }

    var transactionToReverse by remember { mutableStateOf<Transaction?>(null) }
    var archiveTarget by remember { mutableStateOf<Boolean?>(null) }

    val messageText = when (val current = message) {
        is GoalDetailMessage.Error -> domainErrorText(current.error)
        GoalDetailMessage.TransactionReversed -> stringResource(R.string.transaction_reversed)
        GoalDetailMessage.Archived -> stringResource(R.string.goal_archived_success)
        GoalDetailMessage.Unarchived -> stringResource(R.string.goal_unarchived_success)
        null -> null
    }

    LaunchedEffect(message) {
        if (message != null && messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            viewModel.clearMessage()
        }
    }

    val confirming by viewModel.confirming.collectAsStateWithLifecycle()
    val content = state as? GoalDetailUiState.Content

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(content?.goal?.name ?: stringResource(R.string.goal_detail))
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
                actions = {
                    if (content != null) {
                        GoalMenu(
                            goal = content.goal,
                            onEdit = { onEdit(content.goal.id) },
                            onArchive = { archiveTarget = true },
                            onUnarchive = { archiveTarget = false },
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        when (val current = state) {
            GoalDetailUiState.Loading -> AppLoading(modifier = Modifier.padding(padding))
            is GoalDetailUiState.Error -> AppErrorState(
                title = stringResource(R.string.error_title),
                message = domainErrorText(current.error),
                modifier = Modifier.padding(padding),
            )
            is GoalDetailUiState.Content -> GoalDetailContent(
                goal = current.goal,
                transactions = current.transactions,
                locale = locale,
                onDeposit = { onDeposit(current.goal.id) },
                onWithdraw = { onWithdraw(current.goal.id) },
                onReverse = { transactionToReverse = it },
                confirming = confirming,
                onConfirm = viewModel::confirm,
                modifier = Modifier.padding(padding),
            )
        }
    }

    transactionToReverse?.let { transaction ->
        val newType = if (transaction.type == TransactionType.DEPOSIT) {
            TransactionType.WITHDRAWAL
        } else {
            TransactionType.DEPOSIT
        }
        val typeLabel = stringResource(
            if (newType == TransactionType.DEPOSIT) R.string.deposits else R.string.withdrawals,
        )
        ConfirmDialog(
            title = stringResource(R.string.reverse_confirm_title),
            message = stringResource(
                R.string.reverse_confirm_message,
                typeLabel,
                moneyText(transaction.amount, transaction.currency),
            ),
            confirmLabel = stringResource(R.string.reverse),
            dismissLabel = stringResource(R.string.cancel),
            onConfirm = {
                viewModel.reverse(transaction.id)
                transactionToReverse = null
            },
            onDismiss = { transactionToReverse = null },
        )
    }

    archiveTarget?.let { archiving ->
        // Resolve labels in the localized screen. A dialog has its own Android context.
        ConfirmDialog(
            title = stringResource(
                if (archiving) R.string.archive_confirm_title else R.string.unarchive_confirm_title,
            ),
            message = stringResource(
                if (archiving) R.string.archive_confirm_message else R.string.unarchive_confirm_message,
            ),
            confirmLabel = stringResource(if (archiving) R.string.archive else R.string.unarchive),
            dismissLabel = stringResource(R.string.cancel),
            onConfirm = {
                viewModel.setArchived(archiving)
                archiveTarget = null
            },
            onDismiss = { archiveTarget = null },
        )
    }
}

@Composable
private fun GoalMenu(
    goal: SavingsGoal,
    onEdit: () -> Unit,
    onArchive: () -> Unit,
    onUnarchive: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    IconButton(onClick = { expanded = true }) {
        Icon(
            imageVector = Icons.Filled.MoreVert,
            contentDescription = stringResource(R.string.cd_more),
        )
    }
    val editLabel = stringResource(R.string.edit)
    val archiveLabel = stringResource(if (goal.isArchived) R.string.unarchive else R.string.archive)
    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
        if (!goal.isArchived && goal.currency != null) {
            DropdownMenuItem(
                text = { Text(editLabel) },
                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                onClick = {
                    expanded = false
                    onEdit()
                },
            )
        }
        DropdownMenuItem(
            modifier = Modifier.semantics { contentDescription = archiveLabel },
            text = { Text(archiveLabel) },
            leadingIcon = {
                Icon(
                    imageVector = if (goal.isArchived) {
                        Icons.Filled.Unarchive
                    } else {
                        Icons.Filled.Archive
                    },
                    contentDescription = null,
                )
            },
            onClick = {
                expanded = false
                if (goal.isArchived) onUnarchive() else onArchive()
            },
        )
    }
}

@Composable
private fun GoalDetailContent(
    goal: SavingsGoal,
    transactions: List<Transaction>,
    locale: Locale,
    onDeposit: () -> Unit,
    onWithdraw: () -> Unit,
    onReverse: (Transaction) -> Unit,
    confirming: Boolean,
    onConfirm: (Currency) -> Unit,
    modifier: Modifier = Modifier,
) {
    val reversedIds = remember(transactions) {
        transactions.mapNotNull { it.reversalOfId }.toSet()
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (goal.currency == null) {
            item(key = "currency_confirmation") {
                LegacyConfirmation(goal, transactions.size, confirming, onConfirm)
            }
        }
        item(key = "summary") {
            GoalSummaryCard(goal = goal, locale = locale)
        }

        if (goal.isArchived) {
            item(key = "archived_banner") {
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
                        StatusBadge(text = stringResource(R.string.archived))
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.archive_confirm_message),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }

        item(key = "actions") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = onDeposit,
                    enabled = !goal.isArchived && goal.currency != null,
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.deposit))
                }
                OutlinedButton(
                    onClick = onWithdraw,
                    enabled = !goal.isArchived && goal.currency != null,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.withdraw))
                }
            }
        }

        item(key = "history_header") {
            SectionHeader(title = stringResource(R.string.history))
        }

        if (transactions.isEmpty()) {
            item(key = "empty") {
                AppEmptyState(
                    title = stringResource(R.string.no_transactions_title),
                    body = stringResource(R.string.no_transactions_body),
                )
            }
        } else {
            items(transactions, key = { it.id }) { transaction ->
                val reverseAction: (@Composable () -> Unit)? = if (
                    !goal.isArchived && goal.currency != null &&
                    !transaction.isReversal &&
                    transaction.id !in reversedIds
                ) {
                    {
                        IconButton(onClick = { onReverse(transaction) }) {
                            Icon(
                                imageVector = Icons.Filled.Restore,
                                contentDescription = stringResource(R.string.cd_reverse),
                            )
                        }
                    }
                } else {
                    null
                }
                Column {
                    TransactionRow(
                        transaction = transaction,
                        locale = locale,
                        isReversed = transaction.id in reversedIds,
                        trailing = reverseAction,
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}

@Composable
private fun GoalSummaryCard(goal: SavingsGoal, locale: Locale) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.balance),
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                text = moneyText(goal.currentAmount, goal.currency),
                style = MaterialTheme.typography.displaySmall,
            )
            LinearProgressIndicator(
                progress = { goal.progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(MaterialTheme.shapes.small),
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    modifier = Modifier.weight(1f),
                    text = stringResource(
                        R.string.of_target,
                        moneyText(goal.targetAmount, goal.currency),
                    ),
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    text = stringResource(R.string.progress_percent, goal.percent),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    modifier = Modifier.weight(1f),
                    text = stringResource(
                        R.string.remaining_amount,
                        moneyText(goal.remainingAmount, goal.currency),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                val deadlineEpochDay = goal.deadlineEpochDay
                Text(
                    modifier = Modifier.weight(1f),
                    text = if (deadlineEpochDay != null) {
                        stringResource(
                            R.string.reminder_deadline,
                            AppFormatters.formatEpochDay(deadlineEpochDay, locale),
                        )
                    } else {
                        stringResource(R.string.no_deadline)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (goal.isComplete) {
                StatusBadge(
                    text = stringResource(R.string.target_reached),
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun LegacyConfirmation(goal: SavingsGoal, count: Int, saving: Boolean, confirm: (Currency) -> Unit) {
    var selected by remember(goal.id) { mutableStateOf<Currency?>(null) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.legacy_explanation))
            CurrencyPicker(selected, !saving) { selected = it }
            selected?.let { unit ->
                val preview = try {
                    Money.fromWhole(goal.currentAmount, unit) to Money.fromWhole(goal.targetAmount, unit)
                } catch (_: ArithmeticException) { null }
                if (preview == null) {
                    Text(stringResource(R.string.error_overflow), color = MaterialTheme.colorScheme.error)
                } else {
                    Text(
                        pluralStringResource(
                            R.plurals.legacy_preview, count,
                            moneyText(goal.currentAmount, null), moneyText(preview.first.minor, unit),
                            moneyText(goal.targetAmount, null), moneyText(preview.second.minor, unit),
                            count, unit.name,
                        ),
                    )
                    Text(stringResource(if (unit == Currency.USD) R.string.legacy_usd else R.string.legacy_idr))
                    Button(onClick = { confirm(unit) }, enabled = !saving) {
                        Text(stringResource(R.string.confirm_unit, unit.name))
                    }
                }
            }
        }
    }
}
