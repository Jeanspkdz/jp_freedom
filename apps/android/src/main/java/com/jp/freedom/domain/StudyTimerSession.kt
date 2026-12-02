package com.jp.freedom.domain

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.LocalTime
import java.time.ZonedDateTime

enum class StudySessionState { ACTIVE, PENDING_REVIEW, REST_OFFERED, BREAKING, REVIEWED }
enum class SessionOutcome { FINISHED, NOT_FINISHED }

data class SessionTaskSnapshot(val taskId: String, val title: String)



data class StudyTimerSession(
    val id: String,
    val taskName: String,
    val durationMillis: Long,
    val taskId: String? = null,
    val allowedAppsListId: String = AllowedAppsList.ESSENTIALS_ID,
    val allowedAppsListName: String = "Essentials",
    val allowedAppPackages: Set<String> = emptySet(),
    val startedAt: Instant,
    val endedAt: Instant? = null,
    val actualMillis: Long = 0,
    val state: StudySessionState = StudySessionState.ACTIVE,
    val completionStatus: CompletionStatus? = null,
    val focusAreaId: String? = null,
    val outcome: SessionOutcome? = null,
    val note: String = "",
    val remaining: String = "",
    val breakStartedAt: Instant? = null,
    val breakDurationMillis: Long = 0,
    val nextTask: String = "",
    val profileId: String? = null,
    val profileName: String = "Essentials only",
    val allowedPackages: Set<String>? = null,
    val accessProfile: AccessProfile = AccessProfile.ESSENTIALS_ONLY,
    /** Null means the payload predates task snapshots; an empty list is an explicit empty selection. */
    val selectedTasks: List<SessionTaskSnapshot>? = null,
    /** Tasks marked complete during this session's saved review. */
    val completedTaskIds: Set<String> = emptySet(),
) {
    fun sessionTaskSnapshots(): List<SessionTaskSnapshot> = selectedTasks
        ?: listOfNotNull(taskId?.let { SessionTaskSnapshot(it, taskName) })

    companion object {
        fun start(taskName: String, duration: Duration, allowedAppsList: AllowedAppsList, now: Instant) =
            StudyTimerSession(
                id = java.util.UUID.randomUUID().toString(),
                taskName = taskName,
                durationMillis = duration.toMillis(),
                allowedAppsListId = allowedAppsList.id,
                allowedAppsListName = allowedAppsList.name,
                allowedAppPackages = allowedAppsList.packageNames,
                startedAt = now,
            )

        fun start(taskName: String, duration: Duration, profile: AccessProfile, now: Instant) =
            start(taskName, duration, AllowedAppsList.fromLegacyAccessProfile(profile.name), now)
                .copy(accessProfile = profile)
    }
}

object StudyTimerPolicy {
    val PRESETS = listOf(Duration.ofMinutes(30), Duration.ofMinutes(60), Duration.ofMinutes(90), Duration.ofMinutes(120))

    fun remaining(session: StudyTimerSession, now: Instant): Duration =
        Duration.ofMillis((session.durationMillis - Duration.between(session.startedAt, now).toMillis()).coerceAtLeast(0))

    fun finishIfDue(session: StudyTimerSession, now: Instant): StudyTimerSession? =
        if (session.state == StudySessionState.ACTIVE && !now.isBefore(session.startedAt.plusMillis(session.durationMillis))) {
            finish(session, session.startedAt.plusMillis(session.durationMillis))
        } else null

    fun stop(session: StudyTimerSession, now: Instant): StudyTimerSession = finish(session, now)

    fun stopForSharedReview(
        session: StudyTimerSession,
        pendingStudyReviewSessionId: String?,
        now: Instant,
    ): StudyTimerSession? = if (session.state == StudySessionState.ACTIVE && session.id == pendingStudyReviewSessionId) {
        finish(session, now)
    } else {
        null
    }

    fun breakRemaining(session: StudyTimerSession, now: Instant): Duration {
        val startedAt = session.breakStartedAt ?: return Duration.ZERO
        return Duration.ofMillis((session.breakDurationMillis - Duration.between(startedAt, now).toMillis()).coerceAtLeast(0))
    }

    fun finishBreakIfDue(session: StudyTimerSession, now: Instant): StudyTimerSession? =
        if (session.state == StudySessionState.BREAKING && breakRemaining(session, now).isZero) session.copy(state = StudySessionState.REVIEWED) else null

    fun review(session: StudyTimerSession, taskName: String, outcome: SessionOutcome, note: String) =
        session.copy(
            taskName = taskName.trim(),
            outcome = outcome,
            completionStatus = if (outcome == SessionOutcome.FINISHED) CompletionStatus.FINISHED else CompletionStatus.NOT_DONE,
            note = note,
            remaining = "",
            state = StudySessionState.REVIEWED,
        )

    fun review(session: StudyTimerSession, taskName: String, status: CompletionStatus, note: String, remaining: String = "") =
        session.copy(taskName = taskName.trim(), completionStatus = status, note = note, remaining = remaining, state = StudySessionState.REVIEWED)

    fun canStartAnother(session: StudyTimerSession?): Boolean = session == null || session.state == StudySessionState.REVIEWED

    fun receiveSharedSession(session: SharedStudySession, now: Instant): StudyTimerSession {
        val durationMillis = Duration.between(session.startedAt, session.endsAt).toMillis()
        require(durationMillis > 0) { "A shared session must end after it starts." }
        return if (session.endsAt <= now) {
            StudyTimerSession(
                id = session.id,
                taskName = session.taskName,
                taskId = session.taskId,
                focusAreaId = session.focusAreaId,
                selectedTasks = session.selectedTasks,
                durationMillis = durationMillis,
                accessProfile = session.accessProfile,
                profileId = session.profileId,
                profileName = session.profileName,
                allowedPackages = session.allowedPackages,
                startedAt = session.startedAt,
                endedAt = session.endsAt,
                actualMillis = durationMillis,
                state = StudySessionState.PENDING_REVIEW,
            )
        } else {
            StudyTimerSession(
                id = session.id,
                taskName = session.taskName,
                taskId = session.taskId,
                focusAreaId = session.focusAreaId,
                selectedTasks = session.selectedTasks,
                durationMillis = durationMillis,
                accessProfile = session.accessProfile,
                profileId = session.profileId,
                profileName = session.profileName,
                allowedPackages = session.allowedPackages,
                startedAt = session.startedAt,
            )
        }
    }

    fun dailyReview(
        date: LocalDate,
        zone: ZoneId,
        targetMinutes: Int,
        sessions: List<StudyTimerSession>,
        now: Instant = Instant.now(),
        focusAreas: List<FocusArea> = emptyList(),
    ): DailyReview {
        val todaysSessions = sessions.filter { it.startedAt.atZone(zone).toLocalDate() == date }.sortedBy { it.startedAt }
        val countedSessions = todaysSessions
            .groupBy { it.id.removeSuffix("-phone-copy") }
            .values
            .map { versions -> versions.firstOrNull { !it.id.endsWith("-phone-copy") } ?: versions.first() }
        val areaNames = focusAreas.associate { it.id to it.name }
        val recordedAreaMinutes = countedSessions
            .groupBy { session -> session.focusAreaId?.takeIf(areaNames::containsKey) }
            .mapNotNull { (areaId, groupedSessions) ->
                val minutes = groupedSessions.sumOf { it.actualStudyMinutes(now) }
                if (minutes == 0L) return@mapNotNull null
                FocusAreaMinutes(areaId, areaId?.let(areaNames::get) ?: "Unassigned", minutes)
            }
            .sortedWith(compareBy<FocusAreaMinutes> { it.focusAreaId == null }.thenBy { it.name })
        val focusAreaMinutes = focusAreas.map { area ->
            recordedAreaMinutes.firstOrNull { it.focusAreaId == area.id }
                ?: FocusAreaMinutes(area.id, area.name, 0L)
        } + recordedAreaMinutes.filter { it.focusAreaId == null }
        return DailyReview(
            date = date,
            sessions = todaysSessions,
            actualMinutes = countedSessions.sumOf { it.actualStudyMinutes(now) },
            targetMinutes = targetMinutes,
            focusAreaMinutes = focusAreaMinutes,
        )
    }

    fun nextReminder(now: ZonedDateTime, reminderTime: LocalTime): ZonedDateTime =
        now.toLocalDate().atTime(reminderTime).atZone(now.zone).let { if (it.isAfter(now)) it else it.plusDays(1) }

    private fun finish(session: StudyTimerSession, now: Instant) = session.copy(
        endedAt = now,
        actualMillis = Duration.between(session.startedAt, now).toMillis().coerceAtLeast(0).coerceAtMost(session.durationMillis),
        state = StudySessionState.PENDING_REVIEW,
    )

    private fun StudyTimerSession.actualStudyMinutes(now: Instant): Long =
        (if (state == StudySessionState.ACTIVE) {
            Duration.between(startedAt, now).toMillis().coerceIn(0, durationMillis)
        } else actualMillis) / 60_000
}

data class FocusArea(val id: String, val name: String)

object FocusAreaPolicy {
    fun prepare(areas: List<FocusArea>): List<FocusArea> = areas.asSequence()
        .map { it.copy(name = it.name.trim()) }
        .filter { it.id.isNotBlank() && it.name.isNotBlank() }
        .distinctBy { it.name.lowercase() }
        .toList()
}

data class FocusAreaMinutes(val focusAreaId: String?, val name: String, val minutes: Long)

data class DailyReview(
    val date: LocalDate,
    val sessions: List<StudyTimerSession>,
    val actualMinutes: Long,
    val targetMinutes: Int,
    val focusAreaMinutes: List<FocusAreaMinutes>,
)
