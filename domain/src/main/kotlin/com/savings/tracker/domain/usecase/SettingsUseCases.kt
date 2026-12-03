package com.savings.tracker.domain.usecase

import com.savings.tracker.domain.model.AppLanguage
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.repository.SettingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow

class ObserveCurrencyUseCase @Inject constructor(
    private val repository: SettingsRepository,
) {
    operator fun invoke(): Flow<Currency> = repository.currency
}

class SetCurrencyUseCase @Inject constructor(
    private val repository: SettingsRepository,
) {
    suspend operator fun invoke(currency: Currency) = repository.setCurrency(currency)
}

class ObserveLanguageUseCase @Inject constructor(
    private val repository: SettingsRepository,
) {
    operator fun invoke(): Flow<AppLanguage> = repository.language
}

class SetLanguageUseCase @Inject constructor(
    private val repository: SettingsRepository,
) {
    suspend operator fun invoke(language: AppLanguage) = repository.setLanguage(language)
}
