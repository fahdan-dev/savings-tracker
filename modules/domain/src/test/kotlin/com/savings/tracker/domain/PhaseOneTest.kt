package com.savings.tracker.domain

import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.AppLanguage.ENGLISH
import com.savings.tracker.domain.model.AppLanguage.INDONESIAN
import com.savings.tracker.domain.model.Currency.IDR
import com.savings.tracker.domain.model.Currency.USD
import com.savings.tracker.domain.model.DashboardData
import com.savings.tracker.domain.model.Money
import com.savings.tracker.domain.model.TransactionType.DEPOSIT
import com.savings.tracker.domain.model.TransactionType.WITHDRAWAL
import com.savings.tracker.domain.repository.SavingsRepository
import com.savings.tracker.domain.result.DomainResult
import com.savings.tracker.domain.usecase.*
import com.savings.tracker.domain.validation.MoneyInput
import com.savings.tracker.domain.validation.TransactionValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class PhaseOneTest {
    private val store = FakeSavingsRepository()
    private val time = FakeTimeProvider()
    private val create = CreateGoalUseCase(store, time)
    private val edit = UpdateGoalUseCase(store, time)
    private val record = RecordTransactionUseCase(store, time)

    @Test fun blankIsNotZeroAndPaddingDoesNotConsumeTheLimit() {
        assertEquals(DomainResult.Success(null), MoneyInput.parse(" \t", IDR, ENGLISH))
        assertEquals(DomainError.AmountNotPositive, MoneyInput.parse("000", IDR, ENGLISH).failureError())
        assertEquals(DomainError.TargetNotPositive, MoneyInput.parse("0.00", USD, ENGLISH, true).failureError())
        for (raw in listOf("10000", "0000010000", " 10000\n", "10.000", "0".repeat(120) + "10000")) {
            assertEquals(Money(10000, IDR), MoneyInput.parse(raw, IDR, INDONESIAN).successOrFail())
        }
        assertEquals(Money(15, IDR), MoneyInput.parse("0000000000015", IDR, INDONESIAN).successOrFail())
    }

    @Test fun localeAndUnitAreIndependent() {
        assertEquals(Money(1000000, IDR), MoneyInput.parse("1.000.000", IDR, INDONESIAN).successOrFail())
        assertEquals(Money(1000000, IDR), MoneyInput.parse("1,000,000", IDR, ENGLISH).successOrFail())
        assertEquals(Money(100005, USD), MoneyInput.parse("1.000,05", USD, INDONESIAN).successOrFail())
        for (text in listOf("12.50", "12.5", " 0012.50 ")) {
            assertEquals(Money(1250, USD), MoneyInput.parse(text, USD, ENGLISH).successOrFail())
        }
        assertEquals(Money(1, USD), MoneyInput.parse("0.01", USD, ENGLISH).successOrFail())
        assertEquals(Money(15099, USD), MoneyInput.parse("150.99", USD, ENGLISH).successOrFail())
    }

    @Test fun malformedPastesAndIncompleteEditsNeverProduceMoney() {
        for (text in listOf("-50000", "+3", "1e10", "100abc500", "12 34", "1\n2", "１", "−9",
                "1,00,000", "1,23", "1,234,", "2.", ".50", "0,123", "1.000,50", "12.999", "1..2")) {
            assertTrue(text, MoneyInput.parse(text, USD, ENGLISH) is DomainResult.Failure)
        }
        assertEquals(DomainError.BadGrouping, MoneyInput.parse("1.00.000", IDR, INDONESIAN).failureError())
        assertEquals(DomainError.BadPrecision, MoneyInput.parse("12,50", IDR, INDONESIAN).failureError())
    }

    @Test fun exactLimitsAndStorageOverflowAreDifferentErrors() {
        for (unit in listOf(IDR, USD)) {
            for (target in listOf(true, false)) {
                val limit = MoneyInput.parse("999999999999", unit, ENGLISH, target)
                assertEquals(Money(unit.maxMinor, unit), limit.successOrFail())
                val error = if (target) DomainError.TargetTooLarge else DomainError.AmountTooLarge
                assertEquals(error, MoneyInput.parse("1234567890123", unit, ENGLISH, target).failureError())
                assertEquals(DomainError.Overflow, MoneyInput.parse("9".repeat(40), unit, ENGLISH, target).failureError())
            }
        }
        assertEquals(DomainError.AmountTooLarge, MoneyInput.parse("999999999999.01", USD, ENGLISH).failureError())
    }

    @Test fun moneyCannotWrapOrMix() {
        assertEquals(Money(100, USD), Money.fromWhole(1, USD))
        assertThrows(ArithmeticException::class.java) { Money.fromWhole(Long.MAX_VALUE, USD) }
        assertThrows(ArithmeticException::class.java) { Money(Long.MAX_VALUE, IDR) + Money(1, IDR) }
        assertThrows(ArithmeticException::class.java) { Money(Long.MIN_VALUE, IDR) - Money(1, IDR) }
        assertThrows(IllegalArgumentException::class.java) { Money(1, USD) + Money(1, IDR) }
        assertThrows(IllegalArgumentException::class.java) { Money(1, IDR) - Money(1, USD) }
    }

    @Test fun reversingWithdrawalCannotOverflowOrChangeUnit() {
        val full = goal(current = Long.MAX_VALUE).copy(currency = USD)
        val original = transaction(type = WITHDRAWAL, amount = 1).copy(currency = USD)
        assertEquals(DomainError.Overflow, TransactionValidator.validateReversal(full, original, false).failureError())
        val wrong = original.copy(currency = IDR)
        assertEquals(DomainError.CurrencyMismatch, TransactionValidator.validateReversal(full, wrong, false).failureError())
        val exact = full.copy(currentAmount = Long.MAX_VALUE - 1)
        assertTrue(TransactionValidator.validateReversal(exact, original, false) is DomainResult.Success)
    }

    @Test fun readErrorsAreDifferentFromMissingGoalsAndCancellation() = runTest {
        val broken = object : SavingsRepository by store {
            override suspend fun getGoal(goalId: String) = when (goalId) {
                "cancel" -> throw CancellationException("cancelled")
                "failure" -> error("unreadable")
                else -> null
            }
        }
        val write = RecordTransactionUseCase(broken, time)
        assertEquals(DomainError.GoalNotFound, write("absent", DEPOSIT, 5, null).failureError())
        assertEquals(DomainError.StorageFailure, write("failure", DEPOSIT, 5, null).failureError())
        try {
            write("cancel", DEPOSIT, 5, null)
            fail("Cancellation must propagate")
        } catch (expected: CancellationException) {
            assertEquals("cancelled", expected.message)
        }
        assertTrue(store.transactions.value.isEmpty())
    }

    @Test fun persistedDeadlineAloneCanBeRetained() = runTest {
        val today = time.today
        assertEquals(DomainError.DeadlineInPast, create("A", 2, today - 1).failureError())
        create("Future", 3, today + 1).successOrFail()
        val id = create("A", 2, today).successOrFail().id
        time.today += 5
        assertEquals("B", edit(id, "B", 2, today).successOrFail().name)
        assertEquals(4L, edit(id, "B", 4, today).successOrFail().targetAmount)
        assertEquals(DomainError.DeadlineInPast, edit(id, "B", 4, today + 1).failureError())
        assertNull(edit(id, "B", 4, null).successOrFail().deadlineEpochDay)
        assertEquals(DomainError.DeadlineInPast, edit(id, "B", 4, today).failureError())
        assertEquals(today + 8, edit(id, "B", 4, today + 8).successOrFail().deadlineEpochDay)
        assertEquals(DomainError.InvalidDate, edit(id, "B", 4, Long.MAX_VALUE).failureError())
    }

    @Test fun currencyMismatchCannotMutateStoredBalance() = runTest {
        val id = create("USD", 100, null, USD).successOrFail().id
        assertEquals(DomainError.CurrencyMismatch, record(id, DEPOSIT, 10, null, currency = IDR).failureError())
        assertEquals(DomainError.CurrencyMismatch, edit(id, "X", 1, null, IDR).failureError())
        assertEquals(0L, store.getGoal(id)!!.currentAmount)
        assertTrue(store.transactions.value.isEmpty())
    }

    @Test fun exactBucketsRemainIndependentAndUnconfirmedAmountsAreExcluded() {
        val rows = (0..3).map { goal(id = it.toString(), current = Long.MAX_VALUE, archived = it >= 2) }
        val totals = DashboardData.from(rows + goal("old", current = 100).copy(currency = null))
        val expected = Long.MAX_VALUE.toBigInteger().shiftLeft(1)
        assertEquals(mapOf(IDR to expected), totals.totalSavings)
        assertEquals(mapOf(IDR to expected), totals.archivedFunds)
        assertEquals(1, totals.unconfirmedCount)
    }

    @Test fun dashboardUsesOneSubscriptionEvenDuringRapidMoves() = runTest {
        val observe = ObserveDashboardUseCase(store)
        val states = mutableListOf<DashboardData>()
        val collector = launch(start = CoroutineStart.UNDISPATCHED) { observe().toList(states) }
        assertEquals(1, store.goals.subscriptionCount.value)
        assertTrue(states.single().activeGoals.isEmpty())
        val id = create("A", 200, null).successOrFail().id
        val other = create("B", 500, null, USD).successOrFail().id
        record(other, DEPOSIT, 125, null, currency = USD).successOrFail()
        record(id, DEPOSIT, 90, null).successOrFail()
        runCurrent()
        val debit = record(id, WITHDRAWAL, 40, null).successOrFail()
        runCurrent()
        assertEquals(50.toBigInteger(), states.last().totalSavings[IDR])
        ReverseTransactionUseCase(store, time)(debit.id).successOrFail()
        runCurrent()
        val start = states.lastIndex
        repeat(100) {
            store.setArchived(id, it % 2 == 0, time.now)
            if (it % 3 == 0) runCurrent()
        }
        runCurrent()
        assertTrue(states.any { IDR in it.archivedFunds })
        states.drop(start).forEach {
            assertEquals(listOf(90.toBigInteger()), listOfNotNull(it.totalSavings[IDR], it.archivedFunds[IDR]))
            assertEquals(125.toBigInteger(), it.totalSavings[USD])
        }
        collector.cancelAndJoin()
        assertEquals(0, store.goals.subscriptionCount.value)
        assertEquals(states.last(), observe().first())
    }

    @Test fun selectedDaySurvivesZoneChangesIncludingDst() = runTest {
        val id = create("Dates", 3, null).successOrFail().id
        for (date in listOf("2024-03-10", "2024-11-03").map { LocalDate.parse(it) }) {
            for (zone in listOf("Asia/Jakarta", "Asia/Makassar", "Asia/Jayapura", "UTC", "America/New_York", "Asia/Tokyo")) {
                time.now = date.atStartOfDay(ZoneId.of(zone)).toInstant().toEpochMilli()
                val tx = record(id, DEPOSIT, 1, null, calendarDay = date.toEpochDay()).successOrFail()
                assertEquals(date, LocalDate.ofEpochDay(tx.displayDay))
                assertEquals(time.now, tx.createdAt)
            }
        }
        assertEquals(-1L, transaction().copy(occurredAt = -1L).displayDay)
        assertEquals(DomainError.InvalidDate, record(id, DEPOSIT, 1, null, calendarDay = Long.MAX_VALUE).failureError())
    }
}
