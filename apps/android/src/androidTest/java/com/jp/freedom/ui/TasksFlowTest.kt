package com.jp.freedom.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
        compose.onNodeWithText("Create task").performClick()
        compose.onNodeWithText("Save").assertIsNotEnabled()
        compose.onNodeWithText("Title").performTextInput("  Finish exercise  ")
        compose.onNodeWithText("Description (optional)").performTextInput("Complete page 12")
        compose.onNodeWithText("Save").performClick()

        compose.onNodeWithText("Finish exercise").assertIsDisplayed()
        compose.onNodeWithText("Complete page 12").assertIsDisplayed()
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
        compose.onNodeWithText("Save").performClick()
        compose.onAllNodesWithText("Read chapter five").assertCountEquals(2)
        compose.onNodeWithText("Complete task").performClick()
        compose.onNodeWithText("Reopen task").assertIsDisplayed()
        compose.onNodeWithText("Reopen task").performClick()
        compose.onNodeWithText("Archive task").performClick()
        compose.onNodeWithText("Restore task").assertIsDisplayed()
        compose.onNodeWithText("Tasks").performClick()
        compose.onNodeWithText("Read chapter five").performClick()
        compose.onNodeWithText("Restore task").performClick()
        compose.onNodeWithText("Tasks").performClick()
        compose.onNodeWithText("Open · 15 min").assertIsDisplayed()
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
}
