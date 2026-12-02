package com.jp.freedom.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jp.freedom.domain.AllowedAppsList
import com.jp.freedom.domain.FocusArea
import com.jp.freedom.domain.StudySessionState
import com.jp.freedom.domain.StudyTimerSession
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SessionEndConfirmationTest {
    @get:Rule val compose = createComposeRule()

    @Test fun endOpensLiveConfirmationKeepStudyingContinuesAndConfirmOpensReview() {
        val startedAt = Instant.parse("2026-11-10T12:00:00Z")
        val now = mutableStateOf(startedAt.plus(Duration.ofMinutes(15)))
        var stopRequests = 0
        val session = StudyTimerSession.start("Read chapter", Duration.ofMinutes(90), AllowedAppsList.ESSENTIALS, startedAt)
            .copy(
                taskId = "task-reading",
                focusAreaId = "math",
                selectedTasks = listOf(
                    com.jp.freedom.domain.SessionTaskSnapshot("task-reading", "Read chapter"),
                    com.jp.freedom.domain.SessionTaskSnapshot("task-practice", "Practice problems"),
                ),
            )
        val activeSession = mutableStateOf<StudyTimerSession?>(session)
        val pendingReview = mutableStateOf<StudyTimerSession?>(null)

        compose.setContent {
            FocusTheme {
                StudyTimerScreen(
                    session = activeSession.value,
                    pendingReview = pendingReview.value,
                    focusAreas = listOf(FocusArea("math", "Mathematics")),
                    tasks = emptyList(),
                    notificationPermissionDenied = false,
                    selectedAllowedAppsList = AllowedAppsList.ESSENTIALS,
                    onBack = {},
                    onStart = { _, _, _, _ -> },
                    onCreateTask = { true },
                    onOpenAllowedAppsLists = {},
                    onStop = {
                        stopRequests++
                        activeSession.value = null
                        pendingReview.value = session.copy(
                            endedAt = now.value,
                            actualMillis = Duration.between(startedAt, now.value).toMillis(),
                            state = StudySessionState.PENDING_REVIEW,
                        )
                    },
                    onResumeSession = {},
                    onOpenFocusAreaSettings = {},
                    onReview = { _, _ -> },
                    onEndBreak = {},
                    clock = { now.value },
                )
            }
        }

        compose.onNodeWithText("End and review").performClick()

        compose.onNodeWithText("End this session early").assertIsDisplayed()
        compose.onNodeWithText("Elapsed").assertExists()
        compose.onNodeWithText("Remaining").assertExists()
        compose.onNodeWithText("00:15").assertExists()
        compose.onNodeWithText("01:15").assertExists()
        compose.onNodeWithText("Started").assertExists()
        compose.onNodeWithText(startedAt.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault()))).assertExists()
        compose.onAllNodesWithText("Mathematics").assertCountEquals(2)
        compose.onAllNodesWithText("Read chapter").assertCountEquals(2)
        compose.onNodeWithText("Practice problems").assertExists()
        compose.onNodeWithText("End & review").assertIsDisplayed()
        compose.onNodeWithText("Keep studying").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(0, stopRequests)
            now.value = startedAt.plus(Duration.ofMinutes(18))
        }
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("00:18").assertExists()
        compose.onNodeWithText("01:12").assertExists()

        compose.onNodeWithText("Keep studying").performClick()

        compose.onNodeWithText("End this session early").assertDoesNotExist()
        compose.onNodeWithText("Elapsed 00:18").assertExists()
        compose.runOnIdle { assertEquals(0, stopRequests) }

        compose.onNodeWithText("End and review").performClick()
        compose.onNodeWithText("End & review").performClick()

        compose.onNodeWithText("Session complete").assertIsDisplayed()
        compose.onNodeWithText("Save review").assertExists()
        compose.onNodeWithText("Continue session").assertDoesNotExist()
        compose.runOnIdle { assertEquals(1, stopRequests) }
    }

    @Test fun naturalExpiryWhileConfirmationIsOpenWinsAndClosesTheSheet() {
        val startedAt = Instant.parse("2026-11-10T12:00:00Z")
        val session = StudyTimerSession.start("Read chapter", Duration.ofMinutes(90), AllowedAppsList.ESSENTIALS, startedAt)
            .copy(focusAreaId = "math")
        val activeSession = mutableStateOf<StudyTimerSession?>(session)
        val pendingReview = mutableStateOf<StudyTimerSession?>(null)
        var stopRequests = 0
        compose.setContent {
            FocusTheme {
                StudyTimerScreen(
                    session = activeSession.value,
                    pendingReview = pendingReview.value,
                    focusAreas = listOf(FocusArea("math", "Mathematics")),
                    tasks = emptyList(),
                    notificationPermissionDenied = false,
                    selectedAllowedAppsList = AllowedAppsList.ESSENTIALS,
                    onBack = {},
                    onStart = { _, _, _, _ -> },
                    onCreateTask = { true },
                    onOpenAllowedAppsLists = {},
                    onStop = { stopRequests++ },
                    onResumeSession = {},
                    onOpenFocusAreaSettings = {},
                    onReview = { _, _ -> },
                    onEndBreak = {},
                    clock = { startedAt.plus(Duration.ofMinutes(91)) },
                )
            }
        }

        compose.onNodeWithText("End and review").performClick()
        compose.onNodeWithText("End this session early").assertIsDisplayed()
        compose.runOnIdle {
            activeSession.value = null
            pendingReview.value = session.copy(
                endedAt = startedAt.plus(Duration.ofMinutes(90)),
                actualMillis = session.durationMillis,
                state = StudySessionState.PENDING_REVIEW,
            )
        }

        compose.onNodeWithText("End this session early").assertDoesNotExist()
        compose.onNodeWithText("Session complete").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, stopRequests) }
    }
}
