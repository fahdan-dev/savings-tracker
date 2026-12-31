package com.savings.tracker.domain.usecase

import com.savings.tracker.domain.model.DashboardData
import com.savings.tracker.domain.model.GoalDetail
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.domain.repository.SavingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class ObserveDashboardUseCase @Inject constructor(
    private val repository: SavingsRepository,
) {
    operator fun invoke(): Flow<DashboardData> = repository.observeGoals().map(DashboardData::from)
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
    operator fun invoke(goalId: String): Flow<GoalDetail?> = repository.observeDetail(goalId)
}

class ObserveHistoryUseCase @Inject constructor(private val repository: SavingsRepository) {
    operator fun invoke() = repository.observeHistory()
}
