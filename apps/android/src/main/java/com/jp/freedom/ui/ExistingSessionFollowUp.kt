package com.jp.freedom.ui

import com.jp.freedom.mascot.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jp.freedom.domain.AllowedAppsList
import com.jp.freedom.domain.FocusArea
import com.jp.freedom.domain.StudySessionState
import com.jp.freedom.domain.StudyTimerPolicy
import com.jp.freedom.domain.StudyTimerSession
import com.jp.freedom.tasks.domain.Task
import com.jp.freedom.tasks.domain.TaskStatus
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExistingSessionFollowUp(
    session:StudyTimerSession?,pendingReview:StudyTimerSession?,onBack:()->Unit,onResumeSession:()->Unit,
    onReview:(String,Boolean)->Unit,onStartRest:()->Unit,onSkipRest:()->Unit,onEndBreak:()->Unit,clock:()->Instant,focusAreaName:String?=null,
    onReviewTasks: ((String, Set<String>) -> Unit)? = null,
) {
    var note by androidx.compose.runtime.saveable.rememberSaveable(pendingReview?.id) { mutableStateOf(pendingReview?.note.orEmpty()) }
    var completedTaskIds by androidx.compose.runtime.saveable.rememberSaveable(pendingReview?.id) {
        mutableStateOf<Set<String>>(emptySet())
    }
    var clockTick by remember {mutableIntStateOf(0)}
    LaunchedEffect(session?.id,pendingReview?.id) {while(true) {delay(1000);clockTick++}}
    if (pendingReview != null && pendingReview.state != StudySessionState.REST_OFFERED) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)) {
            TallyMascot(Modifier.align(Alignment.CenterHorizontally), size = 132.dp,
                mood = MascotMood.HAPPY, reaction = MascotReaction.CELEBRATE,
                eventKey = "session-complete:${pendingReview.id}")
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Session complete", style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold)
                Text("Review your focus time and choose what to do next.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Surface(
                color = androidx.compose.ui.graphics.Color(0xFF29233F).copy(alpha = .72f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = .45f)),
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
                    ReviewSummaryRow(Icons.Filled.AccessTime, "Duration",
                        formatDuration((pendingReview.actualMillis / 60_000).toInt()))
                    androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.secondary.copy(alpha = .18f))
                    ReviewSummaryRow(Icons.Filled.MenuBook, "Focus area", focusAreaName ?: "No focus area")
                    androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.secondary.copy(alpha = .18f))
                    ReviewSummaryRow(Icons.Filled.CheckCircle, "Task", pendingReview.taskName.ifBlank { "No task selected" })
                }
            }
            pendingReview.sessionTaskSnapshots().forEach { task ->
                val checked = task.taskId in completedTaskIds
                Row(Modifier.fillMaxWidth().clickable {
                    completedTaskIds = if (checked) completedTaskIds - task.taskId else completedTaskIds + task.taskId
                }, verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = checked,
                        onCheckedChange = { value ->
                            completedTaskIds = if (value) completedTaskIds + task.taskId else completedTaskIds - task.taskId
                        },
                        modifier = Modifier.semantics { contentDescription = "Complete ${task.title}" },
                    )
                    Text(if (pendingReview.sessionTaskSnapshots().size == 1) "Mark task complete" else task.title)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Quick reflection", style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.secondary)
                Text("Add an optional note about how this session went.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            OutlinedTextField(note, { note = it }, placeholder = { Text("What went well?",
                fontStyle = androidx.compose.ui.text.font.FontStyle.Italic) },
                modifier = Modifier.fillMaxWidth().height(112.dp)
                    .semantics { contentDescription = "Quick reflection, optional" },
                shape = RoundedCornerShape(18.dp),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    unfocusedContainerColor = androidx.compose.ui.graphics.Color(0xFF29233F).copy(alpha = .6f),
                    focusedContainerColor = androidx.compose.ui.graphics.Color(0xFF29233F).copy(alpha = .6f),
                    unfocusedBorderColor = MaterialTheme.colorScheme.secondary.copy(alpha = .65f)),
                minLines = 2)
            Button(onClick = {
                if (onReviewTasks != null) onReviewTasks(note, completedTaskIds)
                else onReview(note, pendingReview.taskId in completedTaskIds)
            },
                modifier = Modifier.fillMaxWidth().height(56.dp), shape = RoundedCornerShape(28.dp)) {
                Icon(Icons.Filled.CheckCircle, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Save review", style = MaterialTheme.typography.titleMedium)
            }
        }
        }
        return
    }
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(horizontal=24.dp,vertical=16.dp),verticalArrangement=Arrangement.spacedBy(20.dp)) {
        when {
                pendingReview?.state == StudySessionState.REST_OFFERED -> {
                    TallyMascot(Modifier.align(Alignment.CenterHorizontally),size=144.dp,mood=MascotMood.RESTING,
                        reaction=if(completedTaskIds.isNotEmpty()) MascotReaction.CELEBRATE else MascotReaction.ACKNOWLEDGE,eventKey="session-reviewed:${pendingReview.id}")
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Review saved", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("Would you like to take a ${pendingReview.breakDurationMillis / 60_000} minute rest?", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Button(onClick = onStartRest, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Start rest") }
                    OutlinedButton(onClick = onSkipRest, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Skip rest") }
                }
                session?.state == StudySessionState.BREAKING -> {
                    val now = remember(clockTick) { clock() }
                    val remainingTime = StudyTimerPolicy.breakRemaining(session, now)
                    TallyMascot(Modifier.align(Alignment.CenterHorizontally),size=168.dp,
                        mood=if(remainingTime.seconds<=1) MascotMood.RESTING else MascotMood.SLEEPING,
                        reaction=if(remainingTime.seconds<=1) MascotReaction.WAKE else null,
                        eventKey="rest-ending:${session.id}")
                    StatusHero(icon = { Icon(Icons.Filled.PauseCircle, contentDescription = null) }, heading = "Take a break", detail = "Restrictions are paused during your break.")
                    TimerReadout("${remainingTime.toMinutes().toString().padStart(2, '0')}:${(remainingTime.seconds % 60).toString().padStart(2, '0')}", "Break remaining")
                    Button(onClick = onEndBreak, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("End rest") }
                    OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Back to home") }
                }

        }
    }
    }
}

@Composable
private fun ReviewSummaryRow(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Surface(color = MaterialTheme.colorScheme.secondary.copy(alpha = .16f), shape = RoundedCornerShape(12.dp)) {
            Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(22.dp))
            }
        }
        Column {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (label == "Duration") FontWeight.SemiBold else FontWeight.Normal,
                fontStyle = if (value.startsWith("No ")) androidx.compose.ui.text.font.FontStyle.Italic else androidx.compose.ui.text.font.FontStyle.Normal)
        }
    }
}

private fun formatDuration(minutes: Int): String = when {
    minutes < 60 -> "$minutes min"
    minutes % 60 == 0 -> "${minutes / 60} h"
    else -> "${minutes / 60} h ${minutes % 60} min"
}

private fun formatClock(duration: Duration): String =
    "${duration.toHours().toString().padStart(2, '0')}:${(duration.toMinutes() % 60).toString().padStart(2, '0')}"

@Composable
private fun StatusHero(icon: @Composable () -> Unit, heading: String, detail: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(56.dp)) {
            Box(contentAlignment = Alignment.Center) { icon() }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(heading, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun TimerReadout(value: String, caption: String) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
        Column(Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(value, style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, color = MaterialTheme.colorScheme.onSecondaryContainer)
            Text(caption, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}
