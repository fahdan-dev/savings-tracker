package com.savings.tracker.ui

import androidx.lifecycle.SavedStateHandle
import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.AppLanguage
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.domain.model.Transaction
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.domain.result.DomainResult
import com.savings.tracker.domain.time.TimeProvider
import com.savings.tracker.domain.usecase.*
import com.savings.tracker.ui.dashboard.DashboardUiState
import com.savings.tracker.ui.dashboard.DashboardViewModel
import com.savings.tracker.ui.goalform.GoalFormViewModel
import com.savings.tracker.ui.settings.FakeSavingsRepository
import com.savings.tracker.ui.settings.FakeSettingsRepository
import com.savings.tracker.ui.transaction.TransactionFormViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class FormRegressionTest {
    private val dispatcher = StandardTestDispatcher()
    private val settings = FakeSettingsRepository()
    private val clock = object : TimeProvider {
        var today = 100L
        override fun todayEpochDay() = today
        override fun nowMillis() = 1_000L
    }
    private val goal = SavingsGoal(
        id = "g", name = "Test", targetAmount = 15099, currentAmount = 100,
        deadlineEpochDay = 95, isArchived = false, createdAt = 1, updatedAt = 1, currency = Currency.USD,
    )
    private val store = object : FakeSavingsRepository() {
        var calls = 0
        var fail = false
        val goals = MutableStateFlow(listOf(goal))
        override fun observeGoals() = goals
        override suspend fun getGoal(goalId: String) = goals.value.find { it.id == goalId }
        override suspend fun createGoal(
            name: String, targetAmount: Long, deadlineEpochDay: Long?, now: Long, currency: Currency,
        ): DomainResult<SavingsGoal> {
            calls++
            return DomainResult.Success(goal.copy(name = name, targetAmount = targetAmount, currency = currency))
        }
        override suspend fun recordTransaction(
            goalId: String, type: TransactionType, amount: Long, note: String?, occurredAt: Long,
            now: Long, currency: Currency, calendarDay: Long,
        ): DomainResult<Transaction> {
            calls++
            if (fail) return DomainResult.Failure(DomainError.StorageFailure)
            return DomainResult.Success(Transaction("t", goalId, type, amount, note, occurredAt, now,
                currency = currency, calendarDay = calendarDay))
        }
    }
    private fun form(handle: SavedStateHandle) = GoalFormViewModel(
        handle, ObserveLanguageUseCase(settings), ObserveCurrencyUseCase(settings),
        CreateGoalUseCase(store, clock), UpdateGoalUseCase(store, clock), GetGoalUseCase(store), clock,
    )
    private fun payment(handle: SavedStateHandle) = TransactionFormViewModel(
        handle, ObserveLanguageUseCase(settings), GetGoalUseCase(store), RecordTransactionUseCase(store, clock), clock,
    )
    @Before fun setup() = Dispatchers.setMain(dispatcher)
    @After fun teardown() = Dispatchers.resetMain()

    @Test fun preserveInvalidDraftThenSubmitOnce() = runTest {
        settings.setLanguage(AppLanguage.ENGLISH)
        val handle = SavedStateHandle()
        val vm = form(handle)
        assertTrue(vm.state.value.loading)
        runCurrent()
        vm.onNameChange("Trip")
        vm.selectCurrency(Currency.USD)
        vm.onTargetChange("12.999")
        vm.save()
        assertEquals(0, store.calls)
        val restored = form(handle)
        runCurrent()
        assertEquals("12.999", restored.state.value.targetDigits)
        assertEquals(Currency.USD, restored.state.value.currency)
        assertEquals(DomainError.BadPrecision, restored.state.value.targetError)
        restored.onTargetChange("12.5")
        assertEquals(1250L, restored.state.value.targetAmount)
        repeat(20) { restored.save() }
        assertTrue(restored.state.value.isSaving)
        runCurrent()
        restored.save()
        assertTrue(restored.state.value.saved)
        assertEquals(1, store.calls)
    }

    @Test fun editKeepsOverdueDeadlineButNewDeadlineExpiresAtMidnight() = runTest {
        val existing = form(SavedStateHandle(mapOf("goalId" to "g")))
        settings.setCurrency(Currency.USD)
        val fresh = form(SavedStateHandle())
        runCurrent()
        existing.onNameChange("Updated")
        existing.selectCurrency(Currency.IDR)
        assertEquals(Currency.USD, existing.state.value.currency)
        assertEquals("150,99", existing.state.value.targetDigits)
        assertTrue(existing.state.value.canSubmit)
        existing.onDeadlineSelected(96)
        assertFalse(existing.state.value.canSubmit)
        existing.onDeadlineToggle(false)
        assertTrue(existing.state.value.canSubmit)
        assertEquals(Currency.USD, fresh.state.value.currency)
        fresh.onNameChange("Trip")
        fresh.onTargetChange("1")
        fresh.onDeadlineSelected(100)
        assertTrue(fresh.state.value.canSubmit)
        clock.today++
        fresh.save()
        assertEquals(DomainError.DeadlineInPast, fresh.state.value.deadlineError)
        assertEquals(0, store.calls)
    }

    @Test fun invalidRouteAndMissingGoalBlockWrites() = runTest {
        val bad = payment(SavedStateHandle(mapOf("goalId" to "g", "type" to "TYPO")))
        val missing = form(SavedStateHandle(mapOf("goalId" to "missing")))
        runCurrent()
        assertEquals(DomainError.InvalidType, bad.state.value.submitError)
        assertEquals(DomainError.GoalNotFound, missing.state.value.submitError)
        assertFalse(bad.state.value.canSubmit)
        assertFalse(missing.state.value.canSubmit)
    }

    @Test fun transactionDraftIsPreservedAndFailedSaveCanBeRetried() = runTest {
        val handle = SavedStateHandle(mapOf("goalId" to "g", "type" to "WITHDRAWAL"))
        val first = payment(handle)
        runCurrent()
        first.onAmountChange("-50000")
        assertFalse(first.state.value.canSubmit)
        first.onNoteChange("Test")
        first.onDateSelected(85)
        val vm = payment(handle)
        runCurrent()
        assertEquals("-50000", vm.state.value.amountDigits)
        assertEquals("Test", vm.state.value.note)
        assertEquals(85L, vm.state.value.calendarDay)
        vm.onAmountChange("1,01")
        assertEquals(DomainError.InsufficientBalance, vm.state.value.amountError)
        vm.onAmountChange("0,50")
        store.fail = true
        repeat(10) { vm.save() }
        runCurrent()
        assertEquals(1, store.calls)
        assertEquals(DomainError.StorageFailure, vm.state.value.submitError)
        assertTrue(vm.state.value.canSubmit)
        store.fail = false
        repeat(10) { vm.save() }
        runCurrent()
        assertEquals(2, store.calls)
        assertTrue(vm.state.value.saved)
    }

    @Test fun dashboardMovesTheWholeBalance() = runTest {
        val dashboard = DashboardViewModel(ObserveDashboardUseCase(store))
        backgroundScope.launch { dashboard.state.collect {} }
        runCurrent()
        assertEquals(1, store.goals.subscriptionCount.value)
        assertEquals(100.toBigInteger(), (dashboard.state.value as DashboardUiState.Content).data.totalSavings[Currency.USD])
        store.goals.value = listOf(goal.copy(isArchived = true))
        runCurrent()
        val data = (dashboard.state.value as DashboardUiState.Content).data
        assertTrue(data.totalSavings.isEmpty())
        assertEquals(100.toBigInteger(), data.archivedFunds[Currency.USD])
    }
}
