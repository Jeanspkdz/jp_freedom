package com.jp.freedom.tasks.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jp.freedom.ui.*
import kotlin.math.*

internal val TaskNight = Color(0xFF080B1B)
internal val TaskIvory = Color(0xFFF4F0EB)
internal val TaskLavender = Color(0xFFC9B5FF)
internal val TaskGold = Color(0xFFFFC582)
internal val TaskMuted = Color(0xFFA295BF)
internal val TaskSecondary = Color(0xFFB9ABD7)

@Composable
internal fun TaskTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = MaterialTheme.colorScheme.copy(
        background=TaskNight,onBackground=TaskIvory,surface=Color(0xFF12192C),onSurface=TaskIvory,
        surfaceVariant=Color(0xFF22223E),onSurfaceVariant=TaskSecondary,
        primary=TaskGold,onPrimary=Color(0xFF342314),secondary=TaskLavender,
        outline=TaskLavender.copy(alpha=.24f),outlineVariant=TaskLavender.copy(alpha=.14f),
    ),content=content)
}

@Composable
internal fun TasksSpace(modifier: Modifier=Modifier,content: @Composable BoxScope.()->Unit) {
    val interaction=remember {CosmicInteraction()}
    val style=remember { CosmicEnvironmentStyle(
        mainGalaxy=GalaxyStyle(.91f,.19f,.505f,.43f,-35.523f,2.177f,.65f,18000),
        distantGalaxies=listOf(GalaxyStyle(.11f,.64f,.15f,.45f,27.502f,-2.177f,.34f,1700),GalaxyStyle(.21f,.095f,.05f,.40f,-22.918f,2.177f,.30f,450)),
        starCount=380,maxComets=0,parallaxX=10f,parallaxY=8f,galaxyDepths=listOf(1.2f,.7f,.4f),galaxyDriftDp=2f,
    ) }
    Box(modifier.fillMaxSize().background(TaskNight).cosmicParallax(interaction)) {
        CosmicBackground(Modifier.fillMaxSize(),style=style,interaction=interaction)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0f to Color.Transparent,.45f to TaskNight.copy(alpha=.145f),1f to TaskNight.copy(alpha=.69f))))
        content()
    }
}

/** Drawing-only time; stops off-screen and honours Android's motion preference. */
@Composable
internal fun taskAnimationTime(enabled:Boolean=true): State<Float> {
    val owner=LocalLifecycleOwner.current
    val reduced=rememberReducedMotion()
    var active by remember {mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))}
    DisposableEffect(owner) {
        val observer=LifecycleEventObserver {_,_->active=owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)}
        owner.lifecycle.addObserver(observer)
        onDispose {owner.lifecycle.removeObserver(observer)}
    }
    val time=remember {mutableFloatStateOf(0f)}
    LaunchedEffect(active,reduced,enabled) {
        if(reduced) {time.floatValue=0f;return@LaunchedEffect}
        if(!active||!enabled) return@LaunchedEffect
        var previous=withFrameNanos {it}
        while(true) withInfiniteAnimationFrameNanos { now ->
            time.floatValue+=((now-previous)/1_000_000_000f).coerceIn(0f,.05f)
            previous=now
        }
    }
    return time
}

@Composable
internal fun TasksHeader(onBack:()->Unit,detail:Boolean=false) {
    val source=remember {MutableInteractionSource()}
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if(pressed) .94f else 1f,tween(160),label="Back press")
    Row(Modifier.fillMaxWidth().padding(top=4.dp,bottom=17.dp),verticalAlignment=Alignment.CenterVertically) {
        IconButton(onClick=onBack,interactionSource=source,modifier=Modifier.size(48.dp).graphicsLayer {scaleX=scale;scaleY=scale}) {
            Box(Modifier.size(39.dp).background(TaskLavender.copy(alpha=.04f),CircleShape).border(.7.dp,TaskLavender.copy(alpha=.16f),CircleShape),contentAlignment=Alignment.Center) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack,if(detail) "Tasks" else "Back",Modifier.size(18.dp),tint=TaskLavender)
            }
        }
        Text("YOUR UNIVERSE",Modifier.weight(1f).padding(start=10.dp),color=TaskSecondary,fontSize=10.sp,letterSpacing=2.sp)
        Canvas(Modifier.size(13.dp)) {sparkle(center,5.dp.toPx(),TaskGold)}
        Text("Tally.",Modifier.padding(start=5.dp),color=TaskIvory,fontSize=18.sp,fontWeight=FontWeight.SemiBold)
    }
}

@Composable
internal fun TaskGlass(modifier:Modifier=Modifier,empty:Boolean=false,content:@Composable ColumnScope.()->Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(if(empty) 23.dp else 17.dp))
        .background(Brush.linearGradient(listOf(Color(0xFF22223E).copy(alpha=if(empty) .47f else .67f),Color(0xFF12192C).copy(alpha=.53f))))
        .border(.7.dp,TaskLavender.copy(alpha=.14f),RoundedCornerShape(if(empty) 23.dp else 17.dp)),content=content)
}

@Composable
internal fun CreateTaskButton(label:String="Create task",enabled:Boolean=true,shimmer:Boolean=true,tag:String="task-primary-action",onClick:()->Unit) {
    val time=taskAnimationTime(shimmer)
    val source=remember {MutableInteractionSource()}
    val pressed by source.collectIsPressedAsState()
    val reduced=rememberReducedMotion()
    val scale by animateFloatAsState(if(pressed&&!reduced) .97f else 1f,tween(170),label="Create press")
    Surface(onClick=onClick,enabled=enabled,interactionSource=source,shape=RoundedCornerShape(17.dp),color=Color.Transparent,
        border=BorderStroke(.7.dp,TaskGold.copy(alpha=if(enabled) .7f else .18f)),
        modifier=Modifier.fillMaxWidth().heightIn(min=54.dp).testTag(tag).shadow(if(pressed) 13.dp else 9.dp,RoundedCornerShape(17.dp),ambientColor=TaskGold.copy(alpha=.12f),spotColor=TaskGold.copy(alpha=.08f)).graphicsLayer {scaleX=scale;scaleY=scale}) {
        Box(Modifier.background(Brush.linearGradient(listOf(Color(0xFFFFCE92),Color(0xFFFFBD75)))).drawWithContent {
            drawContent()
            if(shimmer&&!reduced&&enabled) {
                val phase=(time.value%7f)/7f
                if(phase>.7f) {
                    val x=(-.5f+(phase-.7f)/.3f*2f)*size.width
                    drawRect(Brush.linearGradient(listOf(Color.Transparent,Color.White.copy(alpha=.21f),Color.Transparent),Offset(x-80.dp.toPx(),0f),Offset(x+30.dp.toPx(),size.height)))
                }
            }
            if(!enabled) drawRect(TaskNight.copy(alpha=.55f))
        }.padding(horizontal=18.dp,vertical=16.dp),contentAlignment=Alignment.Center) {
            Row(horizontalArrangement=Arrangement.spacedBy(9.dp),verticalAlignment=Alignment.CenterVertically) {
                if(shimmer) Icon(Icons.Outlined.Add,null,Modifier.size(18.dp),tint=Color(0xFF342314))
                Text(label,color=if(enabled) Color(0xFF342314) else TaskSecondary,fontSize=14.sp,fontWeight=FontWeight(650))
            }
            if(shimmer) Icon(Icons.AutoMirrored.Outlined.ArrowForward,null,Modifier.align(Alignment.CenterEnd).size(15.dp),tint=Color(0xFF342314))
        }
    }
}

@Composable
internal fun AnimatedChecklist() {
    val time=taskAnimationTime()
    Canvas(Modifier.size(205.dp,155.dp).testTag("celestial-checklist")) {
        scale(size.width/200f,size.height/154f,pivot=Offset.Zero) {
            val t=time.value
            val c=Offset(100f,76f)
            drawCircle(Brush.radialGradient(listOf(TaskLavender.copy(alpha=.18f),Color.Transparent),c,76f),76f,c)
            drawCircle(TaskLavender.copy(alpha=.15f),61f,c,style=Stroke(.7f,pathEffect=PathEffect.dashPathEffect(floatArrayOf(1f,4f))))
            drawCircle(TaskLavender.copy(alpha=.11f),49f,c,style=Stroke(.7f))
            rotate(-27f,c) {drawOval(TaskLavender.copy(alpha=.25f),Offset(14f,46f),Size(172f,60f),style=Stroke(.7f))}
            fun satellite(radius:Float,angle:Float,r:Float,color:Color) {
                val at=c+Offset(cos(angle)*radius,sin(angle)*radius)
                drawCircle(Brush.radialGradient(listOf(color.copy(alpha=.38f),Color.Transparent),at,7f),7f,at)
                drawCircle(color,r,at)
            }
            satellite(61f,t*(2*PI/32).toFloat()-.8f,2.6f,TaskGold)
            satellite(49f,-t*(2*PI/47).toFloat()+2f,1.8f,TaskLavender)
            satellite(49f,-t*(2*PI/47).toFloat()+4.6f,1.7f,TaskLavender)
            translate(0f,-3f*(1-cos(t*(2*PI/5).toFloat()))) {
                rotate(7f,c) {
                    drawRoundRect(Color(0xFF22233C),Offset(78f,38f),Size(52f,78f),CornerRadius(10f))
                    drawRoundRect(TaskLavender.copy(alpha=.24f),Offset(78f,38f),Size(52f,78f),CornerRadius(10f),style=Stroke(.8f))
                }
                rotate(-8f,c) {
                    drawRoundRect(Brush.linearGradient(listOf(Color(0xFF343052),Color(0xFF171C36)),Offset(74f,36f),Offset(127f,113f)),Offset(74f,36f),Size(53f,77f),CornerRadius(9f))
                    drawRoundRect(TaskLavender.copy(alpha=.65f),Offset(74f,36f),Size(53f,77f),CornerRadius(9f),style=Stroke(.9f))
                    repeat(3) {i ->
                        val y=52f+i*20
                        if(i==0) {
                            val check=Path().apply {moveTo(82f,y+3);lineTo(85f,y+6);lineTo(90f,y)}
                            drawPath(check,TaskGold,style=Stroke(1.6f,cap=StrokeCap.Round,join=StrokeJoin.Round))
                        } else drawRoundRect(TaskLavender.copy(alpha=.58f),Offset(82f,y),Size(8f,8f),CornerRadius(2f),style=Stroke(.9f))
                        drawLine(TaskLavender.copy(alpha=if(i==0) .7f else .35f),Offset(96f,y+4),Offset(118f-i*3,y+4),1.1f,StrokeCap.Round)
                    }
                }
            }
            val pulse=.675f+.325f*cos(t*(2*PI/3.5).toFloat())
            sparkle(Offset(164f,37f),6f,TaskGold.copy(alpha=pulse))
            sparkle(Offset(37f,119f),3.5f,TaskLavender.copy(alpha=pulse))
            listOf(Offset(42f,34f),Offset(153f,118f),Offset(177f,88f),Offset(20f,72f),Offset(137f,18f)).forEachIndexed {i,p->drawCircle(TaskLavender.copy(alpha=.3f+i*.1f),if(i%2==0) .9f else .6f,p)}
        }
    }
}

internal fun DrawScope.sparkle(at:Offset,r:Float,color:Color) {
    val path=Path().apply {moveTo(at.x,at.y-r);quadraticTo(at.x+r*.18f,at.y-r*.18f,at.x+r,at.y);quadraticTo(at.x+r*.18f,at.y+r*.18f,at.x,at.y+r);quadraticTo(at.x-r*.18f,at.y+r*.18f,at.x-r,at.y);quadraticTo(at.x-r*.18f,at.y-r*.18f,at.x,at.y-r);close()}
    drawPath(path,color,style=Stroke(.8f))
}
