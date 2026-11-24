package com.jp.freedom.ui

import androidx.compose.runtime.Composable
import com.jp.freedom.dashboard.CosmicDashboard
import com.jp.freedom.domain.FocusSettings
import com.jp.freedom.domain.StudyTimerPolicy
import com.jp.freedom.domain.StudyTimerSession
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun HomeScreen(
    date: LocalDate,
    isTomorrowSelected: Boolean,
    studySessions: List<StudyTimerSession>,
    activeStudySession: StudyTimerSession?,
    pendingSessionReview: StudyTimerSession?,
    settings: FocusSettings,
    accessibilityEnabled: Boolean,
    onOpenSettings: () -> Unit,
    onOpenTasks: () -> Unit,
    onOpenStudyTimer: () -> Unit,
    onOpenDailyReview: () -> Unit,
    onSelectToday: () -> Unit,
    onSelectTomorrow: () -> Unit,
) {
    val actualMinutes = StudyTimerPolicy.dailyReview(
        date, ZoneId.systemDefault(), settings.studyHoursTargetMinutes, studySessions,
    ).actualMinutes.toInt()
    CosmicDashboard(
        date = date,
        tomorrow = isTomorrowSelected,
        studiedMinutes = actualMinutes,
        goalMinutes = settings.studyHoursTargetMinutes,
        accessibilityEnabled = accessibilityEnabled,
        sessionAction = when {
            pendingSessionReview != null -> "Review session"
            activeStudySession != null -> "View active session"
            else -> "Start session"
        },
        onSettings = onOpenSettings,
        onTasks = onOpenTasks,
        onSession = onOpenStudyTimer,
        onReview = onOpenDailyReview,
        onToday = onSelectToday,
        onTomorrow = onSelectTomorrow,
    )
}
