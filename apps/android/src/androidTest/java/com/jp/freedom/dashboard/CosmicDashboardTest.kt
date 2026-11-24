package com.jp.freedom.dashboard

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jp.freedom.ui.FocusTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class CosmicDashboardTest {
    @get:Rule val compose = createComposeRule()

    @Test fun dashboardKeepsDaySelectionNavigationAndAnchoredSessionAction() {
        var tomorrow by mutableStateOf(false)
        var reviews = 0
        var tasks = 0
        var settings = 0
        var sessions = 0
        compose.setContent {
            FocusTheme {
                CosmicDashboard(
                    date = LocalDate.of(2026,11,24).plusDays(if (tomorrow) 1 else 0),
                    tomorrow = tomorrow, studiedMinutes = if (tomorrow) 0 else 90, goalMinutes = 180,
                    accessibilityEnabled = false, sessionAction = "Start session",
                    onSettings = { settings++ }, onTasks = { tasks++ }, onSession = { sessions++ },
                    onReview = { reviews++ }, onToday = { tomorrow = false }, onTomorrow = { tomorrow = true },
                )
            }
        }
        compose.onNodeWithText("24 November").assertExists()
        compose.onNodeWithText("1:30").assertExists()
        compose.onNodeWithContentDescription("Open daily review").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1,reviews) }
        compose.onNodeWithText("Tomorrow").performScrollTo().performClick()
        compose.onNodeWithText("25 November").assertExists()
        compose.onNodeWithText("0:00").assertExists()
        compose.onNodeWithText("Today").performClick()
        compose.onNodeWithText("1:30").assertExists()
        compose.onNodeWithText("Tasks").performScrollTo().performClick()
        compose.onNodeWithText("Settings").performScrollTo().performClick()
        val action = compose.onNodeWithText("Start session")
        action.assertIsDisplayed().performClick()
        val button = action.fetchSemanticsNode().boundsInRoot
        val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue("Session action remains near the bottom while content scrolls", button.bottom > root.height*.8f)
        compose.runOnIdle { assertEquals(1,tasks); assertEquals(1,settings); assertEquals(1,sessions) }
        compose.onNodeWithText("Review day").assertDoesNotExist()
    }

    @Test fun zeroGoalAndPendingReviewRemainUsable() {
        var opened = false
        compose.setContent { FocusTheme {
            CosmicDashboard(LocalDate.of(2026,11,24), false, 0, 0, true, "Review session", {}, {}, { opened = true }, {}, {}, {})
        } }
        compose.onNodeWithText("Review session").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(opened) }
        compose.onNodeWithText("Enable accessibility to block distracting apps during a session.").assertDoesNotExist()
    }
}
