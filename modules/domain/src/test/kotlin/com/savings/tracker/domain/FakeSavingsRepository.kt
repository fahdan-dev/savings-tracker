package com.savings.tracker.domain

import com.savings.tracker.domain.error.DomainError
import com.savings.tracker.domain.ledger.LedgerMath
import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.GoalDetail
import com.savings.tracker.domain.model.HistorySnapshot
import com.savings.tracker.domain.model.LedgerMismatch
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.domain.model.Transaction
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.domain.repository.SavingsRepository
import com.savings.tracker.domain.result.DomainResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.util.UUID

class FakeSavingsRepository : SavingsRepository {
    val goals = MutableStateFlow<List<SavingsGoal>>(emptyList())
    val transactions = MutableStateFlow<List<Transaction>>(emptyList())

    override fun observeGoals(): Flow<List<SavingsGoal>> = goals

    override fun observeGoal(goalId: String): Flow<SavingsGoal?> =
        goals.map { list -> list.firstOrNull { it.id == goalId } }

    override fun observeTransactions(goalId: String?): Flow<List<Transaction>> =
        transactions.map { list ->
            if (goalId == null) list else list.filter { it.goalId == goalId }
        }

    override fun observeDetail(goalId: String) = goals.map {
        getGoal(goalId)?.let { goal -> GoalDetail(goal, transactions.value.filter { it.goalId == goalId }) }
    }
    override fun observeHistory() = goals.map { HistorySnapshot(it, transactions.value) }
    override suspend fun confirmCurrency(goalId: String, currency: Currency): DomainResult<Unit> = error("unused")

    override suspend fun getGoal(goalId: String): SavingsGoal? =
        goals.value.firstOrNull { it.id == goalId }

    override suspend fun getTransaction(transactionId: String): Transaction? =
        transactions.value.firstOrNull { it.id == transactionId }

    override suspend fun findReversal(originalTransactionId: String): Transaction? =
        transactions.value.firstOrNull { it.reversalOfId == originalTransactionId }

    override suspend fun createGoal(
        name: String,
        targetAmount: Long,
        deadlineEpochDay: Long?,
        now: Long,
        currency: Currency,
    ): DomainResult<SavingsGoal> {
        val goal = SavingsGoal(
            id = UUID.randomUUID().toString(),
            name = name,
            currency = currency,
            targetAmount = targetAmount,
            currentAmount = 0L,
            deadlineEpochDay = deadlineEpochDay,
            isArchived = false,
            createdAt = now,
            updatedAt = now,
        )
        goals.update { it + goal }
        return DomainResult.Success(goal)
    }

    override suspend fun updateGoal(
        goalId: String,
        name: String,
        targetAmount: Long,
        deadlineEpochDay: Long?,
        now: Long,
        currency: Currency,
    ): DomainResult<SavingsGoal> {
        val goal = getGoal(goalId) ?: return DomainResult.Failure(DomainError.GoalNotFound)
        if (goal.isArchived) return DomainResult.Failure(DomainError.GoalArchived)
        val updated = goal.copy(
            name = name,
            currency = currency,
            targetAmount = targetAmount,
            deadlineEpochDay = deadlineEpochDay,
            updatedAt = now,
        )
        goals.update { list -> list.map { if (it.id == goalId) updated else it } }
        return DomainResult.Success(updated)
    }

    override suspend fun recordTransaction(
        goalId: String,
        type: TransactionType,
        amount: Long,
        note: String?,
        occurredAt: Long,
        now: Long,
        currency: Currency,
        calendarDay: Long,
    ): DomainResult<Transaction> {
        val goal = getGoal(goalId) ?: return DomainResult.Failure(DomainError.GoalNotFound)
        if (goal.isArchived) return DomainResult.Failure(DomainError.GoalArchived)
        val newBalance = try {
            LedgerMath.applyToBalance(goal.currentAmount, type, amount)
        } catch (_: ArithmeticException) {
            return DomainResult.Failure(DomainError.Overflow)
        }
        if (newBalance < 0L) return DomainResult.Failure(DomainError.InsufficientBalance)

        val transaction = Transaction(
            id = UUID.randomUUID().toString(),
            goalId = goalId,
            type = type,
            amount = amount,
            note = note,
            occurredAt = occurredAt,
            calendarDay = calendarDay,
            currency = goal.currency,
            createdAt = now,
        )
        transactions.update { it + transaction }
        goals.update { list ->
            list.map {
                if (it.id == goalId) it.copy(currentAmount = newBalance, updatedAt = now) else it
            }
        }
        return DomainResult.Success(transaction)
    }

    override suspend fun reverseTransaction(
        originalTransactionId: String,
        occurredAt: Long,
        now: Long,
        calendarDay: Long,
    ): DomainResult<Transaction> {
        val original = getTransaction(originalTransactionId)
            ?: return DomainResult.Failure(DomainError.TransactionNotFound)
        if (original.reversalOfId != null) {
            return DomainResult.Failure(DomainError.CannotReverseReversal)
        }
        val goal = getGoal(original.goalId)
            ?: return DomainResult.Failure(DomainError.GoalNotFound)
        if (goal.isArchived) return DomainResult.Failure(DomainError.GoalArchived)
        if (findReversal(original.id) != null) {
            return DomainResult.Failure(DomainError.AlreadyReversed)
        }

        val reversalType = LedgerMath.reversalType(original.type)
        val newBalance = try {
            LedgerMath.applyToBalance(goal.currentAmount, reversalType, original.amount)
        } catch (_: ArithmeticException) {
            return DomainResult.Failure(DomainError.Overflow)
        }
        if (newBalance < 0L) return DomainResult.Failure(DomainError.InsufficientBalance)

        val reversal = Transaction(
            id = UUID.randomUUID().toString(),
            goalId = goal.id,
            type = reversalType,
            amount = original.amount,
            note = null,
            occurredAt = occurredAt,
            calendarDay = calendarDay,
            currency = goal.currency,
            createdAt = now,
            reversalOfId = original.id,
        )
        transactions.update { it + reversal }
        goals.update { list ->
            list.map {
                if (it.id == goal.id) it.copy(currentAmount = newBalance, updatedAt = now) else it
            }
        }
        return DomainResult.Success(reversal)
    }

    override suspend fun setArchived(
        goalId: String,
        archived: Boolean,
        now: Long,
    ): DomainResult<Unit> {
        val goal = getGoal(goalId) ?: return DomainResult.Failure(DomainError.GoalNotFound)
        goals.update { list ->
            list.map {
                if (it.id == goalId) goal.copy(isArchived = archived, updatedAt = now) else it
            }
        }
        return DomainResult.Success(Unit)
    }

    override suspend fun verifyLedger(): List<LedgerMismatch> = goals.value.mapNotNull { goal ->
        val ledger = transactions.value
            .filter { it.goalId == goal.id }
            .sumOf { LedgerMath.signedAmount(it.type, it.amount) }
        if (ledger == goal.currentAmount) {
            null
        } else {
            LedgerMismatch(goal.id, goal.name, goal.currentAmount, ledger.toBigInteger(), goal.currency)
        }
    }
}
