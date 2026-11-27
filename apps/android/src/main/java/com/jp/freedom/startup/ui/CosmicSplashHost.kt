package com.jp.freedom.startup.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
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
    var dismissed by rememberSaveable {mutableStateOf(false)}
    val elapsed=remember {Animatable(0f)}
    val exit=remember {Animatable(0f)}
    val fade=remember {Animatable(if(reducedMotion) 0f else 1f)}
    val visible=enabled&&!dismissed
    val owner=LocalLifecycleOwner.current
    var active by remember {mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))}
    DisposableEffect(owner) {
        val observer=LifecycleEventObserver {_,_->active=owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)}
        owner.lifecycle.addObserver(observer)
        onDispose {owner.lifecycle.removeObserver(observer)}
    }
    LaunchedEffect(visible,reducedMotion,timeline,active) {
        if(!visible||!active) return@LaunchedEffect
        if(reducedMotion) {
            elapsed.snapTo(4.5f)
            fade.animateTo(1f,tween(120))
        } else {
            val remaining=(1f-elapsed.value/SplashVisualConfiguration.ReferenceSeconds).coerceIn(0f,1f)
            elapsed.animateTo(SplashVisualConfiguration.ReferenceSeconds,tween((timeline.durationMillis*remaining).toInt(),easing=LinearEasing))
        }
    }
    LaunchedEffect(ready,visible,reducedMotion) {
        if(visible&&ready) {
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
    }
}
