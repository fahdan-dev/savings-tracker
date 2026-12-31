package com.savings.tracker.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.savings.tracker.domain.model.AppLanguage
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.LedgerMismatch
import com.savings.tracker.domain.model.ThemeMode
import com.savings.tracker.ui.R
import com.savings.tracker.ui.components.domainErrorText
import com.savings.tracker.ui.format.moneyText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    isDebug: Boolean,
    versionName: String,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val currency by viewModel.currency.collectAsStateWithLifecycle()
    val language by viewModel.language.collectAsStateWithLifecycle()
    val writeFailed by viewModel.writeFailed.collectAsStateWithLifecycle()
    val ledgerCheck by viewModel.ledgerCheck.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { TopAppBar(title = { Text(stringResource(R.string.settings_title)) }) },
        bottomBar = {
            if (writeFailed) {
                Text(
                    text = stringResource(R.string.error_storage),
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(16.dp),
                )
            }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionLabel(stringResource(R.string.appearance))

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    ThemeMode.entries.forEachIndexed { index, mode ->
                        OptionRow(
                            label = stringResource(
                                when (mode) {
                                    ThemeMode.SYSTEM -> R.string.theme_system
                                    ThemeMode.LIGHT -> R.string.theme_light
                                    ThemeMode.DARK -> R.string.theme_dark
                                },
                            ),
                            selected = themeMode == mode,
                            onClick = { viewModel.setThemeMode(mode) },
                        )
                        if (index != ThemeMode.entries.lastIndex) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }
            }

            SectionLabel(stringResource(R.string.currency))

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    OptionRow(
                        label = stringResource(R.string.currency_idr),
                        selected = currency == Currency.IDR,
                        onClick = { viewModel.setCurrency(Currency.IDR) },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    OptionRow(
                        label = stringResource(R.string.currency_usd),
                        selected = currency == Currency.USD,
                        onClick = { viewModel.setCurrency(Currency.USD) },
                    )
                }
            }
            Text(
                text = stringResource(R.string.currency_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SectionLabel(stringResource(R.string.language))

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            ) {
                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                    OptionRow(
                        label = stringResource(R.string.language_indonesian),
                        selected = language == AppLanguage.INDONESIAN,
                        onClick = { viewModel.setLanguage(AppLanguage.INDONESIAN) },
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                    OptionRow(
                        label = stringResource(R.string.language_english),
                        selected = language == AppLanguage.ENGLISH,
                        onClick = { viewModel.setLanguage(AppLanguage.ENGLISH) },
                    )
                }
            }

            SectionLabel(stringResource(R.string.about))

            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                ),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = stringResource(R.string.about_body),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.version, versionName),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (isDebug) {
                SectionLabel(stringResource(R.string.debug_tools))
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Button(
                            onClick = viewModel::runLedgerCheck,
                            enabled = ledgerCheck != LedgerCheckState.Checking,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("run_ledger_check"),
                        ) {
                            Text(stringResource(R.string.run_ledger_check))
                        }
                        when (val current = ledgerCheck) {
                            LedgerCheckState.Idle -> Unit
                            LedgerCheckState.Checking -> Text(stringResource(R.string.ledger_checking))
                            LedgerCheckState.Ok -> Text(
                                text = stringResource(R.string.ledger_check_ok),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            is LedgerCheckState.Failed -> Text(
                                text = domainErrorText(current.error),
                                color = MaterialTheme.colorScheme.error,
                            )
                            is LedgerCheckState.Mismatches -> LedgerMismatchReport(
                                mismatches = current.mismatches,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@Composable
private fun OptionRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun LedgerMismatchReport(mismatches: List<LedgerMismatch>) {
    Text(
        text = pluralStringResource(R.plurals.ledger_check_failed, mismatches.size, mismatches.size),
        color = MaterialTheme.colorScheme.error,
        style = MaterialTheme.typography.bodyMedium,
    )
    mismatches.forEach { mismatch ->
        Text(
            text = stringResource(
                R.string.ledger_check_item,
                mismatch.goalName,
                moneyText(mismatch.cachedAmount, mismatch.currency),
                moneyText(mismatch.ledgerAmount, mismatch.currency),
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
