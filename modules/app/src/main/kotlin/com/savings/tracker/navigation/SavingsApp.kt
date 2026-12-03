package com.savings.tracker.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.savings.tracker.BuildConfig
import com.savings.tracker.domain.model.TransactionType
import com.savings.tracker.ui.R
import com.savings.tracker.ui.dashboard.DashboardScreen
import com.savings.tracker.ui.goaldetail.GoalDetailScreen
import com.savings.tracker.ui.goalform.GoalFormScreen
import com.savings.tracker.ui.goals.GoalsScreen
import com.savings.tracker.ui.history.HistoryScreen
import com.savings.tracker.ui.navigation.DashboardRoute
import com.savings.tracker.ui.navigation.GoalDetailRoute
import com.savings.tracker.ui.navigation.GoalFormRoute
import com.savings.tracker.ui.navigation.GoalsRoute
import com.savings.tracker.ui.navigation.HistoryRoute
import com.savings.tracker.ui.navigation.SettingsRoute
import com.savings.tracker.ui.navigation.TransactionFormRoute
import com.savings.tracker.ui.settings.SettingsScreen
import com.savings.tracker.ui.transaction.TransactionFormScreen
import kotlin.reflect.KClass

private enum class TopLevelDestination(
    val route: Any,
    val routeClass: KClass<*>,
    @param:StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    DASHBOARD(DashboardRoute, DashboardRoute::class, R.string.nav_dashboard, Icons.Filled.Home),
    GOALS(GoalsRoute, GoalsRoute::class, R.string.nav_goals, Icons.Filled.Savings),
    HISTORY(HistoryRoute, HistoryRoute::class, R.string.nav_history, Icons.Filled.History),
    SETTINGS(SettingsRoute, SettingsRoute::class, R.string.nav_settings, Icons.Filled.Settings),
}

@Composable
fun SavingsApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination: NavDestination? = backStackEntry?.destination

    val navigateTopLevel: (Any) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                TopLevelDestination.entries.forEach { destination ->
                    val selected = currentDestination
                        ?.hierarchy
                        ?.any { it.hasRoute(destination.routeClass) } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = { navigateTopLevel(destination.route) },
                        icon = { Icon(destination.icon, contentDescription = null) },
                        label = { Text(stringResource(destination.labelRes)) },
                    )
                }
            }
        },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = DashboardRoute,
            modifier = Modifier.padding(padding),
        ) {
            composable<DashboardRoute> {
                DashboardScreen(
                    onCreateGoal = { navController.navigate(GoalFormRoute()) },
                    onGoalClick = { goalId -> navController.navigate(GoalDetailRoute(goalId)) },
                    onSeeAllGoals = { navigateTopLevel(GoalsRoute) },
                )
            }

            composable<GoalsRoute> {
                GoalsScreen(
                    onCreateGoal = { navController.navigate(GoalFormRoute()) },
                    onGoalClick = { goalId -> navController.navigate(GoalDetailRoute(goalId)) },
                )
            }

            composable<GoalDetailRoute> {
                GoalDetailScreen(
                    onBack = { navController.popBackStack() },
                    onEdit = { goalId -> navController.navigate(GoalFormRoute(goalId)) },
                    onDeposit = { goalId ->
                        navController.navigate(
                            TransactionFormRoute(goalId, TransactionType.DEPOSIT.name),
                        )
                    },
                    onWithdraw = { goalId ->
                        navController.navigate(
                            TransactionFormRoute(goalId, TransactionType.WITHDRAWAL.name),
                        )
                    },
                )
            }

            composable<GoalFormRoute> {
                GoalFormScreen(
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() },
                )
            }

            composable<TransactionFormRoute> {
                TransactionFormScreen(
                    onBack = { navController.popBackStack() },
                    onSaved = { navController.popBackStack() },
                )
            }

            composable<HistoryRoute> {
                HistoryScreen(
                    onGoalClick = { goalId -> navController.navigate(GoalDetailRoute(goalId)) },
                )
            }

            composable<SettingsRoute> {
                SettingsScreen(
                    isDebug = BuildConfig.DEBUG,
                    versionName = BuildConfig.VERSION_NAME,
                )
            }
        }
    }
}
