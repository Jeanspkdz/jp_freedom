package com.jp.freedom.preferences

import android.text.format.DateFormat
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jp.freedom.domain.*
import com.jp.freedom.ui.TimeWheelPickerDialog
import java.time.LocalTime
import java.util.Calendar
import kotlin.math.roundToInt

internal fun durationLabel(minutes: Int): String = when { minutes<60 -> "$minutes min"; minutes%60==0 -> "${minutes/60}h"; else -> "${minutes/60}h ${minutes%60}m" }

@Composable
internal fun preferredTime(value: String): String {
    val context = LocalContext.current
    val time = runCatching { LocalTime.parse(value) }.getOrDefault(LocalTime.of(21,0))
    return DateFormat.getTimeFormat(context).format(Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY,time.hour);set(Calendar.MINUTE,time.minute) }.time)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DurationPreference(initial: Int,min: Int,max: Int,step: Int,presets: List<Int>,rest: Boolean,onSave: (Int) -> Unit) {
    var selected by rememberSaveable(initial) { mutableIntStateOf(initial.coerceIn(min,max)) }
    PreferenceDetailLayout(
        if (rest) "Break duration" else "Daily goal",
        if (rest) "Give your attention a little breathing room." else "A little commitment, one orbit at a time.",
        actions = { PreferencePrimaryButton("Save changes") { onSave(selected) } },
    ) {
    SettingsGroup {
        Column(Modifier.padding(20.dp),verticalArrangement = Arrangement.spacedBy(18.dp),horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(if (rest) Icons.Outlined.Coffee else Icons.Outlined.TrackChanges,null,Modifier.padding(top = 7.dp).size(26.dp),tint = PrefGold)
            Text(if (rest) selected.toString() else durationLabel(selected),color = PrefWhite,fontSize = 44.sp,lineHeight = 53.sp,fontWeight = FontWeight.Medium,style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"))
            if (rest) Text("MINUTES OF REST",color = PrefText,fontSize = 10.sp,letterSpacing = 2.sp)
            Slider(value = selected.toFloat(),onValueChange = { selected = ((it/step).roundToInt()*step).coerceIn(min,max) },valueRange = min.toFloat()..max.toFloat(),steps = (max-min)/step-1,
                colors = SliderDefaults.colors(thumbColor = PrefGold,activeTrackColor = PrefGold,inactiveTrackColor = PrefLavender.copy(alpha = .16f)),
                thumb = { Canvas(Modifier.size(20.dp)) { drawCircle(Brush.radialGradient(listOf(PrefGold.copy(alpha = .3f),Color.Transparent)),size.minDimension/2);drawCircle(PrefGold,6.dp.toPx()) } },
                track = { Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                    drawLine(PrefLavender.copy(alpha = .16f),Offset(0f,center.y),Offset(size.width,center.y),4.dp.toPx(),StrokeCap.Round)
                    drawLine(PrefGold,Offset(0f,center.y),Offset(size.width*(selected-min).toFloat()/(max-min),center.y),4.dp.toPx(),StrokeCap.Round)
                } })
            Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.SpaceBetween) { PreferenceCaption(if (rest) "$min min" else durationLabel(min)); PreferenceCaption(if (rest) "$max min" else durationLabel(max)) }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        presets.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { minutes ->
                    FilterChip(selected = selected==minutes,onClick = { selected=minutes },label = { Text(if (rest) "$minutes min" else durationLabel(minutes),fontSize = 12.sp) },modifier = Modifier.weight(1f).heightIn(min = 48.dp),shape = RoundedCornerShape(11.dp),
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = PrefGold.copy(alpha = .12f),selectedLabelColor = PrefGold,labelColor = PrefText),
                        border = BorderStroke(.7.dp,if (selected==minutes) PrefGold.copy(alpha = .5f) else PrefLavender.copy(alpha = .14f)))
                }
            }
        }
    }
    PreferenceCaption(if (rest) "Phone restrictions pause during your rest timer after a saved session review." else "Your recorded study time is compared with this daily goal.")
    }
}

@Composable
internal fun FocusAreaPreferences(areas: List<FocusArea>,onChange: (List<FocusArea>) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    fun add() {
        val clean = name.trim()
        if (clean.isNotEmpty() && areas.size<FocusAreaPolicy.MAX_AREAS && areas.none { it.name.equals(clean,true) }) {
            onChange(FocusAreaPolicy.prepare(areas+FocusArea(java.util.UUID.randomUUID().toString(),clean))); name=""
        }
    }
    PreferenceDetailLayout("Focus areas","Give your time a sense of direction.",actions = {
        if (areas.size<2) PreferencePrimaryButton("Add focus area",name.isNotBlank() && areas.none {it.name.equals(name.trim(),true)}) {add()}
    }) {
    PreferenceStatus("${areas.size} of 2 areas",PrefLavender)
    SettingsGroup {
        if (areas.isEmpty()) Column(Modifier.padding(18.dp)) { PreferenceCaption("No focus areas yet. Add your first priority below.") }
        areas.forEachIndexed { index,area ->
            if (index>0) PreferenceDivider()
            Row(Modifier.fillMaxWidth().padding(start = 15.dp,end = 4.dp,top = 10.dp,bottom = 10.dp),verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                PreferenceIcon(Icons.Outlined.AutoAwesome,if (index==0) PrefLavender else PrefGold)
                Text(area.name,Modifier.weight(1f),color = PrefWhite,style = MaterialTheme.typography.bodyLarge)
                IconButton(onClick = { onChange(areas-area) }) { Icon(Icons.Outlined.DeleteOutline,"Remove ${area.name}",Modifier.size(19.dp),tint = PrefRose) }
            }
        }
    }
    if (areas.size<2) {
        CosmicTextInput(name,{name=it.take(40)},"New focus area",onDone = {add()})
        if (name.isNotBlank() && areas.any { it.name.equals(name.trim(),true) }) Text("This focus area already exists.",color = PrefRose,style = MaterialTheme.typography.bodySmall)
    } else PreferenceCaption("You can keep up to two focus areas. Remove one to make room for another.")
    }
}

@Composable
internal fun ProtectionPreferences(vpn: Boolean,accessibility: Boolean,alarms: Boolean,onVpn: () -> Unit,onAccessibility: () -> Unit,onAlarms: () -> Unit) {
    SettingsGroup {
        PermissionPreference(Icons.Outlined.Shield,"Website protection",vpn,if(vpn) "VPN active" else "VPN permission needed","Filters DNS queries using a local VPN during study sessions. It does not guarantee blocking every HTTPS connection.",if(vpn) "Manage website protection" else "Authorize website protection",onVpn)
        PreferenceDivider()
        PermissionPreference(Icons.Outlined.AccessibilityNew,"App blocking",accessibility,if(accessibility) "Accessibility enabled" else "Permission needed","Android accessibility keeps your allowed apps available and blocks other apps during a session.",if(accessibility) "Manage app blocking" else "Allow app blocking",onAccessibility)
        PreferenceDivider()
        PermissionPreference(Icons.Outlined.Schedule,"Timer reliability",alarms,if(alarms) "Exact alarms available" else "Permission needed","Allow Android to check session completion on time, including when the phone is idle.",if(alarms) "View timer permission" else "Allow exact alarms",onAlarms)
    }
    PreferenceCaption("Permissions are managed by Android. Status updates when you return to Tally.")
}

@Composable
private fun PermissionPreference(icon: ImageVector,title: String,enabled: Boolean,status: String,description: String,action: String,onClick: () -> Unit) {
    Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            PreferenceIcon(icon,if(enabled) PrefMint else PrefLavender)
            Text(title,color = PrefWhite,fontSize = 14.sp,fontWeight = FontWeight.Medium)
        }
        PreferenceStatus(status,if(enabled) PrefMint else PrefGold)
        PreferenceCaption(description)
        OutlinedButton(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
            colors = ButtonDefaults.outlinedButtonColors(containerColor = Color.Transparent,contentColor = PrefGold),
            border = BorderStroke(1.dp,PrefGold.copy(alpha = .65f)),
            shape = RoundedCornerShape(16.dp),
        ) { Text(action) }
    }
}

@Composable
internal fun WebsitePreferences(domains: List<String>,locked: Boolean,onChange: (List<String>) -> Unit) {
    var draft by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    fun add() {
        val domain = DesktopSiteBlocklist.normalize(draft)
        when (DesktopSiteBlocklist.validate(domains+domain)) {
            BlocklistValidation.Valid -> {onChange(domains+domain);draft="";error=null}
            BlocklistValidation.DuplicateDomain -> error="This website is already blocked."
            BlocklistValidation.TooManyDomains -> error="You can block up to 100 websites."
            BlocklistValidation.ActiveBlockLocked -> error="Existing websites stay blocked until this session ends."
            is BlocklistValidation.InvalidDomain -> error="Enter a domain such as example.com."
        }
    }
    PreferenceDetailLayout("Blocked websites","Leave a little more space for what matters.",actions = {
        PreferencePrimaryButton("Add website",draft.isNotBlank()) {add()}
    }) {
    PreferenceStatus("${domains.size} blocked domains",PrefLavender)
    if (locked) SettingsGroup { Text("A study session is active. You can add websites; existing ones stay blocked until it ends.",Modifier.padding(15.dp),color = PrefGold,style = MaterialTheme.typography.bodyMedium) }
    SettingsGroup {
        if (domains.isEmpty()) Column(Modifier.padding(18.dp)) { PreferenceCaption("No blocked websites yet.") }
        domains.forEachIndexed { index,domain ->
            if(index>0) PreferenceDivider()
            Row(Modifier.fillMaxWidth().padding(start = 14.dp,end = 4.dp,top = 8.dp,bottom = 8.dp),verticalAlignment = Alignment.CenterVertically,horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(Icons.Outlined.Language,null,Modifier.size(18.dp),tint = PrefLavender)
                Text(domain,Modifier.weight(1f),color = PrefWhite,fontSize = 13.sp)
                IconButton(onClick = {onChange(domains-domain)},enabled = !locked) { Icon(if(locked) Icons.Outlined.Lock else Icons.Outlined.Close,"Remove $domain",Modifier.size(18.dp),tint = if(locked) PrefMuted else PrefRose) }
            }
        }
    }
    CosmicTextInput(draft,{draft=it;error=null},"Domain",error = error!=null,onDone = {if(draft.isNotBlank()) add()})
    error?.let { Text(it,color = PrefRose,style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
internal fun ReminderPreferences(initial: String,notifications: Boolean,onNotifications: () -> Unit,onSave: (String) -> Unit) {
    var draft by rememberSaveable(initial) { mutableStateOf(initial) }
    var picker by rememberSaveable { mutableStateOf(false) }
    PreferenceDetailLayout("Daily review reminder","A gentle reminder, once a day.",actions = {
        PreferencePrimaryButton("Save reminder") {onSave(draft)}
    }) {
    PreferenceStatus(if(notifications) "Notifications allowed" else "Notification permission needed",if(notifications) PrefMint else PrefGold)
    OutlinedButton(onClick = onNotifications,modifier = Modifier.fillMaxWidth(),shape = RoundedCornerShape(12.dp)) { Text(if(notifications) "Manage notifications" else "Allow notifications",color = if(notifications) PrefLavender else PrefGold) }
    Surface(onClick = {picker=true},color = Color.Transparent,shape = RoundedCornerShape(19.dp),modifier = Modifier.fillMaxWidth()) {
        SettingsGroup {
            Column(Modifier.fillMaxWidth().padding(vertical = 28.dp,horizontal = 16.dp),horizontalAlignment = Alignment.CenterHorizontally,verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(44.dp)) { drawCircle(Brush.radialGradient(listOf(PrefLavender.copy(alpha = .18f),Color.Transparent))) }
                    Icon(Icons.Outlined.NotificationsNone,null,Modifier.size(27.dp),tint = PrefLavender)
                }
                Text("Reminder time",color = PrefText,fontSize = 12.sp)
                Text(preferredTime(draft),color = PrefWhite,fontSize = 40.sp,lineHeight = 49.sp,style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"))
                Text("Change time",color = PrefGold,fontSize = 12.sp)
            }
        }
    }
    PreferenceCaption("Choose a moment to reflect on your day. The reminder uses your phone's local time.")
    }
    if (picker) TimeWheelPickerDialog("Daily review reminder",runCatching {LocalTime.parse(draft)}.getOrDefault(LocalTime.of(21,0)),{picker=false},{draft=it.toString();picker=false})
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HistoryPreferences(count: Int,onClear: () -> Unit) {
    var confirm by rememberSaveable { mutableStateOf(false) }
    PreferenceDetailLayout("Study history","The moments that brought you here.",actions = {
        OutlinedButton(onClick = {confirm=true},enabled = count>0,modifier = Modifier.fillMaxWidth().heightIn(min=54.dp),shape = RoundedCornerShape(13.dp),border = BorderStroke(.7.dp,PrefRose.copy(alpha = if(count>0) .4f else .12f))) { Text("Clear history",color = if(count>0) PrefRose else PrefMuted) }
    }) {
    SettingsGroup {
        Column(Modifier.fillMaxWidth().padding(28.dp),horizontalAlignment = Alignment.CenterHorizontally,verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PreferenceIcon(Icons.Outlined.History)
            Text(count.toString(),color = PrefWhite,fontSize = 53.sp,lineHeight = 62.sp,style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"))
            Text("REVIEWED SESSIONS",color = PrefText,fontSize = 10.sp,letterSpacing = 2.sp)
        }
    }
    SettingsGroup {
        Column(Modifier.padding(18.dp),verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Clear study history",color = PrefRose,fontWeight = FontWeight.Medium)
            PreferenceCaption("Permanently remove your study history. This action cannot be undone.")
        }
    }
    }
    if (confirm) ModalBottomSheet(onDismissRequest = {confirm=false},containerColor = Color(0xFF12192C)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp,vertical = 12.dp),verticalArrangement = Arrangement.spacedBy(15.dp)) {
            Text("Clear study history?",color = PrefWhite,style = MaterialTheme.typography.headlineSmall)
            PreferenceCaption("This removes synced study sessions and reviews from this phone and the shared record. Blocked websites stay unchanged. This action cannot be undone.")
            OutlinedButton(onClick = {confirm=false;onClear()},modifier = Modifier.fillMaxWidth(),colors = ButtonDefaults.outlinedButtonColors(containerColor = PrefRose.copy(alpha = .10f),contentColor = PrefRose),border = BorderStroke(.7.dp,PrefRose.copy(alpha = .5f))) {Text("Clear history permanently")}
            TextButton(onClick = {confirm=false},modifier = Modifier.fillMaxWidth()) {Text("Cancel",color = PrefText)}
        }
    }
}
