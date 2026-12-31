package com.savings.tracker.ui.settings

import com.savings.tracker.domain.model.AppLanguage
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.GoalDetail
import com.savings.tracker.domain.model.HistorySnapshot
import com.savings.tracker.domain.model.LedgerMismatch
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.domain.model.ThemeMode
import com.savings.tracker.domain.model.Transaction
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.domain.repository.SavingsRepository
import com.savings.tracker.domain.repository.SettingsRepository
import com.savings.tracker.domain.result.DomainResult
import com.savings.tracker.domain.usecase.ObserveCurrencyUseCase
import com.savings.tracker.domain.usecase.ObserveLanguageUseCase
import com.savings.tracker.domain.usecase.ObserveThemeModeUseCase
import com.savings.tracker.domain.usecase.SetCurrencyUseCase
import com.savings.tracker.domain.usecase.SetLanguageUseCase
import com.savings.tracker.domain.usecase.SetThemeModeUseCase
import com.savings.tracker.domain.usecase.VerifyLedgerUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `selecting a theme calls the set-theme use case exactly once`() {
        val settings = FakeSettingsRepository()
        val viewModel = createViewModel(settings)

        viewModel.setThemeMode(ThemeMode.DARK)

        assertEquals(listOf(ThemeMode.DARK), settings.themeWrites)
    }

    @Test
    fun `selecting a currency persists it`() {
        val settings = FakeSettingsRepository()
        val viewModel = createViewModel(settings)

        viewModel.setCurrency(Currency.USD)

        assertEquals(listOf(Currency.USD), settings.currencyWrites)
    }

    @Test
    fun `selecting a language persists it`() {
        val settings = FakeSettingsRepository()
        val viewModel = createViewModel(settings)

        viewModel.setLanguage(AppLanguage.ENGLISH)

        assertEquals(listOf(AppLanguage.ENGLISH), settings.languageWrites)
    }

    @Test
    fun failedPreferenceWriteCanBeRetried() {
        val settings = FakeSettingsRepository()
        val viewModel = createViewModel(settings)
        settings.failWrite = true
        viewModel.setCurrency(Currency.USD)
        assertEquals(true, viewModel.writeFailed.value)
        assertEquals(emptyList<Currency>(), settings.currencyWrites)

        settings.failWrite = false
        viewModel.setCurrency(Currency.USD)
        assertEquals(false, viewModel.writeFailed.value)
        assertEquals(listOf(Currency.USD), settings.currencyWrites)
    }

    private fun createViewModel(settings: FakeSettingsRepository) = SettingsViewModel(
        observeThemeMode = ObserveThemeModeUseCase(settings),
        observeCurrency = ObserveCurrencyUseCase(settings),
        observeLanguage = ObserveLanguageUseCase(settings),
        setThemeModeUseCase = SetThemeModeUseCase(settings),
        setCurrencyUseCase = SetCurrencyUseCase(settings),
        setLanguageUseCase = SetLanguageUseCase(settings),
        verifyLedger = VerifyLedgerUseCase(FakeSavingsRepository()),
    )
}

internal class FakeSettingsRepository : SettingsRepository {
    var failWrite = false
    val themeWrites = mutableListOf<ThemeMode>()
    val currencyWrites = mutableListOf<Currency>()
    val languageWrites = mutableListOf<AppLanguage>()

    private val themeState = MutableStateFlow(ThemeMode.SYSTEM)
    private val currencyState = MutableStateFlow(Currency.IDR)
    private val languageState = MutableStateFlow(AppLanguage.INDONESIAN)

    override val themeMode: Flow<ThemeMode> = themeState
    override val currency: Flow<Currency> = currencyState
    override val language: Flow<AppLanguage> = languageState

    override suspend fun setThemeMode(mode: ThemeMode) {
        themeWrites += mode
        themeState.value = mode
    }

    override suspend fun setCurrency(currency: Currency) {
        if (failWrite) throw java.io.IOException("test storage failure")
        currencyWrites += currency
        currencyState.value = currency
    }

    override suspend fun setLanguage(language: AppLanguage) {
        languageWrites += language
        languageState.value = language
    }
}

internal open class FakeSavingsRepository : SavingsRepository {
    override fun observeGoals(): Flow<List<SavingsGoal>> = emptyFlow()

    override fun observeGoal(goalId: String): Flow<SavingsGoal?> = emptyFlow()

    override fun observeTransactions(goalId: String?): Flow<List<Transaction>> = emptyFlow()

    override fun observeDetail(goalId: String): Flow<GoalDetail?> = emptyFlow()
    override fun observeHistory(): Flow<HistorySnapshot> = emptyFlow()
    override suspend fun confirmCurrency(goalId: String, currency: Currency): DomainResult<Unit> = error("unused")

    override suspend fun getGoal(goalId: String): SavingsGoal? = null

    override suspend fun getTransaction(transactionId: String): Transaction? = null

    override suspend fun findReversal(originalTransactionId: String): Transaction? = null

    override suspend fun createGoal(
        name: String,
        targetAmount: Long,
        deadlineEpochDay: Long?,
        now: Long,
        currency: Currency,
    ): DomainResult<SavingsGoal> = error("unused")

    override suspend fun updateGoal(
        goalId: String,
        name: String,
        targetAmount: Long,
        deadlineEpochDay: Long?,
        now: Long,
        currency: Currency,
    ): DomainResult<SavingsGoal> = error("unused")

    override suspend fun recordTransaction(
        goalId: String,
        type: TransactionType,
        amount: Long,
        note: String?,
        occurredAt: Long,
        now: Long,
        currency: Currency,
        calendarDay: Long,
    ): DomainResult<Transaction> = error("unused")

    override suspend fun reverseTransaction(
        originalTransactionId: String,
        occurredAt: Long,
        now: Long,
        calendarDay: Long,
    ): DomainResult<Transaction> = error("unused")

    override suspend fun setArchived(
        goalId: String,
        archived: Boolean,
        now: Long,
    ): DomainResult<Unit> = error("unused")

    override suspend fun verifyLedger(): List<LedgerMismatch> = emptyList()
}
