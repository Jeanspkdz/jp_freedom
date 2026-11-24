package com.jp.freedom.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

private val onboardingPhases = listOf("Welcome", "Daily target", "Focus areas", "Daily rhythm", "First action")

@Composable
@OptIn(ExperimentalMaterial3Api::class)
fun OnboardingScreen(
    step: Int,
    targetMinutes: Int,
    focusAreas: List<String>,
    focusAreaDraft: String,
    wakingStart: String,
    wakingEnd: String,
    restDay: DayOfWeek,
    reminderTime: String,
    onTargetChange: (Int) -> Unit,
    onFocusAreaDraftChange: (String) -> Unit,
    onAddFocusArea: () -> Unit,
    onWakingStartChange: (String) -> Unit,
    onWakingEndChange: (String) -> Unit,
    onRestDayChange: (DayOfWeek) -> Unit,
    onReminderTimeChange: (String) -> Unit,
    onBack: () -> Unit,
    onContinue: () -> Unit,
    onCreateBlock: () -> Unit,
    onStartTimer: () -> Unit,
    onSkip: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val phase = step.coerceIn(0, 4)
    var wakingStartDraft by rememberSaveable(wakingStart) { mutableStateOf(wakingStart) }
    var wakingEndDraft by rememberSaveable(wakingEnd) { mutableStateOf(wakingEnd) }
    var reminderDraft by rememberSaveable(reminderTime) { mutableStateOf(reminderTime) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Tally", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background),
                actions = { TextButton(onClick = onSkip) { Text("Skip setup") } },
            )
        },
        containerColor = colors.background,
    ) { insets ->
        Column(
            modifier = Modifier.fillMaxSize().padding(insets).verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text("${phase + 1} of 5  ·  ${onboardingPhases[phase]}", style = MaterialTheme.typography.labelLarge, color = colors.primary, fontWeight = FontWeight.Bold)
            LinearProgressIndicator(progress = { (phase + 1) / 5f }, modifier = Modifier.fillMaxWidth().height(5.dp))
            AnimatedContent(
                targetState = phase,
                transitionSpec = {
                    if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
                        (fadeIn() + slideInHorizontally { it / 12 }) togetherWith (fadeOut() + slideOutHorizontally { -it / 12 })
                    } else EnterTransition.None togetherWith ExitTransition.None
                },
                label = "onboarding phase",
            ) { visiblePhase ->
                Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                    when (visiblePhase) {
                        0 -> {
                            RitmyMascot(modifier = Modifier.align(Alignment.CenterHorizontally), size = 180.dp)
                            Text("Make room for\nwhat matters.", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                            Text("Make a plan, protect your focus, and see the study time you build—one day at a time.", style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                            Text("Choose your goal. Name your focus. Start small.", style = MaterialTheme.typography.bodyMedium, color = colors.secondary)
                        }
                        1 -> {
                            Text("A goal that fits your day", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                            Text("Choose a daily study goal that fits the life you already have.", style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceVariant)) {
                                Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                                    Text("DAILY STUDY-HOURS TARGET", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = colors.onSurfaceVariant)
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        IconButton(onClick = { onTargetChange(targetMinutes - 30) }, enabled = targetMinutes > 30) { Icon(Icons.Outlined.Remove, contentDescription = "Decrease target") }
                                        Text(targetMinutes.targetLabel(), modifier = Modifier.weight(1f), style = MaterialTheme.typography.displaySmall, fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold, color = colors.primary, textAlign = TextAlign.Center)
                                        IconButton(onClick = { onTargetChange(targetMinutes + 30) }, enabled = targetMinutes < 720) { Icon(Icons.Outlined.Add, contentDescription = "Increase target") }
                                    }
                                    Text("From 30 minutes to 12 hours. Change it in Settings whenever your routine shifts.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                                }
                            }
                        }
                        2 -> {
                            Text("What are you working toward?", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                            Text("What do you want your focus to make room for? Add a few areas and see them appear in your review.", style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = focusAreaDraft, onValueChange = onFocusAreaDraftChange, modifier = Modifier.weight(1f), singleLine = true, label = { Text("Focus area") }, placeholder = { Text("e.g. Biology") })
                                IconButton(onClick = onAddFocusArea, enabled = focusAreaDraft.isNotBlank() && focusAreas.size < 2) { Icon(Icons.Outlined.Add, contentDescription = "Add focus area") }
                            }
                            if (focusAreas.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                focusAreas.forEach { area -> FilterChip(selected = true, onClick = {}, label = { Text(area) }) }
                            }
                            ReviewPreviewCard(focusAreas)
                        }
                        3 -> {
                            Text("A moment to look back.", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                            Text("Set a rhythm that respects your day. You can adjust any of this in Settings later.", style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceVariant)) {
                                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    OutlinedTextField(reminderDraft, { reminderDraft = it.filter { c -> c.isDigit() || c == ':' }.take(5); onReminderTimeChange(reminderDraft) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Daily review reminder (HH:mm)") }, supportingText = { Text("A gentle nudge to look back on your day.") })
                                }
                            }
                        }
                        else -> {
                            RitmyMascot(modifier = Modifier.align(Alignment.CenterHorizontally), size = 140.dp)
                            Text("Ready when you are.", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                            Text("Your routine is ready. Take one small step now, then keep shaping the plan as you go.", style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                            PreviewCard(targetMinutes, focusAreas)
                            ReviewPreviewCard(focusAreas)
                            Button(onClick = onCreateBlock, modifier = Modifier.fillMaxWidth().height(58.dp)) { Text("Go to home") }
                            OutlinedButton(onClick = onStartTimer, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Start my first timer") }
                        }
                    }
                    if (phase < 4) Button(onClick = onContinue, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text(if (phase == 3) "See my first step" else "Continue") }
                }
            }
            if (phase > 0) TextButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("Back") }
        }
    }
}

@Composable
private fun ReviewPreviewCard(focusAreas: List<String>) {
    val colors = MaterialTheme.colorScheme
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = colors.surface)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("YOUR REVIEW", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, fontWeight = FontWeight.Bold)
            Text("Today, in focus", style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold)
            Text("Study time by focus area", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            if (focusAreas.isEmpty()) Text("Your focus areas will show here as you build study time.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            else focusAreas.forEachIndexed { index, area ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(10.dp).padding(1.dp), contentAlignment = Alignment.Center) { Canvas(Modifier.fillMaxSize()) { drawCircle(if (index % 2 == 0) colors.primary else colors.tertiary) } }
                    Text(area, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Text("—", color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun OnboardingArtwork() {
    val colors = MaterialTheme.colorScheme
    Card(modifier = Modifier.fillMaxWidth().height(184.dp), shape = RoundedCornerShape(30.dp), colors = CardDefaults.cardColors(containerColor = colors.surfaceVariant)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(colors.primary.copy(alpha = 0.16f), radius = size.minDimension * 0.42f, center = androidx.compose.ui.geometry.Offset(size.width * 0.72f, size.height * 0.62f))
                drawCircle(colors.tertiary.copy(alpha = 0.24f), radius = size.minDimension * 0.23f, center = androidx.compose.ui.geometry.Offset(size.width * 0.7f, size.height * 0.6f))
            }
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                    Text("A plan you can follow", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Small blocks. Clear progress.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                Box(contentAlignment = Alignment.Center) {
                    Canvas(Modifier.size(88.dp)) {
                        drawCircle(colors.outlineVariant, radius = size.minDimension / 2, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 5.dp.toPx()))
                        drawArc(colors.primary, -90f, 245f, false, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                    }
                    androidx.compose.material3.Surface(color = colors.tertiary, shape = CircleShape, modifier = Modifier.size(14.dp)) {}
                }
            }
        }
    }
}

@Composable
private fun PreviewCard(targetMinutes: Int, focusAreas: List<String>) {
    val colors = MaterialTheme.colorScheme
    Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = colors.surface)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("YOUR DAY, IN FOCUS", style = MaterialTheme.typography.labelMedium, color = colors.onSurfaceVariant, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("1.5 h", style = MaterialTheme.typography.headlineMedium, fontFamily = FontFamily.Default, fontWeight = FontWeight.Bold)
                Text("of ${targetMinutes.targetLabel()}", modifier = Modifier.padding(bottom = 3.dp), style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
            }
            LinearProgressIndicator(progress = { (90f / targetMinutes.coerceAtLeast(1)).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(6.dp), color = colors.primary, trackColor = colors.surfaceVariant)
            Text(if (focusAreas.isEmpty()) "A clear view of your plan and the time you put in." else "Focus areas: ${focusAreas.joinToString(" · ")}", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

private fun Int.targetLabel(): String {
    if (this == 30) return "30 minutes a day"
    val hours = this / 60
    val minutes = this % 60
    val amount = when { minutes == 0 -> hours.toString(); hours == 0 -> "0.5"; else -> "$hours.5" }
    return "$amount ${if (amount == "1" || amount == "0.5") "hour" else "hours"} a day"
}
