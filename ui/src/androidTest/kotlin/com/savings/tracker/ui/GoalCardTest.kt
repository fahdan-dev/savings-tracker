package com.savings.tracker.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.savings.tracker.domain.model.SavingsGoal
import com.savings.tracker.ui.components.GoalCard
import com.savings.tracker.ui.theme.SavingsTheme
import java.util.Locale
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GoalCardTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun cardShowsGoalNameBalanceAndProgress() {
        val goal = SavingsGoal(
            id = "goal-1",
            name = "Vacation",
            targetAmount = 1_000_000L,
            currentAmount = 250_000L,
            deadlineEpochDay = null,
            isArchived = false,
            createdAt = 1L,
            updatedAt = 1L,
        )

        composeRule.setContent {
            SavingsTheme {
                GoalCard(goal = goal, locale = Locale.US, onClick = {})
            }
        }

        composeRule.onNodeWithTag("goal_card_goal-1").assertIsDisplayed()
        composeRule.onNodeWithText("Vacation").assertIsDisplayed()
        composeRule.onNodeWithText("Rp 250,000").assertIsDisplayed()
        composeRule.onNodeWithText("25%").assertIsDisplayed()
    }
}
