package com.jp.freedom.focus.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import com.jp.freedom.ui.*
import kotlin.math.*

internal const val MAX_SESSION_MINUTES=720
internal fun orbitRange(minutes:Int)=max(120,((minutes+119)/120)*120)
internal fun orbitMinutes(angle:Float,range:Int)=((angle/(2*PI)*range/5).roundToInt()*5).coerceIn(5,range)
internal fun boundedOrbitAngle(previous:Float,raw:Float,accumulated:Float):Float {
    var delta=raw-previous
    if(delta>PI) delta-=(2*PI).toFloat()
    if(delta< -PI) delta+=(2*PI).toFloat()
    return (accumulated+delta).coerceIn(0f,(2*PI).toFloat())
}

@Composable
internal fun CelestialDurationSelector(minutes:Int,range:Int,onChange:(Int)->Unit) {
    var dragging by remember {mutableStateOf(false)}
    val current by rememberUpdatedState(minutes)
    val change by rememberUpdatedState(onChange)
    val haptic=LocalHapticFeedback.current
    val reduced=rememberReducedMotion()
    val animated by animateFloatAsState(minutes.toFloat(),tween(if(dragging||reduced) 0 else 400),label="Selected orbital duration")
    val displayed=if(dragging) minutes.toFloat() else animated
    Box(Modifier.size(250.dp).testTag("celestial-duration-dial")
        .semantics {
            contentDescription="Session duration, $minutes minutes. Orbit range $range minutes."
            progressBarRangeInfo=ProgressBarRangeInfo(minutes.toFloat(),1f..range.toFloat(),0)
            setProgress {requested->change(if(requested<=1f) 1 else (requested/5).roundToInt().times(5).coerceIn(5,range));true}
        }
        .pointerInput(range) {
            awaitEachGesture {
                val down=awaitFirstDown(requireUnconsumed=false)
                val center=Offset(size.width/2f,size.height/2f)
                val scale=size.width/250f
                if(abs((down.position-center).getDistance()-91f*scale)<=20f*scale) {
                    fun angle(at:Offset):Float {val d=at-center;val a=atan2(d.x,-d.y);return if(a<0) a+(2*PI).toFloat() else a}
                    var previous=angle(down.position)
                    var accumulated=if(current>range/2 && (previous<.25f||previous>6f)) (2*PI).toFloat() else previous
                    var lastApplied=current
                    fun applyAngle() {val next=orbitMinutes(accumulated,range);if(next!=lastApplied) {lastApplied=next;change(next);haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)}}
                    dragging=true
                    down.consume()
                    applyAngle()
                    try {
                        do {
                            val event=awaitPointerEvent()
                            val pointer=event.changes.firstOrNull {it.id==down.id} ?: break
                            if(pointer.pressed||pointer.previousPressed) {
                                val raw=angle(pointer.position)
                                accumulated=boundedOrbitAngle(previous,raw,accumulated)
                                previous=raw
                                applyAngle()
                                pointer.consume()
                            }
                        } while(event.changes.any {it.id==down.id&&it.pressed})
                    } finally {dragging=false}
                }
            }
        },contentAlignment=Alignment.Center) {
        OrbitArtwork((displayed/range).coerceIn(0f,1f),false,Modifier.fillMaxSize())
        Column(horizontalAlignment=Alignment.CenterHorizontally) {
            val value=displayed.roundToInt().coerceAtLeast(1)
            Text(durationNumber(value),color=CosmicIvory,fontSize=if(value%60!=0&&value>60) 48.sp else 55.sp,lineHeight=63.sp,letterSpacing=(-3).sp,fontWeight=FontWeight(430),style=MaterialTheme.typography.displayMedium.copy(fontFeatureSettings="tnum"))
            Text(durationUnit(value),color=CosmicLavender,fontSize=9.sp,lineHeight=14.sp,letterSpacing=2.sp)
            Text("Drag the orbit to adjust",Modifier.padding(top=13.dp),color=CosmicMuted,fontSize=10.sp,lineHeight=15.sp)
        }
    }
}

@Composable
internal fun OrbitalCountdown(remainingMillis:Long,totalMillis:Long) {
    val remaining=remainingMillis.coerceAtLeast(0)/1000
    val value=if(remaining>=3600) "%d:%02d:%02d".format(remaining/3600,(remaining/60)%60,remaining%60) else "%02d:%02d".format(remaining/60,remaining%60)
    BoxWithConstraints(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center) {
    val diameter=minOf(maxWidth,300.dp)
    val fontScale=LocalDensity.current.fontScale
    val countdownSize=minOf(if(value.length>5) 41f else 51f,diameter.value*.66f/(value.length*.62f*fontScale))
    Box(Modifier.size(diameter).testTag("orbital-countdown"),contentAlignment=Alignment.Center) {
        OrbitArtwork((remainingMillis.toFloat()/totalMillis.coerceAtLeast(1)).coerceIn(0f,1f),true,Modifier.fillMaxSize())
        Column(horizontalAlignment=Alignment.CenterHorizontally) {
            Text(value,color=CosmicIvory,fontSize=countdownSize.sp,lineHeight=64.sp,letterSpacing=(-2.5).sp,fontWeight=FontWeight(430),style=MaterialTheme.typography.displayMedium.copy(fontFeatureSettings="tnum"))
            Text("TIME REMAINING",color=CosmicLavender,fontSize=10.sp,letterSpacing=2.sp)
        }
    }
    }
}

@Composable
private fun OrbitArtwork(progress:Float,active:Boolean,modifier:Modifier) {
    val time=rememberCosmicAnimationTime()
    Canvas(modifier) {
        val base=if(active) 300f else 250f
        scale(size.minDimension/base,pivot=Offset.Zero) {
            val c=Offset(base/2,base/2)
            val outer=if(active) 140f else 116f
            val secondary=if(active) 128f else 105f
            val radius=if(active) 112f else 91f
            val t=time.value
            drawCircle(Brush.radialGradient(listOf(CosmicLavender.copy(alpha=.14f),CosmicLavender.copy(alpha=.04f),Color.Transparent),c,base/2),base/2,c)
            drawCircle(CosmicLavender.copy(alpha=.17f),outer,c,style=Stroke(.7f,pathEffect=PathEffect.dashPathEffect(floatArrayOf(1f,4f))))
            drawCircle(CosmicLavender.copy(alpha=.13f),secondary,c,style=Stroke(.7f))
            drawCircle(CosmicLavender.copy(alpha=.17f),radius,c,style=Stroke(4f))
            drawCircle(CosmicLavender.copy(alpha=.07f),radius-11,c,style=Stroke(.7f))
            repeat(60) {i->
                val angle=i*(2*PI/60).toFloat()
                val v=Offset(sin(angle),-cos(angle))
                drawLine(CosmicLavender.copy(alpha=if(i%5==0) .38f else .13f),c+v*(radius+if(i%5==0) 7f else 9f),c+v*(radius+12f),if(i%5==0) .9f else .65f)
            }
            repeat(4) {i->val a=i*(PI/2).toFloat();val v=Offset(sin(a),-cos(a));drawLine(CosmicLavender.copy(alpha=.35f),c+v*(outer-2),c+v*(outer+3),.8f)}
            if(progress>0) rotate(-90f,c) {
                drawArc(if(active) Brush.sweepGradient(listOf(CosmicGold,CosmicGold),c) else Brush.sweepGradient(0f to Color(0xFFA78CE5),(progress*.55f) to Color(0xFFD1BAFA),progress to CosmicGold,1f to CosmicGold,center=c),0f,360f*progress,false,c-Offset(radius,radius),Size(radius*2,radius*2),style=Stroke(3f,cap=StrokeCap.Round))
            }
            fun satellite(r:Float,a:Float,core:Float,color:Color) {
                val at=c+Offset(sin(a),-cos(a))*r
                drawCircle(Brush.radialGradient(listOf(color.copy(alpha=.3f),Color.Transparent),at,7f),7f,at)
                drawCircle(color,core,at)
            }
            satellite(secondary,t*(2*PI/39).toFloat()+.7f,2f,CosmicLavender)
            satellite(outer,-t*(2*PI/53).toFloat()+2.3f,1.7f,Color(0xFFA1B8FF))
            satellite(outer,-t*(2*PI/53).toFloat()+4.5f,1.1f,Color(0xFFA1B8FF))
            val a=progress*(2*PI).toFloat()
            val star=c+Offset(sin(a),-cos(a))*radius
            val pulse=.65f+.35f*cos(t*(2*PI/3).toFloat())
            drawCircle(Brush.radialGradient(listOf(CosmicGold.copy(alpha=.14f*pulse),Color.Transparent),star,15f),15f,star)
            drawCircle(CosmicGold.copy(alpha=.35f*pulse),9f,star,style=Stroke(.8f))
            drawCircle(Color(0xFFFFD08D),4.7f,star)
        }
    }
}

internal fun durationNumber(minutes:Int)=when {minutes<60->"$minutes";minutes%60==0->"${minutes/60}";else->"${minutes/60}:${(minutes%60).toString().padStart(2,'0')}"}
internal fun durationUnit(minutes:Int)=when {minutes<60->"MINUTES";minutes==60->"HOUR";minutes%60==0->"HOURS";else->"HOURS · MINUTES"}
internal fun sessionDurationLabel(minutes:Int)=when {minutes<60->"$minutes min";minutes%60==0->"${minutes/60} h";else->"${minutes/60} h ${minutes%60} min"}
