package com.jp.freedom.ui

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jp.freedom.domain.AllowedAppsList
import com.jp.freedom.domain.FocusArea
import com.jp.freedom.domain.SessionTaskSnapshot
import com.jp.freedom.domain.StudySessionState
import com.jp.freedom.domain.StudyTimerSession
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SessionReviewTasksTest {
    @get:Rule val compose = createComposeRule()

    @Test fun selectedTasksHaveIndependentUncheckedCompletionControls() {
        var savedTaskIds: Set<String>? = null
        val pending = StudyTimerSession(
            id = "review-two-tasks",
            taskName = "Read chapter",
            taskId = "read",
            durationMillis = Duration.ofMinutes(60).toMillis(),
            allowedAppsListId = AllowedAppsList.ESSENTIALS_ID,
            allowedAppsListName = AllowedAppsList.ESSENTIALS.name,
            startedAt = Instant.parse("2026-11-10T12:00:00Z"),
            endedAt = Instant.parse("2026-11-10T12:17:00Z"),
            actualMillis = Duration.ofMinutes(17).toMillis(),
            state = StudySessionState.PENDING_REVIEW,
            focusAreaId = "math",
            selectedTasks = listOf(
                SessionTaskSnapshot("read", "Read chapter"),
                SessionTaskSnapshot("practice", "Solve exercises"),
            ),
        )
        compose.setContent {
            FocusTheme {
                StudyTimerScreen(
                    session = null,
                    pendingReview = pending,
                    focusAreas = listOf(FocusArea("math", "Math")),
                    tasks = emptyList(),
                    notificationPermissionDenied = false,
                    selectedAllowedAppsList = AllowedAppsList.ESSENTIALS,
                    onBack = {}, onStart = { _, _, _, _ -> }, onCreateTask = { true },
                    onOpenAllowedAppsLists = {}, onStop = {}, onResumeSession = {},
                    onOpenFocusAreaSettings = {}, onReview = { _, _ -> },
                    onReviewTasks = { _, taskIds -> savedTaskIds = taskIds }, onEndBreak = {},
                )
            }
        }

        compose.onNodeWithContentDescription("Complete Read chapter").assertIsOff()
        compose.onNodeWithContentDescription("Complete Solve exercises").assertIsOff()
        compose.onNodeWithContentDescription("Complete Read chapter").performClick().assertIsOn()
        compose.onNodeWithContentDescription("Complete Solve exercises").assertIsOff()
        compose.onNodeWithContentDescription("Complete Solve exercises").performClick().assertIsOn()
        compose.onNodeWithContentDescription("Complete Solve exercises").performClick().assertIsOff()
        compose.onNodeWithText("Save review").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(setOf("read"), savedTaskIds) }
    }
}
