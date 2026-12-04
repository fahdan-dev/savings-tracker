package com.savings.tracker.domain.usecase

import com.savings.tracker.domain.model.DashboardData
import com.savings.tracker.domain.model.GoalDetail
import com.savings.tracker.domain.model.HistoryEntry
import com.savings.tracker.domain.model.Money
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.domain.repository.SavingsRepository
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class ObserveDashboardUseCase @Inject constructor(
    private val repository: SavingsRepository,
) {
    operator fun invoke(): Flow<DashboardData> = combine(
        repository.observeGoals(),
        repository.observeArchivedFunds(),
    ) { goals, archivedFunds ->
        val active = goals.filter { it.isActive }.sortedByDescending { it.updatedAt }
        DashboardData(
            totalSavings = Money.sumSaturating(active.map { it.currentAmount }),
            archivedFunds = archivedFunds,
            activeGoals = active,
        )
    }
}

class ObserveGoalsUseCase @Inject constructor(
    private val repository: SavingsRepository,
) {
    operator fun invoke(): Flow<List<SavingsGoal>> = repository.observeGoals()
}

class GetGoalUseCase @Inject constructor(
    private val repository: SavingsRepository,
) {
    suspend operator fun invoke(goalId: String): SavingsGoal? = repository.getGoal(goalId)
}

class ObserveGoalDetailUseCase @Inject constructor(
    private val repository: SavingsRepository,
) {
    operator fun invoke(goalId: String): Flow<GoalDetail?> = combine(
        repository.observeGoal(goalId),
        repository.observeTransactions(goalId),
    ) { goal, transactions ->
        goal?.let { GoalDetail(goal = it, transactions = transactions) }
    }
}

class ObserveHistoryUseCase @Inject constructor(
    private val repository: SavingsRepository,
) {
    operator fun invoke(): Flow<List<HistoryEntry>> = combine(
        repository.observeTransactions(),
        repository.observeGoals(),
    ) { transactions, goals ->
        val names = goals.associate { it.id to it.name }
        val byId = transactions.associateBy { it.id }
        transactions.map { transaction ->
            HistoryEntry(
                transaction = transaction,
                goalName = names[transaction.goalId].orEmpty(),
                original = transaction.reversalOfId?.let(byId::get),
            )
        }
    }
}
