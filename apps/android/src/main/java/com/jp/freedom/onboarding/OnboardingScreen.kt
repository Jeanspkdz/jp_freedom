package com.jp.freedom.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.jp.freedom.data.FocusRepository
import com.jp.freedom.domain.FocusArea
import com.jp.freedom.domain.MAX_STUDY_HOURS_TARGET_MINUTES
import com.jp.freedom.domain.FocusAreaPolicy
import com.jp.freedom.enforcement.DailyReviewReminder
import com.jp.freedom.ui.TimeWheelPickerDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalTime
import java.util.UUID

/** The repository remains the source of truth; only unsubmitted text and navigation are local. */
@Composable
fun OnboardingScreen(repository: FocusRepository, notificationsAllowed: Boolean, onRequestNotifications: () -> Unit, onComplete: (Boolean) -> Unit) {
    val context = LocalContext.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    var step by rememberSaveable { mutableIntStateOf(0) }
    var minutes by rememberSaveable { mutableIntStateOf(repository.settings().studyHoursTargetMinutes) }
    var areas by rememberSaveable(stateSaver = androidx.compose.runtime.saveable.listSaver(
        save = { value: List<FocusArea> -> value.flatMap { listOf(it.id, it.name) } },
        restore = { value -> value.chunked(2).map { FocusArea(it[0], it[1]) } },
    )) { mutableStateOf(repository.focusAreas()) }
    var timeMinute by rememberSaveable { mutableIntStateOf(DailyReviewReminder.time(context).toSecondOfDay() / 60) }
    val time = LocalTime.of(timeMinute / 60, timeMinute % 60)
    var name by rememberSaveable { mutableStateOf("") }
    var picker by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var failure by remember { mutableStateOf<String?>(null) }
    var destination by remember { mutableStateOf<Boolean?>(null) }
    val reduced = com.jp.freedom.ui.rememberReducedMotion()
    val colors = MaterialTheme.colorScheme
    val formattedTime = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Calendar.getInstance().apply { set(java.util.Calendar.HOUR_OF_DAY, time.hour); set(java.util.Calendar.MINUTE, time.minute) }.time)
    BackHandler(step > 0 && !saving) { step-- }
    LaunchedEffect(destination) {
        val session = destination ?: return@LaunchedEffect
        saving = true
        try {
            if (!reduced && session) delay(600)
            withContext(Dispatchers.IO) {
                repository.saveSettings(repository.settings().copy(studyHoursTargetMinutes = minutes))
                repository.saveFocusAreas(areas)
                DailyReviewReminder.saveTime(context, time)
                repository.completeOnboarding()
            }
            onComplete(session)
        } catch (_: Exception) {
            failure = "Couldn't save your space. Please try again."
            destination = null
            saving = false
        }
    }
    fun addArea() {
        val clean = name.trim()
        if (areas.size < FocusAreaPolicy.MAX_AREAS && clean.isNotEmpty() && areas.none { it.name.equals(clean, true) }) {
            areas = FocusAreaPolicy.prepare(areas + FocusArea(UUID.randomUUID().toString(), clean))
            name = ""
            if (areas.size == FocusAreaPolicy.MAX_AREAS) { keyboard?.hide(); focusManager.clearFocus() }
        }
    }
    Surface(color = colors.background, modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(Modifier.safeDrawingPadding().imePadding()) {
            val sceneHeight = if (maxHeight < 700.dp) 200.dp else 240.dp
            Column(Modifier.widthIn(max = 520.dp).fillMaxSize().align(Alignment.TopCenter).padding(horizontal = 24.dp)) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(top = 14.dp, bottom = 20.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(25.dp)) {
                        drawCircle(colors.secondary, size.minDimension * .36f, style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                        rotate(-35f) { drawOval(colors.primary, Offset(0f, size.height * .34f), Size(size.width, size.height * .3f), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx())) }
                    }
                    Text("tally.", Modifier.padding(start = 6.dp), fontWeight = FontWeight.ExtraBold, fontSize = 24.sp)
                    Spacer(Modifier.weight(1f))
                    Text("0${step + 1} / 05", color = colors.onSurfaceVariant, style = MaterialTheme.typography.labelSmall, letterSpacing = 2.sp)
                }
                Row(Modifier.padding(top = 18.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(5) { index ->
                        val tint by androidx.compose.animation.animateColorAsState(if (index <= step) colors.secondary else colors.outlineVariant, label = "progress")
                        Surface(Modifier.weight(1f).height(3.dp), color = tint, shape = RoundedCornerShape(3.dp)) {}
                    }
                }
                Box {
                    CosmicScene(step, minutes, areas, time, formattedTime, saving, reduced, Modifier.fillMaxWidth().height(sceneHeight))
                    if (step > 0) IconButton(onClick = { step-- }, enabled = !saving, modifier = Modifier.align(Alignment.TopEnd).padding(top = 10.dp).background(colors.surface.copy(alpha = .65f), androidx.compose.foundation.shape.CircleShape).border(1.dp, colors.outlineVariant, androidx.compose.foundation.shape.CircleShape)) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Previous step", tint = colors.onSurfaceVariant) }
                }
                Crossfade(step, animationSpec = tween(if (reduced) 0 else 300), label = "onboarding content") { page ->
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        val labels = listOf("WELCOME TO TALLY", "DAILY TARGET", "FOCUS AREAS", "DAILY RHYTHM", "YOU'RE ALL SET")
                        Text(labels[page], color = colors.secondary, style = MaterialTheme.typography.labelSmall, letterSpacing = 2.5.sp)
                        val titles = listOf("Make space" to "for focus.", "Set your" to "daily goal.", "What matters" to "to you?", "Find your" to "moment.", "Ready when" to "you are.")
                        Column {
                            Text(titles[page].first, fontSize = 34.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
                            Text(androidx.compose.ui.text.buildAnnotatedString {
                                if (page == 0) {
                                    append("for ")
                                    pushStyle(androidx.compose.ui.text.SpanStyle(color = colors.secondary))
                                    append("focus.")
                                    pop()
                                } else {
                                    pushStyle(androidx.compose.ui.text.SpanStyle(color = colors.secondary))
                                    append(titles[page].second)
                                    pop()
                                }
                            }, fontSize = 34.sp, lineHeight = 37.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1).sp)
                        }
                        Text(listOf("A calmer way to study, protect your attention and understand where your time goes.", "How much time would you like to dedicate to focused work each day?", "Create up to two categories to organize your sessions and track your time.", "Choose a time to review your day and reflect on how you spent your time.", "Your space is ready. Make your first moment of focus count.")[page], color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                        when (page) {
                            0 -> SpaceCard {
                                Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Outlined.FilterCenterFocus, null, tint = colors.secondary); Text("Stay focused on what matters.", Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium) }
                                HorizontalDivider(color = colors.outlineVariant)
                                Row(verticalAlignment = Alignment.CenterVertically) { Icon(Icons.Outlined.BarChart, null, tint = colors.secondary); Text("See your progress over time.", Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyMedium) }
                            }
                            1 -> {
                                SpaceCard {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(onClick = { minutes -= 30 }, enabled = minutes > 30) { Icon(Icons.Outlined.Remove, "Decrease daily target") }
                                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Text(formatDuration(minutes), fontSize = 32.sp, fontWeight = FontWeight.Bold) }
                                        IconButton(onClick = { minutes += 30 }, enabled = minutes < MAX_STUDY_HOURS_TARGET_MINUTES) { Icon(Icons.Outlined.Add, "Increase daily target") }
                                    }
                                    Slider(value = minutes.toFloat(), onValueChange = { minutes = (kotlin.math.round(it / 30f).toInt() * 30).coerceIn(30, MAX_STUDY_HOURS_TARGET_MINUTES) }, valueRange = 30f..MAX_STUDY_HOURS_TARGET_MINUTES.toFloat(), steps = 46)
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Caption("30 min"); Caption("24 hours") }
                                }
                                Caption("You can change this anytime in Settings.")
                            }
                            2 -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(name, { name = it.take(40) }, Modifier.weight(1f), placeholder = { Text("e.g. English") }, singleLine = true, enabled = areas.size < 2, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { addArea() }), shape = RoundedCornerShape(14.dp))
                                    FilledTonalIconButton(onClick = { addArea() }, enabled = areas.size < 2 && name.isNotBlank() && areas.none { it.name.equals(name.trim(), true) }, modifier = Modifier.size(48.dp)) { Icon(Icons.Outlined.Add, "Add focus area") }
                                }
                                areas.forEach { area ->
                                    Surface(color = colors.surface, border = BorderStroke(1.dp, colors.outlineVariant), shape = RoundedCornerShape(14.dp)) {
                                        Row(Modifier.fillMaxWidth().padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                            val tone = if (area.id == areas.first().id) colors.secondary else colors.primary
                                            Canvas(Modifier.size(10.dp)) { drawCircle(tone) }
                                            Text(area.name, Modifier.weight(1f).padding(horizontal = 10.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            IconButton(onClick = { areas = areas - area }) { Icon(Icons.Outlined.Close, "Remove ${area.name}") }
                                        }
                                    }
                                }
                                if (name.isNotBlank() && areas.any { it.name.equals(name.trim(), true) }) Text("This focus area already exists.", color = colors.error, style = MaterialTheme.typography.bodySmall)
                                Caption("${areas.size} of 2 categories added")
                            }
                            3 -> {
                                Surface(onClick = { picker = true }, color = colors.surface, border = BorderStroke(1.dp, colors.outlineVariant), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Caption("DAILY REVIEW REMINDER")
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) { Text(formattedTime, fontSize = 32.sp); Icon(Icons.Outlined.Schedule, "Choose reminder time") }
                                    }
                                }
                                Caption("A gentle reminder, once a day.")
                                if (!notificationsAllowed) {
                                    Caption("Allow notifications to receive your daily review reminder.")
                                    TextButton(onClick = onRequestNotifications) { Text("Allow notifications") }
                                }
                            }
                            4 -> SpaceCard {
                                SummaryRow("Daily target", formatDuration(minutes))
                                HorizontalDivider(color = colors.outlineVariant)
                                SummaryRow("Focus areas", areas.joinToString(" · ") { it.name }.ifEmpty { "No areas yet" })
                                HorizontalDivider(color = colors.outlineVariant)
                                SummaryRow("Daily review", formattedTime)
                            }
                        }
                    }
                }
                }
                Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp)) {
                failure?.let { Text(it, color = colors.error) }
                Button(onClick = { if (step < 4) step++ else destination = true }, enabled = !saving, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(if (saving) "Preparing your space…" else if (step == 0) "Get started" else if (step == 4) "Start first session" else "Continue", fontWeight = FontWeight.SemiBold)
                    if (!saving) Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.padding(start = 12.dp).size(16.dp))
                }
                if (step == 0) Box(Modifier.fillMaxWidth().padding(top = 14.dp), contentAlignment = Alignment.Center) { Caption("Five simple steps · About a minute") }
                if (step == 4) TextButton(onClick = { destination = false }, enabled = !saving, modifier = Modifier.fillMaxWidth()) { Text("Go to home", color = colors.onSurfaceVariant) }
            }
                }
        }
    }
    if (picker) TimeWheelPickerDialog("Daily review reminder", time, { picker = false }, { timeMinute = it.toSecondOfDay() / 60; picker = false })
}

internal fun formatDuration(minutes: Int): String = when { minutes < 60 -> "${minutes}m"; minutes % 60 == 0 -> "${minutes / 60}h"; else -> "${minutes / 60}h ${minutes % 60}m" }
@Composable private fun Caption(text: String) { Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
@Composable private fun SpaceCard(content: @Composable ColumnScope.() -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content) }
}
@Composable private fun SummaryRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) { Caption(label); Text(value, Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold) }
}
