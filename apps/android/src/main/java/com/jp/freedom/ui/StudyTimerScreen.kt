package com.jp.freedom.ui

import androidx.compose.runtime.Composable
import com.jp.freedom.domain.*
import com.jp.freedom.tasks.domain.Task
import com.jp.freedom.focus.ui.SessionWorkspace
import java.time.Duration
import java.time.Instant

@Composable
fun StudyTimerScreen(
    session: StudyTimerSession?, pendingReview: StudyTimerSession?,
    focusAreas: List<FocusArea>,
    tasks: List<Task>,
    notificationPermissionDenied: Boolean,
    selectedAllowedAppsList: AllowedAppsList,
    onBack: () -> Unit, onStart: (Duration, AllowedAppsList, String?, List<Task>) -> Unit,
    onCreateTask: suspend (Task) -> Boolean,
    onOpenAllowedAppsLists: () -> Unit, onStop: () -> Unit,
    onResumeSession: () -> Unit,
    onOpenFocusAreaSettings: () -> Unit,
    onReview: (String, Boolean) -> Unit,
    onReviewTasks: ((String, Set<String>) -> Unit)? = null,
    onStartRest: () -> Unit = {},
    onSkipRest: () -> Unit = {},
    onEndBreak: () -> Unit,
    clock: () -> Instant = Instant::now,
    allowedAppsLists: List<AllowedAppsList> = emptyList(),
    onSelectAllowedAppsList: (AllowedAppsList) -> Unit = {},
    accessibilityEnabled: Boolean = false,
    siteFilterEnabled: Boolean = false,
    startInProgress: Boolean = false,
    startError: String? = null,
) {
    SessionWorkspace(
        session = session,
        pendingReview = pendingReview,
        focusAreas = focusAreas,
        tasks = tasks,
        notificationPermissionDenied = notificationPermissionDenied,
        selectedAllowedAppsList = selectedAllowedAppsList,
        onBack = onBack,
        onStart = onStart,
        onCreateTask = onCreateTask,
        onOpenAllowedAppsLists = onOpenAllowedAppsLists,
        onStop = onStop,
        onResumeSession = onResumeSession,
        onOpenFocusAreaSettings = onOpenFocusAreaSettings,
        onReview = onReview,
        onReviewTasks = onReviewTasks,
        onStartRest = onStartRest,
        onSkipRest = onSkipRest,
        onEndBreak = onEndBreak,
        clock = clock,
        allowedAppsLists = allowedAppsLists,
        onSelectAllowedAppsList = onSelectAllowedAppsList,
        accessibilityEnabled = accessibilityEnabled,
        siteFilterEnabled = siteFilterEnabled,
        startInProgress = startInProgress,
        startError = startError,
    )
}
