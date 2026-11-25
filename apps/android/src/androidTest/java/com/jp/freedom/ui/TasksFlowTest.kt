package com.jp.freedom.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.onNode
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jp.freedom.domain.FocusSettings
import com.jp.freedom.tasks.domain.Task
import com.jp.freedom.tasks.domain.TaskSaveResult
import com.jp.freedom.tasks.domain.TaskMutationResult
import com.jp.freedom.tasks.ui.TasksScreen
import com.jp.freedom.domain.StudySessionState
import com.jp.freedom.domain.StudyTimerSession
import com.jp.freedom.tasks.domain.TaskStatus
import androidx.test.platform.app.InstrumentationRegistry
import android.graphics.Bitmap
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TasksFlowTest {
    @get:Rule val compose = createComposeRule()

    @Test fun userCanOpenEmptyTasksFromHomeAndCreateTaskWithOptionalDescription() {
        compose.setContent {
            var showingTasks by remember { mutableStateOf(false) }
            var tasks by remember { mutableStateOf(emptyList<Task>()) }
            FocusTheme {
                if (showingTasks) {
                    TasksScreen(
                        tasks = tasks,
                        sessions = emptyList(),
                        onBack = { showingTasks = false },
                        onCreateTask = { task ->
                            if (task.title.isBlank()) TaskSaveResult.InvalidTitle else {
                                tasks = tasks + task.copy(title = task.title.trim())
                                TaskSaveResult.Saved
                            }
                        },
                        onUpdateTask = { TaskMutationResult.Saved },
                    )
                } else {
                    HomeScreen(
                        isTomorrowSelected = false,
                        onSelectToday = {},
                        onSelectTomorrow = {},
                        date = LocalDate.of(2026, 11, 20),
                        studySessions = emptyList(),
                        activeStudySession = null,
                        pendingSessionReview = null,
                        settings = FocusSettings(),
                        accessibilityEnabled = true,
                        onOpenSettings = {},
                        onOpenTasks = { showingTasks = true },
                        onOpenStudyTimer = {},
                        onOpenDailyReview = {},
                    )
                }
            }
        }

        compose.onNodeWithText("Tasks").performClick()
        compose.onNodeWithText("No tasks yet").assertIsDisplayed()
        capture("tasks-empty-test")
        compose.onNodeWithText("Create task").performClick()
        compose.onNodeWithTag("task-editor-submit").assertIsNotEnabled()
        capture("tasks-create-sheet")
        compose.onNodeWithText("Title").performTextInput("  Finish exercise  ")
        compose.onNodeWithText("Description (optional)").performTextInput("Complete page 12")
        compose.onNodeWithTag("task-editor-submit").performClick()

        compose.onNodeWithText("Finish exercise").assertIsDisplayed()
        compose.onNodeWithText("Complete page 12").assertIsDisplayed()
        capture("tasks-populated")
    }

    @Test fun taskDetailsShowAccumulatedHistoryAndAllowRenameCompletionArchiveAndRestore() {
        val original = Task(id = "read", title = "Read chapter", description = "Chapter four")
        val session = StudyTimerSession(
            id = "session-1", taskId = original.id, taskName = original.title,
            durationMillis = Duration.ofMinutes(25).toMillis(), startedAt = Instant.parse("2026-11-10T12:00:00Z"),
            endedAt = Instant.parse("2026-11-10T12:15:00Z"), actualMillis = Duration.ofMinutes(15).toMillis(),
            state = StudySessionState.REVIEWED, note = "Finished the examples",
        )
        compose.setContent {
            var tasks by remember { mutableStateOf(listOf(original)) }
            FocusTheme {
                TasksScreen(
                    tasks = tasks,
                    sessions = listOf(session),
                    onBack = {},
                    onCreateTask = { TaskSaveResult.Saved },
                    onUpdateTask = { updated ->
                        tasks = tasks.map { if (it.id == updated.id) updated else it }
                        TaskMutationResult.Saved
                    },
                )
            }
        }

        compose.onNodeWithText("Open · 15 min").assertIsDisplayed()
        compose.onNodeWithText("Read chapter").performClick()
        compose.onNodeWithText("Chapter four").assertIsDisplayed()
        compose.onNodeWithText("Nov 10, 2026").assertIsDisplayed()
        compose.onNodeWithText("15 min").assertIsDisplayed()
        compose.onNodeWithText("Finished the examples").assertIsDisplayed()
        compose.onNodeWithText("Rename").performClick()
        compose.onNodeWithText("New title").performTextClearance()
        compose.onNodeWithText("New title").performTextInput("Read chapter five")
        compose.onNodeWithTag("task-editor-submit").performClick()
        compose.onAllNodesWithText("Read chapter five").assertCountEquals(2)
        compose.onNodeWithText("Complete task").performClick()
        compose.onNodeWithText("Reopen task").assertIsDisplayed()
        compose.onNodeWithText("Reopen task").performClick()
        compose.onNodeWithText("Archive task").performClick()
        compose.onNodeWithText("Restore task").assertIsDisplayed()
        compose.onNodeWithContentDescription("Tasks").performClick()
        compose.onNodeWithText("Archived").performScrollTo().performClick()
        compose.onNodeWithText("Read chapter five").performScrollTo().performClick()
        compose.onNodeWithText("Restore task").performClick()
        compose.onNodeWithContentDescription("Tasks").performClick()
        compose.onNodeWithText("Open").performScrollTo().performClick()
        compose.onNodeWithText("Open · 15 min").assertIsDisplayed()
    }


    @Test fun filtersShowRealCountsAndCreationErrorsKeepDraft() {
        compose.setContent {
            FocusTheme { TasksScreen(
                tasks=listOf(Task(id="one",title="One"),Task(id="two",title="Two",status=TaskStatus.COMPLETED),Task(id="three",title="Three",archived=true)),
                sessions=emptyList(),onBack={},onCreateTask={TaskSaveResult.AlreadyExists},onUpdateTask={TaskMutationResult.Saved},
            ) }
        }
        compose.onNodeWithContentDescription("Open tasks, 1").assertIsDisplayed()
        compose.onNodeWithContentDescription("Completed tasks, 1").performClick()
        compose.onNodeWithText("Two").assertIsDisplayed()
        compose.onNodeWithContentDescription("Archived tasks, 1").performClick()
        compose.onNodeWithText("Three").assertIsDisplayed()
        compose.onNodeWithTag("task-primary-action").performClick()
        compose.onNodeWithText("Title").performTextInput("Keep my draft")
        compose.onNodeWithTag("task-editor-submit").performClick()
        compose.onNodeWithText("This task already exists. Try another title.").assertIsDisplayed()
        compose.onNodeWithText("Keep my draft").assertIsDisplayed()
        capture("tasks-create-error")
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithText("Three").assertIsDisplayed()
    }

    @Test fun selectedActiveTaskCannotBeRenamedCompletedOrArchived() {
        val task = Task(id = "writing", title = "Write proposal")
        val session = StudyTimerSession(
            id = "active-writing", taskId = task.id, taskName = task.title,
            durationMillis = Duration.ofMinutes(25).toMillis(), startedAt = Instant.parse("2026-11-20T12:00:00Z"),
            state = StudySessionState.ACTIVE,
        )
        compose.setContent {
            FocusTheme {
                TasksScreen(
                    tasks = listOf(task),
                    sessions = listOf(session),
                    onBack = {},
                    onCreateTask = { TaskSaveResult.Saved },
                    onUpdateTask = { TaskMutationResult.Saved },
                )
            }
        }

        compose.onNodeWithText("Write proposal").performClick()
        compose.onNodeWithText("Rename").assertIsNotEnabled()
        compose.onNodeWithText("Complete task").assertIsNotEnabled()
        compose.onNodeWithText("Archive task").assertIsNotEnabled()
    }

    @Test fun selectedRestingTaskCannotBeRenamedCompletedOrArchived() {
        val task = Task(id = "resting-writing", title = "Write proposal")
        val session = StudyTimerSession(
            id = "resting-writing-session", taskId = task.id, taskName = task.title,
            durationMillis = Duration.ofMinutes(25).toMillis(), startedAt = Instant.parse("2026-11-20T12:00:00Z"),
            state = StudySessionState.BREAKING,
        )
        compose.setContent {
            FocusTheme {
                TasksScreen(
                    tasks = listOf(task),
                    sessions = listOf(session),
                    onBack = {},
                    onCreateTask = { TaskSaveResult.Saved },
                    onUpdateTask = { TaskMutationResult.Saved },
                )
            }
        }

        compose.onNodeWithText("Write proposal").performClick()
        compose.onNodeWithText("Rename").assertIsNotEnabled()
        compose.onNodeWithText("Complete task").assertIsNotEnabled()
        compose.onNodeWithText("Archive task").assertIsNotEnabled()
        compose.onNodeWithText("This task can’t be changed while its session is active, awaiting review, or resting.").assertIsDisplayed()
    }
    @Test fun compactLayoutKeepsCreateActionReachable() {
        compose.setContent { FocusTheme {TasksScreen(emptyList(),emptyList(),{}, {TaskSaveResult.Saved},{TaskMutationResult.Saved})} }
        compose.onNodeWithTag("task-primary-action").assertIsDisplayed()
        capture("tasks-small-top")
        compose.onNode(hasScrollAction()).performScrollToIndex(3)
        compose.onNodeWithText("No tasks yet").assertIsDisplayed()
        compose.onNodeWithTag("task-primary-action").assertIsDisplayed()
        capture("tasks-small-scrolled")
        compose.onNodeWithTag("task-primary-action").performClick()
        compose.onNodeWithText("Cancel").assertIsDisplayed()
        compose.onNodeWithTag("task-editor-submit").assertIsDisplayed()
        capture("tasks-small-sheet")
    }

    private fun capture(name:String) {
        compose.waitForIdle()
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val folder=File(instrumentation.targetContext.getExternalFilesDir(null),"task-qa").apply {mkdirs()}
        val bitmap=instrumentation.uiAutomation.takeScreenshot()
        File(folder,"$name.png").outputStream().use {bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
        bitmap.recycle()
    }

}
