package com.savings.tracker.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.AppLanguage
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.LedgerMismatch
import com.savings.tracker.domain.model.ThemeMode
import com.savings.tracker.domain.usecase.ObserveCurrencyUseCase
import com.savings.tracker.domain.usecase.ObserveLanguageUseCase
import com.savings.tracker.domain.usecase.ObserveThemeModeUseCase
import com.savings.tracker.domain.usecase.SetCurrencyUseCase
import com.savings.tracker.domain.usecase.SetLanguageUseCase
import com.savings.tracker.domain.usecase.SetThemeModeUseCase
import com.savings.tracker.domain.usecase.VerifyLedgerUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface LedgerCheckState {
    data object Idle : LedgerCheckState
    data object Checking : LedgerCheckState
    data object Ok : LedgerCheckState
    data class Mismatches(val mismatches: List<LedgerMismatch>) : LedgerCheckState
    data class Failed(val error: DomainError) : LedgerCheckState
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    observeThemeMode: ObserveThemeModeUseCase,
    observeCurrency: ObserveCurrencyUseCase,
    observeLanguage: ObserveLanguageUseCase,
    private val setThemeModeUseCase: SetThemeModeUseCase,
    private val setCurrencyUseCase: SetCurrencyUseCase,
    private val setLanguageUseCase: SetLanguageUseCase,
    private val verifyLedger: VerifyLedgerUseCase,
) : ViewModel() {
    val themeMode: StateFlow<ThemeMode> = observeThemeMode()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = ThemeMode.SYSTEM,
        )

    val currency: StateFlow<Currency> = observeCurrency()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = Currency.IDR,
        )

    val language: StateFlow<AppLanguage> = observeLanguage()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AppLanguage.INDONESIAN,
        )

    private val _ledgerCheck = MutableStateFlow<LedgerCheckState>(LedgerCheckState.Idle)
    val ledgerCheck: StateFlow<LedgerCheckState> = _ledgerCheck.asStateFlow()

    private val _writeFailed = MutableStateFlow(false)
    val writeFailed: StateFlow<Boolean> = _writeFailed.asStateFlow()

    private fun savePreference(write: suspend () -> Unit) {
        viewModelScope.launch {
            _writeFailed.value = try {
                write()
                false
            } catch (_: java.io.IOException) {
                true
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) = savePreference { setThemeModeUseCase(mode) }

    fun setCurrency(currency: Currency) = savePreference { setCurrencyUseCase(currency) }

    fun setLanguage(language: AppLanguage) = savePreference { setLanguageUseCase(language) }

    fun runLedgerCheck() {
        if (_ledgerCheck.value == LedgerCheckState.Checking) return
        viewModelScope.launch {
            _ledgerCheck.value = LedgerCheckState.Checking
            _ledgerCheck.value = try {
                val mismatches = verifyLedger()
                if (mismatches.isEmpty()) {
                    LedgerCheckState.Ok
                } else {
                    LedgerCheckState.Mismatches(mismatches)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                LedgerCheckState.Failed(DomainError.StorageFailure)
            }
        }
    }
}
