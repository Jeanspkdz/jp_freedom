package com.jp.freedom.startup.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jp.freedom.ui.LocalCosmicRenderingEnabled
import com.jp.freedom.ui.rememberReducedMotion

internal val SplashReferenceSeconds = SemanticsPropertyKey<Float>("Splash reference seconds")

/** Load app state concurrently, then play the entrance on the visible, prepared surface. */
@Composable
internal fun CosmicSplashHost(
    ready: Boolean, enabled: Boolean, timeline: SplashTimeline = SplashTimeline.Production,
    reducedMotion: Boolean = rememberReducedMotion(), canAnimate: Boolean = true,
    content: @Composable () -> Unit,
) {
    var dismissed by rememberSaveable { mutableStateOf(false) }
    var assetsReady by remember { mutableStateOf(false) }
    val elapsed = remember { Animatable(0f) }
    val exit = remember { Animatable(0f) }
    val fade = remember { Animatable(if (reducedMotion) 0f else 1f) }
    val visible = enabled && !dismissed
    val diagnostic = rememberSplashDiagnostics({elapsed.value},ready,canAnimate)
    val selectedTimeline = if(diagnostic) SplashTimeline.Cinematic else timeline
    val owner = LocalLifecycleOwner.current
    var active by remember { mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, _ -> active = owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(visible, reducedMotion, selectedTimeline, active, canAnimate, assetsReady) {
        if (!visible || !active || !canAnimate || (!reducedMotion && !assetsReady)) return@LaunchedEffect
        // Native removal and resource upload precede the first animated reference frame.
        withFrameNanos { }
        if (reducedMotion) {
            elapsed.snapTo(SplashVisualConfiguration.ReferenceSeconds)
            fade.animateTo(1f, tween(120))
        } else {
            val remaining = (1f - elapsed.value / SplashVisualConfiguration.ReferenceSeconds).coerceIn(0f, 1f)
            elapsed.animateTo(SplashVisualConfiguration.ReferenceSeconds,
                tween((selectedTimeline.durationMillis * remaining).toInt(), easing = LinearEasing))
        }
    }
    val entranceComplete by remember(reducedMotion) {
        derivedStateOf { reducedMotion || elapsed.value >= SplashVisualConfiguration.ReferenceSeconds }
    }
    LaunchedEffect(ready, visible, reducedMotion, entranceComplete, active, canAnimate, diagnostic) {
        if (visible && ready && entranceComplete && active && canAnimate && !diagnostic) {
            exit.animateTo(1f, tween(if (reducedMotion) 120 else 400, easing = FastOutSlowInEasing))
            dismissed = true
        }
    }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalCosmicRenderingEnabled provides !visible) {
            Box((if (visible) Modifier.clearAndSetSemantics {} else Modifier)
                .graphicsLayer { alpha = if (visible) 0f else 1f }) { content() }
        }
        if (visible) CosmicSplashScene(
            elapsedSeconds = { elapsed.value }, exitProgress = { exit.value }, reducedMotion = reducedMotion,
            onVisualReady = { assetsReady = true }, entranceOpacity = { fade.value },
            modifier = Modifier.fillMaxSize()
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } }
                .clearAndSetSemantics {
                    contentDescription = "Tally is opening"
                    this[SplashReferenceSeconds] = elapsed.value
                },
        )
        if(diagnostic&&visible) SplashDiagnosticOverlay {elapsed.value}
    }
}
