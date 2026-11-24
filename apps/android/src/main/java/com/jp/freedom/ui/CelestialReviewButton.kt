package com.jp.freedom.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.launch

private val PortalGold = Color(0xFFFFD08B)
private val PortalGlow = Color(0xFFFFC47F)

@Composable
internal fun CelestialReviewButton(modifier: Modifier = Modifier, onEnter: () -> Unit) {
    val reduced = rememberReducedMotion()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var active by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ -> active = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val breathing: State<Float> = if (active && !reduced) {
        rememberInfiniteTransition(label = "Celestial invitation").animateFloat(
            0f, 1f, infiniteRepeatable(tween(1500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "Golden breath",
        )
    } else remember { mutableFloatStateOf(.3f) }
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 1f else 0f, tween(if (reduced) 0 else 100), label = "Portal press")
    val ripple = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var entering by remember { mutableStateOf(false) }

    // Preserve the existing 112 dp layout footprint; the 62 dp hit target sits 19 dp above the caption.
    Box(modifier.size(112.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center + Offset(0f, 6.dp.toPx())
            val radius = 31.dp.toPx()
            val breath = breathing.value
            val energy = (.09f + breath*.16f + press*.13f + (1-ripple.value)*.12f).coerceAtMost(.42f)
            val halo = radius + (14 + breath*9).dp.toPx()
            drawCircle(Brush.radialGradient(listOf(PortalGlow.copy(alpha = energy), PortalGlow.copy(alpha = energy*.35f), Color.Transparent), c, halo), halo, c)
            drawCircle(PortalGlow.copy(alpha = .02f+breath*.012f), halo, c)
            drawCircle(PortalGlow.copy(alpha = .035f), radius+8.dp.toPx(), c, style = Stroke(.65.dp.toPx()))
            drawCircle(PortalGlow.copy(alpha = .022f), radius+14.dp.toPx(), c, style = Stroke(.5.dp.toPx()))
            if (!reduced && ripple.value < 1f) {
                drawCircle(PortalGlow.copy(alpha = (1-ripple.value)*.20f), radius+ripple.value*23.dp.toPx(), c, style = Stroke(1.dp.toPx()))
            }
        }
        Box(
            Modifier.offset(y = 6.dp).size(62.dp)
                .graphicsLayer { val s = if (reduced) 1f else 1f-press*.06f; scaleX = s; scaleY = s }
                .clip(CircleShape)
                .semantics { contentDescription = "Ver resumen diario" }
                .clickable(interactionSource = interactions, indication = null, enabled = !entering, role = Role.Button) {
                    entering = true
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    scope.launch {
                        if (!reduced) {
                            ripple.snapTo(0f)
                            launch { ripple.animateTo(1f, tween(500, easing = LinearOutSlowInEasing)) }
                        }
                        onEnter()
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val radius = size.minDimension/2
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFFC77F).copy(alpha = .10f), Color(0xFFFFC77F).copy(alpha = .025f), Color.Transparent), center, radius), radius)
                drawCircle(PortalGold, radius-.7.dp.toPx(), style = Stroke(1.4.dp.toPx()))
                sparkle(center+Offset((-2).dp.toPx(), 1.dp.toPx()), 10.dp.toPx(), 1.15.dp.toPx())
                sparkle(center+Offset(10.dp.toPx(), (-10).dp.toPx()), 3.6.dp.toPx(), .9.dp.toPx())
            }
        }
    }
}

private fun DrawScope.sparkle(at: Offset, radius: Float, stroke: Float) {
    val curve = radius*.18f
    val path = Path().apply {
        moveTo(at.x, at.y-radius)
        quadraticTo(at.x+curve, at.y-curve, at.x+radius, at.y)
        quadraticTo(at.x+curve, at.y+curve, at.x, at.y+radius)
        quadraticTo(at.x-curve, at.y+curve, at.x-radius, at.y)
        quadraticTo(at.x-curve, at.y-curve, at.x, at.y-radius)
        close()
    }
    drawPath(path, PortalGold, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
}
