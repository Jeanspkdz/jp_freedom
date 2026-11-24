package com.jp.freedom.onboarding

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jp.freedom.domain.FocusArea
import java.time.LocalTime
import kotlin.math.*
import kotlin.random.Random

private val Lavender = Color(0xFFB39DDB)
private val Blue = Color(0xFF839EDD)
private data class Star(val x: Float, val y: Float, val radius: Float, val alpha: Float)
private data class Dust(val x: Float, val y: Float, val radius: Float, val alpha: Float)

/** Static geometry/textures are cached; frame reads happen inside drawing, not application state. */
@Composable
internal fun CosmicScene(step: Int, minutes: Int, areas: List<FocusArea>, time: LocalTime, timeLabel: String, entering: Boolean, reduced: Boolean, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lowMemory = remember { (context.getSystemService(android.content.Context.ACTIVITY_SERVICE) as android.app.ActivityManager).isLowRamDevice }
    val stars = remember { Random(71).let { r -> List(if (lowMemory) 90 else 180) { Star(r.nextFloat(), r.nextFloat(), .3f + r.nextFloat() * .65f, .15f + r.nextFloat() * .55f) } } }
    val dust = remember {
        val r = Random(19)
        List(if (lowMemory) 900 else 2600) { i ->
            val distance = r.nextFloat().pow(.65f)
            val angle = distance * 9f + (i % 2) * PI.toFloat() + r.nextFloat() * .55f
            Dust(cos(angle) * distance + (r.nextFloat() - .5f) * .12f, sin(angle) * distance + (r.nextFloat() - .5f) * .12f, .25f + r.nextFloat() * .75f, (1f - distance * .7f) * r.nextFloat())
        }
    }
    val galaxyStyle = remember { com.jp.freedom.ui.GalaxyStyle(.5f, .43f, .46f, .43f, -23f, 3f, 1f, if (lowMemory) 7000 else 16000) }
    val galaxyRenderer = remember { com.jp.freedom.ui.GalaxyRenderer(galaxyStyle, 71, calm = true) }
    val textures = remember { listOf(planetTexture(false), planetTexture(true)) }
    val areaTones = remember { mutableMapOf<String, Int>() }
    areas.forEach { area ->
        if (area.id !in areaTones) {
            val occupied = areas.filter { it.id != area.id }.mapNotNull { areaTones[it.id] }
            areaTones[area.id] = (0..1).first { it !in occupied }
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var active by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ -> active = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val phase: State<Float> = if (!reduced && active) {
        rememberInfiniteTransition(label = "cosmic drift").animateFloat(
            0f, 1f, infiniteRepeatable(tween(120_000, easing = LinearEasing)), label = "orbital phase",
        )
    } else remember { mutableFloatStateOf(0f) }
    var touch by remember { mutableStateOf(Offset.Zero) }
    val px by animateFloatAsState(if (reduced) 0f else touch.x, spring(stiffness = 45f), label = "parallax x")
    val py by animateFloatAsState(if (reduced) 0f else touch.y, spring(stiffness = 45f), label = "parallax y")
    val target by animateFloatAsState(minutes / 720f, tween(if (reduced) 0 else 400), label = "target orbit")
    val rhythm = remember { Animatable(time.toSecondOfDay() / 86400f) }
    LaunchedEffect(time) {
        val next = time.toSecondOfDay() / 86400f
        val shortest = ((next - rhythm.value + 1.5f) % 1f) - .5f
        rhythm.animateTo(rhythm.value + shortest, tween(if (reduced) 0 else 450))
    }
    val zoom by animateFloatAsState(if (entering) 1.18f else 1f, tween(if (reduced) 0 else 600), label = "gateway")
    Box(modifier.clipToBounds().pointerInput(reduced) {
        if (!reduced) awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                val point = event.changes.firstOrNull()
                touch = if (point?.pressed == true) Offset((point.position.x / size.width - .5f) * 12f, (point.position.y / size.height - .5f) * 10f) else Offset.Zero
                // Observe only: scrolling and accessibility keep ownership of gestures.
            }
        }
    }) {
        Canvas(Modifier.fillMaxSize()) {
            val p = phase.value
            drawRect(Brush.radialGradient(listOf(Lavender.copy(alpha = .10f), Color.Transparent), Offset(size.width * .65f + px * 2, size.height * .25f + py), size.width * .65f))
            stars.forEachIndexed { i, star ->
                val twinkle = if (reduced) 1f else .76f + .24f * sin(p * 100f + i)
                val at = Offset(star.x * size.width + px * .2f, star.y * size.height * .9f + py * .2f)
                drawCircle(Color(0xFFDDD6F3).copy(alpha = star.alpha * twinkle), star.radius * density, at)
                if (i % 47 == 0) {
                    drawLine(Lavender.copy(alpha = .4f), at - Offset(4.dp.toPx(), 0f), at + Offset(4.dp.toPx(), 0f), .5.dp.toPx())
                    drawLine(Lavender.copy(alpha = .4f), at - Offset(0f, 4.dp.toPx()), at + Offset(0f, 4.dp.toPx()), .5.dp.toPx())
                }
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val navy = Color(0xFF10182B)
            drawRect(Brush.horizontalGradient(listOf(navy, Color.Transparent, Color.Transparent, navy), startX = 0f, endX = size.width))
            drawRect(Brush.verticalGradient(0f to navy, .18f to Color.Transparent, .7f to Color.Transparent, 1f to navy))
        }
        AnimatedContent(step, transitionSpec = { fadeIn(tween(if (reduced) 0 else 550)) togetherWith fadeOut(tween(if (reduced) 0 else 450)) }, label = "cosmic journey") { scene ->
            Box(Modifier.fillMaxSize()) {
                Canvas(Modifier.fillMaxSize()) {
                    val center = Offset(size.width * .5f + px, size.height * .43f + py)
                    val unit = min(size.width, size.height * 1.55f)
                    val p = phase.value
                    fun galaxy(alpha: Float) {
                        galaxyRenderer.draw(this, galaxyStyle.copy(brightness = alpha), p * 120f, Offset(px, py))
                    }
                    fun orbit(rx: Float, ry: Float, alpha: Float = .2f) {
                        rotate(-20f, center) { drawOval(Lavender.copy(alpha = alpha), center - Offset(rx, ry), Size(rx * 2, ry * 2), style = Stroke(.65.dp.toPx())) }
                    }
                    fun marker(ratio: Float, rx: Float, ry: Float) {
                        val angle = ratio * 2f * PI.toFloat() - PI.toFloat() / 2
                        val at = center + Offset(cos(angle) * rx, sin(angle) * ry)
                        glow(at, 12.dp.toPx(), Lavender, .45f)
                        drawCircle(Color(0xFFEBDDFF), 3.dp.toPx(), at)
                    }
                    if (scene == 0) {
                        galaxy(1f); orbit(unit * .47f, unit * .20f); orbit(unit * .40f, unit * .24f, .08f)
                        marker(p, unit * .45f, unit * .18f)
                    } else {
                        galaxy(.12f)
                        orbit(unit * .46f, unit * .16f); orbit(unit * .36f, unit * .23f, .12f)
                    }
                    when (scene) {
                        1 -> {
                            val radius = unit * .27f
                            fun timeOrbit(progress: Float, angle: Float, opacity: Float) {
                                rotate(angle, center) {
                                    scale(1f, .76f, center) {
                                        repeat(48) { tick ->
                                            val a = (tick / 48f * 2f * PI - PI / 2).toFloat()
                                            val length = if (tick % 4 == 0) 6.dp.toPx() else 3.dp.toPx()
                                            val tint = if (tick / 48f < progress) Lavender else Color(0xFF34415D)
                                            drawLine(tint.copy(alpha = opacity), center + Offset(cos(a), sin(a)) * (radius - 5.dp.toPx()), center + Offset(cos(a), sin(a)) * (radius - 5.dp.toPx() - length), 1.dp.toPx())
                                        }
                                        drawCircle(Lavender.copy(alpha = .18f * opacity), radius, center, style = Stroke(1.dp.toPx()))
                                        drawArc(Lavender.copy(alpha = opacity), -90f, progress * 360f, false, center - Offset(radius, radius), Size(radius * 2, radius * 2), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
                                        if (progress > 0f) marker(progress, radius, radius)
                                    }
                                }
                            }
                            // Each perpendicular plane carries twelve hours; the first stays full.
                            if (target > 1f) timeOrbit((target - 1f).coerceIn(0f, 1f), 65f, 1f)
                            timeOrbit(target.coerceIn(0f, 1f), -25f, 1f)
                            planet(textures[0], center, unit * .15f)
                            drawCircle(Color(0xFF10182B).copy(alpha = .35f), unit * .15f, center)
                        }
                        2 -> {
                            areas.forEachIndexed { index, _ ->
                                drawLine(Lavender.copy(alpha = .25f), center, center + Offset(if (index == 0) -unit * .32f else unit * .32f, if (index == 0) unit * .05f else -unit * .05f), .7.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 4.dp.toPx())))
                            }
                            glow(center, unit * .09f, Lavender, .6f)
                            glow(center, unit * .04f, Color(0xFFF2F0EA), 1f)
                        }
                        3 -> {
                            val radius = unit * .19f
                            planet(textures[1], center, radius)
                            val angle = rhythm.value * PI.toFloat() * 2
                            val daylight = (.5f - .5f * cos(angle)).coerceIn(0f, 1f)
                            val light = Offset(cos(angle) * radius, sin(angle) * radius)
                            drawCircle(Brush.radialGradient(listOf(Color.Transparent, Color(0xFF080D1B).copy(alpha = .96f - daylight * .35f)), center + light, radius * 2f), radius, center)
                            drawCircle(Color(0xFF080D1B).copy(alpha = (1f - daylight) * .3f), radius, center)
                            drawOval(Lavender.copy(alpha = .2f), center - Offset(unit * .34f, unit * .26f), Size(unit * .68f, unit * .52f), style = Stroke(.7.dp.toPx()))
                            repeat(24) { hour ->
                                val tickAngle = hour / 24f * 2 * PI.toFloat() - PI.toFloat() / 2
                                val length = if (hour % 6 == 0) 5.dp.toPx() else 2.5.dp.toPx()
                                val direction = Offset(cos(tickAngle), sin(tickAngle))
                                val outer = center + Offset(direction.x * unit * .34f, direction.y * unit * .26f)
                                val inner = center + Offset(direction.x * (unit * .34f - length), direction.y * (unit * .26f - length))
                                drawLine(Lavender.copy(alpha = if (hour % 6 == 0) .75f else .35f), inner, outer, .8.dp.toPx())
                            }
                            marker(rhythm.value, unit * .34f, unit * .26f)
                        }
                        4 -> scale(zoom, zoom, center) {
                            glow(center, unit * .26f, Lavender, .28f)
                            rotate(-22f, center) {
                                repeat(20) { band ->
                                    val rx = unit * (.22f + band * .010f)
                                    val ry = rx * .24f
                                    drawOval(Lavender.copy(alpha = .08f + (band % 4) * .025f), center - Offset(rx, ry), Size(rx * 2, ry * 2), style = Stroke(.7.dp.toPx()))
                                }
                            }
                            glow(center, unit * .17f, Lavender, .65f)
                            drawCircle(Color(0xFF080B17), unit * .126f, center)
                            repeat(4) { ring -> drawCircle(Lavender.copy(alpha = .5f / (ring + 1)), unit * (.13f + ring * .004f), center, style = Stroke((1 + ring).dp.toPx())) }
                            rotate(-22f, center) {
                                repeat(6) { band ->
                                    val rx = unit * (.32f + band * .013f); val ry = rx * .24f
                                    drawArc(Color(0xFFEBDDFF).copy(alpha = .65f / (band + 1)), 4f, 173f, false, center - Offset(rx, ry), Size(rx * 2, ry * 2), style = Stroke(1.dp.toPx()))
                                }
                            }
                            // Dust flows in front only on the near half; the horizon occludes the far half.
                            rotate(-22f, center) {
                                dust.take(if (lowMemory) 220 else 600).forEachIndexed { index, d ->
                                    val angle = index * 2.39996f + p * 12f
                                    val rx = unit * (.21f + abs(d.x) * .23f)
                                    val at = center + Offset(cos(angle) * rx, sin(angle) * rx * .24f)
                                    if (sin(angle) > 0 || (at - center).getDistance() > unit * .14f) {
                                        drawCircle(Lavender.copy(alpha = d.alpha * .65f), d.radius * density, at)
                                    }
                                }
                            }
                            marker(target.coerceAtMost(1f), unit * .44f, unit * .21f)
                            if (target > 1f) rotate(90f, center) {
                                orbit(unit * .44f, unit * .21f)
                                marker(target - 1f, unit * .44f, unit * .21f)
                            }
                            marker(rhythm.value, unit * .47f, unit * .27f)
                        }
                    }
                }
                if (scene == 1 || scene == 3) Column(Modifier.align(Alignment.Center).offset(y = (-14).dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (scene == 1) formatDuration(minutes) else timeLabel, color = Color(0xFFF2F0EA), style = MaterialTheme.typography.titleLarge)
                    if (scene == 1) Text("DAILY FOCUS", color = Color(0xFFB4BED8), fontSize = 7.sp, letterSpacing = 1.sp)
                }
                if (scene == 2 || scene == 4) {
                    if (scene == 2) Text("YOU", Modifier.align(Alignment.Center).offset(y = 12.dp), fontSize = 8.sp, color = Color(0xFFB4BED8))
                    repeat(2) { slot ->
                        val area = areas.getOrNull(slot)
                        // Identity selects the texture even after the other area is removed.
                        val texture = area?.let { textures[areaTones.getValue(it.id)] } ?: textures[slot]
                        val visible by animateFloatAsState(if (area != null) 1f else 0f, tween(if (reduced) 0 else 650), label = "planet formation")
                        Box(Modifier.graphicsLayer {
                            if (!reduced) { translationX = sin(phase.value * 6.283f + slot * 3f) * 3.dp.toPx(); translationY = cos(phase.value * 6.283f + slot * 3f) * 2.dp.toPx() }
                        }.align(if (slot == 0) Alignment.CenterStart else Alignment.CenterEnd).padding(horizontal = 18.dp).offset(y = if (slot == 0) 2.dp else (-30).dp).width(88.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Canvas(Modifier.size(54.dp)) {
                                    val c = center
                                    if (visible > 0f) scale(.65f + visible * .35f, pivot = c) { planet(texture, c, size.minDimension * .36f, visible) }
                                    if (visible > 0f && visible < 1f) {
                                        repeat(18) { index ->
                                            val angle = index * 2.39996f
                                            val radius = size.minDimension * (.6f - visible * .25f)
                                            drawCircle(Lavender.copy(alpha = (1f - visible) * .7f), 1.dp.toPx(), c + Offset(cos(angle), sin(angle)) * radius)
                                        }
                                    }
                                    if (scene == 2 && visible < 1f) {
                                        drawCircle(Lavender.copy(alpha = .5f * (1f - visible)), size.minDimension * .32f, style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))))
                                        drawLine(Lavender.copy(alpha = 1f - visible), c - Offset(4.dp.toPx(), 0f), c + Offset(4.dp.toPx(), 0f), 1.dp.toPx())
                                        drawLine(Lavender.copy(alpha = 1f - visible), c - Offset(0f, 4.dp.toPx()), c + Offset(0f, 4.dp.toPx()), 1.dp.toPx())
                                    }
                                }
                                if (scene == 2 || area != null) Text(area?.name ?: "AREA 0${slot + 1}", color = Color(0xFFB4BED8), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
        if (step == 1) {
            Text("0", Modifier.align(Alignment.TopCenter).padding(top = 5.dp), color = Color(0xFFB4BED8), fontSize = 8.sp)
            Text(if (minutes > 720) "12-24h" else "12h", Modifier.align(Alignment.CenterEnd).padding(end = 38.dp).offset(y = (-14).dp), color = Color(0xFFB4BED8), fontSize = 8.sp)
        }
        if (step == 3) {
            Text("00", Modifier.align(Alignment.TopCenter), color = Color(0xFFB4BED8), fontSize = 8.sp)
            Text("06", Modifier.align(Alignment.CenterEnd).padding(end = 8.dp), color = Color(0xFFB4BED8), fontSize = 8.sp)
            Text("18", Modifier.align(Alignment.CenterStart).padding(start = 8.dp), color = Color(0xFFB4BED8), fontSize = 8.sp)
            Text("12", Modifier.align(Alignment.BottomCenter).padding(bottom = 40.dp), color = Color(0xFFB4BED8), fontSize = 8.sp)
        }
        Text(listOf("A LITTLE MORE SPACE", "01 — YOUR ORBIT", "02 — YOUR CONSTELLATION", "03 — YOUR RHYTHM", "04 — A NEW BEGINNING")[step], Modifier.align(Alignment.BottomCenter).padding(bottom = 18.dp), color = Color(0xFFB4BED8), fontSize = 8.sp, letterSpacing = 2.sp)
    }
}

private fun DrawScope.glow(at: Offset, radius: Float, color: Color, alpha: Float) {
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = alpha), color.copy(alpha = alpha * .2f), Color.Transparent), at, radius), radius, at)
}
private fun DrawScope.planet(texture: ImageBitmap, at: Offset, radius: Float, alpha: Float = 1f) {
    glow(at, radius * 1.25f, Lavender, .16f * alpha)
    drawImage(texture, dstOffset = IntOffset((at.x - radius).toInt(), (at.y - radius).toInt()), dstSize = IntSize((radius * 2).toInt().coerceAtLeast(1), (radius * 2).toInt().coerceAtLeast(1)), alpha = alpha)
}

/** Banded turbulent surface mapped to a sphere with directional light and atmospheric scattering. */
private fun planetTexture(blue: Boolean): ImageBitmap {
    val resolution = 256
    val pixels = IntArray(resolution * resolution)
    for (y in 0 until resolution) for (x in 0 until resolution) {
        val nx = (x - 127.5) / 127.5; val ny = (y - 127.5) / 127.5
        val rr = nx * nx + ny * ny
        if (rr > 1) continue
        val z = sqrt(1 - rr)
        val longitude = atan2(nx, z)
        val latitude = asin(ny)
        val clouds = sin(latitude * 35 + sin(longitude * 7) * 2 + sin(latitude * 61 + longitude * 11) * .5) * .14 + sin(latitude * 91 + longitude * 15) * .06 + sin(longitude * 27 + latitude * 49) * .04
        val light = max(.07, (-nx * .45 - ny * .55 + z * .6))
        val surface = (.52 + clouds) * light
        val rim = (1 - z).pow(5.0) * .3
        val red = ((if (blue) 115 else 167) * surface + 130 * rim).toInt().coerceIn(0, 255)
        val green = ((if (blue) 153 else 137) * surface + 155 * rim).toInt().coerceIn(0, 255)
        val b = (225 * surface + 240 * rim).toInt().coerceIn(0, 255)
        val alpha = ((1 - sqrt(rr)) * 256 * 255).toInt().coerceIn(0, 255)
        pixels[y * resolution + x] = android.graphics.Color.argb(alpha, red, green, b)
    }
    return Bitmap.createBitmap(pixels, resolution, resolution, Bitmap.Config.ARGB_8888).asImageBitmap()
}
