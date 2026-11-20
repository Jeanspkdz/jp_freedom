package com.jp.freedom.domain

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyTimerControllerTest {
    @Test fun selectedTaskAndFocusAreaStayAttachedToSessionAndEarlyStopCountsActualTime() {
        val store = MemorySessionStore()
        val started = controller(store, "2026-11-10T12:00:00Z").start(
            Duration.ofMinutes(60),
            AllowedAppsList.ESSENTIALS,
            focusAreaId = "math",
            task = Task(id = "task-1", title = "Read chapter four"),
        )!!

        assertEquals("task-1", started.taskId)
        assertEquals("Read chapter four", started.taskName)
        assertEquals("math", started.focusAreaId)
        val ended = controller(store, "2026-11-10T12:17:00Z").stop()
        assertEquals("task-1", ended?.taskId)
        assertEquals(17 * 60_000L, ended?.actualMillis)
    }

    @Test fun aTimerWithoutTaskStartsUnassignedAndStillCountsActualStudyTime() {
        val store = MemorySessionStore()
        val controller = controller(store, "2026-11-10T12:00:00Z")
        val started = controller.start(Duration.ofMinutes(60), AllowedAppsList.ESSENTIALS)!!

        assertNull(started.taskId)
        assertEquals("", started.taskName)
        assertEquals(StudySessionState.ACTIVE, store.activeStudySession()?.state)
        val ended = controller(store, "2026-11-10T12:05:00Z").stop()!!
        assertEquals(5 * 60_000L, ended.actualMillis)
        val review = StudyTimerPolicy.dailyReview(
            java.time.LocalDate.parse("2026-11-10"), java.time.ZoneOffset.UTC, 180,
            listOf(ended), Instant.parse("2026-11-10T12:05:00Z"),
        )
        assertEquals(5L, review.actualMinutes)
    }

    @Test fun activeSessionLocksItsSavedProfileUntilItEnds() {
        val store = MemorySessionStore()
        val controller = controller(store, "2026-11-10T12:00:00Z")
        val profile = SavedAccessProfile("reading", "Reading", setOf("reader.app"))
        assertTrue(controller.canMaintainProfile(profile.id))
        controller.start(Duration.ofMinutes(60), profile)
        assertFalse(controller.canMaintainProfile(profile.id))
        assertTrue(controller.canMaintainProfile("other"))
        assertNull(controller.start(Duration.ofMinutes(30), SavedAccessProfile("other", "Other", emptySet())))
        controller.stop()
        assertTrue(controller.canMaintainProfile(profile.id))
    }
    @Test fun savedProfileSelectionAndEssentialsFallbackStayWithTheSession() {
        val store = MemorySessionStore()
        val controller = controller(store, "2026-11-10T12:00:00Z")
        val custom = SavedAccessProfile("reading", "Reading", setOf("reader.app"))

        val started = controller.start(Duration.ofMinutes(60), custom)
        assertEquals("reading", started?.profileId)
        assertEquals("Reading", started?.profileName)
        assertEquals(setOf("reader.app"), store.activeStudySession()?.allowedPackages)
        assertNull(controller.start(Duration.ofMinutes(30), null as SavedAccessProfile?))

        controller.stop()
        controller.review("Reading", CompletionStatus.FINISHED, "")
        controller.endBreak("Next task")
        val essentials = controller.start(Duration.ofMinutes(30), null as SavedAccessProfile?)
        assertEquals(null, essentials?.profileId)
        assertEquals(emptySet<String>(), essentials?.allowedPackages)
    }
    @Test fun startingStoppingNotificationReviewAndStartingAgainFollowTheSessionFlow() {
        val store = MemorySessionStore()
        val started = controller(store, "2026-11-10T12:00:00Z").start(Duration.ofMinutes(90), AccessProfile.ESSENTIALS_ONLY)
        assertNotNull(started)
        assertEquals(StudyTimerDestination.TIMER, controller(store, "2026-11-10T12:05:00Z").destination())

        val reviewController = controller(store, "2026-11-10T12:20:00Z")
        val ended = reviewController.stop()
        assertEquals(20 * 60_000L, ended?.actualMillis)
        assertEquals(StudyTimerDestination.REVIEW, reviewController.destination(openReviewRequest = true))
        assertEquals(StudyTimerDestination.PLANNER, reviewController.dismissReview())
        assertFalse(reviewController.canStartAnother())
        assertNull(reviewController.start(Duration.ofMinutes(60), AccessProfile.ESSENTIALS_ONLY))

        assertNotNull(reviewController.review("Read chapter 4", CompletionStatus.PARTLY_DONE, "Good progress", "Exercises"))
        assertFalse(reviewController.canStartAnother())
        assertNotNull(reviewController.endBreak("Review exercises"))
        assertTrue(reviewController.canStartAnother())
        assertEquals(StudyTimerDestination.PLANNER, reviewController.destination())
        assertNotNull(reviewController.start(Duration.ofMinutes(60), AccessProfile.ESSENTIALS_ONLY))
    }

    @Test fun reviewingStartsAnUnrestrictedBreakThatCanOnlyEndAfterNamingTheNextTask() {
        val store = MemorySessionStore()
        val controller = controller(store, "2026-11-10T12:00:00Z")
        controller.start(Duration.ofMinutes(45), AccessProfile.ESSENTIALS_ONLY)
        controller.stop()
        val reviewed = controller.review("Math", CompletionStatus.FINISHED, "", "", Duration.ofMinutes(15))

        assertEquals(StudySessionState.BREAKING, reviewed?.state)
        assertFalse(controller.canStartAnother())
        assertNull(controller.endBreak(""))
        assertEquals(StudyTimerDestination.BREAK, controller.destination())
        assertEquals(StudySessionState.REVIEWED, controller.endBreak("Read biology" )?.state)
        assertTrue(controller.canStartAnother())
    }

    @Test fun aSharedStopReleasesTheMatchingPhoneSessionAndLeavesItAwaitingReview() {
        val active = StudyTimerSession(
            id = "phone-session-1",
            taskName = "Read chapter four",
            durationMillis = Duration.ofMinutes(60).toMillis(),
            accessProfile = AccessProfile.ESSENTIALS_ONLY,
            startedAt = Instant.parse("2026-11-10T12:00:00Z"),
        )

        val stopped = StudyTimerPolicy.stopForSharedReview(
            active,
            pendingStudyReviewSessionId = "phone-session-1",
            now = Instant.parse("2026-11-10T12:20:00Z"),
        )

        assertEquals(StudySessionState.PENDING_REVIEW, stopped?.state)
        assertEquals(20 * 60_000L, stopped?.actualMillis)
        assertEquals(Instant.parse("2026-11-10T12:20:00Z"), stopped?.endedAt)
        assertFalse(StudyTimerPolicy.canStartAnother(stopped))
        assertNull(StudyTimerPolicy.stopForSharedReview(active, "another-session", Instant.parse("2026-11-10T12:20:00Z")))
    }
    @Test fun returningToAStoppedSessionRestoresItsOriginalDeadline() {
        val store = MemorySessionStore()
        val timer = controller(store, "2026-11-10T12:00:00Z")
        val started = timer.start(Duration.ofMinutes(90), AccessProfile.ESSENTIALS_ONLY)!!
        val review = controller(store, "2026-11-10T12:20:00Z")
        review.stop()

        val resumed = review.resumePendingReview()

        assertEquals(started.id, resumed?.id)
        assertEquals(StudySessionState.ACTIVE, store.activeStudySession()?.state)
        assertEquals(Duration.ofMinutes(70), StudyTimerPolicy.remaining(resumed!!, Instant.parse("2026-11-10T12:20:00Z")))
        assertEquals(StudyTimerDestination.TIMER, review.destination())
        assertTrue(review.canStartAnother().not())
    }

    @Test fun expiredSessionsCannotReturnToAnOngoingTimer() {
        val store = MemorySessionStore()
        controller(store, "2026-11-10T12:00:00Z").start(Duration.ofMinutes(20), AccessProfile.ESSENTIALS_ONLY)
        val review = controller(store, "2026-11-10T12:20:00Z")
        review.finishIfDue()

        assertNull(review.resumePendingReview())
        assertEquals(StudyTimerDestination.REVIEW, review.destination())
    }

    private fun controller(store: MemorySessionStore, now: String) = StudyTimerController(
        store,
        Clock.fixed(Instant.parse(now), ZoneOffset.UTC),
    )

    private class MemorySessionStore : StudySessionStore {
        private val sessions = mutableListOf<StudyTimerSession>()
        override fun activeStudySession() = sessions.lastOrNull { it.state == StudySessionState.ACTIVE || it.state == StudySessionState.BREAKING }
        override fun pendingStudyReview() = sessions.lastOrNull { it.state == StudySessionState.PENDING_REVIEW }
        override fun saveStudySession(session: StudyTimerSession) {
            sessions.removeAll { it.id == session.id }
            sessions += session
        }
        override fun finishStudySession(session: StudyTimerSession): Boolean {
            if (activeStudySession()?.id != session.id) return false
            saveStudySession(session)
            return true
        }
        override fun startStudySession(session: StudyTimerSession): Boolean {
            if (activeStudySession() != null || pendingStudyReview() != null) return false
            sessions += session
            return true
        }
    }
}
