package com.jp.freedom.startup.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.Text
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import android.util.Log
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import com.jp.freedom.ui.rememberReducedMotion
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/** Initialization and routing compose immediately. No minimum animation duration gates readiness. */
@Composable
internal fun CosmicSplashHost(
    ready:Boolean,enabled:Boolean,timeline:SplashTimeline=SplashTimeline.Production,
    reducedMotion:Boolean=rememberReducedMotion(),content:@Composable ()->Unit,
) {
    // TEMP_SPLASH_DIAGNOSTICS: removed after real-launch verification.
    val diagnostic=com.jp.freedom.BuildConfig.DEBUG && (LocalContext.current as? android.app.Activity)?.intent?.getBooleanExtra("splash_diagnostics",false)==true
    val selected=if(diagnostic) SplashTimeline.Cinematic else timeline
    var diagnosticTime by remember {mutableFloatStateOf(0f)}
    var dismissed by rememberSaveable {mutableStateOf(false)}
    val elapsed=remember {Animatable(0f)}
    val exit=remember {Animatable(0f)}
    val fade=remember {Animatable(if(reducedMotion) 0f else 1f)}
    val visible=enabled&&!dismissed
    DisposableEffect(Unit) {
        Log.d("SplashPlayback","[DEBUG-splash] initialized ready=$ready diagnostic=$diagnostic reduced=$reducedMotion")
        onDispose {Log.d("SplashPlayback","[DEBUG-splash] disposed reference=${elapsed.value} exit=${exit.value}")}
    }
    LaunchedEffect(Unit) {
        snapshotFlow { (elapsed.value*10).toInt() }.distinctUntilChanged().collect {
            Log.d("SplashPlayback","[DEBUG-splash] reference=${elapsed.value} ready=$ready exit=${exit.value}")
        }
    }
    LaunchedEffect(diagnostic) {
        if(diagnostic) {
            val start=withFrameNanos {it}
            while(isActive) withFrameNanos { diagnosticTime=(it-start)/1_000_000_000f }
        }
    }
    val owner=LocalLifecycleOwner.current
    var active by remember {mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))}
    DisposableEffect(owner) {
        val observer=LifecycleEventObserver {_,_->active=owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)}
        owner.lifecycle.addObserver(observer)
        onDispose {owner.lifecycle.removeObserver(observer)}
    }
    LaunchedEffect(visible,reducedMotion,selected,active) {
        if(!visible||!active) return@LaunchedEffect
        Log.d("SplashPlayback","[DEBUG-splash] start reference=${elapsed.value} active=$active")
        try {
        if(reducedMotion) {
            elapsed.snapTo(4.5f)
            fade.animateTo(1f,tween(120))
        } else {
            val remaining=(1f-elapsed.value/SplashVisualConfiguration.ReferenceSeconds).coerceIn(0f,1f)
            elapsed.animateTo(SplashVisualConfiguration.ReferenceSeconds,tween((selected.durationMillis*remaining).toInt(),easing=LinearEasing))
        }
        Log.d("SplashPlayback","[DEBUG-splash] completed reference=${elapsed.value}")
        } finally { Log.d("SplashPlayback","[DEBUG-splash] clock ended reference=${elapsed.value}") }
    }
    LaunchedEffect(ready,visible,reducedMotion,diagnostic) {
        if(visible&&ready&&!diagnostic) {
            Log.d("SplashPlayback","[DEBUG-splash] navigation exit reference=${elapsed.value}")
            exit.animateTo(1f,tween(if(reducedMotion) 120 else 400,easing=FastOutSlowInEasing))
            dismissed=true
        }
    }
    Box(Modifier.fillMaxSize()) {
        Box(if(visible) Modifier.clearAndSetSemantics {} else Modifier) {content()}
        if(visible) CosmicSplashScene(
            elapsedSeconds={elapsed.value},exitProgress={exit.value},reducedMotion=reducedMotion,
            modifier=Modifier.fillMaxSize()
                .pointerInput(Unit) {awaitPointerEventScope {while(true) awaitPointerEvent().changes.forEach {it.consume()}}}
                .clearAndSetSemantics {contentDescription="Tally is opening"},
            entranceOpacity={fade.value},
        )
        if(diagnostic&&visible) {
            Column(Modifier.align(Alignment.TopCenter).padding(top=40.dp).background(Color(0xEE151525)).padding(12.dp)) {
                Text("SPLASH DIAGNOSTICS · navigation disabled",color=Color.White,fontSize=13.sp)
                Text("elapsed: %.2fs · progress: %.1f%%".format(diagnosticTime,elapsed.value/4.5f*100),color=Color.White,fontSize=13.sp)
                Text(if(diagnosticTime>=10f) "10-second hold verified" else "Holding for at least 10 seconds",color=Color.Yellow,fontSize=12.sp)
                Box(Modifier.size(16.dp).graphicsLayer {translationX=kotlin.math.sin(diagnosticTime*3)*80.dp.toPx()}.background(Color.Magenta))
            }
        }
    }
}
