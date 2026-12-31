package com.savings.tracker.domain.model

import java.math.BigInteger

data class DashboardData(
    val totalSavings: Map<Currency, BigInteger>,
    val archivedFunds: Map<Currency, BigInteger>,
    val activeGoals: List<SavingsGoal>,
    val unconfirmedCount: Int,
) {
    companion object {
        fun from(goals: List<SavingsGoal>): DashboardData {
            val active = mutableListOf<SavingsGoal>()
            val savings = linkedMapOf<Currency, BigInteger>()
            val archived = linkedMapOf<Currency, BigInteger>()
            var pending = 0
            for (goal in goals) {
                if (goal.isActive) active.add(goal)
                val unit = goal.currency
                if (unit == null) {
                    pending++
                    continue
                }
                require(goal.currentAmount >= 0)
                val totals = if (goal.isActive) savings else archived
                totals[unit] = (totals[unit] ?: BigInteger.ZERO) + goal.currentAmount.toBigInteger()
            }
            active.sortByDescending { it.updatedAt }
            return DashboardData(savings, archived, active, pending)
        }
    }
}

data class GoalDetail(val goal: SavingsGoal, val transactions: List<Transaction>)

data class HistorySnapshot(val goals: List<SavingsGoal>, val transactions: List<Transaction>) {
    fun entries(): List<HistoryEntry> {
        val names = goals.associate { it.id to it.name }
        val byId = transactions.associateBy { it.id }
        return transactions.map {
            HistoryEntry(it, names.getValue(it.goalId), it.reversalOfId?.let(byId::get))
        }
    }
}
