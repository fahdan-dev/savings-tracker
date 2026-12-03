package com.savings.tracker.domain.repository

import com.savings.tracker.domain.model.AppLanguage
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow

/** Theme, currency, and language preferences. */
interface SettingsRepository {
    val themeMode: Flow<ThemeMode>
    val currency: Flow<Currency>
    val language: Flow<AppLanguage>

    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setCurrency(currency: Currency)
    suspend fun setLanguage(language: AppLanguage)
}
