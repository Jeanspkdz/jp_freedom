package com.jp.freedom.data

import android.content.Context
import android.content.ContextWrapper
import android.database.sqlite.SQLiteDatabase
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jp.freedom.domain.AllowedAppsList
import com.jp.freedom.domain.BlocklistValidation
import com.jp.freedom.domain.FocusArea
import com.jp.freedom.domain.SessionOutcome
import com.jp.freedom.domain.StudySessionState
import com.jp.freedom.domain.StudyTimerSession
import com.jp.freedom.domain.SessionTaskSnapshot
import com.jp.freedom.tasks.domain.Task
import com.jp.freedom.tasks.domain.TaskSaveResult
import com.jp.freedom.tasks.domain.TaskMutationResult
import com.jp.freedom.tasks.domain.TaskStatus
import com.jp.freedom.enforcement.DailyReviewReminder
import com.jp.freedom.enforcement.DailyReviewReminderReceiver
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FocusFlowAndroidTest {
    @Test fun previewTasksAlwaysBelongToAnExistingFocusArea() {
        org.junit.Assume.assumeTrue(com.jp.freedom.BuildConfig.USE_MOCK_DATA)
        val repository = FocusRepository(isolatedContext())
        val areas = repository.focusAreas().map { it.id }
        org.junit.Assert.assertTrue(repository.tasks().isNotEmpty())
        org.junit.Assert.assertTrue(repository.tasks().all { it.focusAreaId in areas })
    }

    @Test fun previewTaskMutationsRequireExistingOwnershipIncludingCustomAreas() {
        org.junit.Assume.assumeTrue(com.jp.freedom.BuildConfig.USE_MOCK_DATA)
        val repository = FocusRepository(isolatedContext())
        val original = repository.tasks().first()
        for (area in listOf(null, "", "missing")) {
            assertEquals(TaskSaveResult.InvalidFocusArea, repository.saveTask(Task(title = "Invalid preview", focusAreaId = area)))
            assertEquals(TaskMutationResult.InvalidFocusArea, repository.updateTask(original.copy(focusAreaId = area)))
        }
        assertEquals(true, repository.saveFocusAreas(repository.focusAreas() + FocusArea("custom", "Custom")))
        val custom = Task(title = "Custom preview", focusAreaId = "custom")
        assertEquals(TaskSaveResult.Saved, repository.saveTask(custom))
        assertEquals(TaskMutationResult.Saved, repository.updateTask(original.copy(focusAreaId = "custom")))
        org.junit.Assert.assertTrue(repository.tasks().contains(custom))
    }

    @Test fun tasksWithoutAnExistingFocusAreaAreRejected() {
        val context = isolatedContext()
        context.deleteDatabase("jp-freedom.db")
        try {
            val repository = FocusRepository(context)
            org.junit.Assert.assertNotEquals(TaskSaveResult.Saved, repository.saveTask(Task(title = "Unassigned")))
            assertEquals(emptyList<Task>(), repository.tasks())
        } finally { context.deleteDatabase("jp-freedom.db") }
    }

    @Test fun taskFocusAreaPersistsAndUnknownAreasAreRejected() {
        val context = isolatedContext()
        context.deleteDatabase("jp-freedom.db")
        try {
            val repository = FocusRepository(context)
            repository.saveFocusAreas(listOf(FocusArea("math", "Math")))
            assertEquals(TaskSaveResult.InvalidFocusArea, repository.saveTask(Task(title = "Missing", focusAreaId = "missing")))
            val task = Task(id = "math-task", title = "Algebra", focusAreaId = "math")
            assertEquals(TaskSaveResult.Saved, repository.saveTask(task))
            assertEquals(task, FocusRepository(context).tasks().single())
        } finally { context.deleteDatabase("jp-freedom.db") }
    }

    @Test fun editingCannotRemoveOrInventTaskOwnership() {
        val context = isolatedContext()
        context.deleteDatabase("jp-freedom.db")
        try {
            val repository = FocusRepository(context)
            repository.saveFocusAreas(listOf(FocusArea("math", "Math")))
            val task = Task(id = "math-task", title = "Algebra", focusAreaId = "math")
            assertEquals(TaskSaveResult.Saved, repository.saveTask(task))
            for (invalidArea in listOf(null, "", "missing")) {
                assertEquals(TaskMutationResult.InvalidFocusArea, repository.updateTask(task.copy(focusAreaId = invalidArea)))
                assertEquals(task, FocusRepository(context).tasks().single())
            }
        } finally { context.deleteDatabase("jp-freedom.db") }
    }

    @Test fun legacyUnassignedTaskCleanupIsIdempotentAndPreservesSessionHistory() {
        val context = isolatedContext()
        context.deleteDatabase("jp-freedom.db")
        try {
            val repository = FocusRepository(context)
            repository.saveFocusAreas(listOf(FocusArea("math", "Math")))
            val session = StudyTimerSession(
                id = "legacy-history", taskId = "unassigned", taskName = "Legacy task label",
                durationMillis = 1_800_000, startedAt = Instant.parse("2026-11-10T12:00:00Z"),
                endedAt = Instant.parse("2026-11-10T12:15:00Z"), actualMillis = 900_000,
                state = StudySessionState.REVIEWED, focusAreaId = "math", note = "Keep this history",
            )
            repository.saveStudySession(session)
            val history = repository.studySessions()
            // A version-24 disk fixture; observations below use only the repository API.
            SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath("jp-freedom.db"), null).use { db ->
                db.execSQL("DROP TABLE tasks")
                db.execSQL("CREATE TABLE tasks (id TEXT PRIMARY KEY, title TEXT NOT NULL, description TEXT NOT NULL DEFAULT '', status TEXT NOT NULL DEFAULT 'OPEN', archived INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL)")
                db.execSQL("INSERT INTO tasks (id,title,created_at) VALUES ('unassigned','Legacy task',1)")
                db.execSQL("INSERT INTO tasks (id,title,archived,created_at) VALUES ('archived','Archived legacy task',1,2)")
                db.version = 24
            }
            val migrated = FocusRepository(context)
            assertEquals(emptyList<Task>(), migrated.tasks())
            assertEquals(history, migrated.studySessions())
            val assigned = Task(id = "assigned", title = "Keep assigned task", focusAreaId = "math")
            assertEquals(TaskSaveResult.Saved, migrated.saveTask(assigned))
            // Retry the upgrade on a partially migrated schema to prove deletion is idempotent.
            SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath("jp-freedom.db"), null).use { it.version = 24 }
            val reopened = FocusRepository(context)
            assertEquals(listOf(assigned), reopened.tasks())
            assertEquals(history, reopened.studySessions())
        } finally { context.deleteDatabase("jp-freedom.db") }
    }

    @Test fun replacingFocusAreasCannotOrphanOpenCompletedOrArchivedTasks() {
        val context = isolatedContext()
        context.deleteDatabase("jp-freedom.db")
        try {
            val repository = FocusRepository(context)
            val areas = listOf(FocusArea("math", "Math"), FocusArea("writing", "Writing"))
            repository.saveFocusAreas(areas)
            val task = Task(id = "owned", title = "Algebra", focusAreaId = "math")
            assertEquals(TaskSaveResult.Saved, repository.saveTask(task))
            for (current in listOf(task, task.copy(status = TaskStatus.COMPLETED), task.copy(archived = true))) {
                assertEquals(TaskMutationResult.Saved, repository.updateTask(current))
                repository.saveFocusAreas(listOf(areas.last()))
                assertEquals(areas, FocusRepository(context).focusAreas())
                assertEquals(listOf(current), repository.tasks())
            }
            // Renaming an owned area is allowed; removing an unused area is allowed.
            val renamed = listOf(FocusArea("math", "Mathematics"))
            repository.saveFocusAreas(renamed)
            assertEquals(renamed, FocusRepository(context).focusAreas())
        } finally { context.deleteDatabase("jp-freedom.db") }
    }

    @Test fun taskHistorySurvivesRenameAndArchiveAndSelectedTasksStayLockedUntilReviewIsSaved() {
        val context = isolatedContext()
        context.deleteDatabase("jp-freedom.db")
        try {
            val repository = FocusRepository(context)
            repository.saveFocusAreas(listOf(FocusArea("english", "English"), FocusArea("writing", "Writing")))
            val task = Task(id = "essay", title = "Draft essay", description = "Introduction", focusAreaId = "english")
            assertEquals(TaskSaveResult.Saved, repository.saveTask(task))
            val startedAt = Instant.parse("2026-11-10T12:00:00Z")
            val session = StudyTimerSession(
                id = "essay-session", taskName = task.title, taskId = task.id, focusAreaId = "english", allowedPackages = emptySet(),
                durationMillis = Duration.ofMinutes(60).toMillis(), startedAt = startedAt,
                endedAt = startedAt.plusSeconds(900), actualMillis = Duration.ofMinutes(15).toMillis(),
                state = StudySessionState.ACTIVE, note = "Wrote the outline",
            )
            repository.saveStudySession(session)

            assertEquals(TaskSaveResult.TaskInUse, repository.saveTask(task.copy(title = "Overwrite active task")))
            assertEquals(TaskMutationResult.TaskInUse, repository.updateTask(task.copy(focusAreaId = "writing")))
            assertEquals(TaskMutationResult.TaskInUse, repository.updateTask(task.copy(archived = true)))

            repository.saveStudySession(session.copy(state = StudySessionState.PENDING_REVIEW))
            assertEquals(TaskMutationResult.TaskInUse, repository.updateTask(task.copy(focusAreaId = "writing")))
            repository.saveStudySession(session.copy(state = StudySessionState.REST_OFFERED))
            val moved = task.copy(focusAreaId = "writing")
            assertEquals(TaskMutationResult.Saved, repository.updateTask(moved))

            repository.saveStudySession(session.copy(state = StudySessionState.REVIEWED))
            val renamed = moved.copy(title = "Plan final essay")
            assertEquals(TaskMutationResult.Saved, repository.updateTask(renamed))
            assertEquals(TaskMutationResult.Saved, repository.updateTask(renamed.copy(status = TaskStatus.COMPLETED)))
            assertEquals(TaskMutationResult.Saved, repository.updateTask(renamed.copy(status = TaskStatus.OPEN)))
            assertEquals(TaskMutationResult.Saved, repository.updateTask(renamed.copy(archived = true)))
            assertEquals(TaskMutationResult.Saved, repository.updateTask(renamed))

            val reopened = FocusRepository(context)
            assertEquals(renamed, reopened.tasks().single())
            val linked = reopened.studySessions().single()
            assertEquals(
                session.copy(
                    state = StudySessionState.REVIEWED,
                    selectedTasks = listOf(SessionTaskSnapshot(task.id, task.title)),
                ),
                linked,
            )
            assertEquals(task.id, linked.taskId)
            assertEquals(15 * 60_000L, linked.actualMillis)
            assertEquals("Wrote the outline", linked.note)
        } finally {
            context.deleteDatabase("jp-freedom.db")
        }
    }

    @Test fun tasksStartOpenAndUnarchivedAndPersistAcrossRepositoryInstances() {
        val context = isolatedContext()
        context.deleteDatabase("jp-freedom.db")
        try {
            val repository = FocusRepository(context)
            repository.saveFocusAreas(listOf(FocusArea("math", "Math")))
            val task = Task(focusAreaId = "math", id = "english-essay", title = "Write English essay", description = "Draft the introduction")

            assertEquals(TaskSaveResult.Saved, repository.saveTask(task))

            val reopenedTask = FocusRepository(context).tasks().single()
            assertEquals(task, reopenedTask)
            assertEquals(TaskStatus.OPEN, reopenedTask.status)
            assertEquals(false, reopenedTask.archived)
        } finally {
            context.deleteDatabase("jp-freedom.db")
        }
    }

    @Test fun taskTitleMustContainNonWhitespaceText() {
        val context = isolatedContext()
        context.deleteDatabase("jp-freedom.db")
        try {
            val repository = FocusRepository(context)
            assertEquals(
                TaskSaveResult.InvalidTitle,
                repository.saveTask(Task(id = "blank", title = "   ", description = "Optional")),
            )
            assertEquals(emptyList<Task>(), repository.tasks())
        } finally {
            context.deleteDatabase("jp-freedom.db")
        }
    }

    @Test fun selectedTaskAssociationSurvivesRepositoryRestartWithoutChangingLegacyHistory() {
        val context = isolatedContext()
        context.deleteDatabase("jp-freedom.db")
        try {
            val repository = FocusRepository(context)
            repository.saveFocusAreas(listOf(FocusArea("math", "Math")))
            val task = Task(focusAreaId = "math", id = "math-review", title = "Review algebra")
            assertEquals(TaskSaveResult.Saved, repository.saveTask(task))
            val selected = StudyTimerSession.start(
                task.title, Duration.ofMinutes(60), AllowedAppsList.ESSENTIALS, Instant.parse("2026-11-10T12:00:00Z"),
            ).copy(
                taskId = task.id,
                focusAreaId = "math",
                selectedTasks = listOf(SessionTaskSnapshot(task.id, task.title)),
            )
            assertEquals(true, repository.startStudySession(selected))

            val legacy = StudyTimerSession(
                id = "legacy-session", taskName = "Old free-text activity", durationMillis = 1_800_000,
                startedAt = Instant.parse("2026-11-09T12:00:00Z"), actualMillis = 900_000,
                state = StudySessionState.REVIEWED,
            )
            repository.saveStudySession(legacy)

            val reopened = FocusRepository(context)
            assertEquals(task.id, reopened.activeStudySession()?.taskId)
            assertEquals("math", reopened.activeStudySession()?.focusAreaId)
            assertEquals(listOf(SessionTaskSnapshot(task.id, task.title)), reopened.activeStudySession()?.selectedTasks)
            val restoredLegacy = reopened.studySessions().single { it.id == legacy.id }
            assertEquals(legacy.taskName, restoredLegacy.taskName)
            assertEquals(legacy.durationMillis, restoredLegacy.durationMillis)
            assertEquals(legacy.actualMillis, restoredLegacy.actualMillis)
            assertEquals(null, restoredLegacy.taskId)
        } finally {
            context.deleteDatabase("jp-freedom.db")
        }
    }

    @Test fun multiTaskSelectionAndFrozenAreaSurviveRepositoryRestart() {
        val context = isolatedContext()
        context.deleteDatabase("jp-freedom.db")
        try {
            val repository = FocusRepository(context)
            repository.saveFocusAreas(listOf(FocusArea("math", "Math"), FocusArea("writing", "Writing")))
            val selectedTasks = listOf(
                Task(id = "read", title = "Read", focusAreaId = "math"),
                Task(id = "practice", title = "Practice", focusAreaId = "math"),
            )
            selectedTasks.forEach { assertEquals(TaskSaveResult.Saved, repository.saveTask(it)) }
            val selected = StudyTimerSession.start(
                "Read", Duration.ofMinutes(60), AllowedAppsList.ESSENTIALS, Instant.parse("2026-11-10T12:00:00Z"),
            ).copy(
                id = "multi-task-session", taskId = "read", taskName = "Read", focusAreaId = "math",
                selectedTasks = selectedTasks.map { SessionTaskSnapshot(it.id, it.title) },
            )

            assertEquals(true, repository.startStudySession(selected))
            val restored = FocusRepository(context).activeStudySession()!!

            assertEquals("math", restored.focusAreaId)
            assertEquals(listOf(SessionTaskSnapshot("read", "Read"), SessionTaskSnapshot("practice", "Practice")), restored.selectedTasks)
        } finally { context.deleteDatabase("jp-freedom.db") }
    }

    @Test fun staleSameIdLifecycleEchoCannotReplaceFrozenTaskOrAreaAttribution() {
        val context = isolatedContext()
        context.deleteDatabase("jp-freedom.db")
        try {
            val repository = FocusRepository(context)
            repository.saveFocusAreas(listOf(FocusArea("math", "Math"), FocusArea("writing", "Writing")))
            val original = listOf(SessionTaskSnapshot("read", "Read"), SessionTaskSnapshot("practice", "Practice"))
            val active = StudyTimerSession.start(
                "Read", Duration.ofMinutes(60), AllowedAppsList.ESSENTIALS, Instant.parse("2026-11-10T12:00:00Z"),
            ).copy(id = "frozen-session", taskId = "read", focusAreaId = "math", selectedTasks = original)
            repository.saveStudySession(active)

            repository.saveStudySession(active.copy(
                taskId = "stale-task", taskName = "Stale echo", focusAreaId = "writing",
                selectedTasks = listOf(SessionTaskSnapshot("stale-task", "Stale echo")),
                state = StudySessionState.PENDING_REVIEW, endedAt = active.startedAt.plusSeconds(300), actualMillis = 300_000,
            ))
            val restored = FocusRepository(context).pendingStudyReview()!!

            assertEquals(StudySessionState.PENDING_REVIEW, restored.state)
            assertEquals("math", restored.focusAreaId)
            assertEquals(original, restored.selectedTasks)
            assertEquals("read", restored.taskId)
        } finally { context.deleteDatabase("jp-freedom.db") }
    }

    @Test fun startRevalidatesEverySelectedTaskBeforeCreatingTheSession() {
        val context = isolatedContext()
        context.deleteDatabase("jp-freedom.db")
        try {
            val repository = FocusRepository(context)
            repository.saveFocusAreas(listOf(FocusArea("math", "Math")))
            val tasks = listOf(Task(id = "read", title = "Read", focusAreaId = "math"), Task(id = "practice", title = "Practice", focusAreaId = "math"))
            tasks.forEach { assertEquals(TaskSaveResult.Saved, repository.saveTask(it)) }
            val request = StudyTimerSession.start("Read", Duration.ofMinutes(30), AllowedAppsList.ESSENTIALS, Instant.now())
                .copy(taskId = "read", taskName = "Read", focusAreaId = "math", selectedTasks = tasks.map { SessionTaskSnapshot(it.id, it.title) })
            assertEquals(TaskMutationResult.Saved, repository.updateTask(tasks[1].copy(status = TaskStatus.COMPLETED)))

            org.junit.Assert.assertFalse(repository.startStudySession(request))
            assertEquals(null, repository.activeStudySession())
        } finally { context.deleteDatabase("jp-freedom.db") }
    }

    @Test fun everySelectedTaskIsLockedUntilReviewAndCanMoveAfterwardWithoutChangingHistory() {
        val context = isolatedContext()
        context.deleteDatabase("jp-freedom.db")
        try {
            val repository = FocusRepository(context)
            repository.saveFocusAreas(listOf(FocusArea("math", "Math"), FocusArea("writing", "Writing")))
            val tasks = listOf(Task(id = "read", title = "Read", focusAreaId = "math"), Task(id = "practice", title = "Practice", focusAreaId = "math"))
            tasks.forEach { assertEquals(TaskSaveResult.Saved, repository.saveTask(it)) }
            val session = StudyTimerSession.start("Read", Duration.ofMinutes(30), AllowedAppsList.ESSENTIALS, Instant.now())
                .copy(taskId = "read", taskName = "Read", focusAreaId = "math", selectedTasks = tasks.map { SessionTaskSnapshot(it.id, it.title) })
            assertEquals(true, repository.startStudySession(session))

            assertEquals(TaskMutationResult.TaskInUse, repository.updateTask(tasks[1].copy(focusAreaId = "writing")))
            repository.saveStudySession(session.copy(state = StudySessionState.PENDING_REVIEW, endedAt = session.startedAt.plusSeconds(300), actualMillis = 300_000))
            assertEquals(TaskMutationResult.TaskInUse, repository.updateTask(tasks[1].copy(focusAreaId = "writing")))
            repository.saveStudySession(session.copy(state = StudySessionState.REVIEWED, endedAt = session.startedAt.plusSeconds(300), actualMillis = 300_000))

            val movedAndRenamed = tasks[1].copy(title = "Practice revised", focusAreaId = "writing")
            assertEquals(TaskMutationResult.Saved, repository.updateTask(movedAndRenamed))
            assertEquals(movedAndRenamed, FocusRepository(context).tasks().single { it.id == "practice" })
            val history = FocusRepository(context).studySessions().single()
            assertEquals("math", history.focusAreaId)
            assertEquals(tasks.map { SessionTaskSnapshot(it.id, it.title) }, history.selectedTasks)
        } finally { context.deleteDatabase("jp-freedom.db") }
    }

    @Test fun taskCannotBeMutatedWhileItsLinkedSessionIsResting() {
        val context = isolatedContext()
        context.deleteDatabase("jp-freedom.db")
        try {
            val repository = FocusRepository(context)
            repository.saveFocusAreas(listOf(FocusArea("math", "Math")))
            val task = Task(focusAreaId = "math", id = "resting-task", title = "Review notes")
            assertEquals(TaskSaveResult.Saved, repository.saveTask(task))
            val session = StudyTimerSession.start(
                task.title, Duration.ofMinutes(25), AllowedAppsList.ESSENTIALS, Instant.now(),
            ).copy(taskId = task.id, state = StudySessionState.BREAKING)
            repository.saveStudySession(session)

            assertEquals(TaskMutationResult.Saved, repository.updateTask(task.copy(title = "Changed")))
            assertEquals("Changed", repository.tasks().single().title)
        } finally {
            context.deleteDatabase("jp-freedom.db")
        }
    }

    @Test fun activeTimerLocksExistingDesktopSites() {
        val context = isolatedContext()
        context.deleteDatabase("jp-freedom.db")
        try {
            val repository = FocusRepository(context)
            assertEquals(BlocklistValidation.Valid, repository.saveDesktopBlockedDomains(listOf("reddit.com")))
            repository.saveStudySession(
                StudyTimerSession.start("Reading", Duration.ofMinutes(25), AllowedAppsList.ESSENTIALS, Instant.now()),
            )
            assertEquals(BlocklistValidation.ActiveBlockLocked, repository.saveDesktopBlockedDomains(emptyList()))
            assertEquals(listOf("reddit.com"), repository.desktopBlockedDomains())
        } finally {
            context.deleteDatabase("jp-freedom.db")
        }
    }

    @Test fun versionTwentyDatabaseWithoutFocusAreasRecoversOnUpgrade() {
        val context = isolatedContext()
        context.deleteDatabase("jp-freedom.db")
        try {
            SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath("jp-freedom.db"), null).use { db ->
                db.version = 20
            }
            assertEquals(emptyList<FocusArea>(), FocusRepository(context).focusAreas())
        } finally {
            context.deleteDatabase("jp-freedom.db")
        }
    }

    @Test fun legacyFocusAreaTableMigratesAndKeepsSessionAssignments() {
        val context = isolatedContext()
        context.deleteDatabase("jp-freedom.db")
        try {
            SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath("jp-freedom.db"), null).use { db ->
                db.execSQL("CREATE TABLE focus_areas (name TEXT PRIMARY KEY NOT NULL)")
                db.execSQL("INSERT INTO focus_areas (name) VALUES ('English')")
                db.execSQL("CREATE TABLE study_sessions (id TEXT PRIMARY KEY, focus_area TEXT, focus_area_id TEXT)")
                db.execSQL("INSERT INTO study_sessions (id, focus_area) VALUES ('session-1', 'English')")
                db.version = 19
            }

            val repository = FocusRepository(context)
            val area = repository.focusAreas().single()
            assertEquals("English", area.name)

            SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath("jp-freedom.db"), null).use { db ->
                assertEquals(27, db.version)
                db.query("focus_areas", arrayOf("id", "name", "position"), null, null, null, null, null).use { cursor ->
                    assertEquals(1, cursor.count)
                    assertEquals(setOf("id", "name", "position"), (0 until cursor.columnCount).map { cursor.getColumnName(it) }.toSet())
                }
                db.query("study_sessions", arrayOf("focus_area_id"), "id = ?", arrayOf("session-1"), null, null, null).use { cursor ->
                    assertEquals(true, cursor.moveToFirst())
                    assertEquals(area.id, cursor.getString(0))
                }
                db.query("study_sessions", arrayOf("completed_task_ids_json"), "id = ?", arrayOf("session-1"), null, null, null).use { cursor ->
                    assertEquals(true, cursor.moveToFirst())
                    assertEquals("[]", cursor.getString(0))
                }
            }
        } finally {
            context.deleteDatabase("jp-freedom.db")
        }
    }

    @Test fun focusAreaAndSessionAssignmentPersistAcrossRepositoryInstances() {
        val context = isolatedContext()
        context.deleteDatabase("jp-freedom.db")
        try {
            val repository = FocusRepository(context)
            val area = FocusArea("english", "English")
            repository.saveFocusAreas(listOf(area))
            repository.saveStudySession(
                StudyTimerSession(
                    id = "session-1",
                    taskName = "Vocabulary",
                    durationMillis = Duration.ofMinutes(25).toMillis(),
                    allowedAppsListId = AllowedAppsList.ESSENTIALS_ID,
                    allowedAppsListName = AllowedAppsList.ESSENTIALS.name,
                    allowedAppPackages = emptySet(),
                    startedAt = Instant.parse("2026-11-13T15:00:00Z"),
                    endedAt = Instant.parse("2026-11-13T15:25:00Z"),
                    actualMillis = Duration.ofMinutes(25).toMillis(),
                    state = StudySessionState.REVIEWED,
                    focusAreaId = area.id,
                    outcome = SessionOutcome.FINISHED,
                    note = "Reviewed words",
                ),
            )

            val reopened = FocusRepository(context)
            assertEquals(listOf(area), reopened.focusAreas())
            assertEquals(area.id, reopened.studySessions().single().focusAreaId)
            assertEquals(SessionOutcome.FINISHED, reopened.studySessions().single().outcome)
            assertEquals("Reviewed words", reopened.studySessions().single().note)
        } finally {
            context.deleteDatabase("jp-freedom.db")
        }
    }

    @Test fun reminderTimePersistsAndReceiverPostsNotificationForToday() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
            context.packageName, android.Manifest.permission.POST_NOTIFICATIONS,
        )
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val originalTime = DailyReviewReminder.time(context)
        try {
            val testTime = LocalTime.of(12, 42)
            DailyReviewReminder.saveTime(context, testTime)
            assertEquals(testTime, DailyReviewReminder.time(context))

            DailyReviewReminderReceiver().onReceive(context, null)

            val reminder = manager.activeNotifications.singleOrNull { it.id == 85 }
            assertNotNull("Daily review reminder should be posted", reminder)
            assertEquals("Review your study day", reminder!!.notification.extras.getString(android.app.Notification.EXTRA_TITLE))
            assertNotNull("Reminder tap should open today's review", reminder.notification.contentIntent)
            assertEquals(LocalDate.now().toString(), DailyReviewReminder.openReviewIntent(context, LocalDate.now()).getStringExtra(DailyReviewReminder.EXTRA_DATE))
        } finally {
            manager.cancel(85)
            DailyReviewReminder.saveTime(context, originalTime)
        }
    }

    private fun isolatedContext(): Context {
        val target = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(target.cacheDir, "focus-flow-android-test").apply { mkdirs() }
        return object : ContextWrapper(target) {
            override fun getApplicationContext(): Context = this
            override fun getDatabasePath(name: String): File = File(directory, name)
            override fun openOrCreateDatabase(name: String, mode: Int, factory: SQLiteDatabase.CursorFactory?): SQLiteDatabase =
                SQLiteDatabase.openOrCreateDatabase(getDatabasePath(name), factory)
            override fun deleteDatabase(name: String): Boolean = getDatabasePath(name).delete()
        }
    }
}
