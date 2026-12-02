package com.jp.freedom.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.compose.runtime.Composable
import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import java.io.FileInputStream
import com.jp.freedom.data.SyncStatus
import com.jp.freedom.domain.AllowedAppsList
import com.jp.freedom.domain.FocusSettings
import com.jp.freedom.domain.FocusArea
import com.jp.freedom.domain.SessionOutcome
import com.jp.freedom.domain.StudySessionState
import com.jp.freedom.domain.StudyTimerSession
import com.jp.freedom.tasks.domain.Task
import com.jp.freedom.tasks.domain.TaskStatus
import com.jp.freedom.enforcement.StudySessionNotifier
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StudyTimerFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun androidSessionCannotStartWithoutSelectingAnOpenTask() {
        compose.setContent {
            FocusTheme {
                StudyTimerScreen(
                    session = null,
                    pendingReview = null,
                    focusAreas = listOf(FocusArea("writing", "Writing")),
                    tasks = emptyList(),
                    notificationPermissionDenied = false,
                    selectedAllowedAppsList = AllowedAppsList.ESSENTIALS,
                    onBack = {},
                    onStart = { _, _, _, _ -> },
                    onCreateTask = { true },
                    onOpenAllowedAppsLists = {},
                    onStop = {},
                    onResumeSession = {},
                    onOpenFocusAreaSettings = {},
                    onReview = { _, _ -> },
                    onEndBreak = {},
                )
            }
        }

        compose.onNodeWithTag("start-focus-session").assertIsNotEnabled()
    }

    @Test
    fun taskPickerStaysOpenWhileSelectingSeveralTasks() {
        compose.setContent {
            FocusTheme {
                StudyTimerScreen(
                    session = null,
                    pendingReview = null,
                    focusAreas = listOf(FocusArea("math", "Math")),
                    tasks = listOf(Task(id = "task-1", title = "Read", focusAreaId = "math"), Task(id = "task-2", title = "Practice", focusAreaId = "math")),
                    notificationPermissionDenied = false,
                    selectedAllowedAppsList = AllowedAppsList.ESSENTIALS,
                    onBack = {}, onStart = { _, _, _, _ -> }, onCreateTask = { true },
                    onOpenAllowedAppsLists = {}, onStop = {}, onResumeSession = {},
                    onOpenFocusAreaSettings = {}, onReview = { _, _ -> }, onEndBreak = {},
                )
            }
        }

        compose.onNodeWithText("Focus area").performScrollTo().performClick()
        compose.onNodeWithText("Math").performClick()
        compose.onNodeWithText("Choose tasks").performScrollTo().performClick()
        compose.onNodeWithText("Tasks in one session must share a focus area. Finish the current timer before switching areas or starting a different task/session.").assertIsDisplayed()
        compose.onNodeWithText("Read").performClick()
        compose.onNodeWithText("Practice").assertIsDisplayed()
    }

    @Test
    fun switchingFocusAreaClearsTasksAndPickerOnlyShowsTasksFromThatArea() {
        compose.setContent {
            FocusTheme {
                StudyTimerScreen(
                    session = null,
                    pendingReview = null,
                    focusAreas = listOf(FocusArea("math", "Math"), FocusArea("writing", "Writing")),
                    tasks = listOf(Task(id = "math-task", title = "Read", focusAreaId = "math"), Task(id = "writing-task", title = "Draft", focusAreaId = "writing")),
                    notificationPermissionDenied = false,
                    selectedAllowedAppsList = AllowedAppsList.ESSENTIALS,
                    onBack = {}, onStart = { _, _, _, _ -> }, onCreateTask = { true },
                    onOpenAllowedAppsLists = {}, onStop = {}, onResumeSession = {},
                    onOpenFocusAreaSettings = {}, onReview = { _, _ -> }, onEndBreak = {},
                )
            }
        }

        compose.onNodeWithText("Focus area").performScrollTo().performClick()
        compose.onNodeWithText("Math").performClick()
        compose.onNodeWithText("Choose tasks").performScrollTo().performClick()
        compose.onNodeWithText("Read").performClick()
        compose.onNodeWithText("Done selecting tasks").performClick()
        compose.onNodeWithText("Focus area").performScrollTo().performClick()
        compose.onNodeWithText("Changing focus areas clears selected tasks. Tasks in a session must share one focus area; finish the current timer before starting a different task or session.").assertIsDisplayed()
        compose.onNodeWithText("Writing").performClick()
        compose.onNodeWithText("Start session").assertIsNotEnabled()
        compose.onNodeWithText("Choose tasks").performScrollTo().performClick()
        compose.onNodeWithText("Read").assertDoesNotExist()
        compose.onNodeWithText("Draft").assertIsDisplayed()
        compose.onNodeWithText("Done selecting tasks").performClick()
        compose.onNodeWithText("Focus area").performScrollTo().performClick()
        compose.onNodeWithText("Math").performClick()
        compose.onNodeWithText("Start session").assertIsNotEnabled()
    }

    @Test
    fun sessionConfirmationShowsEverySelectedTask() {
        var startedTasks = emptyList<Task>()
        compose.setContent {
            FocusTheme {
                StudyTimerScreen(
                    session = null,
                    pendingReview = null,
                    focusAreas = listOf(FocusArea("math", "Math")),
                    tasks = listOf(Task(id = "task-1", title = "Read", focusAreaId = "math"), Task(id = "task-2", title = "Practice", focusAreaId = "math")),
                    notificationPermissionDenied = false,
                    selectedAllowedAppsList = AllowedAppsList.ESSENTIALS,
                    onBack = {}, onStart = { _, _, _, selected -> startedTasks = selected }, onCreateTask = { true },
                    onOpenAllowedAppsLists = {}, onStop = {}, onResumeSession = {},
                    onOpenFocusAreaSettings = {}, onReview = { _, _ -> }, onEndBreak = {},
                )
            }
        }

        compose.onNodeWithText("Focus area").performScrollTo().performClick()
        compose.onNodeWithText("Math").performClick()
        compose.onNodeWithText("Choose tasks").performScrollTo().performClick()
        compose.onNodeWithText("Read").performClick()
        compose.onNodeWithText("Practice").performClick()
        compose.onNodeWithText("Done selecting tasks").performClick()
        compose.onNodeWithText("Start session").performClick()
        compose.onNodeWithText("Confirm & start").performClick()

        compose.onNodeWithText("Practice").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf("task-1", "task-2"), startedTasks.map(Task::id)) }
    }

    @Test
    fun homeHasNoPlannedBlockControls() {
        compose.setContent { FocusTheme { planner() } }
        compose.onNodeWithText("Add block").assertDoesNotExist()
        compose.onNodeWithText("Tomorrow").assertIsDisplayed()
    }

    @Test
    fun plannerButtonOpensTheActiveSessionInsteadOfSayingStart() {
        val active = session(StudySessionState.ACTIVE)
        var opened = false
        compose.setContent {
            FocusTheme {
                planner(activeSession = active, onOpenStudyTimer = { opened = true })
            }
        }

        compose.onNodeWithText("View active session").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(opened) }
    }

    @Test
    fun plannerButtonOffersPendingReviewWhenTheSessionHasEnded() {
        compose.setContent {
            FocusTheme {
                planner(pendingReview = session(StudySessionState.PENDING_REVIEW))
            }
        }

        compose.onNodeWithText("Review session").assertIsDisplayed()
    }

    @Test
    fun pendingReviewRequiresSavingWithoutResumingTheCompletedSession() {
        var continued = false
        compose.setContent {
            FocusTheme {
                StudyTimerScreen(
                    session = null,
                    pendingReview = session(StudySessionState.PENDING_REVIEW),
                    focusAreas = emptyList(),
                    tasks = emptyList(),
                    notificationPermissionDenied = false,
                    selectedAllowedAppsList = AllowedAppsList.ESSENTIALS,
                    onBack = {},
                    onStart = { _, _, _, _ -> },
                    onCreateTask = { true },
                    onOpenAllowedAppsLists = {},
                    onStop = {},
                    onResumeSession = { continued = true },
                    onOpenFocusAreaSettings = {},
                    onReview = { _, _ -> },
                    onEndBreak = {},
                )
            }
        }

        compose.onNodeWithText("Continue session").assertDoesNotExist()
        compose.onNodeWithText("Save review").performScrollTo().assertIsEnabled()
        compose.runOnIdle { assertTrue(!continued) }
    }

    @Test
    fun postTimerReviewShowsTheFixedTaskAndAllowsEmptyNotesWithExplicitCompletion() {
        val pending = session(StudySessionState.PENDING_REVIEW).copy(taskId = "task-1", taskName = "Read chapter four")
        var reviewedNote: String? = null
        var completed = false
        compose.setContent {
            FocusTheme {
                StudyTimerScreen(
                    session = null,
                    pendingReview = pending,
                    focusAreas = emptyList(),
                    tasks = listOf(Task(id = "task-1", title = "Read chapter four")),
                    notificationPermissionDenied = false,
                    selectedAllowedAppsList = AllowedAppsList.ESSENTIALS,
                    onBack = {}, onStart = { _, _, _, _ -> }, onCreateTask = { true },
                    onOpenAllowedAppsLists = {}, onStop = {}, onResumeSession = {},
                    onOpenFocusAreaSettings = {},
                    onReview = { note, completeTask -> reviewedNote = note; completed = completeTask },
                    onEndBreak = {},
                )
            }
        }

        compose.onNodeWithText("Read chapter four").assertIsDisplayed()
        compose.onNodeWithText("Activity").assertDoesNotExist()
        compose.onNodeWithText("Finished").assertDoesNotExist()
        compose.onNodeWithText("Not finished").assertDoesNotExist()
        compose.onNodeWithText("Save review").performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals("", reviewedNote); assertFalse(completed) }

        compose.onNodeWithText("Mark task complete").performScrollTo().performClick()
        compose.onNodeWithText("Save review").performClick()
        compose.runOnIdle { assertEquals("", reviewedNote); assertTrue(completed) }
    }

    @Test
    fun noTaskReviewCanBeSavedAndDailyHistoryKeepsDurationAndNotes() {
        val pending = session(StudySessionState.PENDING_REVIEW).copy(taskName = "", taskId = null, actualMillis = 7 * 60_000L, note = "Unplanned reading")
        val history = com.jp.freedom.domain.StudyTimerPolicy.dailyReview(
            LocalDate.now(), java.time.ZoneId.systemDefault(), 180, listOf(pending.copy(state = StudySessionState.REVIEWED)),
        )
        var reviewed = false
        compose.setContent {
            FocusTheme {
                val showingHistory = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                if (showingHistory.value) {
                    DailyReviewScreen(history, onBack = {}, onResolveImportConflict = { _, _ -> })
                } else {
                    StudyTimerScreen(
                        session = null, pendingReview = pending, focusAreas = emptyList(), tasks = emptyList(),
                        notificationPermissionDenied = false, selectedAllowedAppsList = AllowedAppsList.ESSENTIALS,
                        onBack = {}, onStart = { _, _, _, _ -> }, onCreateTask = { true },
                        onOpenAllowedAppsLists = {}, onStop = {}, onResumeSession = {}, onOpenFocusAreaSettings = {},
                        onReview = { _, _ -> reviewed = true; showingHistory.value = true }, onEndBreak = {},
                    )
                }
            }
        }

        compose.onNodeWithText("Save review").performScrollTo().assertIsEnabled().performClick()
        compose.runOnIdle { assertTrue(reviewed) }
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Ver resumen diario").performClick()
        compose.mainClock.advanceTimeBy(15_000)
        compose.onNodeWithText("No task").performScrollTo().assertIsDisplayed()
        compose.onAllNodesWithText("7 min").onLast().performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Unplanned reading").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun timerCanOpenAllowedAppsPickerBeforeStartingASession() {
        var pickerOpened = false
        compose.setContent {
            FocusTheme {
                StudyTimerScreen(
                    session = null,
                    pendingReview = null,
                    focusAreas = emptyList(),
                    tasks = emptyList(),
                    notificationPermissionDenied = false,
                    selectedAllowedAppsList = AllowedAppsList.ESSENTIALS,
                    onBack = {},
                    onStart = { _, _, _, _ -> },
                    onCreateTask = { true },
                    onOpenAllowedAppsLists = { pickerOpened = true },
                    onStop = {},
                    onResumeSession = {},
                    onOpenFocusAreaSettings = {},
                    onReview = { _, _ -> },
                    onEndBreak = {},
                )
            }
        }

        compose.onNodeWithText("Allowed apps").performScrollTo().performClick()
        compose.onNodeWithText("Manage collections").performClick()
        compose.runOnIdle { assertTrue(pickerOpened) }
    }

    @Test
    fun timerPickerDefaultsToNoTaskShowsOnlyOpenTasksAndKeepsTaskAndFocusAreaSeparate() {
        val openTask = Task(id = "open-1", title = "Read chapter four", focusAreaId = "math")
        val completedTask = Task(id = "done-1", title = "Finished task", status = TaskStatus.COMPLETED)
        val archivedTask = Task(id = "archived-1", title = "Archived task", archived = true)
        var startedTasks = emptyList<Task>()
        var startedFocusArea: String? = null
        compose.setContent {
            FocusTheme {
                StudyTimerScreen(
                    session = null,
                    pendingReview = null,
                    focusAreas = listOf(FocusArea("math", "Math")),
                    tasks = listOf(openTask, completedTask, archivedTask),
                    notificationPermissionDenied = false,
                    selectedAllowedAppsList = AllowedAppsList.ESSENTIALS,
                    onBack = {},
                    onStart = { _, _, areaId, selected -> startedFocusArea = areaId; startedTasks = selected },
                    onCreateTask = { true },
                    onOpenAllowedAppsLists = {},
                    onStop = {},
                    onResumeSession = {},
                    onOpenFocusAreaSettings = {},
                    onReview = { _, _ -> },
                    onEndBreak = {},
                )
            }
        }

        compose.onNodeWithText("Focus area").performScrollTo().performClick()
        compose.onNodeWithText("Math").performClick()
        compose.onNodeWithText("Choose tasks").performScrollTo().performClick()
        compose.onNodeWithText("Read chapter four").assertIsDisplayed()
        compose.onNodeWithText("Finished task").assertDoesNotExist()
        compose.onNodeWithText("Archived task").assertDoesNotExist()
        compose.onNodeWithText("Read chapter four").performClick()
        compose.onNodeWithText("Done selecting tasks").performClick()
        compose.onNodeWithText("Start session").performClick()
        compose.onNodeWithText("Confirm & start").performClick()

        compose.runOnIdle {
            assertEquals(listOf(openTask), startedTasks)
            assertTrue(startedFocusArea == "math")
        }
    }

    @Test
    fun timerPickerCanCreateAndSelectATask() {
        var createdTask: Task? = null
        var startedTasks = emptyList<Task>()
        compose.setContent {
            FocusTheme {
                StudyTimerScreen(
                    session = null,
                    pendingReview = null,
                    focusAreas = listOf(FocusArea("writing", "Writing")),
                    tasks = emptyList(),
                    notificationPermissionDenied = false,
                    selectedAllowedAppsList = AllowedAppsList.ESSENTIALS,
                    onBack = {},
                    onStart = { _, _, _, selected -> startedTasks = selected },
                    onCreateTask = { task -> createdTask = task; true },
                    onOpenAllowedAppsLists = {},
                    onStop = {},
                    onResumeSession = {},
                    onOpenFocusAreaSettings = {},
                    onReview = { _, _ -> },
                    onEndBreak = {},
                )
            }
        }

        compose.onNodeWithText("Choose tasks").performScrollTo().performClick()
        compose.onNodeWithText("Create task").performClick()
        compose.onNodeWithText("Task title").performTextInput("Draft essay")
        compose.onNodeWithTag("create-session-task").assertIsNotEnabled()
        compose.onNodeWithText("Choose a focus area for this task.").assertIsDisplayed()
        compose.onNodeWithTag("task-focus-area").performScrollTo().performClick()
        compose.onNodeWithText("Writing").performClick()
        compose.onNodeWithTag("create-session-task").performClick()
        compose.waitUntil(5_000) { createdTask != null }
        compose.runOnIdle {org.junit.Assert.assertEquals("writing",createdTask?.focusAreaId)}
        compose.onNodeWithText("Start session").performClick()
        compose.onNodeWithText("Confirm & start").performClick()

        compose.runOnIdle { assertEquals(listOf(createdTask), startedTasks) }
    }

    @Test
    fun expiredReviewDoesNotOfferToContinueTheSession() {
        val expired = session(StudySessionState.PENDING_REVIEW).copy(
            endedAt = Instant.now(),
            durationMillis = Duration.ofMinutes(10).toMillis(),
            actualMillis = Duration.ofMinutes(10).toMillis(),
        )
        compose.setContent {
            FocusTheme {
                StudyTimerScreen(
                    session = null,
                    pendingReview = expired,
                    focusAreas = emptyList(),
                    tasks = emptyList(),
                    notificationPermissionDenied = false,
                    selectedAllowedAppsList = AllowedAppsList.ESSENTIALS,
                    onBack = {},
                    onStart = { _, _, _, _ -> },
                    onCreateTask = { true },
                    onOpenAllowedAppsLists = {},
                    onStop = {},
                    onResumeSession = {},
                    onOpenFocusAreaSettings = {},
                    onReview = { _, _ -> },
                    onEndBreak = {},
                )
            }
        }

        compose.onNodeWithText("Continue session").assertDoesNotExist()
    }

    @Test
    fun completedReviewNeverOffersResumeEvenBeforeTheOriginalCountdownExpires() {
        val startedAt = Instant.now()
        var testNow = startedAt.plusSeconds(1)
        val aboutToExpire = session(StudySessionState.PENDING_REVIEW).copy(
            startedAt = startedAt,
            durationMillis = 3_000,
            endedAt = startedAt,
            actualMillis = 0,
        )
        compose.setContent {
            FocusTheme {
                StudyTimerScreen(
                    session = null,
                    pendingReview = aboutToExpire,
                    focusAreas = emptyList(),
                    tasks = emptyList(),
                    notificationPermissionDenied = false,
                    selectedAllowedAppsList = AllowedAppsList.ESSENTIALS,
                    onBack = {},
                    onStart = { _, _, _, _ -> },
                    onCreateTask = { true },
                    onOpenAllowedAppsLists = {},
                    onStop = {},
                    onResumeSession = {},
                    onOpenFocusAreaSettings = {},
                    onReview = { _, _ -> },
                    onEndBreak = {},
                    clock = { testNow },
                )
            }
        }

        compose.onNodeWithText("Continue session").assertDoesNotExist()
        compose.runOnIdle { testNow = startedAt.plusSeconds(4) }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("Continue session").fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun activeTimerShowsElapsedAndTotalTimeAlongsideRemainingTime() {
        compose.setContent {
            FocusTheme {
                StudyTimerScreen(
                    session = session(StudySessionState.ACTIVE),
                    pendingReview = null,
                    focusAreas = emptyList(),
                    tasks = emptyList(),
                    notificationPermissionDenied = false,
                    selectedAllowedAppsList = AllowedAppsList.ESSENTIALS,
                    onBack = {},
                    onStart = { _, _, _, _ -> },
                    onCreateTask = { true },
                    onOpenAllowedAppsLists = {},
                    onStop = {},
                    onResumeSession = {},
                    onOpenFocusAreaSettings = {},
                    onReview = { _, _ -> },
                    onEndBreak = {},
                )
            }
        }

        compose.onNodeWithText("TIME REMAINING").assertIsDisplayed()
        compose.onNodeWithText("Elapsed 00:10").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Total 01:00").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("End and review").assertIsDisplayed()
    }

    @Test
    fun activeTimerPublishesAnOngoingCountdownNotification() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            val command = instrumentation.uiAutomation.executeShellCommand("pm grant ${context.packageName} ${Manifest.permission.POST_NOTIFICATIONS}")
            FileInputStream(command.fileDescriptor).bufferedReader().use { it.readText() }
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 33) {
            org.junit.Assert.assertEquals(PackageManager.PERMISSION_GRANTED, context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS))
        }
        org.junit.Assert.assertTrue("App notifications should be enabled", manager.areNotificationsEnabled())
        StudySessionNotifier.dismiss(context)

        val active = session(StudySessionState.ACTIVE)
        StudySessionNotifier.showActive(context, active)
        val deadline = android.os.SystemClock.elapsedRealtime() + 5_000
        var activeNotifications = manager.activeNotifications
        var posted = activeNotifications.singleOrNull { it.id == 41 }
        while (posted == null && android.os.SystemClock.elapsedRealtime() < deadline) {
            Thread.sleep(100)
            activeNotifications = manager.activeNotifications
            posted = activeNotifications.singleOrNull { it.id == 41 }
        }

        org.junit.Assert.assertNotNull(
            "A running study session should publish a notification. permission=${context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)}, " +
                "enabled=${manager.areNotificationsEnabled()}, channel=${manager.getNotificationChannel("study_session_active_v2")?.importance}, " +
                "activeIds=${activeNotifications.map { it.id }}",
            posted,
        )
        val notification = posted!!.notification
        org.junit.Assert.assertTrue("The notification should remain ongoing", notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        org.junit.Assert.assertTrue("The notification should show a live chronometer", notification.extras.getBoolean("android.showChronometer"))
        org.junit.Assert.assertTrue("The chronometer should count down", notification.extras.getBoolean("android.chronometerCountDown"))
        org.junit.Assert.assertEquals(active.startedAt.toEpochMilli() + active.durationMillis, notification.`when`)
        org.junit.Assert.assertEquals("Lectura", notification.extras.getString(Notification.EXTRA_TITLE))
        org.junit.Assert.assertEquals("Study time remaining", notification.extras.getString(Notification.EXTRA_TEXT))
        org.junit.Assert.assertNotNull("The notification should reopen the session screen", notification.contentIntent)
        StudySessionNotifier.dismiss(context)
    }

    @Test
    fun savedReviewOffersStartOrSkipRestAndEndingRestNeedsNoNextActivity() {
        var startedRest = false
        var skippedRest = false
        compose.setContent {
            FocusTheme {
                StudyTimerScreen(
                    session = null,
                    pendingReview = session(StudySessionState.REST_OFFERED).copy(breakDurationMillis = Duration.ofMinutes(15).toMillis()),
                    focusAreas = emptyList(),
                    tasks = emptyList(),
                    notificationPermissionDenied = false,
                    selectedAllowedAppsList = AllowedAppsList.ESSENTIALS,
                    onBack = {},
                    onStart = { _, _, _, _ -> },
                    onCreateTask = { true },
                    onOpenAllowedAppsLists = {},
                    onStop = {},
                    onResumeSession = {},
                    onOpenFocusAreaSettings = {},
                    onReview = { _, _ -> },
                    onStartRest = { startedRest = true },
                    onSkipRest = { skippedRest = true },
                    onEndBreak = {},
                )
            }
        }

        compose.onNodeWithText("Start rest").assertIsDisplayed().performClick()
        compose.onNodeWithText("Skip rest").assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertTrue(startedRest)
            assertTrue(skippedRest)
        }
    }

    @Test
    fun endingRestDoesNotRequireEnteringTheNextActivity() {
        var endedRest = false
        compose.setContent {
            FocusTheme {
                StudyTimerScreen(
                    session = session(StudySessionState.BREAKING),
                    pendingReview = null,
                    focusAreas = emptyList(),
                    tasks = emptyList(),
                    notificationPermissionDenied = false,
                    selectedAllowedAppsList = AllowedAppsList.ESSENTIALS,
                    onBack = {},
                    onStart = { _, _, _, _ -> },
                    onCreateTask = { true },
                    onOpenAllowedAppsLists = {},
                    onStop = {},
                    onResumeSession = {},
                    onOpenFocusAreaSettings = {},
                    onReview = { _, _ -> },
                    onEndBreak = { endedRest = true },
                )
            }
        }
        compose.onNodeWithText("What will you work on next?").assertDoesNotExist()
        compose.onNodeWithText("End rest").assertIsDisplayed().performClick()
        compose.runOnIdle { assertTrue(endedRest) }
    }

    @Test
    fun startingRestPublishesTheRemainingRestTime() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            val command = instrumentation.uiAutomation.executeShellCommand("pm grant ${context.packageName} ${Manifest.permission.POST_NOTIFICATIONS}")
            FileInputStream(command.fileDescriptor).bufferedReader().use { it.readText() }
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        assertTrue(manager.areNotificationsEnabled())
        StudySessionNotifier.dismiss(context)
        val startedAt = Instant.now()
        val rest = session(StudySessionState.BREAKING).copy(
            breakStartedAt = startedAt,
            breakDurationMillis = Duration.ofMinutes(15).toMillis(),
        )

        StudySessionNotifier.showRest(context, rest)

        val deadline = android.os.SystemClock.elapsedRealtime() + 5_000
        var notification = manager.activeNotifications.singleOrNull { it.id == 41 }?.notification
        while (notification == null && android.os.SystemClock.elapsedRealtime() < deadline) {
            Thread.sleep(100)
            notification = manager.activeNotifications.singleOrNull { it.id == 41 }?.notification
        }
        org.junit.Assert.assertNotNull(notification)
        notification = notification!!
        assertEquals("Rest started", notification.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("Rest time remaining", notification.extras.getString(Notification.EXTRA_TEXT))
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertTrue(notification.extras.getBoolean("android.chronometerCountDown"))
        assertEquals(startedAt.toEpochMilli() + rest.breakDurationMillis, notification.`when`)
        StudySessionNotifier.showRestFinished(context)
        var finished = manager.activeNotifications.singleOrNull { it.id == 41 }?.notification
        val finishDeadline = android.os.SystemClock.elapsedRealtime() + 5_000
        while (finished?.extras?.getString(Notification.EXTRA_TITLE) != "Rest complete" && android.os.SystemClock.elapsedRealtime() < finishDeadline) {
            Thread.sleep(100)
            finished = manager.activeNotifications.singleOrNull { it.id == 41 }?.notification
        }
        org.junit.Assert.assertNotNull(finished)
        finished = finished!!
        assertEquals("Rest complete", finished.extras.getString(Notification.EXTRA_TITLE))
        assertEquals("You can start another study timer.", finished.extras.getString(Notification.EXTRA_TEXT))
        StudySessionNotifier.dismiss(context)
    }

    @Composable
    private fun planner(
        activeSession: StudyTimerSession? = null,
        pendingReview: StudyTimerSession? = null,
        onOpenStudyTimer: () -> Unit = {},
    ) {
        HomeScreen(
            isTomorrowSelected = false,
            onSelectToday = {},
            onSelectTomorrow = {},
            date = LocalDate.of(2026, 11, 16),
            studySessions = emptyList(),
            activeStudySession = activeSession,
            pendingSessionReview = pendingReview,
            settings = FocusSettings(),
            accessibilityEnabled = true,
            onOpenSettings = {},
            onOpenTasks = {},
            onOpenStudyTimer = onOpenStudyTimer,
            onOpenDailyReview = {},
        )
    }

    private fun session(state: StudySessionState): StudyTimerSession {
        val startedAt = Instant.now().minus(Duration.ofMinutes(10))
        return StudyTimerSession.start("Lectura", Duration.ofMinutes(60), AllowedAppsList.ESSENTIALS, startedAt)
            .copy(
                state = state,
                endedAt = if (state == StudySessionState.PENDING_REVIEW) startedAt.plus(Duration.ofMinutes(10)) else null,
                actualMillis = if (state == StudySessionState.PENDING_REVIEW) Duration.ofMinutes(10).toMillis() else 0,
                outcome = if (state == StudySessionState.PENDING_REVIEW) SessionOutcome.NOT_FINISHED else null,
            )
    }
}
