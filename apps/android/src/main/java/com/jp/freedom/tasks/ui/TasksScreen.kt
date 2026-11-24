package com.jp.freedom.tasks.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
    var selectedFilter by remember { mutableStateOf(TaskListFilter.OPEN) }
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
                title = {
                    Text(
                        selectedTask?.title ?: "Tasks",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                actions = { com.jp.freedom.ui.MockDataBadge() },
                navigationIcon = {
                    if (selectedTask != null) {
                        TextButton(onClick = { selectedTaskId = null }) { Text("Tasks") }
                    } else {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (selectedTask == null) {
                Button(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(min = 56.dp),
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Create task")
                }
            }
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
            val openTasks = tasks.filter { it.status == TaskStatus.OPEN && !it.archived }
            val completedTasks = tasks.filter { it.status == TaskStatus.COMPLETED && !it.archived }
            val archivedTasks = tasks.filter { it.archived }
            val taskGroups = mapOf(
                TaskListFilter.OPEN to openTasks,
                TaskListFilter.COMPLETED to completedTasks,
                TaskListFilter.ARCHIVED to archivedTasks,
            )
            val visibleTasks = taskGroups.getValue(selectedFilter)

            Column(Modifier.fillMaxSize().padding(padding)) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TaskListFilter.entries.forEach { filter ->
                        val count = taskGroups.getValue(filter).size
                        FilterChip(
                            selected = selectedFilter == filter,
                            onClick = { selectedFilter = filter },
                            label = { Text("${filter.label} $count") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                        )
                    }
                }
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 112.dp),
                ) {
                    item {
                        Text(
                            when (selectedFilter) {
                                TaskListFilter.OPEN -> "Up next"
                                TaskListFilter.COMPLETED -> "Completed"
                                TaskListFilter.ARCHIVED -> "Archived"
                            },
                            style = MaterialTheme.typography.titleLarge,
                            modifier = Modifier.padding(bottom = 2.dp),
                        )
                    }
                    if (visibleTasks.isEmpty()) {
                        item {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.large,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Column(
                                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 32.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Icon(Icons.Outlined.Checklist, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(if (selectedFilter == TaskListFilter.OPEN) "No tasks yet" else "Nothing here yet", style = MaterialTheme.typography.titleLarge)
                                    Text(
                                        if (selectedFilter == TaskListFilter.OPEN) "Create a task to get started." else "Tasks in this section will appear here.",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else {
                        items(visibleTasks, key = { it.id }) { task ->
                            TaskListCard(
                                task = task,
                                sessions = sessions,
                                section = selectedFilter.label,
                                locked = task.id in activeIds,
                                onOpen = { selectedTaskId = task.id },
                                onCheckedChange = { checked ->
                                    val status = if (checked) TaskStatus.COMPLETED else TaskStatus.OPEN
                                    scope.launch { onUpdateTask(task.copy(status = status)) }
                                },
                            )
                        }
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

private enum class TaskListFilter(val label: String) {
    OPEN("Open"),
    COMPLETED("Completed"),
    ARCHIVED("Archived"),
}

@Composable
private fun TaskListCard(
    task: Task,
    sessions: List<StudyTimerSession>,
    section: String,
    locked: Boolean,
    onOpen: () -> Unit,
    onCheckedChange: (Boolean) -> Unit,
) {
    val minutes = sessions.filter { it.taskId == task.id }.sumOf { actualDurationMillis(it) } / 60_000
    OutlinedCard(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(task.title, style = MaterialTheme.typography.titleMedium)
                if (task.description.isNotBlank()) {
                    Text(
                        task.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                    )
                }
                Text(
                    "$section · ${formatDuration(Duration.ofMinutes(minutes))}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Checkbox(
                checked = task.status == TaskStatus.COMPLETED,
                onCheckedChange = onCheckedChange,
                enabled = !locked && !task.archived,
            )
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
