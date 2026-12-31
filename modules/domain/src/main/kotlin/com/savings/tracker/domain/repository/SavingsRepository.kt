package com.savings.tracker.domain.repository

import com.savings.tracker.domain.model.Currency
import com.savings.tracker.domain.model.GoalDetail
import com.savings.tracker.domain.model.HistorySnapshot
import com.savings.tracker.domain.model.LedgerMismatch
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.domain.model.Transaction
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.domain.result.DomainResult
import kotlinx.coroutines.flow.Flow

/**
 * The only write path into the ledger. Implementations must perform each
 * mutation (ledger insert + cached balance update) inside a single database
 * transaction and must re-check the critical invariants atomically.
 */
interface SavingsRepository {
    fun observeGoals(): Flow<List<SavingsGoal>>
    fun observeGoal(goalId: String): Flow<SavingsGoal?>
    fun observeTransactions(goalId: String? = null): Flow<List<Transaction>>
    fun observeDetail(goalId: String): Flow<GoalDetail?>
    fun observeHistory(): Flow<HistorySnapshot>

    suspend fun confirmCurrency(goalId: String, currency: Currency): DomainResult<Unit>
    suspend fun getGoal(goalId: String): SavingsGoal?
    suspend fun getTransaction(transactionId: String): Transaction?
    suspend fun findReversal(originalTransactionId: String): Transaction?

    suspend fun createGoal(
        name: String,
        targetAmount: Long,
        deadlineEpochDay: Long?,
        now: Long,
        currency: Currency = Currency.IDR,
    ): DomainResult<SavingsGoal>

    suspend fun updateGoal(
        goalId: String,
        name: String,
        targetAmount: Long,
        deadlineEpochDay: Long?,
        now: Long,
        currency: Currency = Currency.IDR,
    ): DomainResult<SavingsGoal>

    suspend fun recordTransaction(
        goalId: String,
        type: TransactionType,
        amount: Long,
        note: String?,
        occurredAt: Long,
        now: Long,
        currency: Currency = Currency.IDR,
        calendarDay: Long = Math.floorDiv(occurredAt, 86_400_000L),
    ): DomainResult<Transaction>

    suspend fun reverseTransaction(
        originalTransactionId: String,
        occurredAt: Long,
        now: Long,
        calendarDay: Long = Math.floorDiv(occurredAt, 86_400_000L),
    ): DomainResult<Transaction>

    suspend fun setArchived(
        goalId: String,
        archived: Boolean,
        now: Long,
    ): DomainResult<Unit>

    suspend fun verifyLedger(): List<LedgerMismatch>
}
