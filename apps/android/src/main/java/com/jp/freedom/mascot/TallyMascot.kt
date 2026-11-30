package com.jp.freedom.mascot

import android.content.Context
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jp.freedom.ui.rememberReducedMotion
import kotlin.math.*

/** Native vector puppet, with independent tail, flippers, face and event choreography. */
@Composable
fun TallyMascot(
    modifier: Modifier = Modifier,
    size: Dp = 112.dp,
    mood: MascotMood = MascotMood.CURIOUS,
    reaction: MascotReaction? = null,
    eventKey: String? = null,
    reducedMotion: Boolean = rememberReducedMotion(),
) {
    val context = LocalContext.current.applicationContext
    val history = remember(context) { context.getSharedPreferences("tally-mascot", Context.MODE_PRIVATE) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val view = LocalView.current
    var resumed by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    var visible by remember { mutableStateOf(false) }
    val reduced = reducedMotion
    var seconds by remember { mutableFloatStateOf(0f) }
    var playing by remember { mutableStateOf<MascotReaction?>(null) }
    var reactionTime by remember { mutableFloatStateOf(0f) }
    var seenKey by remember { mutableStateOf<String?>(null) }
    val art = remember { CometArt() }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ -> resumed = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(reaction, eventKey, resumed, visible) {
        if (!resumed || !visible || reaction == null || eventKey == null || seenKey == eventKey) return@LaunchedEffect
        seenKey = eventKey
        val events = MascotEventHistory(history.getString("events", "").orEmpty().split('\n').filter { it.isNotEmpty() })
        if (events.claim(eventKey)) {
            history.edit().putString("events", events.snapshot().joinToString("\n")).apply()
            playing = reaction
            reactionTime = 0f
        }
    }
    // A single draw clock, stopped when hidden/backgrounded. No infinite transition on idle screens.
    LaunchedEffect(resumed, visible, reduced) {
        if (!resumed || !visible) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val frame = withInfiniteAnimationFrameNanos { it }
            val dt = ((frame - last) / 1_000_000_000f).coerceIn(0f, .05f)
            last = frame
            if (!reduced) seconds += dt
            if (playing != null) {
                reactionTime += dt
                if (reactionTime >= playing!!.seconds) playing = null
            }
            // In reduced motion we only need frames while acknowledging an action.
            if (reduced && playing == null) break
        }
    }
    // Reduced-motion acknowledgments still expire without starting a continuous draw loop.
    LaunchedEffect(playing, reduced) {
        if (reduced && playing != null) {
            kotlinx.coroutines.delay((playing!!.seconds * 1000).toLong())
            playing = null
        }
    }
    Canvas(modifier.size(size).testTag("tally-mascot").onGloballyPositioned { coordinates ->
        val bounds = coordinates.boundsInWindow()
        visible = bounds.width > 0f && bounds.height > 0f && bounds.overlaps(Rect(0f, 0f, view.width.toFloat(), view.height.toFloat()))
    }.semantics {
        contentDescription = "Tally, your comet companion"
        stateDescription = playing?.name?.lowercase() ?: mood.description
    }.clickable(enabled = mood != MascotMood.SLEEPING, role = Role.Button, onClickLabel = "Greet Tally") {
        // Touch never interrupts the current achievement or launches the domain action.
        if (playing == null && mood != MascotMood.SLEEPING) {
            playing = MascotReaction.WAVE
            reactionTime = 0f
        }
    }) {
        val motion = if (reduced) 0f else seconds
        withTransform({
            val fit = min(this@Canvas.size.width / 640f, this@Canvas.size.height / 480f)
            translate((this@Canvas.size.width - 640f * fit) / 2, (this@Canvas.size.height - 480f * fit) / 2)
            scale(fit, fit, Offset.Zero)
        }) { art.draw(this, motion, if(playing == MascotReaction.WAKE || playing == MascotReaction.ACKNOWLEDGE) MascotMood.HAPPY else mood, playing, if (reduced) 0f else reactionTime, reduced) }
    }
}

private val Lavender = Color(0xFFC9B5FF)
private val Purple = Color(0xFFA78CE5)
private val Deep = Color(0xFF6357B5)
private val Cream = Color(0xFFFFF4E0)
private val Gold = Color(0xFFFFD08D)
private val Ink = Color(0xFF2A1B4D)

private class CometArt {
    private fun path(d: String) = PathParser().parsePathString(d).toPath()
    private val body = path("M128 166 C215 141 283 164 316 186 C370 165 438 177 470 219 C506 265 480 311 426 330 C377 348 326 334 286 339 C264 342 247 354 247 348 C250 333 265 322 280 315 C207 314 143 339 94 377 C103 324 150 283 194 258 C142 254 112 264 73 282 C129 237 190 228 233 211 C203 184 161 174 128 166 Z")
    private val fin = path("M359 289 C339 257 306 268 311 289 C316 308 344 310 362 303 C368 299 366 293 359 289 Z")
    private val farFin = path("M465 266 C481 224 505 226 510 244 C515 264 491 287 473 286 Z")
    private val smile = path("M418 280 Q436 282 449 269 C460 305 431 322 418 280 Z")
    private val tongue = path("M425 299 Q436 289 449 294 C444 312 432 312 425 299 Z")
    private val cloud = path("M295 347 C263 345 260 319 286 311 C285 281 325 278 339 299 C355 274 399 279 409 305 C438 285 473 306 464 330 C500 342 473 367 437 365 L314 365 C297 365 286 357 295 347 Z")
    private val bookLeft = path("M338 289 Q365 279 390 296 L390 351 Q366 335 338 341 Z")
    private val bookRight = path("M390 296 Q418 278 446 286 L446 338 Q417 334 390 351 Z")
    private val cometBrush = Brush.linearGradient(listOf(Deep, Purple, Lavender, Color(0xFFF1C5EA), Cream), Offset(135f, 163f), Offset(454f, 326f))
    private val finBrush = Brush.linearGradient(listOf(Cream, Lavender, Purple), Offset(320f, 268f), Offset(354f, 310f))
    private val tailBrush = Brush.linearGradient(listOf(Deep.copy(alpha=.08f), Purple, Lavender), Offset(82f, 174f), Offset(320f, 265f))
    private val tail = Path()
    private val detail = Path()

    fun draw(scope: DrawScope, t: Float, mood: MascotMood, reaction: MascotReaction?, rt: Float, reduced: Boolean) = with(scope) {
        val resting = mood == MascotMood.RESTING || mood == MascotMood.SLEEPING
        val excited = reaction == MascotReaction.CELEBRATE
        val focused = mood == MascotMood.FOCUSED
        val wave = if (reduced) 0f else sin(t * 2.7f)
        val intensity = if (focused || resting) .32f else 1f
        val p = if (reaction == null) 0f else (rt / reaction.seconds).coerceIn(0f, 1f)
        val arc = if (reduced) 0f else sin(p * PI).toFloat()
        val moveX = if (reaction == MascotReaction.LAUNCH && !reduced) sin(p * 2 * PI).toFloat() * 27 else 0f
        val moveY = if (excited) -arc * 30 else if(reaction == MascotReaction.WAKE) -arc * 12 else if(reaction == MascotReaction.ACKNOWLEDGE) arc * 8 else 0f
        withTransform({
            translate(moveX, sin(t * 1.55f) * 5 * intensity + moveY)
            rotate(sin(t * 1.55f) * 2 * intensity + if(excited) sin(p * 2 * PI).toFloat() * 11 else 0f, Offset(355f,260f))
            val breathing = if(resting && !reduced) sin(t * 1.3f) * .008f else 0f
            val stretch = if(reaction == MascotReaction.WAKE) arc * .045f else 0f
            scale(1f + breathing, 1f + breathing + stretch, Offset(380f,280f))
        }) {
            if (resting) { drawPath(cloud, Brush.verticalGradient(listOf(Lavender.copy(alpha=.6f), Deep.copy(alpha=.6f)), 285f, 370f)) }
            rotate(-wave * 12 * intensity + if(reaction == MascotReaction.WAVE) sin(p * 6 * PI).toFloat() * 19 else 0f, Offset(475f, 267f)) {
                drawPath(farFin, finBrush); drawPath(farFin, Cream.copy(alpha=.65f), style=Stroke(2f))
            }
            // Each lobe deforms along a different phase, trailing behind the body.
            val a = sin(t * 2.7f - .5f) * 12 * intensity
            val b = sin(t * 2.7f - 1.3f) * 18 * intensity
            tail.reset(); tail.moveTo(335f,203f)
            tail.cubicTo(275f,139f+a,198f,126f+b,121f,137f+b)
            tail.cubicTo(184f,142f+b,230f,155f+a,251f,179f)
            tail.cubicTo(198f,193f+a,143f,213f+b,106f,244f+b)
            tail.cubicTo(181f,221f+b,238f,237f+a,307f,256f); tail.close()
            drawPath(tail,tailBrush)
            tail.reset(); tail.moveTo(316f,279f)
            tail.cubicTo(236f,267f-a,149f,315f-b,94f,377f-b)
            tail.cubicTo(88f,404f-b,106f,418f-b,143f,422f-b)
            tail.cubicTo(111f,410f-b,107f,398f-b,122f,385f-b)
            tail.cubicTo(186f,346f-b,250f,350f-a,302f,328f);tail.close()
            drawPath(tail,tailBrush)
            drawPath(body, Gold.copy(alpha=.05f), style=Stroke(12f))
            drawPath(body, cometBrush)
            drawPath(body, Brush.linearGradient(listOf(Lavender,Cream),Offset(145f,166f),Offset(470f,330f)), style=Stroke(2f))
            clipPath(body) {
                drawCircle(Brush.radialGradient(listOf(Cream.copy(alpha=.8f),Cream.copy(alpha=0f)),Offset(439f,303f),105f),105f,Offset(439f,303f))
                for(i in 0..16) drawCircle(Cream.copy(alpha=.45f), if(i%3==0) 1.5f else .8f,Offset(173f+(i*43%178),204f+(i*29%99)))
            }
            star(391f,213f,16f,Cream)
            star(208f,294f,7f,Gold)
            if (!resting) {
                rotate(wave * 14 * intensity,Offset(357f,292f)) {drawPath(fin,finBrush);drawPath(fin,Cream.copy(alpha=.65f),style=Stroke(2f))}
            }
            val sleeping = mood == MascotMood.SLEEPING
            val smiling = mood == MascotMood.HAPPY || excited || reaction == MascotReaction.WAVE
            val blink = !reduced && t % 5.7f in 4.9f..5.07f
            if(sleeping || smiling || blink) {
                eyeCurve(383f,267f,24f,!sleeping&&!blink)
                eyeCurve(447f,248f,20f,!sleeping&&!blink)
            } else {
                rotate(-19f,Offset(395f,265f)) {drawOval(Ink,Offset(382f,245f),Size(26f,40f));drawOval(Cream,Offset(387f,250f),Size(8f,11f))}
                rotate(-19f,Offset(456f,247f)) {drawOval(Ink,Offset(445f,229f),Size(22f,36f));drawOval(Cream,Offset(449f,233f),Size(7f,10f))}
            }
            when {
                mood == MascotMood.SURPRISED || mood == MascotMood.THINKING -> {
                    drawOval(Ink,Offset(426f,285f),Size(10f,13f))
                    if(mood==MascotMood.THINKING) {star(480f,189f,5f,Gold);drawCircle(Gold,3f,Offset(492f,176f));drawCircle(Gold,5f,Offset(505f,162f))}
                }
                mood==MascotMood.RESTING && !reduced && t % 9f in 6.5f..7.6f -> {
                    drawOval(Ink,Offset(425f,283f),Size(13f,18f))
                }
                sleeping || focused || mood==MascotMood.RESTING -> {
                    detail.reset();detail.moveTo(419f,287f);detail.quadraticTo(432f,297f,444f,281f)
                    drawPath(detail,Ink,style=Stroke(3f,cap=StrokeCap.Round))
                }
                else -> {drawPath(smile,Color(0xFF70244E));drawPath(tongue,Color(0xFFFF809B))}
            }
            if(focused && !smiling) {
                drawLine(Ink,Offset(382f,240f),Offset(401f,244f),3f,StrokeCap.Round)
                drawLine(Ink,Offset(444f,225f),Offset(460f,218f),3f,StrokeCap.Round)
            }
            for(x in listOf(380f,387f,470f,477f)) drawLine(Color(0xFFF38C9A),Offset(x,if(x<400) 291f else 275f),Offset(x-2,if(x<400) 296f else 280f),3.5f,StrokeCap.Round)
            if(focused) {
                drawPath(bookLeft,Deep);drawPath(bookRight,Color(0xFF473A79));drawPath(bookLeft,Lavender,style=Stroke(2f));drawPath(bookRight,Lavender,style=Stroke(2f));star(416f,313f,9f,Gold)
                drawLine(Cream.copy(alpha=.7f),Offset(345f,287f),Offset(385f,297f),3f)
            }
            if(sleeping) {
                for(i in 0..2) {
                    val y=188f-i*17 - if(reduced) 0f else sin(t+i)*3
                    val x=460f+i*13
                    val s=5f+i*1.5f
                    drawLine(Lavender,Offset(x,y),Offset(x+s,y),2f,StrokeCap.Round)
                    drawLine(Lavender,Offset(x+s,y),Offset(x,y+s),2f,StrokeCap.Round)
                    drawLine(Lavender,Offset(x,y+s),Offset(x+s,y+s),2f,StrokeCap.Round)
                }
            }
            if(excited) for(i in 0..5) {
                val angle = i*1.03f
                val radius = 74f + arc*42f
                star(378f+cos(angle)*radius,250f+sin(angle)*radius,5f+arc*3f,if(i%2==0) Gold else Lavender)
            }
            if(reaction==MascotReaction.LAUNCH) for(i in 0..2) drawLine(Gold.copy(alpha=.55f),Offset(74f,252f+i*19),Offset(118f+arc*26,242f+i*19),3f,StrokeCap.Round)
        }
    }

    private fun DrawScope.eyeCurve(x: Float,y: Float,w: Float,happy: Boolean) {
        detail.reset();detail.moveTo(x,y);detail.quadraticTo(x+w/2,y+(if(happy) -12f else 10f),x+w,y-5f)
        drawPath(detail,Ink,style=Stroke(4f,cap=StrokeCap.Round))
    }
    private fun DrawScope.star(x:Float,y:Float,r:Float,color:Color) {
        detail.reset();detail.moveTo(x,y-r);detail.quadraticTo(x+r*.2f,y-r*.2f,x+r,y)
        detail.quadraticTo(x+r*.2f,y+r*.2f,x,y+r);detail.quadraticTo(x-r*.2f,y+r*.2f,x-r,y)
        detail.quadraticTo(x-r*.2f,y-r*.2f,x,y-r);detail.close();drawPath(detail,color)
    }
}
