package com.savings.tracker.domain.model

data class DashboardData(
    val totalSavings: Long,
    val archivedFunds: Long,
    val activeGoals: List<SavingsGoal>,
)

data class GoalDetail(
    val goal: SavingsGoal,
    val transactions: List<Transaction>,
)
