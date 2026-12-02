package com.jp.freedom.domain

import com.jp.freedom.tasks.domain.Task
import java.time.Clock
import java.time.Duration
import java.time.Instant

interface StudySessionStore {
    fun activeStudySession(): StudyTimerSession?
    fun pendingStudyReview(): StudyTimerSession?
    fun saveStudySession(session: StudyTimerSession)
    fun startStudySession(session: StudyTimerSession): Boolean
    fun finishStudySession(session: StudyTimerSession): Boolean
    fun completeTask(taskId: String): Boolean = false
}

enum class StudyTimerDestination { PLANNER, TIMER, REVIEW, BREAK }

/** App-flow boundary shared by the planner UI and a lightweight in-memory test store. */
class StudyTimerController(
    private val store: StudySessionStore,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val canStartSession: () -> Boolean = { true },
) {
    fun destination(openReviewRequest: Boolean = false): StudyTimerDestination {
        val pending = store.pendingStudyReview()
        if (pending != null) return StudyTimerDestination.REVIEW
        if (openReviewRequest) return StudyTimerDestination.PLANNER
        val active = store.activeStudySession()
        return when (active?.state) {
            StudySessionState.BREAKING -> StudyTimerDestination.BREAK
            StudySessionState.ACTIVE -> StudyTimerDestination.TIMER
            else -> StudyTimerDestination.PLANNER
        }
    }

    fun canStartAnother(): Boolean =
        StudyTimerPolicy.canStartAnother(store.activeStudySession() ?: store.pendingStudyReview())

    fun canMaintainProfile(profileId: String): Boolean =
        store.activeStudySession()?.profileId != profileId

    fun start(duration: Duration, allowedAppsList: AllowedAppsList, focusAreaId: String? = null, task: Task? = null): StudyTimerSession? {
        return startWithTasks(duration, allowedAppsList, focusAreaId, listOfNotNull(task))
    }


    fun startWithTasks(duration: Duration, allowedAppsList: AllowedAppsList, focusAreaId: String?, tasks: List<Task>): StudyTimerSession? {
        if (!canStartSession() || !canStartAnother() || focusAreaId.isNullOrBlank() || tasks.isEmpty()) return null
        if (tasks.map(Task::id).distinct().size != tasks.size || tasks.any {
                it.status != com.jp.freedom.tasks.domain.TaskStatus.OPEN || it.archived || it.focusAreaId != focusAreaId
            }) return null
        val snapshots = tasks.map { SessionTaskSnapshot(it.id, it.title) }
        val firstTask = snapshots.first()
        return StudyTimerSession.start(firstTask.title, duration, allowedAppsList, Instant.now(clock))
            .copy(taskId = firstTask.taskId, taskName = firstTask.title, focusAreaId = focusAreaId, selectedTasks = snapshots)
            .takeIf(store::startStudySession)
    }

    fun start(duration: Duration, profile: AccessProfile, focusAreaId: String? = null, tasks: List<Task> = emptyList()): StudyTimerSession? =
        startWithTasks(duration, AllowedAppsList.fromLegacyAccessProfile(profile.name), focusAreaId, tasks)

    fun start(duration: Duration, profile: SavedAccessProfile?, focusAreaId: String? = null, tasks: List<Task> = emptyList()): StudyTimerSession? {
        if (!canStartSession() || !canStartAnother() || focusAreaId.isNullOrBlank() || tasks.isEmpty()) return null
        if (tasks.map(Task::id).distinct().size != tasks.size || tasks.any {
                it.status != com.jp.freedom.tasks.domain.TaskStatus.OPEN || it.archived || it.focusAreaId != focusAreaId
            }) return null
        val snapshots = tasks.map { SessionTaskSnapshot(it.id, it.title) }
        val firstTask = snapshots.first()
        val session = StudyTimerSession.start(firstTask.title, duration, AllowedAppsList.ESSENTIALS, Instant.now(clock))
            .copy(
                taskId = firstTask.taskId,
                taskName = firstTask.title,
                selectedTasks = snapshots,
                profileId = profile?.id,
                profileName = profile?.name ?: "Essentials only",
                allowedPackages = profile?.packages ?: emptySet(),
                allowedAppsListId = profile?.id ?: AllowedAppsList.ESSENTIALS_ID,
                allowedAppsListName = profile?.name ?: "Essentials",
                allowedAppPackages = profile?.packages ?: emptySet(),
                focusAreaId = focusAreaId,
            )
        return session.takeIf(store::startStudySession)
    }

    fun stop(): StudyTimerSession? = store.activeStudySession()?.let {
        StudyTimerPolicy.finishIfDue(it, Instant.now(clock)) ?: StudyTimerPolicy.stop(it, Instant.now(clock))
    }?.takeIf(store::finishStudySession)

    fun resumePendingReview(): StudyTimerSession? {
        val review = store.pendingStudyReview() ?: return null
        val now = Instant.now(clock)
        if (StudyTimerPolicy.remaining(review, now).isZero) return null
        return review.copy(
            endedAt = null,
            actualMillis = 0,
            state = StudySessionState.ACTIVE,
        ).also(store::saveStudySession)
    }

    fun finishIfDue(): StudyTimerSession? = store.activeStudySession()?.let {
        StudyTimerPolicy.finishIfDue(it, Instant.now(clock))
    }?.takeIf(store::finishStudySession)

    fun review(taskName: String, outcome: SessionOutcome, note: String, breakDuration: Duration = Duration.ofMinutes(15)): StudyTimerSession? =
        store.pendingStudyReview()?.let {
            StudyTimerPolicy.review(it, taskName, outcome, note).copy(
                state = StudySessionState.REST_OFFERED,
                breakStartedAt = null,
                breakDurationMillis = breakDuration.toMillis(),
            ).also(store::saveStudySession)
        }

    fun review(note: String, completeTask: Boolean, breakDuration: Duration = Duration.ofMinutes(15)): StudyTimerSession? =
        store.pendingStudyReview()?.let { pending ->
            review(note, if (completeTask) setOfNotNull(pending.taskId) else emptySet(), breakDuration)
        }

    fun review(note: String, completedTaskIds: Set<String>, breakDuration: Duration = Duration.ofMinutes(15)): StudyTimerSession? =
        store.pendingStudyReview()?.let { pending ->
            val selectedIds = pending.sessionTaskSnapshots().map(SessionTaskSnapshot::taskId).toSet()
            val completed = completedTaskIds.intersect(selectedIds).filterTo(mutableSetOf(), store::completeTask)
            pending.copy(
                completedTaskIds = completed,
                note = note.trim(),
                completionStatus = null,
                outcome = null,
                remaining = "",
                state = StudySessionState.REST_OFFERED,
                breakStartedAt = null,
                breakDurationMillis = breakDuration.toMillis(),
            ).also(store::saveStudySession)
        }

    fun startRest(): StudyTimerSession? = store.pendingStudyReview()?.takeIf { it.state == StudySessionState.REST_OFFERED }?.copy(
        state = StudySessionState.BREAKING,
        breakStartedAt = Instant.now(clock),
    )?.also(store::saveStudySession)

    fun skipRest(): StudyTimerSession? = store.pendingStudyReview()?.takeIf { it.state == StudySessionState.REST_OFFERED }?.copy(
        state = StudySessionState.REVIEWED,
    )?.also(store::saveStudySession)

    fun finishBreakIfDue(): StudyTimerSession? = store.activeStudySession()?.let {
        StudyTimerPolicy.finishBreakIfDue(it, Instant.now(clock))
    }?.also(store::saveStudySession)

    fun endBreak(): StudyTimerSession? = store.activeStudySession()?.takeIf { it.state == StudySessionState.BREAKING }?.copy(
            state = StudySessionState.REVIEWED,
        )?.also(store::saveStudySession)

    fun dismissReview(): StudyTimerDestination = StudyTimerDestination.PLANNER
}
