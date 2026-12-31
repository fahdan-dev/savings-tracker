package com.savings.tracker.domain

import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.domain.result.DomainResult
import com.savings.tracker.domain.usecase.CreateGoalUseCase
import com.savings.tracker.domain.usecase.ObserveDashboardUseCase
import com.savings.tracker.domain.usecase.RecordTransactionUseCase
import com.savings.tracker.domain.usecase.ReverseTransactionUseCase
import com.savings.tracker.domain.usecase.SetGoalArchivedUseCase
import com.savings.tracker.domain.usecase.UpdateGoalUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GoalUseCasesTest {
    private val repository = FakeSavingsRepository()
    private val time = FakeTimeProvider()
    private val createGoal = CreateGoalUseCase(repository, time)
    private val updateGoal = UpdateGoalUseCase(repository, time)

    @Test
    fun `create trims name and uses injected clock`() = runTest {
        val result = createGoal("  Vacation  ", 5_000_000L, time.today + 10)
        val created = result.successOrFail()

        assertEquals("Vacation", created.name)
        assertEquals(5_000_000L, created.targetAmount)
        assertEquals(0L, created.currentAmount)
        assertEquals(time.now, created.createdAt)
    }

    @Test
    fun `create rejects a past deadline`() = runTest {
        val result = createGoal("Vacation", 1_000L, time.today - 1)
        assertEquals(DomainError.DeadlineInPast, result.failureError())
    }

    @Test
    fun `create rejects oversized target`() = runTest {
        val result = createGoal("Vacation", 1_000_000_000_000L, null)
        assertEquals(DomainError.TargetTooLarge, result.failureError())
    }

    @Test
    fun `editing an archived goal requires unarchiving first`() = runTest {
        val goal = createGoal("Vacation", 1_000L, null).successOrFail()
        repository.setArchived(goal.id, true, time.now)

        val result = updateGoal(goal.id, "Renamed", 2_000L, null)
        assertEquals(DomainError.GoalArchived, result.failureError())
    }

    @Test
    fun `editing a missing goal fails`() = runTest {
        assertEquals(
            DomainError.GoalNotFound,
            updateGoal("missing", "Name", 1_000L, null).failureError(),
        )
    }
}

class RecordTransactionUseCaseTest {
    private val repository = FakeSavingsRepository()
    private val time = FakeTimeProvider()
    private val createGoal = CreateGoalUseCase(repository, time)
    private val record = RecordTransactionUseCase(repository, time)

    @Test
    fun `deposit updates the cached balance and appends history`() = runTest {
        val goal = createGoal("Vacation", 1_000_000L, null).successOrFail()

        val result = record(goal.id, TransactionType.DEPOSIT, 250_000L, "  salary  ")
        val transaction = result.successOrFail()

        assertEquals(TransactionType.DEPOSIT, transaction.type)
        assertEquals("salary", transaction.note)
        assertEquals(time.now, transaction.occurredAt)
        assertEquals(250_000L, repository.getGoal(goal.id)!!.currentAmount)
        assertEquals(1, repository.transactions.value.size)
    }

    @Test
    fun `withdrawal cannot exceed the balance`() = runTest {
        val goal = createGoal("Vacation", 1_000_000L, null).successOrFail()
        record(goal.id, TransactionType.DEPOSIT, 100_000L, null)

        val result = record(goal.id, TransactionType.WITHDRAWAL, 100_001L, null)

        assertEquals(DomainError.InsufficientBalance, result.failureError())
        assertEquals(100_000L, repository.getGoal(goal.id)!!.currentAmount)
        assertEquals(1, repository.transactions.value.size)
    }

    @Test
    fun `archived goals reject new transactions`() = runTest {
        val goal = createGoal("Vacation", 1_000_000L, null).successOrFail()
        repository.setArchived(goal.id, true, time.now)

        val result = record(goal.id, TransactionType.DEPOSIT, 1_000L, null)
        assertEquals(DomainError.GoalArchived, result.failureError())
        assertEquals(0, repository.transactions.value.size)
    }

    @Test
    fun `missing goals are rejected`() = runTest {
        assertEquals(
            DomainError.GoalNotFound,
            record("missing", TransactionType.DEPOSIT, 1_000L, null).failureError(),
        )
    }

    @Test
    fun `amount validation runs before writing`() = runTest {
        val goal = createGoal("Vacation", 1_000_000L, null).successOrFail()
        assertEquals(
            DomainError.AmountNotPositive,
            record(goal.id, TransactionType.DEPOSIT, 0L, null).failureError(),
        )
        assertEquals(0, repository.transactions.value.size)
    }
}

class ReverseTransactionUseCaseTest {
    private val repository = FakeSavingsRepository()
    private val time = FakeTimeProvider()
    private val createGoal = CreateGoalUseCase(repository, time)
    private val record = RecordTransactionUseCase(repository, time)
    private val reverse = ReverseTransactionUseCase(repository, time)

    private suspend fun seededGoal(balance: Long): SavingsGoal {
        return createGoal("Vacation", 10_000_000L, null).successOrFail().also { goal ->
            if (balance > 0) {
                repository.recordTransaction(
                    goalId = goal.id,
                    type = TransactionType.DEPOSIT,
                    amount = balance,
                    note = null,
                    occurredAt = time.now,
                    now = time.now,
                )
            }
        }
    }

    @Test
    fun `reversing a deposit appends a withdrawal and restores the balance`() = runTest {
        val goal = seededGoal(500_000L)
        val original = repository.transactions.value.single()

        val reversal = reverse(original.id).successOrFail()

        assertEquals(TransactionType.WITHDRAWAL, reversal.type)
        assertEquals(500_000L, reversal.amount)
        assertEquals(original.id, reversal.reversalOfId)
        assertEquals(0L, repository.getGoal(goal.id)!!.currentAmount)
        assertEquals(2, repository.transactions.value.size)
        assertNotNull(repository.findReversal(original.id))
    }

    @Test
    fun `reversing a withdrawal restores the funds`() = runTest {
        val goal = seededGoal(500_000L)
        val withdrawal = record(goal.id, TransactionType.WITHDRAWAL, 200_000L, null).successOrFail()
        assertEquals(300_000L, repository.getGoal(goal.id)!!.currentAmount)

        val reversal = reverse(withdrawal.id).successOrFail()

        assertEquals(TransactionType.DEPOSIT, reversal.type)
        assertEquals(500_000L, repository.getGoal(goal.id)!!.currentAmount)
    }

    @Test
    fun `a transaction cannot be reversed twice`() = runTest {
        val goal = seededGoal(500_000L)
        val original = repository.transactions.value.single()
        reverse(original.id).successOrFail()

        assertEquals(
            DomainError.AlreadyReversed,
            reverse(original.id).failureError(),
        )
    }

    @Test
    fun `a reversal cannot itself be reversed`() = runTest {
        val goal = seededGoal(500_000L)
        val original = repository.transactions.value.single()
        val reversal = reverse(original.id).successOrFail()

        assertEquals(
            DomainError.CannotReverseReversal,
            reverse(reversal.id).failureError(),
        )
    }

    @Test
    fun `deposit reversal is blocked when funds were already withdrawn`() = runTest {
        val goal = seededGoal(500_000L)
        val original = repository.transactions.value.single()
        record(goal.id, TransactionType.WITHDRAWAL, 400_000L, null)

        assertEquals(
            DomainError.InsufficientBalance,
            reverse(original.id).failureError(),
        )
    }

    @Test
    fun `archived goals cannot reverse transactions`() = runTest {
        val goal = seededGoal(500_000L)
        val original = repository.transactions.value.single()
        repository.setArchived(goal.id, true, time.now)

        assertEquals(
            DomainError.GoalArchived,
            reverse(original.id).failureError(),
        )
    }

    @Test
    fun `missing transactions are rejected`() = runTest {
        assertEquals(
            DomainError.TransactionNotFound,
            reverse("missing").failureError(),
        )
    }
}

class DashboardAndArchiveUseCasesTest {
    private val repository = FakeSavingsRepository()
    private val time = FakeTimeProvider()
    private val createGoal = CreateGoalUseCase(repository, time)
    private val record = RecordTransactionUseCase(repository, time)
    private val setArchived = SetGoalArchivedUseCase(repository, time)
    private val dashboard = ObserveDashboardUseCase(repository)

    @Test
    fun `total savings excludes archived goals`() = runTest {
        val first = createGoal("First", 1_000_000L, null).successOrFail()
        val second = createGoal("Second", 1_000_000L, null).successOrFail()
        record(first.id, TransactionType.DEPOSIT, 100_000L, null)
        record(second.id, TransactionType.DEPOSIT, 250_000L, null)

        setArchived(second.id, true).successOrFail()

        val data = dashboard().first()
        assertEquals(mapOf(Currency.IDR to 100_000L.toBigInteger()), data.totalSavings)
        assertEquals(mapOf(Currency.IDR to 250_000L.toBigInteger()), data.archivedFunds)
        assertEquals(listOf(first.id), data.activeGoals.map { it.id })
    }

    @Test
    fun `total savings stays exact beyond Long`() = runTest {
        repository.goals.value = listOf(
            SavingsGoal(
                id = "first",
                name = "First",
                targetAmount = Long.MAX_VALUE,
                currentAmount = Long.MAX_VALUE,
                deadlineEpochDay = null,
                isArchived = false,
                createdAt = time.now,
                updatedAt = time.now,
            ),
            SavingsGoal(
                id = "second",
                name = "Second",
                targetAmount = Long.MAX_VALUE,
                currentAmount = 1L,
                deadlineEpochDay = null,
                isArchived = false,
                createdAt = time.now,
                updatedAt = time.now,
            ),
        )

        assertEquals(Long.MAX_VALUE.toBigInteger() + 1L.toBigInteger(), dashboard().first().totalSavings[Currency.IDR])
    }

    @Test
    fun `archive always succeeds and unarchive restores writes`() = runTest {
        val goal = createGoal("Goal", 1_000L, null).successOrFail()

        setArchived(goal.id, true).successOrFail()
        assertEquals(true, repository.getGoal(goal.id)!!.isArchived)

        setArchived(goal.id, false).successOrFail()
        assertNull(repository.getGoal(goal.id)!!.takeIf { it.isArchived })
        val deposit = record(goal.id, TransactionType.DEPOSIT, 500L, null)
        assertNull((deposit as? DomainResult.Failure))
    }
}
