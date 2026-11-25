package com.jp.freedom.ui

import androidx.compose.runtime.Composable
import com.jp.freedom.domain.FocusSettings
import com.jp.freedom.domain.FocusArea
import com.jp.freedom.data.SyncStatus
import com.jp.freedom.sync.SyncConfiguration

@Composable
fun SettingsScreen(
    onRerunOnboarding: () -> Unit = {},
    settings: FocusSettings,
    desktopBlockedDomains: List<String>,
    activeFocusBlock: Boolean,
    syncConfiguration: SyncConfiguration,
    syncStatus: SyncStatus,
    syncRevision: Long,
    syncMessage: String?,
    accessibilityEnabled: Boolean,
    exactAlarmsAllowed: Boolean,
    siteFilterEnabled: Boolean,
    dailyReviewReminderTime: String,
    studyHistoryCount: Int,
    focusAreas: List<FocusArea>,
    notificationsAllowed: Boolean,
    onDailyReviewReminderTimeChange: (String) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onFocusAreasChange: (List<FocusArea>) -> Unit,
    onClearStudyHistory: () -> Unit,
    onBack: () -> Unit,
    onSettingsChange: (FocusSettings) -> Unit,
    onDesktopDomainsChange: (List<String>) -> Unit,
    onConfigureSync: (String, String) -> Unit,
    onSyncNow: () -> Unit,
    onResolveReviewConflict: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenAllowedAppsLists: () -> Unit,
    onRequestExactAlarmAccess: () -> Unit,
    onRequestSiteFilter: () -> Unit,
    allowedAppsListCount: Int = 0,
    onLoadReviewConflicts: suspend () -> List<com.jp.freedom.sync.StudyReviewConflict> = { emptyList() },
    onResolveInspectedReview: ((com.jp.freedom.sync.StudyReviewConflict, Boolean) -> Unit)? = null,

) {
    com.jp.freedom.preferences.CosmicPreferences(
        onRerunOnboarding = onRerunOnboarding,
        settings = settings,
        desktopBlockedDomains = desktopBlockedDomains,
        activeFocusBlock = activeFocusBlock,
        syncConfiguration = syncConfiguration,
        syncStatus = syncStatus,
        syncRevision = syncRevision,
        syncMessage = syncMessage,
        accessibilityEnabled = accessibilityEnabled,
        exactAlarmsAllowed = exactAlarmsAllowed,
        siteFilterEnabled = siteFilterEnabled,
        dailyReviewReminderTime = dailyReviewReminderTime,
        studyHistoryCount = studyHistoryCount,
        focusAreas = focusAreas,
        notificationsAllowed = notificationsAllowed,
        onDailyReviewReminderTimeChange = onDailyReviewReminderTimeChange,
        onRequestNotificationPermission = onRequestNotificationPermission,
        onFocusAreasChange = onFocusAreasChange,
        onClearStudyHistory = onClearStudyHistory,
        onBack = onBack,
        onSettingsChange = onSettingsChange,
        onDesktopDomainsChange = onDesktopDomainsChange,
        onConfigureSync = onConfigureSync,
        onSyncNow = onSyncNow,
        onResolveReviewConflict = onResolveReviewConflict,
        onOpenAccessibilitySettings = onOpenAccessibilitySettings,
        onOpenAllowedAppsLists = onOpenAllowedAppsLists,
        onRequestExactAlarmAccess = onRequestExactAlarmAccess,
        onRequestSiteFilter = onRequestSiteFilter,
        allowedAppsListCount = allowedAppsListCount,
        onLoadReviewConflicts = onLoadReviewConflicts,
        onResolveInspectedReview = onResolveInspectedReview,
    )
}
