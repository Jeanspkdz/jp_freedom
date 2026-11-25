package com.jp.freedom.preferences

import androidx.compose.foundation.layout.*
import androidx.compose.animation.core.*
import androidx.compose.ui.graphics.graphicsLayer
import com.jp.freedom.ui.rememberReducedMotion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jp.freedom.data.SyncStatus
import com.jp.freedom.domain.StudyTimerSession
import com.jp.freedom.sync.*
import kotlinx.coroutines.launch

internal fun syncLabel(status: SyncStatus): String = when(status) {
    SyncStatus.NOT_CONFIGURED -> "Not connected"
    SyncStatus.PENDING -> "Pending"
    SyncStatus.SYNCING -> "Synchronizing"
    SyncStatus.UP_TO_DATE -> "Up to date"
    SyncStatus.CONFLICT_RESOLVED -> "Conflict resolved"
    SyncStatus.ERROR -> "Needs attention"
}

@Composable
internal fun SyncPreferences(configuration: SyncConfiguration,status: SyncStatus,revision: Long,message: String?,onConfigure: (String,String)->Unit,onSync: ()->Unit,onLoad: suspend ()->List<StudyReviewConflict>,onResolve: (Boolean)->Unit,onInspected: ((StudyReviewConflict,Boolean)->Unit)?) {
    var endpoint by rememberSaveable(configuration.endpoint) { mutableStateOf(configuration.endpoint) }
    // Credentials deliberately never enter saved instance state.
    var key by remember { mutableStateOf("") }
    var reveal by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var conflicts by remember { mutableStateOf<List<StudyReviewConflict>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val busy = status == SyncStatus.SYNCING
    PreferenceDetailLayout("Chrome synchronization","One universe, across your devices.",actions = {
            PreferencePrimaryButton("Save connection",!busy) {
                when(val result=SyncEndpoint.validate(endpoint)) {
                    is EndpointValidation.Invalid -> error=result.explanation
                    is EndpointValidation.Valid -> if(key.isBlank()&&!configuration.hasWriteToken) error="Enter your private key." else {
                        onConfigure(result.endpoint,key.trim());key="";reveal=false
                    }
                }
            }
            PreferencePrimaryButton("Sync now",!busy&&configuration.hasWriteToken,onSync)
    }) {
    SettingsGroup {
        Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            PreferenceStatus(syncLabel(status),if(status==SyncStatus.UP_TO_DATE) PrefMint else PrefGold)
            if(busy) {
                val reduced = rememberReducedMotion()
                val rotation = if(reduced) 0f else {
                    val transition = rememberInfiniteTransition(label="Synchronization")
                    transition.animateFloat(0f,360f,infiniteRepeatable(tween(1800,easing=LinearEasing)),label="Sync rotation").value
                }
                Icon(Icons.Outlined.Sync,null,Modifier.size(22.dp).graphicsLayer {rotationZ=rotation},tint=PrefGold)
            }
            if(revision>=0) PreferenceCaption("Shared revision: $revision")
            if(!message.isNullOrBlank()) PreferenceCaption(message)
            CosmicTextInput(endpoint,{endpoint=it;error=null},"API address")
            CosmicTextInput(key,{key=it;error=null},if(configuration.hasWriteToken) "Private key (saved securely)" else "Private key",password=true,showPassword=reveal,trailingIcon={
                IconButton(onClick={reveal=!reveal}) { Icon(if(reveal) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,if(reveal) "Hide private key" else "Show private key",tint=PrefLavender) }
            })
            PreferenceCaption("Your private key is encrypted using Android Keystore. Leave it blank to keep the saved key.")
            error?.let { Text(it,color=PrefRose) }

        }
    }
    if(status==SyncStatus.ERROR || conflicts.isNotEmpty()) {
        SettingsGroup {
            Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Text("Review conflicts",color=PrefWhite)
                PreferenceCaption("Inspect both versions before choosing which review to keep.")
                OutlinedButton(enabled=!busy&&!loading,onClick={scope.launch {
                    loading=true
                    try { conflicts=onLoad();error=null } catch(cancelled: kotlinx.coroutines.CancellationException) { throw cancelled } catch(_: Exception) {error="Could not load both versions. Check your connection and try again."} finally {loading=false}
                }}) {Text(if(loading) "Loading reviews" else "Check conflicts",color=PrefLavender)}
                if(conflicts.isNotEmpty()) PreferenceCaption("${conflicts.size} conflicting reviews")
                conflicts.forEach { conflict ->
                    ReviewVersion("This phone",conflict.phone)
                    ReviewVersion("Synced version",conflict.synced)
                    PreferencePrimaryButton("Keep phone version",!busy) { if(onInspected!=null) onInspected(conflict,true) else onResolve(true);conflicts=emptyList() }
                    OutlinedButton(enabled=!busy,onClick={if(onInspected!=null) onInspected(conflict,false) else onResolve(false);conflicts=emptyList()}) {Text("Keep synced version",color=PrefLavender)}
                    PreferenceDivider()
                }
            }
        }
    }
    }
}

@Composable
private fun ReviewVersion(label: String,session: StudyTimerSession) {
    Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
        Text(label,color=PrefGold)
        Text(session.taskName,color=PrefWhite)
        PreferenceCaption("Started: ${session.startedAt}\nStudied: ${session.actualMillis/60000} min / ${session.durationMillis/60000} min\nOutcome: ${session.outcome ?: "Unspecified"}")
        if(session.note.isNotBlank()) PreferenceCaption("Reflection: ${session.note}")
        if(session.remaining.isNotBlank()) PreferenceCaption("Remaining: ${session.remaining}")
    }
}
