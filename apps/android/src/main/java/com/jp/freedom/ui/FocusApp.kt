package com.jp.freedom.ui

import android.app.Activity
import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.jp.freedom.data.FocusRepository
import com.jp.freedom.data.AllowedAppsCatalog
import com.jp.freedom.data.PendingSyncState
import com.jp.freedom.data.SyncStatus
import com.jp.freedom.domain.AllowedAppsList
import com.jp.freedom.domain.AllowedAppsListPolicy
import com.jp.freedom.domain.AllowedAppsListValidation
import com.jp.freedom.domain.FocusSettings
import com.jp.freedom.domain.FocusArea
import com.jp.freedom.domain.InstalledApp
import com.jp.freedom.domain.StudyTimerSession
import com.jp.freedom.tasks.domain.Task
import com.jp.freedom.tasks.domain.TaskSaveResult
import com.jp.freedom.tasks.domain.TaskMutationResult
import com.jp.freedom.tasks.ui.TasksScreen
import com.jp.freedom.domain.StudyTimerController
import com.jp.freedom.domain.StudyTimerDestination
import com.jp.freedom.enforcement.BlockedReason
import com.jp.freedom.enforcement.FocusAccessibilityService
import com.jp.freedom.enforcement.FocusPolicy
import com.jp.freedom.enforcement.PolicyAlarmScheduler
import com.jp.freedom.enforcement.SiteFilterVpnService
import com.jp.freedom.focus.PhoneProtections
import com.jp.freedom.domain.BlocklistValidation
import com.jp.freedom.sync.AndroidSyncJobService
import com.jp.freedom.sync.SyncConfiguration
import com.jp.freedom.sync.SyncConfigurationStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Duration
import java.time.Instant

private enum class AppPage {
    ONBOARDING,
    HOME,
    SETTINGS,
    ALLOWED_APPS_LISTS,
    ALLOWED_APPS_LIST_EDITOR,
    BLOCKED,
    STUDY_TIMER,
    SESSION_REVIEW,
    DAILY_REVIEW,
    TASKS,
}

private data class TimerStartRequest(
    val duration: Duration,
    val allowedAppsList: AllowedAppsList,
    val focusAreaId: String?,
    val tasks: List<Task>,
)

@Composable
fun FocusApp(
    repository: FocusRepository,
    activityResumeVersion: Int,
    initialBlockedReason: BlockedReason?,
    blockedRequestVersion: Int,
    openSessionReviewVersion: Int,
    openSessionTimerVersion: Int,
    openDailyReviewVersion: Int,
    requestedDailyReviewDate: String?,
    showLaunchSplash: Boolean = false,
    launchSplashReady: Boolean = true,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val syncConfigurationStore = remember(context) { SyncConfigurationStore(context) }
    var page by rememberSaveable {
        mutableStateOf(if (initialBlockedReason != null) AppPage.BLOCKED else if (context.getSharedPreferences("onboarding", 0).getBoolean("complete", false)) AppPage.HOME else AppPage.ONBOARDING)
    }
    var dayOffset by rememberSaveable { mutableIntStateOf(0) }
    var refreshVersion by remember { mutableIntStateOf(0) }
    var focusSettings by remember { mutableStateOf(FocusSettings()) }
    var desktopBlockedDomains by remember { mutableStateOf(com.jp.freedom.domain.DEFAULT_DESKTOP_BLOCKED_DOMAINS) }
    var syncState by remember { mutableStateOf(PendingSyncState(-1, 0, false, SyncStatus.NOT_CONFIGURED, null, emptySet())) }
    var syncConfiguration by remember { mutableStateOf(syncConfigurationStore.configuration()) }
    var currentPolicyBlocked by remember { mutableStateOf(false) }
    var stateLoaded by remember { mutableStateOf(false) }
    var siteFilterEnabled by remember { mutableStateOf(SiteFilterVpnService.isRunning()) }
    var studySession by remember { mutableStateOf<StudyTimerSession?>(null) }
    var pendingReview by remember { mutableStateOf<StudyTimerSession?>(null) }
    var studySessions by remember { mutableStateOf(emptyList<StudyTimerSession>()) }
    var focusAreas by remember { mutableStateOf(emptyList<FocusArea>()) }
    var tasks by remember { mutableStateOf(emptyList<Task>()) }
    var allowedAppsLists by remember { mutableStateOf(emptyList<AllowedAppsList>()) }
    var installedApps by remember { mutableStateOf(emptyList<InstalledApp>()) }
    var selectedAllowedAppsList by remember { mutableStateOf(AllowedAppsList.ESSENTIALS) }
    var allowedAppsListsReturnPage by remember { mutableStateOf(AppPage.SETTINGS) }
    var editingAllowedAppsList by remember { mutableStateOf<AllowedAppsList?>(null) }
    var dailyReviewDate by remember { mutableStateOf(requestedDailyReviewDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()) }
    var dailyReviewReminderTime by remember { mutableStateOf(com.jp.freedom.enforcement.DailyReviewReminder.time(context).toString()) }
    val studyTimerController = remember(repository, context) {
        StudyTimerController(repository, canStartSession = { phoneProtections(context).ready })
    }
    var queuedTimerStart by remember { mutableStateOf<TimerStartRequest?>(null) }
    var timerStartBusy by remember { mutableStateOf(false) }
    var timerStartError by remember { mutableStateOf<String?>(null) }
    var missingProtections by remember { mutableStateOf(emptyList<String>()) }
    fun requirePhoneProtections(): Boolean {
        val missing = phoneProtections(context).missing
        if (missing.isEmpty()) return true
        missingProtections = missing
        timerStartBusy = false
        timerStartError = "Enable all phone protections in Settings before starting a session."
        return false
    }
    fun persistTimerStart(duration: Duration, allowedAppsList: AllowedAppsList, focusAreaId: String?, tasks: List<Task>) {
        if (!requirePhoneProtections()) return
        scope.launch {
            try {
                val started = withContext(Dispatchers.IO) { studyTimerController.startWithTasks(duration, allowedAppsList, focusAreaId, tasks) }
                if (started != null) {
                    studySession = started
                    pendingReview = null
                    com.jp.freedom.enforcement.StudySessionNotifier.showActive(context, started)
                    PolicyAlarmScheduler.scheduleNext(context)
                    PolicyAlarmScheduler.broadcastRecheck(context)
                    page = AppPage.STUDY_TIMER
                } else {
                    if (!requirePhoneProtections()) return@launch
                    studySession = withContext(Dispatchers.IO) { repository.activeStudySession() }
                    pendingReview = withContext(Dispatchers.IO) { repository.pendingStudyReview() }
                    timerStartError = if(studySession == null && pendingReview == null) "Couldn't start your session. Please try again." else null
                    page = if(pendingReview != null) AppPage.SESSION_REVIEW else AppPage.STUDY_TIMER
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                timerStartError = "Couldn't finish starting your session. Check its status before trying again."
            } finally {
                timerStartBusy = false
                refreshVersion++
            }
        }
    }
    var notificationPermissionDenied by remember { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationPermissionDenied = !granted
        if (granted) queuedTimerStart?.let { request -> persistTimerStart(request.duration, request.allowedAppsList, request.focusAreaId, request.tasks) }
        else if (queuedTimerStart != null) {
            timerStartBusy = false
            timerStartError = "Notification permission is needed to start this session. Enable notifications and try again."
        }
        queuedTimerStart = null
    }
    val startTimer: (Duration, AllowedAppsList, String?, List<Task>) -> Unit = start@{ duration, allowedAppsList, focusAreaId, tasks ->
        if(timerStartBusy) return@start
        timerStartBusy = true
        timerStartError = null
        val protections = phoneProtections(context)
        if (!protections.appBlocking || !protections.websiteProtection || !protections.timerReliability) {
            requirePhoneProtections()
            return@start
        }
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            queuedTimerStart = TimerStartRequest(duration, allowedAppsList, focusAreaId, tasks)
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else persistTimerStart(duration, allowedAppsList, focusAreaId, tasks)
    }
    val notificationsAllowed = (Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) &&
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager).areNotificationsEnabled()
    val requestNotificationPermission: () -> Unit = {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED && !notificationPermissionDenied) notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        else context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    val siteFilterPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            SiteFilterVpnService.startIfAuthorized(context)
        }
    }
    val currentDate = LocalDate.now()
    val selectedDate = currentDate.plusDays(dayOffset.toLong())

    // Keep the shared timer current while the Android app stays open.
    LaunchedEffect(Unit) {
        while (isActive) {
            if (!com.jp.freedom.BuildConfig.USE_MOCK_DATA && com.jp.freedom.sync.SyncConfigurationStore(context).configuration().hasWriteToken) {
                com.jp.freedom.sync.SyncScheduler.schedule(context)
            }
            delay(60_000)
        }
    }

    LaunchedEffect(dayOffset, activityResumeVersion, refreshVersion, page) {
        while (isActive) {
            if (!stateLoaded && com.jp.freedom.BuildConfig.USE_MOCK_DATA) delay(400)
            val wasResting = studySession?.state == com.jp.freedom.domain.StudySessionState.BREAKING
            val snapshot = withContext(Dispatchers.IO) {
                val settings = repository.settings()
                val domains = repository.desktopBlockedDomains()
                val sync = repository.syncState()
                val ended = studyTimerController.finishIfDue()
                if (ended != null) {
                    com.jp.freedom.enforcement.StudySessionNotifier.show(context, ended)
                    PolicyAlarmScheduler.scheduleNext(context)
                    PolicyAlarmScheduler.broadcastRecheck(context)
                }
                if (studyTimerController.finishBreakIfDue() != null) {
                    com.jp.freedom.enforcement.StudySessionNotifier.showRestFinished(context)
                    PolicyAlarmScheduler.scheduleNext(context)
                    PolicyAlarmScheduler.broadcastRecheck(context)
                }
                val timer = repository.activeStudySession()
                val review = repository.pendingStudyReview()
                val sessions = repository.studySessions()
                val areas = repository.focusAreas()
                val policy = FocusPolicy.evaluate(
                    now = LocalDateTime.now(),
                    blocks = emptyList(),
                    settings = settings,
                    studySession = repository.activeStudySession(),
                )
                val policyBlocked = policy.blockedReason != null
            PlannerSnapshot(settings, domains, sync, policyBlocked, timer, review, sessions, areas)
            }
            focusSettings = snapshot.settings
            desktopBlockedDomains = snapshot.desktopBlockedDomains
            syncState = snapshot.syncState
            currentPolicyBlocked = snapshot.policyBlocked
            studySession = snapshot.studySession
            pendingReview = snapshot.pendingReview
            studySessions = snapshot.studySessions
            focusAreas = snapshot.focusAreas
            if (wasResting && snapshot.studySession == null) page = AppPage.HOME
            stateLoaded = true
            delay(if (studySession != null || page == AppPage.STUDY_TIMER) 1_000 else if (page == AppPage.SETTINGS) 1_500 else 60_000)
        }
    }

    LaunchedEffect(activityResumeVersion, page) {
        if (page in setOf(AppPage.SETTINGS, AppPage.STUDY_TIMER, AppPage.ALLOWED_APPS_LISTS, AppPage.ALLOWED_APPS_LIST_EDITOR)) {
            val loaded = withContext(Dispatchers.IO) {
                val apps = AllowedAppsCatalog.installedLaunchableApps(context)
                repository.removeUninstalledAllowedApps(apps.mapTo(mutableSetOf(), InstalledApp::packageName))
                apps to repository.allowedAppsLists()
            }
            installedApps = loaded.first
            allowedAppsLists = loaded.second
            if (selectedAllowedAppsList.id != AllowedAppsList.ESSENTIALS_ID &&
                loaded.second.none { it.id == selectedAllowedAppsList.id }
            ) selectedAllowedAppsList = AllowedAppsList.ESSENTIALS
        }
    }

    LaunchedEffect(page, refreshVersion) {
        if (page == AppPage.TASKS || page == AppPage.STUDY_TIMER) tasks = withContext(Dispatchers.IO) { repository.tasks() }
    }

    LaunchedEffect(blockedRequestVersion, initialBlockedReason) {
        if (initialBlockedReason != null) page = AppPage.BLOCKED
    }

    LaunchedEffect(openSessionReviewVersion, stateLoaded) {
        if (openSessionReviewVersion > 0 && stateLoaded) {
            val destination = withContext(Dispatchers.IO) { studyTimerController.destination(openReviewRequest = true) }
            page = if (destination == StudyTimerDestination.REVIEW) AppPage.SESSION_REVIEW else AppPage.HOME
        }
    }

    LaunchedEffect(openSessionTimerVersion, stateLoaded) {
        if (openSessionTimerVersion > 0 && stateLoaded) {
            page = when {
                pendingReview != null -> AppPage.SESSION_REVIEW
                studySession != null -> AppPage.STUDY_TIMER
                else -> AppPage.HOME
            }
        }
    }

    LaunchedEffect(openDailyReviewVersion, stateLoaded, requestedDailyReviewDate) {
        if (openDailyReviewVersion > 0 && stateLoaded) {
            dailyReviewDate = requestedDailyReviewDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: LocalDate.now()
            page = AppPage.DAILY_REVIEW
        }
    }

    LaunchedEffect(activityResumeVersion) {
        repeat(5) {
            delay(400)
            siteFilterEnabled = SiteFilterVpnService.isRunning()
            if (siteFilterEnabled) return@LaunchedEffect
        }
    }

    LaunchedEffect(page, currentPolicyBlocked, stateLoaded) {
        if (stateLoaded && page == AppPage.BLOCKED && !currentPolicyBlocked) page = AppPage.HOME
    }

    BackHandler(enabled = page != AppPage.HOME && page != AppPage.ONBOARDING) {
        page = when (page) {
            AppPage.SETTINGS, AppPage.BLOCKED, AppPage.STUDY_TIMER, AppPage.SESSION_REVIEW, AppPage.DAILY_REVIEW, AppPage.TASKS -> AppPage.HOME
            AppPage.ALLOWED_APPS_LISTS -> allowedAppsListsReturnPage
            AppPage.ALLOWED_APPS_LIST_EDITOR -> AppPage.ALLOWED_APPS_LISTS
            AppPage.ONBOARDING -> AppPage.ONBOARDING
            AppPage.HOME -> AppPage.HOME
        }
    }

    val accessibilityEnabled = remember(activityResumeVersion) {
        isAccessibilityServiceEnabled(context)
    }
    val exactAlarmsAllowed = remember(activityResumeVersion) {
        canScheduleExactAlarms(context)
    }
    val syncNow: () -> Unit = sync@{
        if (com.jp.freedom.BuildConfig.USE_MOCK_DATA || syncState.status == SyncStatus.SYNCING) return@sync
        scope.launch {
            syncState = syncState.copy(status = SyncStatus.SYNCING, message = null)
            val result = withContext(Dispatchers.IO) {
                runCatching { AndroidSyncJobService.syncNow(context) }
            }
            if (result.isFailure) {
                val error = result.exceptionOrNull()
                withContext(Dispatchers.IO) {
                    repository.markSyncError(error?.message ?: "Couldn't sync. Try again.")
                }
            }
            refreshVersion++
        }
    }

    TallySplashHost(ready = stateLoaded, enabled = showLaunchSplash, canAnimate = launchSplashReady) {
    when (page) {
        AppPage.ONBOARDING -> if (stateLoaded) com.jp.freedom.onboarding.OnboardingScreen(
            repository = repository,
            notificationsAllowed = notificationsAllowed,
            onRequestNotifications = requestNotificationPermission,
            onComplete = { prepareSession ->
                refreshVersion++
                page = if (prepareSession) {
                    selectedAllowedAppsList = AllowedAppsList.ESSENTIALS
                    if (pendingReview != null) AppPage.SESSION_REVIEW else AppPage.STUDY_TIMER
                } else AppPage.HOME
            },
        )
        AppPage.HOME -> HomeScreen(
            date = selectedDate,
            isTomorrowSelected = dayOffset == 1,
            studySessions = studySessions,
            activeStudySession = studySession,
            pendingSessionReview = pendingReview,
            settings = focusSettings,
            accessibilityEnabled = accessibilityEnabled,
            onOpenSettings = { page = AppPage.SETTINGS },
            onOpenTasks = { page = AppPage.TASKS },
            onOpenStudyTimer = {
                if (studySession == null && pendingReview == null) selectedAllowedAppsList = AllowedAppsList.ESSENTIALS
                page = if (pendingReview != null) AppPage.SESSION_REVIEW else AppPage.STUDY_TIMER
            },
            onOpenDailyReview = { dailyReviewDate = selectedDate; page = AppPage.DAILY_REVIEW },
            onSelectToday = { dayOffset = 0 },
            onSelectTomorrow = { dayOffset = 1 },
        )

        AppPage.TASKS -> TasksScreen(
            focusAreas = focusAreas,
            tasks = tasks,
            sessions = studySessions,
            onBack = { page = AppPage.HOME },
            onCreateTask = { task ->
                val result = withContext(Dispatchers.IO) { repository.saveTask(task) }
                if (result == TaskSaveResult.Saved) {
                    tasks = withContext(Dispatchers.IO) { repository.tasks() }
                    refreshVersion++
                }
                result
            },
            onUpdateTask = { task ->
                val result = withContext(Dispatchers.IO) { repository.updateTask(task) }
                if (result == TaskMutationResult.Saved) {
                    tasks = withContext(Dispatchers.IO) { repository.tasks() }
                    refreshVersion++
                }
                result
            },
        )

        AppPage.SETTINGS -> SettingsScreen(
            onRerunOnboarding = { page = AppPage.ONBOARDING },
            allowedAppsListCount = allowedAppsLists.size,
            onLoadReviewConflicts = { withContext(Dispatchers.IO) { AndroidSyncJobService.reviewConflicts(context) } },
            onResolveInspectedReview = { inspected, keepPhone ->
                if (syncState.status != SyncStatus.SYNCING) scope.launch {
                    syncState = syncState.copy(status = SyncStatus.SYNCING, message = null)
                    val result = withContext(Dispatchers.IO) {
                        runCatching { AndroidSyncJobService.resolveReviewConflict(context, keepPhone, inspected) }
                    }
                    if (result.isFailure) withContext(Dispatchers.IO) {
                        repository.markSyncError(result.exceptionOrNull()?.message ?: "Couldn't resolve this review.")
                    }
                    refreshVersion++
                }
            },
            settings = focusSettings,
            desktopBlockedDomains = desktopBlockedDomains,
            activeFocusBlock = currentPolicyBlocked,
            syncConfiguration = syncConfiguration,
            syncStatus = syncState.status,
            syncRevision = syncState.revision,
            syncMessage = syncState.message,
            accessibilityEnabled = accessibilityEnabled,
            exactAlarmsAllowed = exactAlarmsAllowed,
            siteFilterEnabled = siteFilterEnabled,
            dailyReviewReminderTime = dailyReviewReminderTime,
            studyHistoryCount = studySessions.count { it.state == com.jp.freedom.domain.StudySessionState.REVIEWED },
            focusAreas = focusAreas,
            notificationsAllowed = notificationsAllowed,
            onDailyReviewReminderTimeChange = { value ->
                dailyReviewReminderTime = value
                runCatching { com.jp.freedom.enforcement.DailyReviewReminder.saveTime(context, java.time.LocalTime.parse(value)) }
            },
            onClearStudyHistory = {
                scope.launch {
                    withContext(Dispatchers.IO) { repository.clearStudyHistory() }
                    refreshVersion++
                }
            },
            onFocusAreasChange = { updated ->
                scope.launch {
                    val saved = withContext(Dispatchers.IO) { repository.saveFocusAreas(updated) }
                    focusAreas = withContext(Dispatchers.IO) { repository.focusAreas() }
                    if (!saved) android.widget.Toast.makeText(context, "Move tasks to another focus area before removing this one.", android.widget.Toast.LENGTH_LONG).show()
                    refreshVersion++
                }
            },
            onRequestNotificationPermission = requestNotificationPermission,
            onBack = { page = AppPage.HOME },
            onSettingsChange = { updated ->
                focusSettings = updated
                scope.launch {
                    withContext(Dispatchers.IO) { repository.saveSettings(updated) }
                    PolicyAlarmScheduler.scheduleNext(context)
                    refreshVersion++
                }
            },
            onDesktopDomainsChange = { updated ->
                scope.launch {
                    val result = withContext(Dispatchers.IO) { repository.saveDesktopBlockedDomains(updated) }
                    if (result == BlocklistValidation.Valid) {
                        desktopBlockedDomains = updated
                        refreshVersion++
                    }
                }
            },
            onConfigureSync = { endpoint, writeToken ->
                syncState = syncState.copy(status = SyncStatus.SYNCING, message = null)
                scope.launch {
                    val saved = runCatching {
                        withContext(Dispatchers.IO) {
                            val oldEndpoint = syncConfigurationStore.configuration().endpoint
                            syncConfigurationStore.saveEndpoint(endpoint)
                            if (writeToken.isNotBlank()) syncConfigurationStore.saveWriteToken(writeToken)
                            if (oldEndpoint.isNotBlank() && oldEndpoint != endpoint) {
                                repository.resetSyncForEndpointChange()
                            } else {
                                repository.requestSync()
                            }
                        }
                    }
                    if (saved.isSuccess) {
                        syncConfiguration = syncConfigurationStore.configuration()
                        refreshVersion++
                    } else {
                        syncState = syncState.copy(
                            status = SyncStatus.ERROR,
                            message = saved.exceptionOrNull()?.message
                                ?: "Couldn't save the sync settings.",
                        )
                    }
                }
            },
            onSyncNow = syncNow,
            onResolveReviewConflict = { keepPhone ->
                scope.launch {
                    syncState = syncState.copy(status = SyncStatus.SYNCING, message = null)
                    val result = withContext(Dispatchers.IO) {
                        runCatching { AndroidSyncJobService.resolveReviewConflict(context, keepPhone) }
                    }
                    if (result.isFailure) withContext(Dispatchers.IO) {
                        repository.markSyncError(result.exceptionOrNull()?.message ?: "Couldn't resolve the review conflict.")
                    }
                    refreshVersion++
                }
            },
            onOpenAccessibilitySettings = { openAccessibilitySettings(context) },
            onOpenAllowedAppsLists = {
                allowedAppsListsReturnPage = AppPage.SETTINGS
                page = AppPage.ALLOWED_APPS_LISTS
            },
            onRequestExactAlarmAccess = { openExactAlarmSettings(context) },
            onRequestSiteFilter = {
                SiteFilterVpnService.requestPermission(context) { intent ->
                    siteFilterPermissionLauncher.launch(intent)
                }
            },
        )

        AppPage.ALLOWED_APPS_LISTS -> AllowedAppsListsScreen(
            lists = allowedAppsLists,
            installedApps = installedApps,
            selectedListId = selectedAllowedAppsList.id,
            selectionMode = allowedAppsListsReturnPage == AppPage.STUDY_TIMER,
            lockedListId = studySession?.allowedAppsListId ?: pendingReview?.allowedAppsListId,
            onBack = { page = allowedAppsListsReturnPage },
            onSelect = { list ->
                if (allowedAppsListsReturnPage == AppPage.STUDY_TIMER) {
                    selectedAllowedAppsList = list
                    page = AppPage.STUDY_TIMER
                }
            },
            onCreate = {
                editingAllowedAppsList = null
                page = AppPage.ALLOWED_APPS_LIST_EDITOR
            },
            onEdit = { list ->
                editingAllowedAppsList = list
                page = AppPage.ALLOWED_APPS_LIST_EDITOR
            },
            onDelete = { list ->
                scope.launch {
                    val result = withContext(Dispatchers.IO) { repository.deleteAllowedAppsList(list.id) }
                    if (result == AllowedAppsListValidation.Valid) {
                        allowedAppsLists = withContext(Dispatchers.IO) { repository.allowedAppsLists() }
                        if (selectedAllowedAppsList.id == list.id) selectedAllowedAppsList = AllowedAppsList.ESSENTIALS
                    }
                }
            },
        )

        AppPage.ALLOWED_APPS_LIST_EDITOR -> AllowedAppsListEditorScreen(
            existingList = editingAllowedAppsList,
            lists = allowedAppsLists,
            installedApps = installedApps,
            locked = AllowedAppsListPolicy.isEditorLocked(
                editorListId = editingAllowedAppsList?.id,
                activeSessionListId = studySession?.allowedAppsListId ?: pendingReview?.allowedAppsListId,
            ),
            onBack = { page = AppPage.ALLOWED_APPS_LISTS },
            onSave = { list ->
                val result = withContext(Dispatchers.IO) { repository.saveAllowedAppsList(list) }
                if (result == AllowedAppsListValidation.Valid) {
                    allowedAppsLists = withContext(Dispatchers.IO) { repository.allowedAppsLists() }
                }
                result
            },
        )

        AppPage.STUDY_TIMER, AppPage.SESSION_REVIEW -> StudyTimerScreen(
            allowedAppsLists = allowedAppsLists,
            onSelectAllowedAppsList = { selectedAllowedAppsList = it },
            accessibilityEnabled = accessibilityEnabled,
            siteFilterEnabled = siteFilterEnabled,
            startInProgress = timerStartBusy,
            startError = timerStartError,
            session = studySession,
            pendingReview = pendingReview,
            focusAreas = focusAreas,
            tasks = tasks,
            notificationPermissionDenied = notificationPermissionDenied,
            selectedAllowedAppsList = selectedAllowedAppsList,
            onBack = { page = AppPage.HOME },
            onStart = startTimer,
            onCreateTask = { task ->
                val result = withContext(Dispatchers.IO) { repository.saveTask(task) }
                if (result == TaskSaveResult.Saved) {
                    tasks = withContext(Dispatchers.IO) { repository.tasks() }
                    refreshVersion++
                }
                result == TaskSaveResult.Saved
            },
            onOpenAllowedAppsLists = {
                allowedAppsListsReturnPage = AppPage.STUDY_TIMER
                page = AppPage.ALLOWED_APPS_LISTS
            },
            onOpenFocusAreaSettings = { page = AppPage.SETTINGS },
            onStop = {
                scope.launch {
                    val stopped = withContext(Dispatchers.IO) {
                        studyTimerController.stop()
                    }
                    studySession = null
                    pendingReview = stopped
                    PolicyAlarmScheduler.scheduleNext(context)
                    PolicyAlarmScheduler.broadcastRecheck(context)
                    page = AppPage.SESSION_REVIEW
                }
            },
            onResumeSession = {
                scope.launch {
                    val resumed = withContext(Dispatchers.IO) { studyTimerController.resumePendingReview() }
                    if (resumed != null) {
                        studySession = resumed
                        pendingReview = null
                        com.jp.freedom.enforcement.StudySessionNotifier.showActive(context, resumed)
                        page = AppPage.STUDY_TIMER
                        PolicyAlarmScheduler.scheduleNext(context)
                        PolicyAlarmScheduler.broadcastRecheck(context)
                        refreshVersion++
                    }
                }
            },
            onReview = { _, _ -> },
            onReviewTasks = { note, completedTaskIds ->
                scope.launch {
                    val reviewed = withContext(Dispatchers.IO) {
                        studyTimerController.review(note, completedTaskIds, Duration.ofMinutes(focusSettings.breakMinutes.toLong()))
                    }
                    tasks = withContext(Dispatchers.IO) { repository.tasks() }
                    com.jp.freedom.enforcement.StudySessionNotifier.dismiss(context)
                    pendingReview = reviewed
                    studySession = null
                    page = AppPage.SESSION_REVIEW
                    PolicyAlarmScheduler.scheduleNext(context)
                    PolicyAlarmScheduler.broadcastRecheck(context)
                    refreshVersion++
                }
            },
            onStartRest = {
                scope.launch {
                    val rest = withContext(Dispatchers.IO) { studyTimerController.startRest() }
                    if (rest != null) {
                        pendingReview = null
                        studySession = rest
                        com.jp.freedom.enforcement.StudySessionNotifier.showRest(context, rest)
                        page = AppPage.STUDY_TIMER
                        PolicyAlarmScheduler.scheduleNext(context)
                        PolicyAlarmScheduler.broadcastRecheck(context)
                        refreshVersion++
                    }
                }
            },
            onSkipRest = {
                scope.launch {
                    val skipped = withContext(Dispatchers.IO) { studyTimerController.skipRest() }
                    if (skipped != null) {
                        pendingReview = null
                        studySession = null
                        page = AppPage.HOME
                        PolicyAlarmScheduler.scheduleNext(context)
                        PolicyAlarmScheduler.broadcastRecheck(context)
                        refreshVersion++
                    }
                }
            },
            onEndBreak = {
                scope.launch {
                    val ended = withContext(Dispatchers.IO) { studyTimerController.endBreak() }
                    if (ended != null) {
                        studySession = null
                        com.jp.freedom.enforcement.StudySessionNotifier.dismiss(context)
                        PolicyAlarmScheduler.scheduleNext(context)
                        PolicyAlarmScheduler.broadcastRecheck(context)
                        page = AppPage.HOME
                        refreshVersion++
                    }
                }
            },
        )

        AppPage.DAILY_REVIEW -> DailyReviewScreen(allSessions = studySessions,
            review = com.jp.freedom.domain.StudyTimerPolicy.dailyReview(
                dailyReviewDate, java.time.ZoneId.systemDefault(), focusSettings.studyHoursTargetMinutes,
                studySessions,
                focusAreas = focusAreas,
            ),
            onBack = { page = AppPage.HOME },
            onResolveImportConflict = { phoneCopyId, keepPhoneVersion ->
                val serverId = phoneCopyId.removeSuffix("-phone-copy")
                scope.launch {
                    withContext(Dispatchers.IO) {
                        repository.deleteStudyHistoryEntry(if (keepPhoneVersion) serverId else phoneCopyId)
                    }
                    refreshVersion++
                }
            },
        )

        AppPage.BLOCKED -> BlockedScreen(
            reason = initialBlockedReason,
            onOpenPlanner = { page = AppPage.HOME },
            onOpenSettings = { page = AppPage.SETTINGS },
            onBackToBlockedApp = {
                context.startActivity(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                (context as? Activity)?.finish()
            },
        )
    }

    if (missingProtections.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { missingProtections = emptyList() },
            title = { Text("Enable phone protections") },
            text = { Text("Turn on all protections before starting your timer:\n\n" + missingProtections.joinToString("\n") + "\n\nReturn to your timer and confirm again when everything is enabled.") },
            confirmButton = {
                Button(onClick = {
                    missingProtections = emptyList()
                    page = AppPage.SETTINGS
                }) { Text("Open Settings") }
            },
            dismissButton = {
                TextButton(onClick = { missingProtections = emptyList() }) { Text("Not yet") }
            },
        )
    }

    syncState.fieldConflicts.firstOrNull()?.let { conflict ->
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Choose which value to keep") },
            text = { Text("${conflict.path}\n\nPhone: ${conflict.localValue}\nSynced: ${conflict.remoteValue}") },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { repository.resolveFieldConflict(conflict.path, keepRemoteValue = false) }
                        refreshVersion++
                    }
                }) { Text("Keep phone value") }
            },
            dismissButton = {
                TextButton(onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) { repository.resolveFieldConflict(conflict.path, keepRemoteValue = true) }
                        refreshVersion++
                    }
                }) { Text("Keep synced value") }
            },
        )
    }
    }
}

private data class PlannerSnapshot(
    val settings: FocusSettings,
    val desktopBlockedDomains: List<String>,
    val syncState: PendingSyncState,
    val policyBlocked: Boolean,
    val studySession: StudyTimerSession?,
    val pendingReview: StudyTimerSession?,
    val studySessions: List<StudyTimerSession>,
    val focusAreas: List<FocusArea>,
)

private fun phoneProtections(context: Context) = PhoneProtections(
    appBlocking = isAccessibilityServiceEnabled(context),
    websiteProtection = SiteFilterVpnService.isRunning() && android.net.VpnService.prepare(context) == null,
    timerReliability = canScheduleExactAlarms(context),
    notifications = (Build.VERSION.SDK_INT < 33 ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) &&
        (context.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager).areNotificationsEnabled(),
)

private fun isAccessibilityServiceEnabled(context: Context): Boolean {
    return FocusAccessibilityService.isEnabled(context)
}

private fun canScheduleExactAlarms(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
    return (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()
}

private fun openAccessibilitySettings(context: Context) {
    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
}

private fun openExactAlarmSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Intent(
            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
            Uri.parse("package:${context.packageName}"),
        )
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
    }
    context.startActivity(intent)
}
