package com.savings.tracker.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object DashboardRoute

@Serializable
data object GoalsRoute

@Serializable
data class GoalDetailRoute(val goalId: String)

@Serializable
data object HistoryRoute

@Serializable
data object SettingsRoute

@Serializable
data class GoalFormRoute(val goalId: String? = null)

@Serializable
data class TransactionFormRoute(
    val goalId: String,
    val type: String = "DEPOSIT",
)
