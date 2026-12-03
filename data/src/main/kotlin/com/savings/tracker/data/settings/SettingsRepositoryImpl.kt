package com.savings.tracker.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.savings.tracker.domain.model.AppLanguage
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.ThemeMode
import com.savings.tracker.domain.repository.SettingsRepository
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepositoryImpl(private val context: Context) : SettingsRepository {
    private val themeKey = stringPreferencesKey("theme_mode")
    private val currencyKey = stringPreferencesKey("currency")
    private val languageKey = stringPreferencesKey("language")

    private val preferences: Flow<Preferences> = context.settingsDataStore.data
        .catch { throwable ->
            if (throwable is IOException) emit(emptyPreferences()) else throw throwable
        }

    override val themeMode: Flow<ThemeMode> = preferences.map { stored ->
        stored[themeKey]?.let { value ->
            runCatching { ThemeMode.valueOf(value) }.getOrNull()
        } ?: ThemeMode.SYSTEM
    }

    override val currency: Flow<Currency> = preferences.map { stored ->
        stored[currencyKey]?.let { value ->
            runCatching { Currency.valueOf(value) }.getOrNull()
        } ?: Currency.IDR
    }

    override val language: Flow<AppLanguage> = preferences.map { stored ->
        stored[languageKey]?.let { value ->
            runCatching { AppLanguage.valueOf(value) }.getOrNull()
        } ?: deviceLanguage()
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        context.settingsDataStore.edit { preferences ->
            preferences[themeKey] = mode.name
        }
    }

    override suspend fun setCurrency(currency: Currency) {
        context.settingsDataStore.edit { preferences ->
            preferences[currencyKey] = currency.name
        }
    }

    override suspend fun setLanguage(language: AppLanguage) {
        context.settingsDataStore.edit { preferences ->
            preferences[languageKey] = language.name
        }
    }

    /** Fresh installs inherit the app's current locale (Indonesian by default). */
    private fun deviceLanguage(): AppLanguage {
        val locales = context.resources.configuration.locales
        if (locales.isEmpty) return AppLanguage.INDONESIAN
        return when (locales[0].language) {
            "en" -> AppLanguage.ENGLISH
            else -> AppLanguage.INDONESIAN
        }
    }
}
