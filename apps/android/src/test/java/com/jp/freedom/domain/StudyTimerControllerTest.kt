package com.jp.freedom.domain

import com.jp.freedom.tasks.domain.Task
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
    @Test fun everyPhoneProtectionIsRequiredBeforeTheTimerCanStart() {
        for (flags in 0..15) {
            val protections = com.jp.freedom.focus.PhoneProtections(
                appBlocking = flags and 1 != 0,
                websiteProtection = flags and 2 != 0,
                timerReliability = flags and 4 != 0,
                notifications = flags and 8 != 0,
            )
            val store = MemorySessionStore()
            val timer = StudyTimerController(store, canStartSession = { protections.ready })
            val started = timer.start(Duration.ofMinutes(30), AllowedAppsList.ESSENTIALS)
            assertEquals("Protection combination $flags", flags == 15, started != null)
            assertEquals(flags == 15, store.activeStudySession() != null)
            assertEquals(4 - Integer.bitCount(flags), protections.missing.size)
        }
    }

    @Test fun missingPhoneProtectionPreventsSessionCreationAcrossEveryStartEntryPoint() {
        val store = MemorySessionStore()
        var protectionsReady = false
        val timer = StudyTimerController(store, canStartSession = { protectionsReady })

        assertNull(timer.start(Duration.ofMinutes(30), AllowedAppsList.ESSENTIALS))
        assertNull(timer.start(Duration.ofMinutes(30), AccessProfile.ESSENTIALS_ONLY))
        assertNull(timer.start(Duration.ofMinutes(30), null as SavedAccessProfile?))
        assertNull(store.activeStudySession())

        protectionsReady = true
        assertNotNull(timer.start(Duration.ofMinutes(30), AllowedAppsList.ESSENTIALS))
    }

    @Test fun protectionsAreCheckedAgainForEveryStartAttempt() {
        val store = MemorySessionStore()
        var protectionsReady = true
        val timer = StudyTimerController(store, canStartSession = { protectionsReady })
        protectionsReady = false
        assertNull(timer.start(Duration.ofMinutes(30), AllowedAppsList.ESSENTIALS))
        assertNull(store.activeStudySession())
    }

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

    @Test fun reviewKeepsTheSelectedTaskFixedAndCompletesOnlyThatTaskWhenRequested() {
        val store = MemorySessionStore()
        val controller = controller(store, "2026-11-10T12:00:00Z")
        controller.start(Duration.ofMinutes(60), AllowedAppsList.ESSENTIALS, task = Task(id = "task-1", title = "Read"))
        controller.stop()

        val reviewed = controller.review(note = "", completeTask = true)

        assertEquals("task-1", reviewed?.taskId)
        assertEquals("Read", reviewed?.taskName)
        assertEquals("", reviewed?.note)
        assertEquals(listOf("task-1"), store.completedTaskIds)
    }

    @Test fun aNoTaskReviewCanBeSavedWithEmptyNotesWithoutCompletingAnyTask() {
        val store = MemorySessionStore()
        val controller = controller(store, "2026-11-10T12:00:00Z")
        controller.start(Duration.ofMinutes(60), AllowedAppsList.ESSENTIALS)
        controller.stop()

        val reviewed = controller.review(note = "", completeTask = true)

        assertNull(reviewed?.taskId)
        assertEquals("", reviewed?.taskName)
        assertEquals("", reviewed?.note)
        assertTrue(store.completedTaskIds.isEmpty())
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
        controller.review(note = "", completeTask = false)
        controller.skipRest()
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

        assertNotNull(reviewController.review(note = "Good progress", completeTask = false))
        assertFalse(reviewController.canStartAnother())
        assertNotNull(reviewController.startRest())
        assertNotNull(reviewController.endBreak())
        assertTrue(reviewController.canStartAnother())
        assertEquals(StudyTimerDestination.PLANNER, reviewController.destination())
        assertNotNull(reviewController.start(Duration.ofMinutes(60), AccessProfile.ESSENTIALS_ONLY))
    }

    @Test fun savingReviewOffersRestWithoutStartingItsCountdown() {
        val store = MemorySessionStore()
        val controller = controller(store, "2026-11-10T12:00:00Z")
        controller.start(Duration.ofMinutes(45), AccessProfile.ESSENTIALS_ONLY)
        controller.stop()
        val reviewed = controller.review(note = "", completeTask = false, breakDuration = Duration.ofMinutes(15))

        assertEquals(StudySessionState.REST_OFFERED, reviewed?.state)
        assertFalse(controller.canStartAnother())
        assertEquals(StudyTimerDestination.REVIEW, controller.destination())
        assertNull(reviewed?.breakStartedAt)
        assertEquals(StudySessionState.BREAKING, controller.startRest()?.state)
        assertEquals(StudyTimerDestination.BREAK, controller.destination())
        assertEquals(StudySessionState.REVIEWED, controller.endBreak()?.state)
        assertTrue(controller.canStartAnother())
    }

    @Test fun skippingRestReturnsTheFlowToTimerReadyState() {
        val store = MemorySessionStore()
        val controller = controller(store, "2026-11-10T12:00:00Z")
        controller.start(Duration.ofMinutes(45), AccessProfile.ESSENTIALS_ONLY)
        controller.stop()
        controller.review(note = "", completeTask = false)

        assertEquals(StudySessionState.REVIEWED, controller.skipRest()?.state)
        assertTrue(controller.canStartAnother())
        assertNotNull(controller.start(Duration.ofMinutes(30), AccessProfile.ESSENTIALS_ONLY))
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
        val completedTaskIds = mutableListOf<String>()
        override fun completeTask(taskId: String): Boolean { completedTaskIds += taskId; return true }
        override fun activeStudySession() = sessions.lastOrNull { it.state == StudySessionState.ACTIVE || it.state == StudySessionState.BREAKING }
        override fun pendingStudyReview() = sessions.lastOrNull { it.state == StudySessionState.PENDING_REVIEW || it.state == StudySessionState.REST_OFFERED }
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
