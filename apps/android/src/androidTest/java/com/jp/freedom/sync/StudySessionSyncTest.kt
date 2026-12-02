package com.jp.freedom.sync

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jp.freedom.data.FocusRepository
import com.jp.freedom.domain.AllowedAppsList
import com.jp.freedom.domain.FocusArea
import com.jp.freedom.domain.SessionTaskSnapshot
import com.jp.freedom.domain.SessionOutcome
import com.jp.freedom.domain.StudySessionState
import com.jp.freedom.domain.StudyTimerSession
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StudySessionSyncTest {
    @Test fun differentCompletedTaskChoicesForTheSameReviewAreReportedAsAConflict() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase("jp-freedom.db")
        context.getSharedPreferences("study_session_sync", Context.MODE_PRIVATE).edit().clear().commit()
        try {
            val repository = FocusRepository(context)
            val startedAt = Instant.parse("2026-11-05T10:00:00Z")
            val local = StudyTimerSession.start(
                "Read", Duration.ofMinutes(60), AllowedAppsList.ESSENTIALS, startedAt,
            ).copy(
                id = "shared-reviewed-session", taskId = "read", focusAreaId = "math",
                selectedTasks = listOf(SessionTaskSnapshot("read", "Read"), SessionTaskSnapshot("practice", "Practice")),
                endedAt = startedAt.plusSeconds(300), actualMillis = 300_000,
                state = StudySessionState.REVIEWED, outcome = SessionOutcome.FINISHED,
                completedTaskIds = setOf("read"), note = "Made progress",
            )
            repository.saveStudySession(local)
            val remote = JSONObject()
                .put("id", local.id).put("taskName", local.taskName).put("taskId", local.taskId)
                .put("startedAt", local.startedAt.toString()).put("durationMillis", local.durationMillis)
                .put("allowedAppsListId", local.allowedAppsListId).put("allowedAppsListName", local.allowedAppsListName)
                .put("allowedAppPackages", JSONArray(local.allowedAppPackages.sorted()))
                .put("state", local.state.name).put("endedAt", local.endedAt.toString())
                .put("actualMillis", local.actualMillis).put("outcome", local.outcome!!.name)
                .put("note", local.note).put("focusAreaId", local.focusAreaId)
                .put("selectedTasks", JSONArray().put(JSONObject().put("taskId", "read").put("title", "Read"))
                    .put(JSONObject().put("taskId", "practice").put("title", "Practice")))
                .put("completedTaskIds", JSONArray().put("practice"))
            val api = SyncApiClient("https://sync.test/v1/snapshot", "write-token", SyncConnectionFactory {
                FakeConnection(it, JSONObject().put("sessions", JSONArray().put(remote)).toString())
            })

            val conflicts = StudySessionSync(context).reviewConflicts(api, repository)

            assertEquals(1, conflicts.size)
            assertEquals(setOf("read"), conflicts.single().phone.completedTaskIds)
            assertEquals(setOf("practice"), conflicts.single().synced.completedTaskIds)
        } finally {
            context.deleteDatabase("jp-freedom.db")
            context.getSharedPreferences("study_session_sync", Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    @Test fun oldSameIdActiveEchoDoesNotCreateAConflictOrEraseFrozenSelection() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase("jp-freedom.db")
        context.getSharedPreferences("study_session_sync", Context.MODE_PRIVATE).edit().clear().commit()
        try {
            val repository = FocusRepository(context)
            repository.saveFocusAreas(listOf(FocusArea("math", "Math")))
            val active = StudyTimerSession.start(
                "Read", Duration.ofMinutes(60), AllowedAppsList.ESSENTIALS, Instant.parse("2026-11-05T10:00:00Z"),
            ).copy(
                id = "same-phone-session", taskId = "read", focusAreaId = "math",
                selectedTasks = listOf(SessionTaskSnapshot("read", "Read"), SessionTaskSnapshot("practice", "Practice")),
            )
            repository.saveStudySession(active)
            val responses = ArrayDeque(listOf(
                """{"sessions":[]}""",
                "{}",
                JSONObject().put("revision", 4).put("session", JSONObject()
                    .put("id", active.id).put("taskName", "Read").put("taskId", "read")
                    .put("startedAt", active.startedAt.toString()).put("durationMillis", active.durationMillis)
                    .put("state", StudySessionState.ACTIVE.name)
                    .put("allowedAppsListId", AllowedAppsList.ESSENTIALS_ID)
                    .put("allowedAppsListName", AllowedAppsList.ESSENTIALS.name)
                    .put("allowedAppPackages", JSONArray())).toString(),
            ))
            val api = SyncApiClient("https://sync.test/v1/snapshot", "write-token", SyncConnectionFactory {
                FakeConnection(it, responses.removeFirst())
            })

            StudySessionSync(context).run(api, repository)

            val restored = repository.activeStudySession()!!
            assertEquals("math", restored.focusAreaId)
            assertEquals(active.selectedTasks, restored.selectedTasks)
        } finally {
            context.deleteDatabase("jp-freedom.db")
            context.getSharedPreferences("study_session_sync", Context.MODE_PRIVATE).edit().clear().commit()
        }
    }

    private class FakeConnection(url: URL, private val responseBody: String) : HttpURLConnection(url) {
        private val requestBody = ByteArrayOutputStream()
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getResponseCode() = HTTP_OK
        override fun getInputStream(): InputStream = ByteArrayInputStream(responseBody.toByteArray(Charsets.UTF_8))
        override fun getOutputStream(): OutputStream = requestBody
    }
}
