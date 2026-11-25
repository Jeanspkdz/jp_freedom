package com.jp.freedom.preferences

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.jp.freedom.BuildConfig
import com.jp.freedom.data.SyncStatus
import com.jp.freedom.domain.*
import com.jp.freedom.sync.*
import com.jp.freedom.ui.rememberReducedMotion

internal enum class PreferencesPage { OVERVIEW, GOAL, BREAK, AREAS, PROTECTION, WEBSITES, REMINDER, HISTORY, SYNC }

@Composable
internal fun CosmicPreferences(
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
    var page by rememberSaveable { mutableStateOf(PreferencesPage.OVERVIEW) }
    val reduced = rememberReducedMotion()
    fun goBack() { if (page == PreferencesPage.OVERVIEW) onBack() else page = PreferencesPage.OVERVIEW }
    BackHandler(enabled = page != PreferencesPage.OVERVIEW) { goBack() }
    PreferencesSpace {
        Column(Modifier.safeDrawingPadding().imePadding().widthIn(max = 580.dp).fillMaxSize().align(Alignment.TopCenter).padding(horizontal = 24.dp)) {
            PreferencesHeader { goBack() }
            AnimatedContent(page, modifier = Modifier.weight(1f), transitionSpec = {
                if (reduced) fadeIn(tween(0)) togetherWith fadeOut(tween(0)) else
                    (fadeIn(tween(270)) + slideInHorizontally(tween(270, easing = LinearOutSlowInEasing)) { it/12 }) togetherWith
                    (fadeOut(tween(180)) + slideOutHorizontally(tween(230)) { -it/16 })
            }, label = "Preferences navigation") { current ->
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    when (current) {
                        PreferencesPage.OVERVIEW -> {
                            PreferencesTitle("Settings","A little alignment makes a world of difference.",overview = true)
                            SettingsSection("Focus & rhythm") {
                                SettingsItem(Icons.Outlined.TrackChanges,"Daily goal","Make room for focused work",durationLabel(settings.studyHoursTargetMinutes)) { page = PreferencesPage.GOAL }
                                PreferenceDivider()
                                SettingsItem(Icons.Outlined.Coffee,"Break duration","A moment to reset","${settings.breakMinutes} min") { page = PreferencesPage.BREAK }
                                PreferenceDivider()
                                SettingsItem(Icons.Outlined.AutoAwesome,"Focus areas","Your personal priorities","${focusAreas.size} of 2") { page = PreferencesPage.AREAS }
                            }
                            Spacer(Modifier.height(9.dp))
                            SettingsSection("Digital protection") {
                                val protected = accessibilityEnabled && siteFilterEnabled && exactAlarmsAllowed
                                SettingsItem(Icons.Outlined.Shield,"Phone protection","Permissions that protect your focus",if (protected) "Ready" else "Setup needed",if (protected) PrefMint else PrefGold) { page = PreferencesPage.PROTECTION }
                                PreferenceDivider()
                                SettingsItem(Icons.Outlined.Apps,"Allowed apps","Choose what stays available","${allowedAppsListCount+1} ${if(allowedAppsListCount==0) "list" else "lists"}") { onOpenAllowedAppsLists() }
                                PreferenceDivider()
                                SettingsItem(Icons.Outlined.Language,"Blocked websites","Keep distractions at a distance","${desktopBlockedDomains.size} sites") { page = PreferencesPage.WEBSITES }
                            }
                            Spacer(Modifier.height(9.dp))
                            SettingsSection("Your activity") {
                                SettingsItem(Icons.Outlined.NotificationsNone,"Daily review reminder","A gentle moment of reflection",preferredTime(dailyReviewReminderTime)) { page = PreferencesPage.REMINDER }
                                PreferenceDivider()
                                SettingsItem(Icons.Outlined.History,"Study history","Every session is part of your journey","$studyHistoryCount sessions") { page = PreferencesPage.HISTORY }
                            }
                            Spacer(Modifier.height(9.dp))
                            SettingsSection("Connected universe") {
                                SettingsItem(Icons.Outlined.Sync,"Chrome synchronization","Keep your devices aligned",syncLabel(syncStatus)) { page = PreferencesPage.SYNC }
                            }
                            if (BuildConfig.TESTING) {
                                Spacer(Modifier.height(9.dp))
                                SettingsSection("Testing") {
                                    SettingsItem(Icons.Outlined.RestartAlt,"Rerun onboarding","Preview the initial setup") { onRerunOnboarding() }
                                }
                            }
                        }
                        PreferencesPage.GOAL -> {
                            PreferencesTitle("Daily goal","A little commitment, one orbit at a time.")
                            DurationPreference(settings.studyHoursTargetMinutes,30,MAX_STUDY_HOURS_TARGET_MINUTES,30,listOf(30,60,120,180,240,360),false) { selected ->
                                onSettingsChange(settings.copy(studyHoursTargetMinutes = selected)); page = PreferencesPage.OVERVIEW
                            }
                        }
                        PreferencesPage.BREAK -> {
                            PreferencesTitle("Break duration","Give your attention a little breathing room.")
                            DurationPreference(settings.breakMinutes,1,60,1,listOf(5,10,15,20,30,60),true) { selected ->
                                onSettingsChange(settings.copy(breakMinutes = selected)); page = PreferencesPage.OVERVIEW
                            }
                        }
                        PreferencesPage.AREAS -> {
                            PreferencesTitle("Focus areas","Give your time a sense of direction.")
                            FocusAreaPreferences(focusAreas,onFocusAreasChange)
                        }
                        PreferencesPage.PROTECTION -> {
                            PreferencesTitle("Phone protection","Your space to focus, protected by Android.")
                            ProtectionPreferences(siteFilterEnabled,accessibilityEnabled,exactAlarmsAllowed,onRequestSiteFilter,onOpenAccessibilitySettings,onRequestExactAlarmAccess)
                        }
                        PreferencesPage.WEBSITES -> {
                            PreferencesTitle("Blocked websites","Leave a little more space for what matters.")
                            WebsitePreferences(desktopBlockedDomains,activeFocusBlock,onDesktopDomainsChange)
                        }
                        PreferencesPage.REMINDER -> {
                            PreferencesTitle("Daily review reminder","A gentle reminder, once a day.")
                            ReminderPreferences(dailyReviewReminderTime,notificationsAllowed,onRequestNotificationPermission) { time ->
                                onDailyReviewReminderTimeChange(time); page = PreferencesPage.OVERVIEW
                            }
                        }
                        PreferencesPage.HISTORY -> {
                            PreferencesTitle("Study history","The moments that brought you here.")
                            HistoryPreferences(studyHistoryCount,onClearStudyHistory)
                        }
                        PreferencesPage.SYNC -> {
                            PreferencesTitle("Chrome synchronization","One universe, across your devices.")
                            SyncPreferences(syncConfiguration,syncStatus,syncRevision,syncMessage,onConfigureSync,onSyncNow,onLoadReviewConflicts,onResolveReviewConflict,onResolveInspectedReview)
                        }
                    }
                }
            }
        }
    }
}
