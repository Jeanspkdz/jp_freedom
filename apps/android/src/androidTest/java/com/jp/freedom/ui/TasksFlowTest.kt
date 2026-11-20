package com.jp.freedom.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.jp.freedom.domain.FocusSettings
import com.jp.freedom.domain.Task
import com.jp.freedom.domain.TaskSaveResult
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
                        onBack = { showingTasks = false },
                        onCreateTask = { task ->
                            if (task.title.isBlank()) TaskSaveResult.InvalidTitle else {
                                tasks = tasks + task.copy(title = task.title.trim())
                                TaskSaveResult.Saved
                            }
                        },
                    )
                } else {
                    HomeScreen(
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
}
