package com.jp.freedom.data

import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jp.freedom.domain.AllowedAppsList
import com.jp.freedom.domain.FocusArea
import com.jp.freedom.domain.SessionTaskSnapshot
import com.jp.freedom.domain.StudySessionState
import com.jp.freedom.domain.StudyTimerController
import com.jp.freedom.tasks.domain.Task
import com.jp.freedom.tasks.domain.TaskSaveResult
import com.jp.freedom.tasks.domain.TaskMutationResult
import com.jp.freedom.tasks.domain.TaskStatus
import java.io.File
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SessionReviewRepositoryTest {
    @Test fun savedReviewKeepsNoteAndPerTaskOutcomesAfterRepositoryRestart() {
        val context = isolatedContext()
        context.deleteDatabase("jp-freedom.db")
        try {
            val repository = FocusRepository(context)
            repository.saveFocusAreas(listOf(FocusArea("math", "Math"), FocusArea("writing", "Writing")))
            val selectedTasks = listOf(
                Task(id = "read", title = "Read chapter", focusAreaId = "math"),
                Task(id = "practice", title = "Solve exercises", focusAreaId = "math"),
            )
            selectedTasks.forEach { assertEquals(TaskSaveResult.Saved, repository.saveTask(it)) }

            val startedAt = Instant.parse("2026-11-10T12:00:00Z")
            val endedAt = Instant.parse("2026-11-10T12:17:23Z")
            val controller = StudyTimerController(repository, Clock.fixed(startedAt, ZoneOffset.UTC))
            assertTrue(controller.startWithTasks(
                Duration.ofMinutes(60), AllowedAppsList.ESSENTIALS, "math", selectedTasks,
            ) != null)
            StudyTimerController(repository, Clock.fixed(endedAt, ZoneOffset.UTC)).stop()

            val saved = controller.review("Finished the reading", setOf("read"))!!
            assertEquals(
                TaskMutationResult.Saved,
                repository.updateTask(selectedTasks[1].copy(title = "Solve exercises revised", focusAreaId = "writing")),
            )
            val reopened = FocusRepository(context)
            val restored = reopened.studySessions().single()

            assertEquals("Finished the reading", restored.note)
            assertEquals(setOf("read"), restored.completedTaskIds)
            assertEquals(StudySessionState.REST_OFFERED, restored.state)
            assertEquals(startedAt, restored.startedAt)
            assertEquals(endedAt, restored.endedAt)
            assertEquals(17 * 60_000L + 23_000L, restored.actualMillis)
            assertEquals("math", restored.focusAreaId)
            assertEquals(
                listOf(SessionTaskSnapshot("read", "Read chapter"), SessionTaskSnapshot("practice", "Solve exercises")),
                restored.selectedTasks,
            )
            assertEquals(TaskStatus.COMPLETED, reopened.tasks().single { it.id == "read" }.status)
            assertEquals(TaskStatus.OPEN, reopened.tasks().single { it.id == "practice" }.status)
            assertEquals("Solve exercises revised", reopened.tasks().single { it.id == "practice" }.title)
            assertEquals(saved.completedTaskIds, restored.completedTaskIds)
        } finally {
            context.deleteDatabase("jp-freedom.db")
        }
    }

    private fun isolatedContext(): Context {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(target.cacheDir, "session-review-repository-test").apply { mkdirs() }
        return object : ContextWrapper(target) {
            override fun getApplicationContext(): Context = this
            override fun getDatabasePath(name: String): File = File(directory, name)
            override fun openOrCreateDatabase(name: String, mode: Int, factory: SQLiteDatabase.CursorFactory?): SQLiteDatabase =
                SQLiteDatabase.openOrCreateDatabase(getDatabasePath(name), factory)
            override fun deleteDatabase(name: String): Boolean = getDatabasePath(name).delete()
        }
    }
}
