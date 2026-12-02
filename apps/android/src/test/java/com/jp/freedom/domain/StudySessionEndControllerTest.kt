package com.jp.freedom.domain

import com.jp.freedom.tasks.domain.Task
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StudySessionEndControllerTest {
    @Test fun earlyEndRecordsTheConfirmationTimeAndOnlyFinishesOnce() {
        val store = MemorySessionStore()
        val startedAt = Instant.parse("2026-11-10T12:00:00Z")
        val started = controller(store, startedAt).start(
            Duration.ofMinutes(60),
            AccessProfile.ESSENTIALS_ONLY,
            focusAreaId = "math",
            tasks = listOf(Task(id = "algebra", title = "Algebra", focusAreaId = "math")),
        )!!
        val confirmedAt = startedAt.plusSeconds(14 * 60 + 37L)

        val ended = controller(store, confirmedAt).stop()
        val repeatedTap = controller(store, confirmedAt.plusSeconds(4)).stop()

        assertEquals(startedAt, ended?.startedAt)
        assertEquals(confirmedAt, ended?.endedAt)
        assertEquals(Duration.ofMinutes(14).toMillis() + 37_000L, ended?.actualMillis)
        assertEquals(StudySessionState.PENDING_REVIEW, ended?.state)
        assertNull(repeatedTap)
        assertEquals(1, store.finishCount)
    }

    @Test fun lateNaturalExpiryRecordsTheScheduledEndInsteadOfThePollTime() {
        val store = MemorySessionStore()
        val startedAt = Instant.parse("2026-11-10T12:00:00Z")
        val controller = controller(store, startedAt)
        val started = controller.start(
            Duration.ofMinutes(60),
            AccessProfile.ESSENTIALS_ONLY,
            focusAreaId = "math",
            tasks = listOf(Task(id = "algebra", title = "Algebra", focusAreaId = "math")),
        )!!

        val finished = controllerAt(store, startedAt.plus(Duration.ofMinutes(63))).finishIfDue()

        assertEquals(startedAt.plus(Duration.ofMinutes(60)), finished?.endedAt)
        assertEquals(Duration.ofMinutes(60).toMillis(), finished?.actualMillis)
        assertEquals(StudySessionState.PENDING_REVIEW, finished?.state)
    }

    @Test fun staleConfirmationCannotOverwriteNaturalExpiryTimestamp() {
        val store = MemorySessionStore()
        val startedAt = Instant.parse("2026-11-10T12:00:00Z")
        controller(store, startedAt).start(
            Duration.ofMinutes(60),
            AccessProfile.ESSENTIALS_ONLY,
            focusAreaId = "math",
            tasks = listOf(Task(id = "algebra", title = "Algebra", focusAreaId = "math")),
        )

        val expiry = controller(store, startedAt.plus(Duration.ofMinutes(62))).finishIfDue()
        val staleEndTap = controller(store, startedAt.plus(Duration.ofMinutes(65))).stop()

        assertEquals(startedAt.plus(Duration.ofMinutes(60)), expiry?.endedAt)
        assertNull(staleEndTap)
        assertEquals(startedAt.plus(Duration.ofMinutes(60)), store.pendingStudyReview()?.endedAt)
        assertEquals(1, store.finishCount)
    }

    @Test fun savingEarlyEndReviewAllowsStartingInAnotherFocusArea() {
        val store = MemorySessionStore()
        val startedAt = Instant.parse("2026-11-10T12:00:00Z")
        val first = controller(store, startedAt).start(
            Duration.ofMinutes(90),
            AccessProfile.ESSENTIALS_ONLY,
            focusAreaId = "math",
            tasks = listOf(Task(id = "algebra", title = "Algebra", focusAreaId = "math")),
        )!!
        controller(store, startedAt.plus(Duration.ofMinutes(23))).stop()

        val reviewController = controller(store, startedAt.plus(Duration.ofMinutes(24)))
        assertEquals(StudySessionState.REST_OFFERED, reviewController.review(note = "", completeTask = false)?.state)
        assertEquals(StudySessionState.REVIEWED, reviewController.skipRest()?.state)
        val next = controller(store, startedAt.plus(Duration.ofMinutes(25))).start(
            Duration.ofMinutes(45),
            AccessProfile.ESSENTIALS_ONLY,
            focusAreaId = "physics",
            tasks = listOf(Task(id = "motion", title = "Motion", focusAreaId = "physics")),
        )

        assertNull(store.pendingStudyReview())
        assertEquals(first.id, store.finishedSessionId)
        assertEquals("physics", next?.focusAreaId)
        assertEquals(StudySessionState.ACTIVE, store.activeStudySession()?.state)
    }

    private fun controller(store: MemorySessionStore, now: Instant) = StudyTimerController(
        store,
        Clock.fixed(now, ZoneOffset.UTC),
    )

    private fun controllerAt(store: MemorySessionStore, now: Instant) = controller(store, now)

    private class MemorySessionStore : StudySessionStore {
        private var current: StudyTimerSession? = null
        var finishCount = 0
        var finishedSessionId: String? = null
        override fun activeStudySession() = current?.takeIf { it.state == StudySessionState.ACTIVE || it.state == StudySessionState.BREAKING }
        override fun pendingStudyReview() = current?.takeIf { it.state == StudySessionState.PENDING_REVIEW || it.state == StudySessionState.REST_OFFERED }
        override fun saveStudySession(session: StudyTimerSession) { current = session }
        override fun startStudySession(session: StudyTimerSession): Boolean {
            if (!StudyTimerPolicy.canStartAnother(current)) return false
            current = session
            return true
        }
        override fun finishStudySession(session: StudyTimerSession): Boolean {
            if (activeStudySession()?.id != session.id) return false
            finishCount++
            finishedSessionId = session.id
            current = session
            return true
        }
    }
}
