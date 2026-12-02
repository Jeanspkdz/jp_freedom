package com.jp.freedom.data

import com.jp.freedom.BuildConfig
import com.jp.freedom.data.mocks.MockFocusData
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.jp.freedom.domain.AllowedAppsList
import com.jp.freedom.domain.AccessProfile
import com.jp.freedom.domain.AllowedAppsListPolicy
import com.jp.freedom.domain.AllowedAppsListValidation
import com.jp.freedom.domain.BlocklistValidation
import com.jp.freedom.domain.DEFAULT_DESKTOP_BLOCKED_DOMAINS
import com.jp.freedom.domain.DesktopSiteBlocklist
import com.jp.freedom.domain.MAX_STUDY_HOURS_TARGET_MINUTES
import com.jp.freedom.domain.FocusSettings
import com.jp.freedom.domain.FocusArea
import com.jp.freedom.domain.FocusAreaPolicy
import com.jp.freedom.domain.SyncSnapshot
import com.jp.freedom.domain.SharedStudySession
import com.jp.freedom.domain.StudyTimerSession
import com.jp.freedom.domain.SessionTaskSnapshot
import com.jp.freedom.domain.StudySessionState
import com.jp.freedom.domain.StudySessionStore
import com.jp.freedom.domain.StudyTimerPolicy
import com.jp.freedom.domain.SavedAccessProfile
import com.jp.freedom.domain.SyncFieldConflict
import com.jp.freedom.tasks.domain.Task
import com.jp.freedom.tasks.domain.TaskStatus
import com.jp.freedom.tasks.domain.TaskSaveResult
import com.jp.freedom.tasks.domain.TaskMutationResult
import com.jp.freedom.sync.SyncScheduler
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject

data class PendingSyncState(
    val revision: Long,
    val generation: Long,
    val pending: Boolean,
    val status: SyncStatus,
    val message: String?,
    val pendingPaths: Set<String>,
    val fieldConflicts: List<SyncFieldConflict> = emptyList(),
)

enum class SyncStatus {
    NOT_CONFIGURED,
    PENDING,
    SYNCING,
    UP_TO_DATE,
    CONFLICT_RESOLVED,
    ERROR,
}

data class LocalSyncBundle(val snapshot: SyncSnapshot, val state: PendingSyncState)

/**
 * Plan data and pending sync paths share SQLite transactions so a merge cannot
 * persist a server revision for a snapshot that missed a concurrent local edit.
 */
class FocusRepository(context: Context) : StudySessionStore {
    private val appContext = context.applicationContext
    private val mockMode = BuildConfig.USE_MOCK_DATA
    private val database = FocusDatabase(appContext, inMemory = mockMode)

    fun accessProfiles(): List<SavedAccessProfile> = database.readableDatabase.query(
        "access_profiles", null, null, null, null, null, "name COLLATE NOCASE",
    ).use { cursor -> buildList {
        while (cursor.moveToNext()) add(SavedAccessProfile(
            cursor.getString(cursor.getColumnIndexOrThrow("id")),
            cursor.getString(cursor.getColumnIndexOrThrow("name")),
            jsonPackages(cursor.getString(cursor.getColumnIndexOrThrow("packages"))),
        ))
    } }

    fun saveAccessProfile(profile: SavedAccessProfile) {
        require(profile.name.isNotBlank())
        require(activeStudySession()?.profileId != profile.id) { "Profile is used by an active session" }
        writeAccessProfile(profile)
    }

    private fun writeAccessProfile(profile: SavedAccessProfile) {
        database.writableDatabase.insertWithOnConflict("access_profiles", null, ContentValues().apply {
            put("id", profile.id)
            put("name", profile.name.trim())
            put("packages", JSONArray(profile.packages.sorted()).toString())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun deleteAccessProfile(profileId: String): Boolean {
        if (activeStudySession()?.profileId == profileId) return false
        return database.writableDatabase.delete("access_profiles", "id = ?", arrayOf(profileId)) > 0
    }

    fun reconcileAccessProfiles(installedPackages: Set<String>): List<SavedAccessProfile> {
        activeStudySession()?.let { session ->
            val current = session.allowedPackages?.intersect(installedPackages)
            if (current != session.allowedPackages) {
                saveStudySession(session.copy(allowedPackages = current))
                markDirty(database.writableDatabase, listOf("activeStudySession"))
            }
        }
        return accessProfiles().map { profile ->
            val current = profile.copy(packages = profile.packages intersect installedPackages)
            if (current != profile) writeAccessProfile(current)
            current
        }
    }

    fun removePackageFromProfiles(packageName: String) {
        accessProfiles().forEach { profile ->
            if (packageName in profile.packages) writeAccessProfile(profile.copy(packages = profile.packages - packageName))
        }
        activeStudySession()?.let { session ->
            if (packageName in session.allowedPackages.orEmpty()) {
                saveStudySession(session.copy(allowedPackages = session.allowedPackages.orEmpty() - packageName))
                markDirty(database.writableDatabase, listOf("activeStudySession"))
            }
        }
    }

    private fun jsonPackages(json: String): Set<String> = JSONArray(json).let { array ->
        (0 until array.length()).map(array::getString).toSet()
    }

    fun settings(): FocusSettings = readSettings(database.readableDatabase)

    /** Keep the established completion key shared by first launch and Settings > repeat onboarding. */
    fun completeOnboarding() {
        check(appContext.getSharedPreferences("onboarding", Context.MODE_PRIVATE).edit()
            .putBoolean("complete", true).commit()) { "Could not persist onboarding completion" }
    }


    override fun activeStudySession(): StudyTimerSession? = readStudySession(database.readableDatabase, "state IN (?, ?)", arrayOf(StudySessionState.ACTIVE.name, StudySessionState.BREAKING.name))

    override fun pendingStudyReview(): StudyTimerSession? = readStudySession(database.readableDatabase, "state IN (?, ?)", arrayOf(StudySessionState.PENDING_REVIEW.name, StudySessionState.REST_OFFERED.name))

    fun studySessions(): List<StudyTimerSession> = if (mockMode) {
        val areas = focusAreas()
        MockFocusData.studySessions().mapIndexed { index, session ->
            session.copy(focusAreaId = areas.getOrNull(if (areas.isEmpty()) 0 else index % areas.size)?.id)
        } + readStudySessions(database.readableDatabase)
    } else {
        readStudySessions(database.readableDatabase)
    }

    fun tasks(): List<Task> = if (mockMode) MockFocusData.tasks() else database.readableDatabase.query(
        TABLE_TASKS, arrayOf("id", "title", "description", "status", "archived", "focus_area_id"),
        null, null, null, null, "created_at ASC",
    ).use { cursor -> buildList {
        while (cursor.moveToNext()) add(Task(
            id = cursor.getString(0),
            title = cursor.getString(1),
            description = cursor.getString(2),
            status = TaskStatus.valueOf(cursor.getString(3)),
            archived = cursor.getInt(4) != 0,
            focusAreaId = cursor.nullableString(5),
        ))
    } }

    fun saveTask(task: Task): TaskSaveResult {
        if (mockMode) return MockFocusData.saveTask(task, focusAreas())
        val title = task.title.trim()
        if (title.isBlank()) return TaskSaveResult.InvalidTitle
        if (focusAreas().none { it.id == task.focusAreaId }) return TaskSaveResult.InvalidFocusArea
        val db = database.writableDatabase
        val inserted = db.insertWithOnConflict(TABLE_TASKS, null, ContentValues().apply {
            put("id", task.id)
            put("focus_area_id", task.focusAreaId)
            put("title", title)
            put("description", task.description.trim())
            put("status", TaskStatus.OPEN.name)
            put("archived", 0)
            put("created_at", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_IGNORE)
        if (inserted != -1L) return TaskSaveResult.Saved
        val selected = hasInUseSessionForTask(db, task.id)
        return if (selected) TaskSaveResult.TaskInUse else TaskSaveResult.AlreadyExists
    }

    fun updateTask(task: Task): TaskMutationResult {
        if (mockMode) return MockFocusData.updateTask(task, focusAreas())
        val title = task.title.trim()
        if (title.isBlank()) return TaskMutationResult.InvalidTitle
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            val exists = db.query(TABLE_TASKS, arrayOf("id"), "id = ?", arrayOf(task.id), null, null, null, "1").use { it.moveToFirst() }
            if (!exists) return TaskMutationResult.NotFound
            val inUse = hasInUseSessionForTask(db, task.id)
            if (inUse) return TaskMutationResult.TaskInUse
            if (focusAreas().none { it.id == task.focusAreaId }) return TaskMutationResult.InvalidFocusArea
            val changed = db.update(
                TABLE_TASKS,
                ContentValues().apply {
                    put("focus_area_id", task.focusAreaId)
                    put("title", title)
                    put("description", task.description.trim())
                    put("status", task.status.name)
                    put("archived", if (task.archived) 1 else 0)
                },
                "id = ?",
                arrayOf(task.id),
            )
            if (changed == 1) {
                db.setTransactionSuccessful()
                return TaskMutationResult.Saved
            }
            return TaskMutationResult.NotFound
        } finally {
            db.endTransaction()
        }
    }

    override fun completeTask(taskId: String): Boolean {
        if (mockMode) {
            val task = MockFocusData.tasks().firstOrNull { it.id == taskId } ?: return false
            return MockFocusData.updateTask(task.copy(status = TaskStatus.COMPLETED), focusAreas()) == TaskMutationResult.Saved
        }
        val db = database.writableDatabase
        val updated = db.update(
            TABLE_TASKS,
            ContentValues().apply { put("status", TaskStatus.COMPLETED.name) },
            "id = ? AND status = ? AND archived = 0",
            arrayOf(taskId, TaskStatus.OPEN.name),
        ) == 1
        return updated
    }

    private fun hasInUseSessionForTask(db: SQLiteDatabase, taskId: String): Boolean {
        val activeIds = db.query(
            "study_sessions", arrayOf("id"), "state IN (?, ?)",
            arrayOf(StudySessionState.ACTIVE.name, StudySessionState.PENDING_REVIEW.name),
            null, null, null,
        ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }
        return activeIds.any { id -> readStudySession(db, "id = ?", arrayOf(id))?.sessionTaskSnapshots()?.any { it.taskId == taskId } == true }
    }

    private fun readStudyHistory(db: SQLiteDatabase): List<StudyTimerSession> = db.query(
        "study_sessions", null, "state = ?", arrayOf(StudySessionState.REVIEWED.name), null, null, "started_at DESC",
    ).use { cursor -> buildList {
        while (cursor.moveToNext()) {
            val sessionId = cursor.getString(cursor.getColumnIndexOrThrow("id"))
            readStudySession(db, "id = ?", arrayOf(sessionId))?.let(::add)
        }
    } }

    private fun readStudySessions(db: SQLiteDatabase): List<StudyTimerSession> = db.query(
        "study_sessions", null, null, null, null, null, "started_at DESC",
    ).use { cursor -> buildList {
        while (cursor.moveToNext()) {
            val id = cursor.getColumnIndexOrThrow("id")
            val sessionId = cursor.getString(id)
            readStudySession(db, "id = ?", arrayOf(sessionId))?.let(::add)
        }
    } }

    fun focusAreas(): List<FocusArea> {
        val savedAreas = database.readableDatabase.query(
        "focus_areas", arrayOf("id", "name"), null, null, null, null, "position ASC",
    ).use { cursor -> buildList {
        while (cursor.moveToNext()) add(FocusArea(cursor.getString(0), cursor.getString(1)))
    } }
        return if (mockMode && savedAreas.isEmpty()) MockFocusData.focusAreas() else savedAreas
    }

    fun allowedAppsLists(): List<AllowedAppsList> = database.readableDatabase.query(
        TABLE_ALLOWED_APPS_LISTS,
        arrayOf("id", "name", "package_names"),
        null,
        null,
        null,
        null,
        "name COLLATE NOCASE ASC",
    ).use { cursor -> buildList {
        while (cursor.moveToNext()) add(
            AllowedAppsList(
                id = cursor.getString(0),
                name = cursor.getString(1),
                packageNames = cursor.getString(2).toPackageSet(),
            ),
        )
    } }

    fun saveAllowedAppsList(list: AllowedAppsList): AllowedAppsListValidation {
        val locked = (activeStudySession() ?: pendingStudyReview())?.allowedAppsListId == list.id
        if (locked) return AllowedAppsListValidation.ActiveSessionLocked
        val existing = allowedAppsLists()
        val validation = AllowedAppsListPolicy.validate(list.name, existing, list.id)
        if (validation != AllowedAppsListValidation.Valid) return validation
        database.writableDatabase.insertWithOnConflict(
            TABLE_ALLOWED_APPS_LISTS,
            null,
            ContentValues().apply {
                put("id", list.id)
                put("name", list.name.trim())
                put("package_names", JSONArray(list.packageNames.sorted()).toString())
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
        return AllowedAppsListValidation.Valid
    }

    fun deleteAllowedAppsList(id: String): AllowedAppsListValidation {
        val locked = (activeStudySession() ?: pendingStudyReview())?.allowedAppsListId == id
        if (locked) return AllowedAppsListValidation.ActiveSessionLocked
        database.writableDatabase.delete(TABLE_ALLOWED_APPS_LISTS, "id = ?", arrayOf(id))
        return AllowedAppsListValidation.Valid
    }

    fun removeUninstalledAllowedApps(installedPackages: Set<String>) {
        val lockedId = (activeStudySession() ?: pendingStudyReview())?.allowedAppsListId
        val db = database.writableDatabase
        val lists = allowedAppsLists()
        lists.filter { it.id != lockedId }.forEach { list ->
            val remaining = list.packageNames.intersect(installedPackages)
            if (remaining != list.packageNames) {
                db.update(
                    TABLE_ALLOWED_APPS_LISTS,
                    ContentValues().apply { put("package_names", JSONArray(remaining.sorted()).toString()) },
                    "id = ?",
                    arrayOf(list.id),
                )
            }
        }
    }

    /** Returns false without changes when replacement would orphan a task. */
    fun saveFocusAreas(areas: List<FocusArea>): Boolean {
        val cleaned = FocusAreaPolicy.prepare(areas)
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            val retainedIds = cleaned.map { it.id }.toSet()
            if (tasks().any { it.focusAreaId !in retainedIds }) return false
            db.delete("focus_areas", null, null)
            cleaned.forEachIndexed { index, area ->
                db.insertOrThrow("focus_areas", null, ContentValues().apply {
                    put("id", area.id)
                    put("name", area.name)
                    put("position", index)
                })
            }
            db.setTransactionSuccessful()
            return true
        } finally {
            db.endTransaction()
        }
    }

    override fun saveStudySession(session: StudyTimerSession) {
        val previous = readStudySession(database.readableDatabase, "id = ?", arrayOf(session.id))
        val frozenSession = if (previous == null) session else preserveSessionAttribution(session, previous)
        val values = ContentValues().apply {
            put("id", frozenSession.id); put("task_name", frozenSession.taskName); put("duration_ms", frozenSession.durationMillis)
            put("task_id", frozenSession.taskId)
            put("access_profile", "ESSENTIALS_ONLY")
            put("profile_id", frozenSession.profileId)
            put("profile_name", frozenSession.profileName)
            put("allowed_list_id", frozenSession.allowedAppsListId)
            put("allowed_list_name", frozenSession.allowedAppsListName)
            put("allowed_packages", JSONArray((frozenSession.allowedPackages ?: frozenSession.allowedAppPackages).sorted()).toString())
            put("started_at", frozenSession.startedAt.toEpochMilli())
            frozenSession.endedAt?.let { put("ended_at", it.toEpochMilli()) } ?: putNull("ended_at")
            put("actual_ms", frozenSession.actualMillis); put("state", frozenSession.state.name)
            frozenSession.outcome?.let { put("completion_status", it.name) } ?: putNull("completion_status")
            put("note", frozenSession.note); put("remaining", frozenSession.remaining)
            frozenSession.breakStartedAt?.let { put("break_started_at", it.toEpochMilli()) } ?: putNull("break_started_at")
            put("break_duration_ms", frozenSession.breakDurationMillis); put("next_task", frozenSession.nextTask)
            frozenSession.focusAreaId?.let { put("focus_area_id", it) } ?: putNull("focus_area_id")
            frozenSession.selectedTasks?.let { put("selected_tasks_json", encodeSessionTasks(it).toString()) }
                ?: putNull("selected_tasks_json")
            put("completed_task_ids_json", JSONArray(frozenSession.completedTaskIds.sorted()).toString())
        }
        val db = database.writableDatabase
        db.insertWithOnConflict("study_sessions", null, values, SQLiteDatabase.CONFLICT_REPLACE)
        markDirty(db, listOf("studyHistory.${frozenSession.id}"))
        if (frozenSession.state == StudySessionState.REST_OFFERED || frozenSession.state == StudySessionState.BREAKING || frozenSession.state == StudySessionState.REVIEWED) {
            markDirty(db, listOf("pendingStudyReviewSessionId"))
        }
        scheduleSync()
    }

    /** Clears timer history and reviews without modifying plans or site settings. */
    fun clearStudyHistory() {
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            db.delete("study_sessions", "state = ?", arrayOf(StudySessionState.REVIEWED.name))
            markDirty(db, listOf("studyHistory.clear"))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        scheduleSync()
    }

    fun deleteStudyHistoryEntry(id: String) {
        val db = database.writableDatabase
        val deleted = db.delete("study_sessions", "id = ? AND state = ?", arrayOf(id, StudySessionState.REVIEWED.name))
        if (deleted == 1) {
            markDirty(db, listOf("studyHistory.$id.deleted"))
            scheduleSync()
        }
    }

    override fun startStudySession(session: StudyTimerSession): Boolean {
        val db = database.writableDatabase
        var started = false
        db.beginTransaction()
        try {
            val requestedTasks = session.sessionTaskSnapshots()
            if (requestedTasks.isEmpty() || requestedTasks.map(SessionTaskSnapshot::taskId).distinct().size != requestedTasks.size) return false
            if (session.focusAreaId.isNullOrBlank()) return false
            val authoritativeTasks = requestedTasks.map { requested ->
                val task = db.query(
                    TABLE_TASKS, arrayOf("title", "status", "archived", "focus_area_id"), "id = ?", arrayOf(requested.taskId), null, null, null, "1",
                ).use { cursor ->
                    if (!cursor.moveToFirst()) return false
                    if (cursor.getString(1) != TaskStatus.OPEN.name || cursor.getInt(2) != 0 || cursor.getString(3) != session.focusAreaId) return false
                    SessionTaskSnapshot(requested.taskId, cursor.getString(0))
                }
                task
            }
            val areaExists = db.query("focus_areas", arrayOf("id"), "id = ?", arrayOf(session.focusAreaId), null, null, null, "1").use { it.moveToFirst() }
            if (!areaExists) return false
            val existing = db.rawQuery("SELECT 1 FROM study_sessions WHERE state IN (?, ?, ?, ?) LIMIT 1", arrayOf("ACTIVE", "PENDING_REVIEW", "REST_OFFERED", "BREAKING")).use { it.moveToFirst() }
            if (existing) return false
            val firstTask = authoritativeTasks.first()
            saveStudySession(session.copy(
                taskId = firstTask.taskId,
                taskName = firstTask.title,
                selectedTasks = authoritativeTasks,
            ))
            markDirty(db, listOf("activeStudySession"))
            db.setTransactionSuccessful()
            started = true
        } finally {
            db.endTransaction()
        }
        if (started) scheduleSync()
        return started
    }

    override fun finishStudySession(session: StudyTimerSession): Boolean {
        val db = database.writableDatabase
        var finished = false
        db.beginTransaction()
        try {
            finished = db.update(
                "study_sessions",
                ContentValues().apply {
                    put("ended_at", session.endedAt?.toEpochMilli())
                    put("actual_ms", session.actualMillis)
                    put("state", session.state.name)
                },
                "id = ? AND state = ?",
                arrayOf(session.id, StudySessionState.ACTIVE.name),
            ) == 1
            if (finished) {
                markDirty(db, listOf("activeStudySession"))
                db.setTransactionSuccessful()
            }
        } finally {
            db.endTransaction()
        }
        if (finished) scheduleSync()
        return finished
    }

    private fun readStudySession(db: SQLiteDatabase, where: String, args: Array<String>): StudyTimerSession? =
        db.query("study_sessions", null, where, args, null, null, "started_at DESC", "1").use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            StudyTimerSession(
                id = cursor.getString(cursor.getColumnIndexOrThrow("id")),
                taskName = cursor.getString(cursor.getColumnIndexOrThrow("task_name")),
                durationMillis = cursor.getLong(cursor.getColumnIndexOrThrow("duration_ms")),
                taskId = cursor.getColumnIndexOrThrow("task_id").let { if (cursor.isNull(it)) null else cursor.getString(it) },
                profileId = cursor.getColumnIndexOrThrow("profile_id").let { if (cursor.isNull(it)) null else cursor.getString(it) },
                profileName = cursor.getString(cursor.getColumnIndexOrThrow("profile_name")),
                allowedPackages = cursor.getColumnIndexOrThrow("allowed_packages").let { if (cursor.isNull(it)) null else jsonPackages(cursor.getString(it)) },
                allowedAppsListId = cursor.getString(cursor.getColumnIndexOrThrow("allowed_list_id")),
                allowedAppsListName = cursor.getString(cursor.getColumnIndexOrThrow("allowed_list_name")),
                allowedAppPackages = cursor.getColumnIndexOrThrow("allowed_packages").let {
                    if (cursor.isNull(it)) emptySet() else cursor.getString(it).toPackageSet()
                },
                startedAt = Instant.ofEpochMilli(cursor.getLong(cursor.getColumnIndexOrThrow("started_at"))),
                endedAt = cursor.getColumnIndexOrThrow("ended_at").let { if (cursor.isNull(it)) null else Instant.ofEpochMilli(cursor.getLong(it)) },
                actualMillis = cursor.getLong(cursor.getColumnIndexOrThrow("actual_ms")),
                state = StudySessionState.valueOf(cursor.getString(cursor.getColumnIndexOrThrow("state"))),
                outcome = cursor.getColumnIndexOrThrow("completion_status").let { index ->
                    if (cursor.isNull(index)) null else when (cursor.getString(index)) {
                        "FINISHED" -> com.jp.freedom.domain.SessionOutcome.FINISHED
                        "NOT_FINISHED", "NOT_DONE", "PARTLY_DONE" -> com.jp.freedom.domain.SessionOutcome.NOT_FINISHED
                        else -> null
                    }
                },
                note = cursor.getString(cursor.getColumnIndexOrThrow("note")) ?: "",
                remaining = cursor.getString(cursor.getColumnIndexOrThrow("remaining")) ?: "",
                breakStartedAt = cursor.getColumnIndexOrThrow("break_started_at").let { if (cursor.isNull(it)) null else Instant.ofEpochMilli(cursor.getLong(it)) },
                breakDurationMillis = cursor.getLong(cursor.getColumnIndexOrThrow("break_duration_ms")),
                nextTask = cursor.getString(cursor.getColumnIndexOrThrow("next_task")) ?: "",
                focusAreaId = cursor.getColumnIndexOrThrow("focus_area_id").let { if (cursor.isNull(it)) null else cursor.getString(it) },
                selectedTasks = cursor.getColumnIndexOrThrow("selected_tasks_json").let { index ->
                    if (cursor.isNull(index)) null else decodeSessionTasks(cursor.getString(index))
                },
                completedTaskIds = cursor.getColumnIndexOrThrow("completed_task_ids_json").let { index ->
                    if (cursor.isNull(index)) emptySet() else cursor.getString(index).toPackageSet()
                },
            )
        }

    fun desktopBlockedDomains(): List<String> = readDomains(database.readableDatabase)

    fun saveSettings(settings: FocusSettings) {
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            val previous = readSettings(db)
            val values = ContentValues().apply {
                put(COLUMN_SETTINGS_ID, 1)
                put(COLUMN_REQUIRED_COUNT, settings.requiredBlockCount)
                put(COLUMN_CUTOFF_MINUTE, settings.eveningCutoff.toMinuteOfDay())
                put(COLUMN_STUDY_TARGET_MINUTES, settings.studyHoursTargetMinutes)
                put(COLUMN_BREAK_MINUTES, settings.breakMinutes)
            }
            db.insertWithOnConflict(TABLE_SETTINGS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
            val paths = buildList {
                if (previous.requiredBlockCount != settings.requiredBlockCount) add("settings.requiredBlockCount")
                if (previous.eveningCutoff != settings.eveningCutoff) add("settings.eveningCutoff")
            }
            markDirty(db, paths)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        scheduleSync()
    }

    fun saveDesktopBlockedDomains(input: List<String>): BlocklistValidation {
        val domains = input.map(DesktopSiteBlocklist::normalize)
        val validation = DesktopSiteBlocklist.validate(domains)
        if (validation != BlocklistValidation.Valid) return validation

        val db = database.writableDatabase
        var changed = false
        db.beginTransaction()
        try {
            val previous = readDomains(db).toSet()
            val updated = domains.toSet()
            val activeTimer = readStudySession(db, "state = ?", arrayOf(StudySessionState.ACTIVE.name))
                ?.let { it.startedAt.plusMillis(it.durationMillis).isAfter(Instant.now()) } == true
            if (activeTimer && !updated.containsAll(previous)) return BlocklistValidation.ActiveBlockLocked
            val paths = ((previous - updated) + (updated - previous)).map { "desktopBlockedDomains.$it" }
            if (paths.isNotEmpty()) {
                db.delete(TABLE_DESKTOP_DOMAINS, null, null)
                domains.forEach { domain ->
                    db.insert(TABLE_DESKTOP_DOMAINS, null, ContentValues().apply { put(COLUMN_DOMAIN, domain) })
                }
                markDirty(db, paths)
                changed = true
                db.setTransactionSuccessful()
            }
        } finally {
            db.endTransaction()
        }
        if (changed) scheduleSync()
        return BlocklistValidation.Valid
    }

    fun syncBundle(): LocalSyncBundle {
        val db = database.readableDatabase
        return LocalSyncBundle(
            snapshot = readSnapshot(db),
            state = readSyncState(db),
        )
    }

    fun syncState(): PendingSyncState = readSyncState(database.readableDatabase)

    fun resolveFieldConflict(path: String, keepRemoteValue: Boolean) {
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            val conflict = readFieldConflicts(db).firstOrNull { it.path == path } ?: return
            if (keepRemoteValue) applyFieldValue(db, conflict.path, conflict.remoteValue)
            val remaining = readFieldConflicts(db).filterNot { it.path == path }
            writeFieldConflicts(db, remaining)
            markDirty(db, listOf(path, "fieldConflicts.$path.resolved"))
            db.update(TABLE_SYNC_STATE, ContentValues().apply {
                put(COLUMN_PENDING, 1)
                put(COLUMN_STATUS, SyncStatus.PENDING.name)
                putNull(COLUMN_MESSAGE)
            }, "$COLUMN_SETTINGS_ID = 1", null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        scheduleSync()
    }

    fun markSyncing() = updateSyncMetadata(status = SyncStatus.SYNCING, message = null)

    fun markSyncError(message: String) = updateSyncMetadata(status = SyncStatus.ERROR, message = message)

    fun markNotConfigured() = updateSyncMetadata(status = SyncStatus.NOT_CONFIGURED, message = null)

    fun resetSyncForEndpointChange() {
        val db = database.writableDatabase
        db.beginTransaction()
        try {
            markDirty(db, listOf("snapshot.replaceAll"))
            val values = ContentValues().apply {
                put(COLUMN_REVISION, -1)
                put(COLUMN_PENDING, 1)
                put(COLUMN_STATUS, SyncStatus.PENDING.name)
                putNull(COLUMN_MESSAGE)
            }
            db.update(TABLE_SYNC_STATE, values, "$COLUMN_SETTINGS_ID = 1", null)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        scheduleSync()
    }

    fun requestSync() {
        val state = syncState()
        updateSyncMetadata(status = if (state.pending) SyncStatus.PENDING else SyncStatus.SYNCING, message = null)
        scheduleSync()
    }

    fun markSynced(revision: Long, sentGeneration: Long, conflictResolved: Boolean) {
        val db = database.writableDatabase
        var scheduleAgain = false
        db.beginTransaction()
        try {
            val current = readSyncState(db)
            val stillPending = current.generation != sentGeneration
            if (!stillPending) db.delete(TABLE_SYNC_CHANGES, null, null)
            val values = ContentValues().apply {
                put(COLUMN_REVISION, revision)
                put(COLUMN_PENDING, if (stillPending) 1 else 0)
                put(COLUMN_STATUS, when {
                    stillPending -> SyncStatus.PENDING.name
                    conflictResolved -> SyncStatus.CONFLICT_RESOLVED.name
                    else -> SyncStatus.UP_TO_DATE.name
                })
                if (stillPending) put(COLUMN_MESSAGE, "New changes are waiting to sync.") else putNull(COLUMN_MESSAGE)
            }
            db.update(TABLE_SYNC_STATE, values, "$COLUMN_SETTINGS_ID = 1", null)
            scheduleAgain = stillPending
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        if (scheduleAgain) scheduleSync()
    }

    fun setReconciledSnapshot(
        snapshot: SyncSnapshot,
        revision: Long,
        conflictResolved: Boolean,
        expectedGeneration: Long,
    ): Boolean {
        val db = database.writableDatabase
        var applied = false
        db.beginTransaction()
        try {
            if (readSyncState(db).generation != expectedGeneration) return false
            val resolvingCompetingStarts = readSessionStartCandidates(db).size > 1
                && snapshot.sessionStartCandidates.isEmpty()
            replaceSnapshot(db, snapshot)
            if (snapshot.activeStudySession == null) {
                val activeSession = readStudySession(
                    db,
                    "state = ?",
                    arrayOf(StudySessionState.ACTIVE.name),
                )
                val now = Instant.now()
                activeSession?.let { active ->
                    val sharedStop = StudyTimerPolicy.stopForSharedReview(
                        active,
                        snapshot.pendingStudyReviewSessionId,
                        now,
                    )
                    val ended = sharedStop ?: active.takeIf { it.id.startsWith("chrome-") }?.let {
                        StudyTimerPolicy.finishIfDue(it, now) ?: StudyTimerPolicy.stop(it, now)
                    }
                    ended?.let {
                        saveStudySession(it)
                        markDirty(db, listOf("activeStudySession", "pendingStudyReviewSessionId"))
                    }
                }
            }
            snapshot.activeStudySession?.let { shared ->
                val active = readStudySession(db, "state IN (?, ?)", arrayOf(StudySessionState.ACTIVE.name, StudySessionState.BREAKING.name))
                val pendingReview = readStudySession(db, "state IN (?, ?)", arrayOf(StudySessionState.PENDING_REVIEW.name, StudySessionState.REST_OFFERED.name))
                val canReceive = (resolvingCompetingStarts || active == null || active.id == shared.id)
                    && (pendingReview == null || pendingReview.id == shared.id)
                if (canReceive) {
                    val local = active?.takeIf { it.id == shared.id } ?: pendingReview?.takeIf { it.id == shared.id }
                    val localTasks = local?.let { it.selectedTasks ?: it.sessionTaskSnapshots().takeIf { tasks -> tasks.isNotEmpty() } }
                    val preserved = if (local == null) shared else shared.copy(
                        taskId = localTasks?.firstOrNull()?.taskId ?: local.taskId ?: shared.taskId,
                        taskName = localTasks?.firstOrNull()?.title ?: local.taskName,
                        focusAreaId = local.focusAreaId ?: shared.focusAreaId,
                        selectedTasks = localTasks ?: shared.selectedTasks,
                    )
                    val received = StudyTimerPolicy.receiveSharedSession(preserved, Instant.now())
                    saveStudySession(received)
                    val changedPaths = mutableListOf<String>()
                    if (received.state == StudySessionState.PENDING_REVIEW) {
                        changedPaths += listOf("activeStudySession", "pendingStudyReviewSessionId")
                    }
                    if (readReceivedSessionId(db) != shared.id) {
                        db.update(TABLE_SYNC_STATE, ContentValues().apply { put(COLUMN_RECEIVED_SESSION_ID, shared.id) }, "$COLUMN_SETTINGS_ID = 1", null)
                        changedPaths += "phoneReceivedStudySessionId"
                    }
                    markDirty(db, changedPaths)
                }
            }
            val values = ContentValues().apply {
                put(COLUMN_REVISION, revision)
                if (conflictResolved) put(COLUMN_STATUS, SyncStatus.CONFLICT_RESOLVED.name)
                else put(COLUMN_STATUS, SyncStatus.SYNCING.name)
                put(COLUMN_PENDING, if (readSyncState(db).pending) 1 else 0)
                putNull(COLUMN_MESSAGE)
            }
            db.update(TABLE_SYNC_STATE, values, "$COLUMN_SETTINGS_ID = 1", null)
            applied = true
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return applied
    }

    private fun scheduleSync() {
        if (!mockMode) SyncScheduler.schedule(appContext)
    }

    private fun readSettings(db: SQLiteDatabase): FocusSettings = db.query(
        TABLE_SETTINGS,
        arrayOf(COLUMN_REQUIRED_COUNT, COLUMN_CUTOFF_MINUTE, COLUMN_STUDY_TARGET_MINUTES, COLUMN_BREAK_MINUTES),
        "$COLUMN_SETTINGS_ID = 1",
        null,
        null,
        null,
        null,
    ).use { cursor ->
        if (!cursor.moveToFirst()) return@use FocusSettings()
        runCatching {
            FocusSettings(
                requiredBlockCount = cursor.getInt(0).coerceAtLeast(1),
                eveningCutoff = LocalTime.of(cursor.getInt(1) / 60, cursor.getInt(1) % 60),
                studyHoursTargetMinutes = cursor.getInt(2).coerceIn(30, MAX_STUDY_HOURS_TARGET_MINUTES),
                breakMinutes = cursor.getInt(3).coerceIn(1, 60),
            )
        }.getOrDefault(FocusSettings())
    }

    private fun readDomains(db: SQLiteDatabase): List<String> = db.query(
        TABLE_DESKTOP_DOMAINS,
        arrayOf(COLUMN_DOMAIN),
        null,
        null,
        null,
        null,
        "$COLUMN_DOMAIN ASC",
    ).use { cursor -> buildList { while (cursor.moveToNext()) add(cursor.getString(0)) } }

    private fun applyFieldValue(db: SQLiteDatabase, path: String, value: String) {
        when {
            path == "settings.requiredBlockCount" -> db.update(TABLE_SETTINGS, ContentValues().apply { put(COLUMN_REQUIRED_COUNT, value.toInt()) }, "$COLUMN_SETTINGS_ID = 1", null)
            path == "settings.eveningCutoff" -> db.update(TABLE_SETTINGS, ContentValues().apply { put(COLUMN_CUTOFF_MINUTE, LocalTime.parse(value).toMinuteOfDay()) }, "$COLUMN_SETTINGS_ID = 1", null)
            path.startsWith("desktopBlockedDomains.") -> {
                val domain = path.removePrefix("desktopBlockedDomains.")
                if (value == "included") db.insertWithOnConflict(TABLE_DESKTOP_DOMAINS, null, ContentValues().apply { put(COLUMN_DOMAIN, domain) }, SQLiteDatabase.CONFLICT_REPLACE)
                else db.delete(TABLE_DESKTOP_DOMAINS, "$COLUMN_DOMAIN = ?", arrayOf(domain))
            }
        }
    }

    private fun readFieldConflicts(db: SQLiteDatabase): List<SyncFieldConflict> = readJsonColumn(db, COLUMN_FIELD_CONFLICTS).let { source ->
        val array = JSONArray(source)
        buildList {
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                add(SyncFieldConflict(item.getString("path"), item.getString("remoteValue"), item.getString("localValue")))
            }
        }
    }

    private fun writeFieldConflicts(db: SQLiteDatabase, conflicts: List<SyncFieldConflict>) {
        val array = JSONArray().apply {
            conflicts.forEach { item -> put(JSONObject().apply {
                put("path", item.path); put("remoteValue", item.remoteValue); put("localValue", item.localValue)
            }) }
        }
        db.update(TABLE_SYNC_STATE, ContentValues().apply { put(COLUMN_FIELD_CONFLICTS, array.toString()) }, "$COLUMN_SETTINGS_ID = 1", null)
    }

    private fun readSessionStartCandidates(db: SQLiteDatabase): List<SharedStudySession> = readJsonColumn(db, COLUMN_SESSION_CANDIDATES).let { source ->
        val array = JSONArray(source)
        buildList {
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                add(SharedStudySession(
                    item.getString("id"), item.getString("taskName"), Instant.parse(item.getString("startedAt")),
                    Instant.parse(item.getString("endsAt")), AccessProfile.valueOf(item.getString("accessProfile")),
                    item.optString("profileId").takeIf { it.isNotBlank() && it != "null" },
                    item.optString("profileName", "Essentials only"),
                    item.optJSONArray("allowedPackages")?.let { packages -> (0 until packages.length()).map(packages::getString).toSet() },
                    item.optString("taskId").takeIf { it.isNotBlank() && it != "null" },
                    item.optString("focusAreaId").takeIf { it.isNotBlank() && it != "null" },
                    item.optJSONArray("selectedTasks")?.let(::decodeSessionTasks),
                ))
            }
        }
    }

    private fun writeSessionStartCandidates(db: SQLiteDatabase, candidates: List<SharedStudySession>) {
        val array = JSONArray().apply {
            candidates.forEach { item -> put(JSONObject().apply {
                put("id", item.id); put("taskName", item.taskName); put("startedAt", item.startedAt.toString())
                put("endsAt", item.endsAt.toString()); put("accessProfile", item.accessProfile.name)
                put("profileId", item.profileId ?: JSONObject.NULL)
                put("profileName", item.profileName)
                put("taskId", item.taskId ?: JSONObject.NULL)
                put("focusAreaId", item.focusAreaId ?: JSONObject.NULL)
                item.selectedTasks?.let { put("selectedTasks", encodeSessionTasks(it)) }
                item.allowedPackages?.let { put("allowedPackages", JSONArray(it.sorted())) }
            }) }
        }
        db.update(TABLE_SYNC_STATE, ContentValues().apply { put(COLUMN_SESSION_CANDIDATES, array.toString()) }, "$COLUMN_SETTINGS_ID = 1", null)
    }

    private fun readJsonColumn(db: SQLiteDatabase, column: String): String = db.query(
        TABLE_SYNC_STATE, arrayOf(column), "$COLUMN_SETTINGS_ID = 1", null, null, null, null,
    ).use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) ?: "[]" else "[]" }

    private fun readSnapshot(db: SQLiteDatabase) = SyncSnapshot(
        settings = readSettings(db),
        desktopBlockedDomains = readDomains(db),
        blocks = emptyList(),
        activeStudySession = readStudySession(db, "state = ?", arrayOf(StudySessionState.ACTIVE.name))?.let { session ->
            SharedStudySession(
                id = session.id,
                taskName = session.taskName,
                taskId = session.taskId,
                startedAt = session.startedAt,
                endsAt = session.startedAt.plusMillis(session.durationMillis),
                accessProfile = session.accessProfile,
                profileId = session.profileId,
                profileName = session.profileName,
                allowedPackages = session.allowedPackages,
                focusAreaId = session.focusAreaId,
                selectedTasks = session.selectedTasks,
            )
        },
        phoneReceivedStudySessionId = readReceivedSessionId(db),
        pendingStudyReviewSessionId = readStudySession(
            db,
            "state IN (?, ?)",
            arrayOf(StudySessionState.PENDING_REVIEW.name, StudySessionState.REST_OFFERED.name),
        )?.id,
        studyHistory = readStudyHistory(db),
        sessionStartCandidates = readSessionStartCandidates(db),
        fieldConflicts = readFieldConflicts(db),
    )

    private fun readReceivedSessionId(db: SQLiteDatabase): String? = db.query(
        TABLE_SYNC_STATE,
        arrayOf(COLUMN_RECEIVED_SESSION_ID),
        "$COLUMN_SETTINGS_ID = 1",
        null,
        null,
        null,
        null,
    ).use { cursor -> if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null }

    private fun readSyncState(db: SQLiteDatabase): PendingSyncState {
        val metadata = db.query(
            TABLE_SYNC_STATE,
            arrayOf(COLUMN_REVISION, COLUMN_GENERATION, COLUMN_PENDING),
            "$COLUMN_SETTINGS_ID = 1",
            null,
            null,
            null,
            null,
        ).use { cursor ->
            if (!cursor.moveToFirst()) return@use longArrayOf(-1, 0, 0)
            longArrayOf(cursor.getLong(0), cursor.getLong(1), cursor.getLong(2))
        }
        val statusAndMessage = db.query(
            TABLE_SYNC_STATE,
            arrayOf(COLUMN_STATUS, COLUMN_MESSAGE),
            "$COLUMN_SETTINGS_ID = 1",
            null,
            null,
            null,
            null,
        ).use { cursor ->
            if (!cursor.moveToFirst()) SyncStatus.NOT_CONFIGURED to null
            else runCatching { SyncStatus.valueOf(cursor.getString(0)) }
                .getOrDefault(SyncStatus.ERROR) to cursor.nullableString(1)
        }
        val paths = db.query(TABLE_SYNC_CHANGES, arrayOf(COLUMN_PATH), null, null, null, null, null)
            .use { cursor -> buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) } }
        return PendingSyncState(
            revision = metadata[0],
            generation = metadata[1],
            pending = metadata[2] != 0L,
            status = statusAndMessage.first,
            message = statusAndMessage.second,
            pendingPaths = paths,
            fieldConflicts = readFieldConflicts(db),
        )
    }

    private fun updateSyncMetadata(status: SyncStatus, message: String?) {
        val values = ContentValues().apply {
            put(COLUMN_STATUS, status.name)
            if (message == null) putNull(COLUMN_MESSAGE) else put(COLUMN_MESSAGE, message)
        }
        database.writableDatabase.update(TABLE_SYNC_STATE, values, "$COLUMN_SETTINGS_ID = 1", null)
    }

    private fun markDirty(db: SQLiteDatabase, paths: List<String>) {
        val uniquePaths = paths.distinct()
        if (uniquePaths.isEmpty()) return
        uniquePaths.forEach { path ->
            db.insertWithOnConflict(
                TABLE_SYNC_CHANGES,
                null,
                ContentValues().apply { put(COLUMN_PATH, path) },
                SQLiteDatabase.CONFLICT_REPLACE,
            )
        }
        db.execSQL(
            "UPDATE $TABLE_SYNC_STATE SET $COLUMN_GENERATION = $COLUMN_GENERATION + 1, " +
                "$COLUMN_PENDING = 1, $COLUMN_STATUS = 'PENDING', $COLUMN_MESSAGE = NULL " +
                "WHERE $COLUMN_SETTINGS_ID = 1",
        )
    }

    private fun replaceSnapshot(db: SQLiteDatabase, snapshot: SyncSnapshot) {
        db.insertWithOnConflict(
            TABLE_SETTINGS,
            null,
            ContentValues().apply {
                put(COLUMN_SETTINGS_ID, 1)
                put(COLUMN_REQUIRED_COUNT, snapshot.settings.requiredBlockCount)
                put(COLUMN_CUTOFF_MINUTE, snapshot.settings.eveningCutoff.toMinuteOfDay())
                put(COLUMN_STUDY_TARGET_MINUTES, readSettings(db).studyHoursTargetMinutes)
            },
            SQLiteDatabase.CONFLICT_REPLACE,
        )
        db.delete(TABLE_BLOCKS, null, null)
        db.delete(TABLE_DESKTOP_DOMAINS, null, null)
        snapshot.desktopBlockedDomains.forEach { domain ->
            db.insert(TABLE_DESKTOP_DOMAINS, null, ContentValues().apply { put(COLUMN_DOMAIN, domain) })
        }
        snapshot.phoneReceivedStudySessionId?.let { receivedId ->
            db.update(TABLE_SYNC_STATE, ContentValues().apply { put(COLUMN_RECEIVED_SESSION_ID, receivedId) }, "$COLUMN_SETTINGS_ID = 1", null)
        }
        val previousHistory = readStudyHistory(db).associateBy(StudyTimerSession::id)
        db.delete("study_sessions", "state = ?", arrayOf(StudySessionState.REVIEWED.name))
        snapshot.studyHistory.forEach { session ->
            val previous = previousHistory[session.id]
            saveSessionRow(db, if (previous == null) session else preserveSessionAttribution(session, previous))
        }
        writeFieldConflicts(db, snapshot.fieldConflicts)
        writeSessionStartCandidates(db, snapshot.sessionStartCandidates)
    }

    private fun saveSessionRow(db: SQLiteDatabase, session: StudyTimerSession) {
        val values = ContentValues().apply {
            put("id", session.id); put("task_name", session.taskName); put("duration_ms", session.durationMillis)
            put("task_id", session.taskId)
            put("access_profile", session.accessProfile.name); put("started_at", session.startedAt.toEpochMilli())
            put("profile_id", session.profileId)
            put("profile_name", session.profileName)
            put("allowed_packages", session.allowedPackages?.let { JSONArray(it.sorted()).toString() })
            session.endedAt?.let { put("ended_at", it.toEpochMilli()) } ?: putNull("ended_at")
            put("actual_ms", session.actualMillis); put("state", session.state.name)
            session.completionStatus?.let { put("completion_status", it.name) } ?: putNull("completion_status")
            put("note", session.note); put("remaining", session.remaining)
            session.breakStartedAt?.let { put("break_started_at", it.toEpochMilli()) } ?: putNull("break_started_at")
            put("break_duration_ms", session.breakDurationMillis); put("next_task", session.nextTask)
            session.focusAreaId?.let { put("focus_area_id", it) } ?: putNull("focus_area_id")
            session.selectedTasks?.let { put("selected_tasks_json", encodeSessionTasks(it).toString()) }
                ?: putNull("selected_tasks_json")
            put("completed_task_ids_json", JSONArray(session.completedTaskIds.sorted()).toString())
            put("allowed_list_id", session.allowedAppsListId)
            put("allowed_list_name", session.allowedAppsListName)
            put("allowed_packages", JSONArray((session.allowedPackages ?: session.allowedAppPackages).sorted()).toString())
        }
        db.insertWithOnConflict("study_sessions", null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    private fun preserveSessionAttribution(incoming: StudyTimerSession, previous: StudyTimerSession): StudyTimerSession {
        val previousTasks = previous.selectedTasks ?: previous.sessionTaskSnapshots().takeIf { it.isNotEmpty() }
        val firstTask = previousTasks?.firstOrNull()
        return incoming.copy(
            taskId = firstTask?.taskId ?: previous.taskId ?: incoming.taskId,
            taskName = firstTask?.title ?: previous.taskName,
            focusAreaId = previous.focusAreaId ?: incoming.focusAreaId,
            selectedTasks = previousTasks ?: incoming.selectedTasks,
            completedTaskIds = previous.completedTaskIds.ifEmpty { incoming.completedTaskIds },
        )
    }

    private fun LocalTime.toMinuteOfDay() = hour * 60 + minute
    private fun android.database.Cursor.nullableString(column: Int) = if (isNull(column)) null else getString(column)
    private fun String.toPackageSet(): Set<String> = runCatching {
        val json = JSONArray(this)
        buildSet { for (index in 0 until json.length()) add(json.getString(index)) }
    }.getOrDefault(emptySet())

    private fun encodeSessionTasks(tasks: List<SessionTaskSnapshot>) = JSONArray().apply {
        tasks.forEach { put(JSONObject().put("taskId", it.taskId).put("title", it.title)) }
    }

    private fun decodeSessionTasks(source: String): List<SessionTaskSnapshot> = decodeSessionTasks(JSONArray(source))

    private fun decodeSessionTasks(tasks: JSONArray): List<SessionTaskSnapshot> = buildList {
        for (index in 0 until tasks.length()) {
            val item = tasks.getJSONObject(index)
            add(SessionTaskSnapshot(item.getString("taskId"), item.getString("title")))
        }
    }

    private class FocusDatabase(context: Context, inMemory: Boolean) : SQLiteOpenHelper(context, if (inMemory) null else DATABASE_NAME, null, DATABASE_VERSION) {
        override fun onCreate(db: SQLiteDatabase) {
            createPlanTables(db)
            createSyncTables(db)
            seedDomains(db)
            insertInitialSyncState(db)
            createStudySessionTable(db)
            createAccessProfileTable(db)
            createFocusAreaTable(db)
            createAllowedAppsListTable(db)
            createTaskTable(db)
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 2) {
                createSyncTables(db)
                seedDomains(db)
                insertInitialSyncState(db)
                val paths = mutableListOf("settings.requiredBlockCount", "settings.eveningCutoff")
                db.query(TABLE_BLOCKS, arrayOf(COLUMN_ID), null, null, null, null, null).use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(0)
                        paths += listOf("date", "name", "startTime", "endTime", "accessProfile", "completionStatus")
                            .map { "blocks.$id.$it" }
                    }
                }
                paths.forEach { path ->
                    db.insertWithOnConflict(TABLE_SYNC_CHANGES, null, ContentValues().apply { put(COLUMN_PATH, path) }, SQLiteDatabase.CONFLICT_REPLACE)
                }
                db.execSQL("UPDATE $TABLE_SYNC_STATE SET $COLUMN_GENERATION = 1, $COLUMN_PENDING = 1, $COLUMN_STATUS = 'PENDING' WHERE $COLUMN_SETTINGS_ID = 1")
            }
            if (oldVersion < 3) {
                db.execSQL("ALTER TABLE $TABLE_BLOCKS ADD COLUMN $COLUMN_NOTE TEXT")
            }
            if (oldVersion < 4) {
                val hadSyncState = db.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type = 'table' AND name = ?",
                    arrayOf(TABLE_SYNC_STATE),
                ).use { it.moveToFirst() }
                val hadNote = db.rawQuery("PRAGMA table_info($TABLE_BLOCKS)", null).use { cursor ->
                    val nameColumn = cursor.getColumnIndexOrThrow("name")
                    var found = false
                    while (cursor.moveToNext()) if (cursor.getString(nameColumn) == COLUMN_NOTE) found = true
                    found
                }
                if (!hadNote) db.execSQL("ALTER TABLE $TABLE_BLOCKS ADD COLUMN $COLUMN_NOTE TEXT")
                createSyncTables(db)
                seedDomains(db)
                insertInitialSyncState(db)
                if (!hadSyncState) {
                    val paths = mutableListOf("settings.requiredBlockCount", "settings.eveningCutoff")
                    db.query(TABLE_BLOCKS, arrayOf(COLUMN_ID), null, null, null, null, null).use { cursor ->
                        while (cursor.moveToNext()) {
                            val id = cursor.getString(0)
                            paths += listOf("date", "name", "startTime", "endTime", "accessProfile", "completionStatus")
                                .map { "blocks.$id.$it" }
                        }
                    }
                    paths.forEach { path ->
                        db.insertWithOnConflict(TABLE_SYNC_CHANGES, null, ContentValues().apply { put(COLUMN_PATH, path) }, SQLiteDatabase.CONFLICT_REPLACE)
                    }
                    db.execSQL("UPDATE $TABLE_SYNC_STATE SET $COLUMN_GENERATION = 1, $COLUMN_PENDING = 1, $COLUMN_STATUS = 'PENDING' WHERE $COLUMN_SETTINGS_ID = 1")
                }
            }
            if (oldVersion < 5) {
                db.execSQL("ALTER TABLE $TABLE_SETTINGS ADD COLUMN $COLUMN_STUDY_TARGET_MINUTES INTEGER NOT NULL DEFAULT 180")
            }
            if (oldVersion < 6) createStudySessionTable(db)
            if (oldVersion < 7) {
                addColumnIfMissing(db, TABLE_SETTINGS, COLUMN_BREAK_MINUTES, "INTEGER NOT NULL DEFAULT 15")
                addColumnIfMissing(db, "study_sessions", "break_started_at", "INTEGER")
                addColumnIfMissing(db, "study_sessions", "break_duration_ms", "INTEGER NOT NULL DEFAULT 0")
                addColumnIfMissing(db, "study_sessions", "next_task", "TEXT NOT NULL DEFAULT ''")
            }
            if (oldVersion < 8) {
                db.insertWithOnConflict(
                    TABLE_SYNC_CHANGES,
                    null,
                    ContentValues().apply { put(COLUMN_PATH, "studyHistory.import") },
                    SQLiteDatabase.CONFLICT_REPLACE,
                )
                db.execSQL("UPDATE $TABLE_SYNC_STATE SET $COLUMN_GENERATION = $COLUMN_GENERATION + 1, $COLUMN_PENDING = 1, $COLUMN_STATUS = 'PENDING' WHERE $COLUMN_SETTINGS_ID = 1")
            }
            if (oldVersion < 9) addColumnIfMissing(db, TABLE_SYNC_STATE, COLUMN_RECEIVED_SESSION_ID, "TEXT")
            if (oldVersion < 10) {
                addColumnIfMissing(db, TABLE_SYNC_STATE, COLUMN_FIELD_CONFLICTS, "TEXT NOT NULL DEFAULT '[]'")
                addColumnIfMissing(db, TABLE_SYNC_STATE, COLUMN_SESSION_CANDIDATES, "TEXT NOT NULL DEFAULT '[]'")
            }
            if (oldVersion < 11) {
                createAccessProfileTable(db)
                addColumnIfMissing(db, "study_sessions", "profile_id", "TEXT")
                addColumnIfMissing(db, "study_sessions", "profile_name", "TEXT NOT NULL DEFAULT 'Essentials only'")
                addColumnIfMissing(db, "study_sessions", "allowed_packages", "TEXT")
            }
            if (oldVersion < 12) {
                // Planned blocks no longer select phone access. Keep their scheduling data intact.
                db.execSQL("UPDATE $TABLE_BLOCKS SET $COLUMN_ACCESS_PROFILE = 'ESSENTIALS_ONLY' WHERE $COLUMN_ACCESS_PROFILE != 'ESSENTIALS_ONLY'")
            }
            if (oldVersion < 19) {
                addColumnIfMissing(db, "study_sessions", "focus_area_id", "TEXT")
                createFocusAreaTable(db)
            }
            if (oldVersion < 20) migrateFocusAreaTable(db)
            if (oldVersion < 21) createFocusAreaTable(db)
            if (oldVersion < 22) migrateAllowedAppsLists(db)
            if (oldVersion < 23) createTaskTable(db)
            if (oldVersion < 24) addColumnIfMissing(db, "study_sessions", "task_id", "TEXT")
            if (oldVersion < 25) {
                addColumnIfMissing(db, TABLE_TASKS, "focus_area_id", "TEXT")
                // Sole-user approved cleanup: retain session snapshots and assigned tasks.
                db.delete(TABLE_TASKS, "focus_area_id IS NULL OR trim(focus_area_id) = ''", null)
            }
            if (oldVersion < 26) addColumnIfMissing(db, "study_sessions", "selected_tasks_json", "TEXT")
            if (oldVersion < 27) addColumnIfMissing(db, "study_sessions", "completed_task_ids_json", "TEXT NOT NULL DEFAULT '[]'")
        }

        private fun createTaskTable(db: SQLiteDatabase) {
            db.execSQL("""CREATE TABLE IF NOT EXISTS $TABLE_TASKS (
                id TEXT PRIMARY KEY NOT NULL, title TEXT NOT NULL, description TEXT NOT NULL DEFAULT '',
                status TEXT NOT NULL DEFAULT 'OPEN', archived INTEGER NOT NULL DEFAULT 0, created_at INTEGER NOT NULL,
                focus_area_id TEXT NOT NULL
            )""")
        }

        private fun migrateFocusAreaTable(db: SQLiteDatabase) {
            val areaColumns = tableColumns(db, "focus_areas")
            val currentColumns = setOf("id", "name", "position")
            if (areaColumns.containsAll(currentColumns)) return

            val existingAreas = if ("name" in areaColumns) {
                db.query("focus_areas", arrayOf("name"), null, null, null, null, "rowid ASC").use { cursor ->
                    buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
                }
            } else emptyList()

            val sessionColumns = tableColumns(db, "study_sessions")
            val existingSessionAreas = if (sessionColumns.containsAll(setOf("id", "focus_area", "focus_area_id"))) {
                db.query(
                    "study_sessions", arrayOf("id", "focus_area"),
                    "focus_area IS NOT NULL AND focus_area_id IS NULL", null, null, null, null,
                ).use { cursor ->
                    buildList { while (cursor.moveToNext()) add(cursor.getString(0) to cursor.getString(1)) }
                }
            } else emptyList()

            if (areaColumns.isNotEmpty()) db.execSQL("ALTER TABLE focus_areas RENAME TO focus_areas_legacy")
            createFocusAreaTable(db)

            val idsByName = mutableMapOf<String, String>()
            existingAreas.forEachIndexed { index, name ->
                val id = java.util.UUID.randomUUID().toString()
                idsByName[name] = id
                db.insertOrThrow("focus_areas", null, ContentValues().apply {
                    put("id", id)
                    put("name", name)
                    put("position", index)
                })
            }

            existingSessionAreas.forEach { (sessionId, areaName) ->
                idsByName[areaName]?.let { areaId ->
                    db.update(
                        "study_sessions", ContentValues().apply { put("focus_area_id", areaId) },
                        "id = ? AND focus_area_id IS NULL", arrayOf(sessionId),
                    )
                }
            }

            if (areaColumns.isNotEmpty()) db.execSQL("DROP TABLE focus_areas_legacy")
        }

        private fun tableColumns(db: SQLiteDatabase, table: String): Set<String> =
            db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
                val nameColumn = cursor.getColumnIndexOrThrow("name")
                buildSet { while (cursor.moveToNext()) add(cursor.getString(nameColumn)) }
            }

        private fun addColumnIfMissing(db: SQLiteDatabase, table: String, column: String, definition: String) {
            val exists = db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
                val nameColumn = cursor.getColumnIndexOrThrow("name")
                var found = false
                while (cursor.moveToNext()) if (cursor.getString(nameColumn) == column) found = true
                found
            }
            if (!exists) db.execSQL("ALTER TABLE $table ADD COLUMN $column $definition")
        }

        private fun createStudySessionTable(db: SQLiteDatabase) {
            db.execSQL("""CREATE TABLE IF NOT EXISTS study_sessions (
                id TEXT PRIMARY KEY NOT NULL, task_name TEXT NOT NULL, task_id TEXT, duration_ms INTEGER NOT NULL,
                access_profile TEXT NOT NULL, started_at INTEGER NOT NULL, ended_at INTEGER,
                actual_ms INTEGER NOT NULL DEFAULT 0, state TEXT NOT NULL,
                completion_status TEXT, note TEXT NOT NULL DEFAULT '', remaining TEXT NOT NULL DEFAULT '',
                break_started_at INTEGER, break_duration_ms INTEGER NOT NULL DEFAULT 0, next_task TEXT NOT NULL DEFAULT '',
                selected_tasks_json TEXT,
                completed_task_ids_json TEXT NOT NULL DEFAULT '[]',
                profile_id TEXT, profile_name TEXT NOT NULL DEFAULT 'Essentials only',
                allowed_packages TEXT NOT NULL DEFAULT '[]', focus_area_id TEXT,
                allowed_list_id TEXT NOT NULL DEFAULT 'essentials',
                allowed_list_name TEXT NOT NULL DEFAULT 'Essentials')""")
        }

        private fun createAllowedAppsListTable(db: SQLiteDatabase) {
            db.execSQL("""CREATE TABLE IF NOT EXISTS $TABLE_ALLOWED_APPS_LISTS (
                id TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL COLLATE NOCASE UNIQUE,
                package_names TEXT NOT NULL DEFAULT '[]')""")
        }

        private fun migrateAllowedAppsLists(db: SQLiteDatabase) {
            createAllowedAppsListTable(db)
            createStudySessionTable(db)
            createAccessProfileTable(db)
            addColumnIfMissing(db, "study_sessions", "access_profile", "TEXT NOT NULL DEFAULT 'ESSENTIALS_ONLY'")
            addColumnIfMissing(db, "study_sessions", "profile_id", "TEXT")
            addColumnIfMissing(db, "study_sessions", "profile_name", "TEXT NOT NULL DEFAULT 'Essentials only'")
            addColumnIfMissing(db, "study_sessions", "allowed_list_id", "TEXT NOT NULL DEFAULT 'essentials'")
            addColumnIfMissing(db, "study_sessions", "allowed_list_name", "TEXT NOT NULL DEFAULT 'Essentials'")
            addColumnIfMissing(db, "study_sessions", "allowed_packages", "TEXT NOT NULL DEFAULT '[]'")
            db.query("access_profiles", arrayOf("id", "name", "packages"), null, null, null, null, null).use { cursor ->
                while (cursor.moveToNext()) {
                    db.insertWithOnConflict(TABLE_ALLOWED_APPS_LISTS, null, ContentValues().apply {
                        put("id", cursor.getString(0))
                        put("name", cursor.getString(1))
                        put("package_names", cursor.getString(2))
                    }, SQLiteDatabase.CONFLICT_IGNORE)
                }
            }
            db.query("study_sessions", arrayOf("id", "access_profile", "profile_id", "profile_name", "allowed_packages"), "allowed_list_id = 'essentials'", null, null, null, null).use { cursor ->
                while (cursor.moveToNext()) {
                    val legacy = AllowedAppsList.fromLegacyAccessProfile(cursor.getString(1))
                    val savedProfileId = if (cursor.isNull(2)) null else cursor.getString(2)
                    val savedProfileName = if (cursor.isNull(3)) null else cursor.getString(3)
                    val savedPackages = if (cursor.isNull(4)) null else cursor.getString(4)
                    db.update(
                        "study_sessions",
                        ContentValues().apply {
                            put("allowed_list_id", savedProfileId ?: legacy.id)
                            put("allowed_list_name", savedProfileName ?: legacy.name)
                            put("allowed_packages", savedPackages ?: JSONArray(legacy.packageNames.sorted()).toString())
                        },
                        "id = ?",
                        arrayOf(cursor.getString(0)),
                    )
                }
            }
        }

        private fun createAccessProfileTable(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS access_profiles (id TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, packages TEXT NOT NULL)")
        }

        private fun createFocusAreaTable(db: SQLiteDatabase) {
            db.execSQL("""CREATE TABLE IF NOT EXISTS focus_areas (
                id TEXT PRIMARY KEY NOT NULL, name TEXT NOT NULL, position INTEGER NOT NULL)""")
        }

        private fun createPlanTables(db: SQLiteDatabase) {
            db.execSQL(
                """CREATE TABLE IF NOT EXISTS $TABLE_BLOCKS (
                    $COLUMN_ID TEXT PRIMARY KEY NOT NULL,
                    $COLUMN_DATE TEXT NOT NULL,
                    $COLUMN_NAME TEXT NOT NULL,
                    $COLUMN_START_MINUTE INTEGER NOT NULL,
                    $COLUMN_END_MINUTE INTEGER NOT NULL,
                    $COLUMN_ACCESS_PROFILE TEXT NOT NULL,
                    $COLUMN_COMPLETION_STATUS TEXT NOT NULL,
                    $COLUMN_NOTE TEXT
                )""".trimIndent(),
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS index_planned_blocks_date_start ON $TABLE_BLOCKS($COLUMN_DATE, $COLUMN_START_MINUTE)")
            db.execSQL(
                """CREATE TABLE IF NOT EXISTS $TABLE_SETTINGS (
                    $COLUMN_SETTINGS_ID INTEGER PRIMARY KEY NOT NULL,
                    $COLUMN_REQUIRED_COUNT INTEGER NOT NULL,
                    $COLUMN_CUTOFF_MINUTE INTEGER NOT NULL,
                    $COLUMN_STUDY_TARGET_MINUTES INTEGER NOT NULL DEFAULT 180,
                    $COLUMN_BREAK_MINUTES INTEGER NOT NULL DEFAULT 15
                )""".trimIndent(),
            )
        }

        private fun createSyncTables(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE IF NOT EXISTS $TABLE_DESKTOP_DOMAINS ($COLUMN_DOMAIN TEXT PRIMARY KEY NOT NULL)")
            db.execSQL(
                """CREATE TABLE IF NOT EXISTS $TABLE_SYNC_STATE (
                    $COLUMN_SETTINGS_ID INTEGER PRIMARY KEY NOT NULL,
                    $COLUMN_REVISION INTEGER NOT NULL,
                    $COLUMN_GENERATION INTEGER NOT NULL,
                    $COLUMN_PENDING INTEGER NOT NULL,
                    $COLUMN_STATUS TEXT NOT NULL,
                    $COLUMN_MESSAGE TEXT,
                    $COLUMN_RECEIVED_SESSION_ID TEXT,
                    $COLUMN_FIELD_CONFLICTS TEXT NOT NULL DEFAULT '[]',
                    $COLUMN_SESSION_CANDIDATES TEXT NOT NULL DEFAULT '[]'
                )""".trimIndent(),
            )
            db.execSQL("CREATE TABLE IF NOT EXISTS $TABLE_SYNC_CHANGES ($COLUMN_PATH TEXT PRIMARY KEY NOT NULL)")
        }

        private fun seedDomains(db: SQLiteDatabase) {
            DEFAULT_DESKTOP_BLOCKED_DOMAINS.forEach { domain ->
                db.insertWithOnConflict(TABLE_DESKTOP_DOMAINS, null, ContentValues().apply { put(COLUMN_DOMAIN, domain) }, SQLiteDatabase.CONFLICT_IGNORE)
            }
        }

        private fun insertInitialSyncState(db: SQLiteDatabase) {
            db.insertWithOnConflict(
                TABLE_SYNC_STATE,
                null,
                ContentValues().apply {
                    put(COLUMN_SETTINGS_ID, 1)
                    put(COLUMN_REVISION, -1)
                    put(COLUMN_GENERATION, 0)
                    put(COLUMN_PENDING, 0)
                    put(COLUMN_STATUS, "NOT_CONFIGURED")
                },
                SQLiteDatabase.CONFLICT_IGNORE,
            )
        }

        companion object {
            private const val DATABASE_NAME = "jp-freedom.db"
            private const val DATABASE_VERSION = 27
        }
    }

    private companion object {
        const val TABLE_BLOCKS = "planned_blocks"
        const val TABLE_SETTINGS = "focus_settings"
        const val TABLE_DESKTOP_DOMAINS = "desktop_blocked_domains"
        const val TABLE_ALLOWED_APPS_LISTS = "allowed_apps_lists"
        const val TABLE_TASKS = "tasks"
        const val TABLE_SYNC_STATE = "sync_state"
        const val TABLE_SYNC_CHANGES = "sync_changes"
        const val COLUMN_ID = "id"
        const val COLUMN_DATE = "date"
        const val COLUMN_NAME = "name"
        const val COLUMN_START_MINUTE = "start_minute"
        const val COLUMN_END_MINUTE = "end_minute"
        const val COLUMN_ACCESS_PROFILE = "access_profile"
        const val COLUMN_COMPLETION_STATUS = "completion_status"
        const val COLUMN_NOTE = "note"
        const val COLUMN_SETTINGS_ID = "id"
        const val COLUMN_REQUIRED_COUNT = "required_count"
        const val COLUMN_CUTOFF_MINUTE = "cutoff_minute"
        const val COLUMN_STUDY_TARGET_MINUTES = "study_target_minutes"
        const val COLUMN_BREAK_MINUTES = "break_minutes"
        const val COLUMN_DOMAIN = "domain"
        const val COLUMN_PATH = "path"
        const val COLUMN_REVISION = "revision"
        const val COLUMN_GENERATION = "generation"
        const val COLUMN_PENDING = "pending"
        const val COLUMN_STATUS = "status"
        const val COLUMN_MESSAGE = "message"
        const val COLUMN_RECEIVED_SESSION_ID = "phone_received_session_id"
        const val COLUMN_FIELD_CONFLICTS = "field_conflicts"
        const val COLUMN_SESSION_CANDIDATES = "session_start_candidates"
        val BLOCK_COLUMNS = arrayOf(
            COLUMN_ID,
            COLUMN_DATE,
            COLUMN_NAME,
            COLUMN_START_MINUTE,
            COLUMN_END_MINUTE,
            COLUMN_COMPLETION_STATUS,
            COLUMN_NOTE,
        )
    }
}
