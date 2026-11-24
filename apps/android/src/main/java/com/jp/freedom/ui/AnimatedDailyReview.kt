package com.jp.freedom.ui

import android.animation.ValueAnimator
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import com.jp.freedom.domain.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.time.DayOfWeek
import java.util.Locale
import kotlin.math.*

private object RecapMotion {
    const val TOTAL = 1600
    const val HEADER = 0f
    const val TITLE = 60f
    const val LINE_DELAY = 80f
    const val PROGRESS = 180f
    const val RING_DURATION = 1000f
    const val STATS = 320f
    const val STAT_DELAY = 100f
    const val SESSIONS = 500f
    const val ROW = 560f
    const val ROW_DELAY = 120f
    const val PILL_DELAY = 100f
    const val CHART = 760f
    const val BAR_DELAY = 70f
    const val BAR_DURATION = 360f
    const val BUTTON = 1240f
    const val ENTER = 360f
    const val COUNT = 450f
    const val PRESS = 100
    const val PULSE = 3000
    val out = CubicBezierEasing(.16f,1f,.3f,1f)
    val bounce = CubicBezierEasing(.2f,.9f,.3f,1.15f)
    fun p(t: Float, at: Float, duration: Float = ENTER) = ((t-at)/duration).coerceIn(0f,1f)
}

// One clock and reusable transform keep the stagger independent of recomposition.
private fun Modifier.recapEntry(t: Float, at: Float, x: Float = 0f, y: Float = 0f, scale: Float = 1f) = graphicsLayer {
    val raw = RecapMotion.p(t, at)
    val p = RecapMotion.out.transform(raw)
    alpha = raw
    translationX = x.dp.toPx()*(1-p)
    translationY = y.dp.toPx()*(1-p)
    val s = scale+(1-scale)*RecapMotion.bounce.transform(raw)
    scaleX=s; scaleY=s
}

@Composable
fun DailyReviewScreen(
    review: DailyReview,
    onBack: () -> Unit,
    onResolveImportConflict: (String, Boolean) -> Unit,
    allSessions: List<StudyTimerSession> = review.sessions,
) {
    var entered by rememberSaveable(review.date.toString()) { mutableStateOf(false) }
    val reduced = !ValueAnimator.areAnimatorsEnabled()
    val transition by animateFloatAsState(if(entered) 1f else 0f,tween(if(reduced) 0 else 650),label="Enter universe")
    val cosmicInteraction = remember { CosmicInteraction() }
    Box(Modifier.fillMaxSize().cosmicParallax(cosmicInteraction)) {
        CosmicBackground(Modifier.fillMaxSize().graphicsLayer { scaleX=1f+transition*.06f; scaleY=scaleX },transition, interaction=cosmicInteraction)
        if(transition<1f) Box(Modifier.fillMaxSize().graphicsLayer { alpha=1-transition }) {
            CosmicReviewIntro(review.date) { entered=true }
        }
        if(entered) Column(Modifier.fillMaxSize().graphicsLayer { alpha=transition }) {
            TextButton(onClick={entered=false},modifier=Modifier.statusBarsPadding()) { Text("Volver a la introducción") }
            Box(Modifier.weight(1f)) { DailyReviewContent(review,onBack,onResolveImportConflict,allSessions) }
        }
    }
}

@Composable
private fun DailyReviewContent(
    review: DailyReview,
    onBack: () -> Unit,
    onResolveImportConflict: (String, Boolean) -> Unit,
    allSessions: List<StudyTimerSession>,
) {
    val reduced = !ValueAnimator.areAnimatorsEnabled()
    var played by rememberSaveable(review.date.toString()) { mutableStateOf(false) }
    val clock = remember(review.date) { Animatable(if(played || reduced) RecapMotion.TOTAL.toFloat() else 0f) }
    var touched by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    val press = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(review.date) {
        if (!played && !reduced) {
            played=true
            launch { delay((RecapMotion.PROGRESS+RecapMotion.RING_DURATION).toLong()); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            clock.animateTo(RecapMotion.TOTAL.toFloat(), tween(RecapMotion.TOTAL, easing=LinearEasing))
        }
    }
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(touched, reduced, clock.value >= RecapMotion.TOTAL) {
        if(touched || reduced || clock.value < RecapMotion.TOTAL) { pulse.snapTo(1f); return@LaunchedEffect }
        while(true) {
            pulse.animateTo(1.02f,tween(RecapMotion.PULSE/2,easing=FastOutSlowInEasing))
            pulse.animateTo(1f,tween(RecapMotion.PULSE/2,easing=FastOutSlowInEasing))
        }
    }
    val t=clock.value
    val bg=Color.Transparent
    val panel=MaterialTheme.colorScheme.surface
    val line=MaterialTheme.colorScheme.outlineVariant
    val purple=MaterialTheme.colorScheme.secondary
    val muted=MaterialTheme.colorScheme.onSurfaceVariant
    val amber=MaterialTheme.colorScheme.primary
    val sessions=review.sessions.distinctBy { it.id.removeSuffix("-phone-copy") }
    val ratio=if(review.targetMinutes>0) (review.actualMinutes.toFloat()/review.targetMinutes).coerceIn(0f,1f) else 0f
    val ring=RecapMotion.out.transform(RecapMotion.p(t,RecapMotion.PROGRESS,RecapMotion.RING_DURATION))
    val weekStart=review.date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val week=remember(allSessions,review.date) {
        val zone=ZoneId.systemDefault()
        val now=java.time.Instant.now()
        (0..6).map { offset ->
            val day=weekStart.plusDays(offset.toLong())
            if(day.isAfter(review.date)) 0L else StudyTimerPolicy.dailyReview(day,zone,review.targetMinutes,allSessions,now).actualMinutes
        }
    }
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
    Column(Modifier.fillMaxSize().background(bg).statusBarsPadding().navigationBarsPadding()
        .pointerInput(Unit) { awaitPointerEventScope { while(true) { if(awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.any { it.pressed }) touched=true } } }
        .verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(20.dp)) {
        Row(Modifier.fillMaxWidth().recapEntry(t,RecapMotion.HEADER,y=-12f),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Surface(color=amber,shape=RoundedCornerShape(50)) { Text(review.date.format(DateTimeFormatter.ofPattern("MMM d",Locale.ENGLISH)),Modifier.padding(horizontal=14.dp,vertical=6.dp),color=MaterialTheme.colorScheme.onPrimary,fontWeight=FontWeight.SemiBold) }
            Text(review.date.format(DateTimeFormatter.ofPattern("EEEE",Locale.ENGLISH)),color=muted,modifier=Modifier.weight(1f))
            MockDataBadge()
        }
        Column {
            listOf("Your day,","in focus.").forEachIndexed { i,text -> Text(text,Modifier.recapEntry(t,RecapMotion.TITLE+i*RecapMotion.LINE_DELAY,y=20f),style=MaterialTheme.typography.displaySmall,fontWeight=FontWeight.Bold) }
        }
        Surface(Modifier.fillMaxWidth().recapEntry(t,RecapMotion.PROGRESS,scale=.95f),color=panel,shape=RoundedCornerShape(16.dp),border=BorderStroke(1.dp,line)) {
            Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                Box(Modifier.size(96.dp),contentAlignment=Alignment.Center) {
                    Canvas(Modifier.fillMaxSize().padding(6.dp)) { drawCircle(line,style=Stroke(9.dp.toPx())); drawArc(purple,-90f,360*ratio*ring,false,style=Stroke(9.dp.toPx(),cap=StrokeCap.Round)) }
                    Text("${(ratio*100*ring).roundToInt()}%",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                }
                Column { Text("${(review.actualMinutes*ring).roundToLong()} min studied",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold); Text("of your ${review.targetMinutes/60}h ${review.targetMinutes%60}m goal",color=muted) }
            }
        }
        Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            listOf(sessions.size.toLong() to "Timer sessions", (if(sessions.isEmpty()) 0L else review.actualMinutes/sessions.size) to "Average session").forEachIndexed { i,(value,label) ->
                val start=RecapMotion.STATS+i*RecapMotion.STAT_DELAY
                Surface(Modifier.weight(1f).recapEntry(t,start,y=24f),color=panel,shape=RoundedCornerShape(16.dp),border=BorderStroke(1.dp,line)) {
                    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        Icon(if(i==0) Icons.Outlined.Timer else Icons.Outlined.BarChart,contentDescription=null,tint=amber,modifier=Modifier.size(24.dp))
                        Text("${(value*RecapMotion.out.transform(RecapMotion.p(t,start,RecapMotion.COUNT))).roundToLong()}${if(i==1) " min" else ""}",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold); Text(label,color=muted)
                    }
                }
            }
        }
        Text("Timer sessions",Modifier.recapEntry(t,RecapMotion.SESSIONS),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
        Surface(color=panel,shape=RoundedCornerShape(16.dp),border=BorderStroke(1.dp,line)) {
            Column(Modifier.fillMaxWidth()) {
                if(sessions.isEmpty()) Text("No timer sessions recorded.",Modifier.padding(16.dp).recapEntry(t,RecapMotion.ROW),color=muted)
                sessions.forEachIndexed { i,s ->
                    val start=RecapMotion.ROW+min(i,2)*RecapMotion.ROW_DELAY
                    Column(Modifier.recapEntry(t,start,x=-24f).padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            Text(s.taskName.ifBlank { "No task" },Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
                            Surface(Modifier.recapEntry(t,start+RecapMotion.PILL_DELAY,scale=.8f),color=amber,shape=RoundedCornerShape(50)) { Text("${s.actualMillis/60000} min",Modifier.padding(horizontal=10.dp,vertical=4.dp),color=MaterialTheme.colorScheme.onPrimary) }
                        }
                        if(s.note.isNotBlank()) Text(s.note,color=muted)
                        if(s.remaining.isNotBlank()) Text("Remaining: ${s.remaining}",color=muted)
                        if(s.id.endsWith("-phone-copy")) {
                            TextButton(onClick={onResolveImportConflict(s.id,true)}) { Text("Keep phone version") }
                            TextButton(onClick={onResolveImportConflict(s.id,false)}) { Text("Keep server version") }
                        }
                    }
                    if(i<sessions.lastIndex) HorizontalDivider(color=line)
                }
            }
        }
        Text("Time by category",Modifier.recapEntry(t,RecapMotion.CHART),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
        Surface(Modifier.fillMaxWidth().recapEntry(t,RecapMotion.CHART),color=panel,shape=RoundedCornerShape(16.dp),border=BorderStroke(1.dp,line)) {
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
                if(review.focusAreaMinutes.isEmpty()) Text("No study time recorded.",color=muted)
                val maximum=review.focusAreaMinutes.maxOfOrNull { it.minutes }?.coerceAtLeast(1L) ?: 1L
                review.focusAreaMinutes.forEach { area ->
                    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                            Icon(Icons.Outlined.School,contentDescription=null,tint=purple,modifier=Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(area.name,Modifier.weight(1f))
                            Text(if(area.minutes>=60) "${area.minutes/60}h ${(area.minutes%60).toString().padStart(2,'0')}m" else "${area.minutes}m",color=muted)
                        }
                        Canvas(Modifier.fillMaxWidth().height(8.dp)) {
                            drawLine(line,androidx.compose.ui.geometry.Offset(0f,size.height/2),androidx.compose.ui.geometry.Offset(size.width,size.height/2),strokeWidth=size.height,cap=StrokeCap.Round)
                            val progress=area.minutes.toFloat()/maximum*RecapMotion.out.transform(RecapMotion.p(t,RecapMotion.CHART))
                            if(progress>0) drawLine(if(area.focusAreaId==null) amber else purple,androidx.compose.ui.geometry.Offset(0f,size.height/2),androidx.compose.ui.geometry.Offset(size.width*progress,size.height/2),strokeWidth=size.height,cap=StrokeCap.Round)
                        }
                    }
                }
            }
        }
        Text(if(review.actualMinutes==0L) "Cada paso cuenta. Mañana puedes comenzar de nuevo." else if(ratio>=1f) "Alcanzaste tu meta. Tu constancia brilla." else "Cada minuto cuenta. Hoy avanzaste hacia tus estrellas.",color=muted)
        Text("This week",Modifier.recapEntry(t,RecapMotion.CHART),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
        Surface(Modifier.fillMaxWidth().recapEntry(t,RecapMotion.CHART),color=panel,shape=RoundedCornerShape(16.dp),border=BorderStroke(1.dp,line)) {
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                Text("Study minutes",color=muted)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp),verticalAlignment=Alignment.Bottom) {
                    week.forEachIndexed { i,minutes ->
                        val today=weekStart.plusDays(i.toLong())==review.date
                        val raw=RecapMotion.p(t,RecapMotion.CHART+i*RecapMotion.BAR_DELAY,RecapMotion.BAR_DURATION)
                        val growth=RecapMotion.bounce.transform(raw)
                        val bump=if(today && !reduced) 1f+.06f*sin(PI*RecapMotion.p(t,RecapMotion.CHART+i*RecapMotion.BAR_DELAY+RecapMotion.BAR_DURATION,180f)).toFloat() else 1f
                        Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(8.dp)) {
                            Box(Modifier.fillMaxWidth().height(84.dp),contentAlignment=Alignment.BottomCenter) {
                                Box(Modifier.fillMaxWidth().height((84f*minutes/week.maxOrNull().orEmptyMax()).coerceAtLeast(2f).dp).graphicsLayer { scaleY=growth*bump; transformOrigin=TransformOrigin(.5f,1f) }.background(if(today) purple else line,RoundedCornerShape(6.dp)))
                            }
                            Text(listOf("M","T","W","T","F","S","S")[i],color=if(today) MaterialTheme.colorScheme.onSurface else muted)
                        }
                    }
                }
            }
        }
        Button(onClick={ if(!leaving) { leaving=true; touched=true; scope.launch { if(!reduced) press.animateTo(.96f,tween(RecapMotion.PRESS)); onBack() } } },
            modifier=Modifier.fillMaxWidth().heightIn(min=52.dp).recapEntry(t,RecapMotion.BUTTON,y=40f,scale=.98f).graphicsLayer { scaleX=press.value*pulse.value; scaleY=scaleX },
            colors=ButtonDefaults.buttonColors(containerColor=amber,contentColor=MaterialTheme.colorScheme.onPrimary)) { Text("Back to home",fontWeight=FontWeight.SemiBold) }
    }
    }
}

private fun Long?.orEmptyMax() = (this ?: 0L).coerceAtLeast(1L).toFloat()
