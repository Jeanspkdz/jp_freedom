package com.jp.freedom.focus.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.blur
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.jp.freedom.domain.*
import com.jp.freedom.tasks.domain.*
import com.jp.freedom.ui.*
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class SessionPanel {NONE,DURATION,APPS,TASK,AREA,CREATE_TASK,CONFIRM,END_CONFIRM}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SessionWorkspace(
    session: StudyTimerSession?, pendingReview: StudyTimerSession?,
    focusAreas: List<FocusArea>,
    tasks: List<Task>,
    notificationPermissionDenied: Boolean,
    selectedAllowedAppsList: AllowedAppsList,
    onBack: () -> Unit, onStart: (Duration, AllowedAppsList, String?, List<Task>) -> Unit,
    onCreateTask: suspend (Task) -> Boolean,
    onOpenAllowedAppsLists: () -> Unit, onStop: () -> Unit,
    onResumeSession: () -> Unit,
    onOpenFocusAreaSettings: () -> Unit,
    onReview: (String, Boolean) -> Unit,
    onReviewTasks: ((String, Set<String>) -> Unit)? = null,
    onStartRest: () -> Unit = {},
    onSkipRest: () -> Unit = {},
    onEndBreak: () -> Unit,
    clock: () -> Instant = Instant::now,
    allowedAppsLists: List<AllowedAppsList> = emptyList(),
    onSelectAllowedAppsList: (AllowedAppsList) -> Unit = {},
    accessibilityEnabled: Boolean = false,
    siteFilterEnabled: Boolean = false,
    startInProgress: Boolean = false,
    startError: String? = null,
) {
    var minutes by rememberSaveable {mutableIntStateOf(60)}
    var range by rememberSaveable {mutableIntStateOf(120)}
    var panel by rememberSaveable {mutableStateOf(SessionPanel.NONE)}
    var selectedTaskIds by rememberSaveable {mutableStateOf<List<String>>(emptyList())}
    var areaId by rememberSaveable {mutableStateOf<String?>(null)}
    var collectionId by rememberSaveable(selectedAllowedAppsList.id) {mutableStateOf(selectedAllowedAppsList.id)}
    var taskTitle by rememberSaveable {mutableStateOf("")}
    var taskDescription by rememberSaveable {mutableStateOf("")}
    var taskAreaId by rememberSaveable {mutableStateOf<String?>(null)}
    var choosingTaskArea by remember {mutableStateOf(false)}
    val taskArea = focusAreas.firstOrNull {it.id == taskAreaId}
    var savingTask by remember {mutableStateOf(false)}
    var taskError by remember {mutableStateOf(false)}
    val createdTasks=remember {mutableStateListOf<Task>()}
    val availableTasks=(tasks+createdTasks).distinctBy {it.id}.filter {it.status==TaskStatus.OPEN&&!it.archived}
    val areaTasks=if(areaId==null) emptyList() else availableTasks.filter {it.focusAreaId==areaId}
    val selectedTasks=areaTasks.filter {it.id in selectedTaskIds}
    val area=focusAreas.firstOrNull {it.id==areaId}
    val collections=(listOf(AllowedAppsList.ESSENTIALS)+allowedAppsLists+selectedAllowedAppsList).distinctBy {it.id}
    val collection=collections.firstOrNull {it.id==collectionId} ?: selectedAllowedAppsList
    val scope=rememberCoroutineScope()
    val busy=startInProgress
    val reduced=rememberReducedMotion()
    val interaction=remember {CosmicInteraction()}
    val style=remember {CosmicEnvironmentStyle(
        mainGalaxy=GalaxyStyle(.94f,.19f,.465f,.40f,-34.377f,2.2345f,.58f,18000),
        distantGalaxies=listOf(GalaxyStyle(.12f,.49f,.135f,.47f,22.918f,-2.2345f,.33f,1400),GalaxyStyle(.23f,.095f,.06f,.40f,-28.648f,2.2345f,.26f,500)),
        starCount=360,maxComets=0,parallaxX=10f,parallaxY=8f,galaxyDepths=listOf(1.1f,.65f,.4f),galaxyDriftDp=2f,
    )}
    var tick by remember {mutableIntStateOf(0)}
    LaunchedEffect(session?.id,session?.state) {while(session?.state==StudySessionState.ACTIVE) {delay(1000);tick++}}
    val now=remember(tick,session?.id) {clock()}
    LaunchedEffect(session?.id,pendingReview?.id,session?.state) {if(session!=null||pendingReview!=null) panel=SessionPanel.NONE}
    CosmicTheme {
        Box(Modifier.fillMaxSize().background(CosmicNight).cosmicParallax(interaction)) {
            CosmicBackground(Modifier.fillMaxSize(),style=style,interaction=interaction)
            Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Transparent,.12f to Color.Transparent,.43f to CosmicNight.copy(alpha=.094f),1f to CosmicNight.copy(alpha=.627f))))
            Column(Modifier.fillMaxSize().blur(if(panel!=SessionPanel.NONE) 3.dp else 0.dp).safeDrawingPadding().widthIn(max=580.dp).align(Alignment.TopCenter)) {
                Box(Modifier.padding(horizontal=24.dp)) {UniverseHeader(onBack)}
                val state=when {pendingReview!=null||session?.state==StudySessionState.BREAKING->"follow-up";session!=null->"active";else->"preparation"}
                AnimatedContent(state,Modifier.weight(1f),transitionSpec={
                    (fadeIn(tween(if(reduced) 0 else 450))+scaleIn(tween(if(reduced) 0 else 500),initialScale=.98f)) togetherWith fadeOut(tween(if(reduced) 0 else 250))
                },label="Focus journey") {destination->
                    when(destination) {
                        "follow-up"->ExistingSessionFollowUp(session,pendingReview,onBack,onResumeSession,onReview,onStartRest,onSkipRest,onEndBreak,clock,focusAreas.firstOrNull { it.id == pendingReview?.focusAreaId }?.name,onReviewTasks)
                        "active"->session?.let {active->ActiveFocusSession(active,now,focusAreas,accessibilityEnabled,{panel=SessionPanel.END_CONFIRM},onBack)}
                        else->Column(Modifier.fillMaxSize().padding(horizontal=24.dp)) {
                            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom=20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                                SessionHeading("A MOMENT FOR YOURSELF","Find your focus.","Leave the noise behind.\nMake this time yours.")
                                Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {CelestialDurationSelector(minutes,range) {minutes=it}}
                                if(range>120) Text("Custom orbit Â· ${sessionDurationLabel(range)} range",Modifier.align(Alignment.CenterHorizontally),color=CosmicGold,fontSize=11.sp)
                                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                    StudyTimerPolicy.PRESETS.forEach {preset->val m=preset.toMinutes().toInt();val selected=minutes==m
                                        FilterChip(selected=selected,onClick={minutes=m;range=120},label={Text(shortDuration(m),fontSize=12.sp,lineHeight=18.sp)},modifier=Modifier.weight(1f).heightIn(min=48.dp),shape=RoundedCornerShape(11.dp),
                                            colors=FilterChipDefaults.filterChipColors(selectedContainerColor=CosmicGold.copy(alpha=.075f),selectedLabelColor=CosmicGold,labelColor=CosmicMuted),border=BorderStroke(.7.dp,if(selected) CosmicGold.copy(alpha=.4f) else CosmicLavender.copy(alpha=.18f)))
                                    }
                                }
                                TextButton(onClick={panel=SessionPanel.DURATION},modifier=Modifier.align(Alignment.CenterHorizontally)) {Icon(Icons.Outlined.Tune,null,Modifier.size(16.dp),tint=CosmicLavender);Spacer(Modifier.width(7.dp));Text("Custom duration",color=CosmicLavender,fontSize=12.sp)}
                                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                    Text("SHAPE YOUR SESSION",color=CosmicLavender,fontSize=10.sp,letterSpacing=1.8.sp)
                                    Canvas(Modifier.weight(1f).height(1.dp)) {drawLine(Brush.horizontalGradient(listOf(CosmicLavender.copy(alpha=.25f),Color.Transparent)),Offset.Zero,Offset(size.width,0f))}
                                }
                                SessionGlass {
                                    SessionRow(Icons.Outlined.Apps,"Allowed apps",collectionDescription(collection),onClick={panel=SessionPanel.APPS})
                                    SessionDivider()
                                    SessionRow(Icons.Outlined.Checklist,"Choose tasks",selectedTasks.joinToString {it.title}.ifBlank {"Select one or more tasks"},if(selectedTasks.isEmpty()) "Required" else "${selectedTasks.size} selected",onClick={panel=SessionPanel.TASK})
                                    SessionDivider()
                                    SessionRow(Icons.Outlined.Public,"Focus area",area?.name ?: "Choose your direction",if(area==null) "Select" else "Selected",onClick={panel=SessionPanel.AREA})
                                }
                                Row(verticalAlignment=Alignment.Top,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
                                    Icon(Icons.Outlined.Shield,null,Modifier.size(16.dp),tint=CosmicLavender)
                                    Text(if(accessibilityEnabled) "App blocking is available during your session." else "App blocking needs accessibility permission in Settings.",color=CosmicMuted,fontSize=11.sp,lineHeight=17.sp)
                                }
                                if(notificationPermissionDenied) Text("Turn on notifications to keep track of your session outside the app.",color=MaterialTheme.colorScheme.error,fontSize=12.sp)
                                startError?.let {Text(it,color=MaterialTheme.colorScheme.error,fontSize=12.sp)}
                            }
                            Column(Modifier.padding(top=12.dp,bottom=16.dp),verticalArrangement=Arrangement.spacedBy(13.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                                Text("ONE MOMENT. INFINITE POSSIBILITIES.",color=CosmicMuted,fontSize=9.sp,lineHeight=14.sp,letterSpacing=1.6.sp)
                                CosmicPrimaryButton(if(busy) "Startingâ€¦" else "Start session",enabled=!busy&&minutes in 1..MAX_SESSION_MINUTES&&area!=null&&selectedTasks.isNotEmpty(),tag="start-focus-session",leadingIcon=Icons.Outlined.PlayArrow,trailingArrow=true) {panel=SessionPanel.CONFIRM}
                            }
                        }
                    }
                }
            }
            when(panel) {
                SessionPanel.NONE->Unit
                SessionPanel.DURATION->CustomDurationSheet(minutes,{panel=SessionPanel.NONE}) {minutes=it;range=orbitRange(it);panel=SessionPanel.NONE}
                SessionPanel.APPS->SessionSheet("A QUIETER DIGITAL WORLD","Allowed apps","Choose which collection of apps will remain available during your session.",{panel=SessionPanel.NONE},actions={SessionCancel("Manage collections") {panel=SessionPanel.NONE;onOpenAllowedAppsLists()}}) {
                    SessionGlass {collections.forEachIndexed {index,list->if(index>0) SessionDivider();SessionRow(Icons.Outlined.Apps,list.name,collectionDescription(list),selected=collection.id==list.id) {collectionId=list.id;onSelectAllowedAppsList(list);panel=SessionPanel.NONE}}}
                }
                SessionPanel.TASK->SessionSheet("ONE CLEAR INTENTION","Choose tasks","Tasks in one session must share a focus area. Finish the current timer before switching areas or starting a different task/session.",{panel=SessionPanel.NONE},actions={
                    SessionCancel("Create task") {taskAreaId=area?.id;panel=SessionPanel.CREATE_TASK}
                    SessionCancel("Done selecting tasks",enabled=area!=null) {panel=SessionPanel.NONE}
                }) {
                    SessionGlass {
                        if(area==null) Text("Choose a focus area first, then select its tasks.",Modifier.padding(14.dp),color=CosmicMuted,fontSize=12.sp)
                        else if(areaTasks.isEmpty()) Text("No open tasks in ${area.name}. Create one to start a session.",Modifier.padding(14.dp),color=CosmicMuted,fontSize=12.sp)
                        areaTasks.forEach {choice->SessionDivider();SessionRow(Icons.Outlined.Checklist,choice.title,choice.description.ifBlank {"Open task"},selected=choice.id in selectedTaskIds) {
                            selectedTaskIds=if(choice.id in selectedTaskIds) selectedTaskIds-choice.id else selectedTaskIds+choice.id
                        }}
                    }
                }
                SessionPanel.AREA->SessionSheet("CHOOSE YOUR DIRECTION","Focus area","Give this session a place in your personal universe.",{panel=SessionPanel.NONE},actions={SessionCancel("Manage focus areas") {panel=SessionPanel.NONE;onOpenFocusAreaSettings()}}) {
                    Text(
                        if(selectedTaskIds.isNotEmpty()) "Changing focus areas clears selected tasks. Tasks in a session must share one focus area; finish the current timer before starting a different task or session."
                        else "Tasks in one session must share a focus area. Finish the current timer before switching areas or starting a different task/session.",
                        Modifier.padding(top=12.dp),color=CosmicMuted,fontSize=12.sp,lineHeight=18.sp,
                    )
                    SessionGlass {
                        focusAreas.forEach {choice->SessionDivider();SessionRow(Icons.Outlined.Public,choice.name,"Focus area",selected=areaId==choice.id) {
                            if(areaId!=choice.id) selectedTaskIds=emptyList()
                            areaId=choice.id;panel=SessionPanel.NONE
                        }}
                    }
                    if(focusAreas.isEmpty()) Text("Add focus areas in Settings.",color=CosmicMuted,fontSize=12.sp)
                }
                SessionPanel.CREATE_TASK->SessionSheet("ONE CLEAR INTENTION","Create task","Give your next step a little direction.",{panel=SessionPanel.TASK},dismissible=!savingTask,actions={
                    CosmicPrimaryButton(if(savingTask) "Savingâ€¦" else "Create and select",taskTitle.isNotBlank()&&taskArea!=null&&!savingTask,shimmer=false,tag="create-session-task") {
                        if(!savingTask) scope.launch {
                            savingTask=true
                            try {
                                val created=Task(title=taskTitle.trim(),description=taskDescription.trim(),focusAreaId=taskArea?.id)
                                if(onCreateTask(created)) {createdTasks+=created;selectedTaskIds=selectedTaskIds+created.id;areaId=taskArea?.id;taskTitle="";taskDescription="";taskError=false;panel=SessionPanel.NONE} else taskError=true
                            } finally {savingTask=false}
                        }
                    }
                    SessionCancel(enabled=!savingTask) {panel=SessionPanel.TASK}
                }) {
                    OutlinedTextField(taskTitle,{taskTitle=it;taskError=false},Modifier.fillMaxWidth(),label={Text("Task title")},singleLine=true)
                    OutlinedTextField(taskDescription,{taskDescription=it},Modifier.fillMaxWidth(),label={Text("Description (optional)")},minLines=2,maxLines=5)
                    ExposedDropdownMenuBox(choosingTaskArea,{if(!savingTask) choosingTaskArea=it}) {
                        OutlinedTextField(taskArea?.name.orEmpty(),{},readOnly=true,label={Text("Focus area")},
                            supportingText={if(taskArea==null) Text(if(focusAreas.isEmpty()) "Add a focus area in Settings before creating a task." else "Choose a focus area for this task.")},
                            modifier=Modifier.fillMaxWidth().testTag("task-focus-area").menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),enabled=!savingTask)
                        ExposedDropdownMenu(choosingTaskArea,{choosingTaskArea=false}) {
                            focusAreas.forEach {choice->DropdownMenuItem(text={Text(choice.name)},onClick={taskAreaId=choice.id;choosingTaskArea=false})}
                        }
                    }
                    if(taskError) Text("Couldn't save the task. Try again.",color=MaterialTheme.colorScheme.error,fontSize=12.sp)
                }
                SessionPanel.CONFIRM->SessionSheet("PROTECT YOUR ATTENTION","Ready for liftoff?","For the next ${sessionDurationLabel(minutes)}, make space for what truly matters.",{panel=SessionPanel.NONE},dismissible=!busy,actions={
                    CosmicPrimaryButton(if(busy) "Startingâ€¦" else "Confirm & start",!busy&&area!=null&&selectedTasks.isNotEmpty(),shimmer=false,tag="confirm-focus-session",leadingIcon=Icons.Outlined.Lock) {
                        if(!startInProgress) onStart(Duration.ofMinutes(minutes.toLong()),collection,area?.id,selectedTasks)
                    }
                    SessionCancel("Not yet",!busy) {panel=SessionPanel.NONE}
                }) {
                    CelestialShield()
                    SessionGlass {
                        SummaryRow("Focus duration",sessionDurationLabel(minutes));SessionDivider();SummaryRow("Allowed apps",collection.name);SessionDivider();SummaryRow("Focus area",area?.name ?: "Uncategorized")
                        selectedTasks.forEachIndexed {index,selected->SessionDivider();SummaryRow(if(index==0) "Tasks" else "",selected.title)}
                    }
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).background(CosmicGold.copy(alpha=.06f),RoundedCornerShape(8.dp))) {
                        Box(Modifier.width(1.dp).fillMaxHeight().background(CosmicGold.copy(alpha=.65f)))
                        Text(if(accessibilityEnabled) "Apps outside your allowed collection will be blocked during the session. This collection stays fixed until the session ends." else "Enable app blocking in Settings before starting your timer. All phone protections must be enabled to start a session.",Modifier.padding(12.dp),color=CosmicSecondary,fontSize=12.sp,lineHeight=18.sp)
                    }
                    if(siteFilterEnabled) Text("Website protection is enabled through the local VPN.",color=CosmicMuted,fontSize=11.sp)
                    if(notificationPermissionDenied) Text("Notification permission is needed to start this session. Enable notifications and try again.",color=MaterialTheme.colorScheme.error,fontSize=12.sp)
                    startError?.let {Text(it,color=MaterialTheme.colorScheme.error,fontSize=12.sp)}
                }
                SessionPanel.END_CONFIRM->session?.takeIf { it.state==StudySessionState.ACTIVE }?.let { active ->
                    val elapsed=Duration.between(active.startedAt,now).coerceIn(Duration.ZERO,Duration.ofMillis(active.durationMillis))
                    val remaining=StudyTimerPolicy.remaining(active,now)
                    val taskLabels=active.sessionTaskSnapshots().map { it.title }.filter(String::isNotBlank)
                    SessionSheet("SESSION IN PROGRESS","End this session early","Your timer is still running. Confirm when you are ready to finish and review the time you have studied.",{panel=SessionPanel.NONE},actions={
                        CosmicPrimaryButton("End & review",shimmer=false,tag="confirm-end-session") {
                            panel=SessionPanel.NONE
                            onStop()
                        }
                        SessionCancel("Keep studying") {panel=SessionPanel.NONE}
                    }) {
                        SessionGlass {
                            SummaryRow("Elapsed",clockLabel(elapsed));SessionDivider()
                            SummaryRow("Remaining",clockLabel(remaining));SessionDivider()
                            SummaryRow("Started",active.startedAt.atZone(java.time.ZoneId.systemDefault()).format(java.time.format.DateTimeFormatter.ofPattern("h:mm a",java.util.Locale.getDefault())));SessionDivider()
                            SummaryRow("Focus area",focusAreas.firstOrNull { it.id==active.focusAreaId }?.name ?: "No focus area")
                            if(taskLabels.isEmpty()) {
                                SessionDivider();SummaryRow("Tasks","No task selected")
                            } else taskLabels.forEachIndexed {index,label->
                                SessionDivider();SummaryRow(if(index==0) "Tasks" else "",label)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryRow(label:String,value:String) {
    Row(Modifier.fillMaxWidth().padding(13.dp),horizontalArrangement=Arrangement.spacedBy(16.dp)) {
        Text(label,Modifier.weight(1f),color=CosmicMuted,fontSize=12.sp,lineHeight=18.sp)
        Text(value,Modifier.weight(1.2f),color=CosmicIvory,fontSize=12.sp,lineHeight=18.sp)
    }
}

@Composable
private fun ActiveFocusSession(session:StudyTimerSession,now:Instant,areas:List<FocusArea>,protected:Boolean,onRequestEnd:()->Unit,onBack:()->Unit) {
    val remaining=StudyTimerPolicy.remaining(session,now)
    val elapsed=Duration.ofMillis((session.durationMillis-remaining.toMillis()).coerceAtLeast(0))
    Column(Modifier.fillMaxSize().padding(horizontal=24.dp)) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom=20.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(16.dp)) {
            Box(Modifier.fillMaxWidth()) {SessionHeading("JOURNEY IN PROGRESS","Stay in orbit.","The rest of the world can wait.")}
            OrbitalCountdown(remaining.toMillis(),session.durationMillis)
            Row(Modifier.background(CosmicLavender.copy(alpha=.06f),RoundedCornerShape(30.dp)).border(.7.dp,CosmicLavender.copy(alpha=.18f),RoundedCornerShape(30.dp)).padding(horizontal=14.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                Canvas(Modifier.size(5.dp)) {drawCircle(CosmicGold)};Text("Focus session",color=CosmicIvory,fontSize=12.sp)
            }
            if(session.taskName.isNotBlank()) Text(session.taskName,color=CosmicIvory,fontSize=16.sp)
            areas.firstOrNull {it.id==session.focusAreaId}?.let {Text(it.name,color=CosmicLavender,fontSize=12.sp)}
            Text("One breath. One thought. One step.",color=CosmicMuted,fontSize=12.sp)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Text("Elapsed ${clockLabel(elapsed)}",color=CosmicMuted,fontSize=11.sp)
                Text("Total ${clockLabel(Duration.ofMillis(session.durationMillis))}",color=CosmicMuted,fontSize=11.sp)
            }
            SessionGlass {
                Column(Modifier.padding(15.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    Text(session.allowedAppsListName,color=CosmicGold,fontSize=13.sp)
                    Text(if(protected) "App blocking is enabled. Your selected collection stays fixed." else "App blocking is currently unavailable. Your session continues counting.",color=CosmicMuted,fontSize=11.sp,lineHeight=17.sp)
                }
            }
        }
        Column(Modifier.padding(top=10.dp,bottom=16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            CosmicPrimaryButton("End and review",shimmer=false,tag="end-focus-session",onClick=onRequestEnd)
            SessionCancel("Back to home",onClick=onBack)
        }
    }
}

private fun collectionDescription(list:AllowedAppsList)=if(list.id==AllowedAppsList.ESSENTIALS_ID) "${list.name} Â· phone, messages and system functions" else "${list.name} Â· ${list.packageNames.size} apps"
private fun shortDuration(minutes:Int)=when {minutes<60->"${minutes}m";minutes%60==0->"${minutes/60}h";else->"${minutes/60}h ${minutes%60}m"}
private fun clockLabel(duration:Duration)="%02d:%02d".format(duration.toHours(),duration.toMinutes()%60)
