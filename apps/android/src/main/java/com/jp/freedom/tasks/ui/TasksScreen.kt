package com.jp.freedom.tasks.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.jp.freedom.domain.*
import com.jp.freedom.tasks.domain.*
import com.jp.freedom.ui.rememberReducedMotion
import kotlinx.coroutines.launch
import java.time.*
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(tasks:List<Task>,sessions:List<StudyTimerSession>,onBack:()->Unit,onCreateTask:suspend(Task)->TaskSaveResult,onUpdateTask:suspend(Task)->TaskMutationResult,focusAreas:List<FocusArea> = emptyList()) {
    var selectedTaskId by rememberSaveable {mutableStateOf<String?>(null)}
    var showCreate by rememberSaveable {mutableStateOf(false)}
    var editingId by rememberSaveable {mutableStateOf<String?>(null)}
    var selectedFilter by rememberSaveable {mutableStateOf(TaskListFilter.OPEN)}
    var mutationBusy by remember {mutableStateOf(false)}
    val selectedTask=tasks.firstOrNull {it.id==selectedTaskId}
    val editingTask=tasks.firstOrNull {it.id==editingId}
    val scope=rememberCoroutineScope()
    val snackbar=remember {SnackbarHostState()}
    val reduced=rememberReducedMotion()
    val activeIds=remember(sessions) {sessions.filter {it.state in setOf(StudySessionState.ACTIVE,StudySessionState.PENDING_REVIEW,StudySessionState.REST_OFFERED,StudySessionState.BREAKING)}.mapNotNull {it.taskId}.toSet()}
    fun update(task:Task) {
        if(mutationBusy) return
        scope.launch {
            mutationBusy=true
            try {
                val result=onUpdateTask(task)
                if(result!=TaskMutationResult.Saved) snackbar.showSnackbar(mutationMessage(result))
            } finally {mutationBusy=false}
        }
    }
    BackHandler {if(selectedTaskId!=null) selectedTaskId=null else onBack()}
    TaskTheme {
        TasksSpace {
            Column(Modifier.fillMaxSize().blur(if(showCreate||editingTask!=null) 3.dp else 0.dp).safeDrawingPadding().widthIn(max=580.dp).align(Alignment.TopCenter).padding(horizontal=24.dp)) {
                TasksHeader(onBack={if(selectedTask!=null) selectedTaskId=null else onBack()},detail=selectedTask!=null)
                if(selectedTask!=null) {
                    TaskDetails(selectedTask,focusAreas.firstOrNull {it.id==selectedTask.focusAreaId}?.name,sessions.filter {it.taskId==selectedTask.id}.sortedByDescending {it.startedAt},selectedTask.id in activeIds||mutationBusy,
                        onRename={editingId=selectedTask.id},onToggleComplete={update(selectedTask.copy(status=if(selectedTask.status==TaskStatus.OPEN) TaskStatus.COMPLETED else TaskStatus.OPEN))},
                        onToggleArchive={update(selectedTask.copy(archived=!selectedTask.archived))})
                } else {
                    val groups=remember(tasks) {TaskListFilter.entries.associateWith {filter->tasks.filter {task->when(filter) {TaskListFilter.OPEN->task.status==TaskStatus.OPEN&&!task.archived;TaskListFilter.COMPLETED->task.status==TaskStatus.COMPLETED&&!task.archived;TaskListFilter.ARCHIVED->task.archived}}}}
                    val visible=groups.getValue(selectedFilter)
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(11.dp),contentPadding=PaddingValues(bottom=22.dp)) {
                        item(key="intro") {TasksIntro()}
                        item(key="filters") {TaskStatusSelector(selectedFilter,groups.mapValues {it.value.size}) {selectedFilter=it}}
                        item(key="section") {
                            Row(Modifier.fillMaxWidth().padding(top=19.dp,bottom=4.dp),verticalAlignment=Alignment.CenterVertically) {
                                Text(selectedFilter.heading,Modifier.weight(1f),color=TaskIvory,fontSize=18.sp,fontWeight=FontWeight.SemiBold)
                                Text("${visible.size} ${selectedFilter.countLabel}",color=TaskMuted,fontSize=11.sp)
                            }
                        }
                        if(visible.isEmpty()) item(key="empty-$selectedFilter") {CelestialEmptyState(selectedFilter)}
                        else items(visible,key={it.id}) {task->
                            val linked=sessions.filter {it.taskId==task.id}
                            val category=focusAreas.firstOrNull {it.id==task.focusAreaId}?.name
                            TaskListCard(task,linked,category,task.id in activeIds||mutationBusy,
                                Modifier.animateItem(fadeInSpec=tween(if(reduced) 0 else 350),placementSpec=tween(if(reduced) 0 else 350),fadeOutSpec=tween(if(reduced) 0 else 200)),
                                onOpen={selectedTaskId=task.id},onComplete={update(task.copy(status=if(task.status==TaskStatus.OPEN) TaskStatus.COMPLETED else TaskStatus.OPEN))},onArchive={update(task.copy(archived=!task.archived))})
                        }
                        item(key="motivation") {TasksMotivation()}
                    }
                    Column(Modifier.fillMaxWidth().padding(top=10.dp,bottom=16.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(14.dp)) {
                        Text("TURN INTENTIONS INTO ACTION",color=TaskMuted,fontSize=9.sp,letterSpacing=2.sp,textAlign=TextAlign.Center)
                        CreateTaskButton {showCreate=true}
                    }
                }
            }
            SnackbarHost(snackbar,Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
            if(showCreate||editingTask!=null) {
                TaskEditorSheet(initial=editingTask,focusAreas=focusAreas,onDismiss={showCreate=false;editingId=null}) {draft->
                    if(editingTask==null) when(onCreateTask(draft)) {
                        TaskSaveResult.Saved->null
                        TaskSaveResult.InvalidFocusArea->"Choose an existing focus area."
                        TaskSaveResult.InvalidTitle->"Enter a task title."
                        TaskSaveResult.AlreadyExists->"This task already exists. Try another title."
                        TaskSaveResult.TaskInUse->"This task is linked to an unfinished session."
                    } else onUpdateTask(draft).let {if(it==TaskMutationResult.Saved) null else mutationMessage(it)}
                }
            }
        }
    }
}

internal enum class TaskListFilter(val label:String,val heading:String,val countLabel:String,val emptyTitle:String,val emptyMessage:String) {
    OPEN("Open","Up next","pending","No tasks yet","Your constellation starts here.\nCreate a task to get started."),
    COMPLETED("Completed","Your achievements","completed","No completed tasks yet","Every finished task is a little victory.\nYour achievements will appear here."),
    ARCHIVED("Archived","Your archive","archived","No archived tasks","A quiet space for past intentions.\nArchived tasks will appear here.")
}

@Composable
private fun TasksIntro() {
    Column(Modifier.padding(top=8.dp,bottom=14.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Text("MAKE EVERY STEP COUNT",color=Color(0xFFBDAEE4),fontSize=10.sp,letterSpacing=2.5.sp)
        Text(buildAnnotatedString {append("Tasks");withStyle(SpanStyle(color=TaskGold)) {append(".")}},color=TaskIvory,fontSize=42.sp,lineHeight=49.sp,fontWeight=FontWeight(550),letterSpacing=(-1.9).sp)
        Text("Small steps today.\nA brighter constellation tomorrow.",color=TaskSecondary,fontSize=13.sp,lineHeight=21.sp)
    }
}

@Composable
private fun TaskStatusSelector(selected:TaskListFilter,counts:Map<TaskListFilter,Int>,onSelect:(TaskListFilter)->Unit) {
    val reduced=rememberReducedMotion()
    BoxWithConstraints(Modifier.fillMaxWidth().background(Color(0xFF14172B).copy(alpha=.61f),RoundedCornerShape(16.dp)).border(.7.dp,TaskLavender.copy(alpha=.14f),RoundedCornerShape(16.dp)).padding(4.dp)) {
        val compact=maxWidth<330.dp||LocalDensity.current.fontScale>1.15f
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            TaskListFilter.entries.forEach {filter->
                val chosen=selected==filter
                val color by animateColorAsState(if(chosen) TaskLavender.copy(alpha=.09f) else Color.Transparent,tween(if(reduced) 0 else 280),label="Task filter")
                val count:@Composable ()->Unit={Box(Modifier.defaultMinSize(minWidth=16.dp).background((if(chosen) TaskGold else TaskLavender).copy(alpha=.07f),RoundedCornerShape(5.dp)).padding(horizontal=4.dp,vertical=1.dp),contentAlignment=Alignment.Center) {Text(counts.getValue(filter).toString(),color=if(chosen) TaskGold else TaskMuted,fontSize=10.sp,lineHeight=15.sp)}}
                Box(Modifier.weight(1f).heightIn(min=48.dp).background(color,RoundedCornerShape(12.dp)).border(.7.dp,if(chosen) TaskLavender.copy(alpha=.23f) else Color.Transparent,RoundedCornerShape(12.dp)).selectable(chosen,role=Role.Tab,onClick={onSelect(filter)}).semantics {contentDescription="${filter.label} tasks, ${counts.getValue(filter)}"}.padding(horizontal=2.dp,vertical=9.dp),contentAlignment=Alignment.Center) {
                    if(compact) Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp)) {Text(filter.label,color=if(chosen) Color(0xFFEEE4FF) else Color(0xFFADA3C4),fontSize=11.sp);count()}
                    else Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {Text(filter.label,color=if(chosen) Color(0xFFEEE4FF) else Color(0xFFADA3C4),fontSize=11.sp);count()}
                }
            }
        }
    }
}

@Composable
private fun CelestialEmptyState(filter:TaskListFilter) {
    TaskGlass(empty=true) {
        Column(Modifier.fillMaxWidth().heightIn(min=290.dp).background(Brush.radialGradient(listOf(Color(0xFF2A2353).copy(alpha=.27f),Color.Transparent))).padding(horizontal=15.dp,vertical=24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)) {
            AnimatedChecklist()
            Text(filter.emptyTitle,color=TaskIvory,fontSize=19.sp,fontWeight=FontWeight(550),textAlign=TextAlign.Center)
            Text(filter.emptyMessage,color=Color(0xFFB3A6CF),fontSize=12.sp,lineHeight=20.sp,textAlign=TextAlign.Center)
            Row(Modifier.padding(top=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                Canvas(Modifier.size(8.dp)) {sparkle(center,3.dp.toPx(),TaskMuted)}
                Text("EVERY STEP MATTERS",color=TaskMuted,fontSize=9.sp,letterSpacing=2.sp)
                Canvas(Modifier.size(8.dp)) {sparkle(center,3.dp.toPx(),TaskMuted)}
            }
        }
    }
}

@Composable
private fun TasksMotivation() {
    Column(Modifier.fillMaxWidth().padding(top=14.dp,bottom=8.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(17.dp)) {
        Canvas(Modifier.fillMaxWidth().height(1.dp)) {drawLine(Brush.horizontalGradient(listOf(Color.Transparent,TaskLavender.copy(alpha=.22f),Color.Transparent)),Offset(0f,0f),Offset(size.width,0f))}
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            Canvas(Modifier.size(11.dp)) {sparkle(center,4.dp.toPx(),TaskMuted)}
            Text("Progress is built one task at a time.",color=TaskMuted,fontSize=11.sp,textAlign=TextAlign.Center)
        }
    }
}

@Composable
private fun TaskListCard(task:Task,sessions:List<StudyTimerSession>,category:String?,locked:Boolean,modifier:Modifier,onOpen:()->Unit,onComplete:()->Unit,onArchive:()->Unit) {
    val completed=task.status==TaskStatus.COMPLETED
    val reduced=rememberReducedMotion()
    val arrival=remember(task.id) {Animatable(if(reduced) 1f else 0f)}
    LaunchedEffect(task.id,reduced) {if(reduced) arrival.snapTo(1f) else arrival.animateTo(1f,tween(350,easing=LinearOutSlowInEasing))}
    TaskGlass(modifier.graphicsLayer {alpha=arrival.value;translationY=(1f-arrival.value)*9.dp.toPx()}.clickable(onClick=onOpen)) {
        Row(Modifier.fillMaxWidth().padding(horizontal=8.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
            IconToggleButton(checked=completed,onCheckedChange={onComplete()},enabled=!locked&&!task.archived,modifier=Modifier.size(48.dp).semantics {contentDescription=if(completed) "Reopen ${task.title}" else "Complete ${task.title}"}) {
                Box(Modifier.size(23.dp).background((if(completed) TaskGold else TaskLavender).copy(alpha=.06f),CircleShape).border(.8.dp,(if(completed) TaskGold else TaskLavender).copy(alpha=if(locked) .2f else .5f),CircleShape),contentAlignment=Alignment.Center) {
                    if(completed) Icon(Icons.Outlined.Check,null,Modifier.size(15.dp),tint=TaskGold)
                }
            }
            Column(Modifier.weight(1f).padding(horizontal=4.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Text(task.title,color=TaskIvory,fontSize=14.sp,fontWeight=FontWeight(550))
                if(task.description.isNotBlank()) Text(task.description,color=TaskSecondary,fontSize=11.sp,lineHeight=16.sp,maxLines=2)
                category?.let {Text(it,color=TaskLavender,fontSize=10.sp)}
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Canvas(Modifier.size(5.dp)) {drawCircle(if(completed) TaskGold else TaskLavender)}
                    Text("${if(task.archived) "Archived" else if(completed) "Completed" else "Open"} · ${formatDuration(Duration.ofMillis(sessions.sumOf(::actualDurationMillis)))}",color=Color(0xFFB3A4D0),fontSize=10.sp)
                }
                if(locked) Text("Session in progress",color=TaskMuted,fontSize=10.sp)
            }
            IconButton(onClick=onArchive,enabled=!locked) {Icon(if(task.archived) Icons.Outlined.Unarchive else Icons.Outlined.Archive,if(task.archived) "Restore ${task.title}" else "Archive ${task.title}",Modifier.size(18.dp),tint=TaskLavender.copy(alpha=if(locked) .25f else .7f))}
        }
    }
}

@Composable
private fun TaskDetails(task:Task,focusAreaName:String?,sessions:List<StudyTimerSession>,locked:Boolean,onRename:()->Unit,onToggleComplete:()->Unit,onToggleArchive:()->Unit) {
    LazyColumn(Modifier.fillMaxSize(),verticalArrangement=Arrangement.spacedBy(14.dp),contentPadding=PaddingValues(bottom=24.dp)) {
        item {Text(task.title,color=TaskIvory,fontSize=30.sp,lineHeight=37.sp,fontWeight=FontWeight.SemiBold)}
        item {focusAreaName?.let {Text("Focus area: $it",color=TaskLavender,fontSize=14.sp)}}
        item {if(task.description.isNotBlank()) Text(task.description,color=TaskSecondary,fontSize=14.sp)}
        item {Text("Total time · ${formatDuration(Duration.ofMillis(sessions.sumOf(::actualDurationMillis)))}",color=TaskGold,fontSize=16.sp)}
        item {Text("Linked sessions",color=TaskIvory,fontSize=18.sp)}
        if(sessions.isEmpty()) item {Text("No sessions yet",color=TaskSecondary)}
        items(sessions,key={it.id}) {session->TaskGlass {Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Text(task.title,color=TaskIvory,fontSize=14.sp)
            Text(session.startedAt.atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("MMM d, yyyy")),color=TaskSecondary,fontSize=12.sp)
            Text(formatDuration(Duration.ofMillis(actualDurationMillis(session))),color=TaskGold,fontSize=12.sp)
            if(session.note.isNotBlank()) Text(session.note,color=TaskSecondary,fontSize=12.sp)
        }}}
        item {Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick=onRename,enabled=!locked,modifier=Modifier.fillMaxWidth()) {Text("Rename")}
            OutlinedButton(onClick=onToggleComplete,enabled=!locked,modifier=Modifier.fillMaxWidth()) {Text(if(task.status==TaskStatus.OPEN) "Complete task" else "Reopen task")}
            OutlinedButton(onClick=onToggleArchive,enabled=!locked,modifier=Modifier.fillMaxWidth()) {Text(if(task.archived) "Restore task" else "Archive task")}
            if(locked) Text("This task can’t be changed while its session is active, awaiting review, or resting.",color=TaskMuted,fontSize=12.sp)
        }}
    }
}

private fun mutationMessage(result:TaskMutationResult)=when(result) {
    TaskMutationResult.InvalidFocusArea->"Choose an existing focus area."
    TaskMutationResult.InvalidTitle->"Enter a task title."
    TaskMutationResult.NotFound->"This task is no longer available. Return to your tasks and try again."
    TaskMutationResult.TaskInUse->"This task can’t be changed while its session is active, awaiting review, or resting."
    TaskMutationResult.Saved->"Saved"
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
