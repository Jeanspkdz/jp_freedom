package com.jp.freedom.tasks.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jp.freedom.domain.StudySessionState
import com.jp.freedom.domain.StudyTimerSession
import com.jp.freedom.tasks.domain.Task
import com.jp.freedom.tasks.domain.TaskMutationResult
import com.jp.freedom.tasks.domain.TaskSaveResult
import com.jp.freedom.tasks.domain.TaskStatus
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(
    tasks: List<Task>,
    sessions: List<StudyTimerSession>,
    onBack: () -> Unit,
    onCreateTask: suspend (Task) -> TaskSaveResult,
    onUpdateTask: suspend (Task) -> TaskMutationResult,
) {
    var selectedTaskId by remember { mutableStateOf<String?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingTask by remember { mutableStateOf<Task?>(null) }
    val scope = rememberCoroutineScope()
    val selectedTask = tasks.firstOrNull { it.id == selectedTaskId }
    val activeIds = sessions.asSequence()
        .filter {
            it.state == StudySessionState.ACTIVE ||
                it.state == StudySessionState.PENDING_REVIEW ||
                it.state == StudySessionState.REST_OFFERED ||
                it.state == StudySessionState.BREAKING
        }
        .mapNotNull { it.taskId }
        .toSet()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(selectedTask?.title ?: "Tasks") },
                navigationIcon = {
                    TextButton(onClick = { if (selectedTask != null) selectedTaskId = null else onBack() }) {
                        Text(if (selectedTask != null) "Tasks" else "Back")
                    }
                },
            )
        },
    ) { padding ->
        if (selectedTask != null) {
            TaskDetails(
                task = selectedTask,
                sessions = sessions.filter { it.taskId == selectedTask.id }.sortedByDescending { it.startedAt },
                locked = selectedTask.id in activeIds,
                onRename = { editingTask = selectedTask },
                onToggleComplete = {
                    val status = if (selectedTask.status == TaskStatus.OPEN) TaskStatus.COMPLETED else TaskStatus.OPEN
                    scope.launch { onUpdateTask(selectedTask.copy(status = status)) }
                },
                onToggleArchive = {
                    scope.launch { onUpdateTask(selectedTask.copy(archived = !selectedTask.archived)) }
                },
                modifier = Modifier.fillMaxSize().padding(padding).padding(20.dp),
            )
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { Text(if (tasks.isEmpty()) "No tasks yet" else "Open", style = MaterialTheme.typography.titleLarge) }
                val openTasks = tasks.filter { it.status == TaskStatus.OPEN && !it.archived }
                if (openTasks.isEmpty()) item { Text("No open tasks") }
                items(openTasks, key = { it.id }) { task ->
                    TaskCard(task, sessions, "Open", Modifier.clickable { selectedTaskId = task.id })
                }
                item { Text("Completed", style = MaterialTheme.typography.titleLarge) }
                val completedTasks = tasks.filter { it.status == TaskStatus.COMPLETED && !it.archived }
                if (completedTasks.isEmpty()) item { Text("No completed tasks") }
                items(completedTasks, key = { it.id }) { task ->
                    TaskCard(task, sessions, "Completed", Modifier.clickable { selectedTaskId = task.id })
                }
                item { Text("Archived", style = MaterialTheme.typography.titleLarge) }
                val archivedTasks = tasks.filter { it.archived }
                if (archivedTasks.isEmpty()) item { Text("No archived tasks") }
                items(archivedTasks, key = { it.id }) { task ->
                    TaskCard(task, sessions, "Archived", Modifier.clickable { selectedTaskId = task.id })
                }
                item {
                    Button(onClick = { showCreateDialog = true }, modifier = Modifier.fillMaxWidth()) {
                        Text("Create task")
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        TaskEditorDialog(titleText = "Create task", initial = null, onDismiss = { showCreateDialog = false }) { title, description ->
            scope.launch {
                if (onCreateTask(Task(title = title, description = description)) == TaskSaveResult.Saved) showCreateDialog = false
            }
        }
    }
    editingTask?.let { original ->
        TaskEditorDialog(titleText = "Rename task", initial = original, onDismiss = { editingTask = null }) { title, description ->
            scope.launch {
                if (onUpdateTask(original.copy(title = title, description = description)) == TaskMutationResult.Saved) editingTask = null
            }
        }
    }
}

@Composable
private fun TaskCard(task: Task, sessions: List<StudyTimerSession>, section: String, modifier: Modifier = Modifier) {
    val minutes = sessions.filter { it.taskId == task.id }.sumOf { actualDurationMillis(it) } / 60_000
    Card(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(task.title, style = MaterialTheme.typography.titleMedium)
            if (task.description.isNotBlank()) Text(task.description, maxLines = 2)
            Text("$section · ${formatDuration(Duration.ofMinutes(minutes))}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun TaskDetails(
    task: Task,
    sessions: List<StudyTimerSession>,
    locked: Boolean,
    onRename: () -> Unit,
    onToggleComplete: () -> Unit,
    onToggleArchive: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = sessions.sumOf(::actualDurationMillis)
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { if (task.description.isNotBlank()) Text(task.description, style = MaterialTheme.typography.bodyLarge) }
        item { Text("Total time · ${formatDuration(Duration.ofMillis(total))}", style = MaterialTheme.typography.titleMedium) }
        item { Text("Linked sessions", style = MaterialTheme.typography.titleLarge) }
        if (sessions.isEmpty()) item { Text("No sessions yet") }
        items(sessions, key = { it.id }) { session ->
            val date = session.startedAt.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d, yyyy"))
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(task.title, style = MaterialTheme.typography.titleSmall)
                    Text(date)
                    Text(formatDuration(Duration.ofMillis(actualDurationMillis(session))))
                    if (session.note.isNotBlank()) Text(session.note)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onRename, enabled = !locked) { Text("Rename") }
                TextButton(onClick = onToggleComplete, enabled = !locked) {
                    Text(if (task.status == TaskStatus.OPEN) "Complete task" else "Reopen task")
                }
                TextButton(onClick = onToggleArchive, enabled = !locked) {
                    Text(if (task.archived) "Restore task" else "Archive task")
                }
            }
            if (locked) Text("This task can’t be changed while its session is active, awaiting review, or resting.")
        }
    }
}

@Composable
private fun TaskEditorDialog(
    titleText: String,
    initial: Task?,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
) {
    var title by remember(initial?.id) { mutableStateOf(initial?.title.orEmpty()) }
    var description by remember(initial?.id) { mutableStateOf(initial?.description.orEmpty()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(titleText) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text(if (initial == null) "Title" else "New title") }, singleLine = true)
                OutlinedTextField(description, { description = it }, label = { Text("Description (optional)") }, minLines = 2)
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(title.trim(), description.trim()) }, enabled = title.isNotBlank()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun formatDuration(duration: Duration): String {
    val minutes = duration.toMinutes()
    val hours = minutes / 60
    val remainder = minutes % 60
    return when {
        hours > 0 && remainder > 0 -> "$hours h $remainder min"
        hours > 0 -> "$hours h"
        else -> "$minutes min"
    }
}

private fun actualDurationMillis(session: StudyTimerSession): Long = if (session.state == StudySessionState.ACTIVE) {
    Duration.between(session.startedAt, Instant.now()).toMillis().coerceIn(0, session.durationMillis)
} else {
    session.actualMillis.coerceAtLeast(0)
}
