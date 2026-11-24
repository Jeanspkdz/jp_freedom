package com.jp.freedom.dashboard

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jp.freedom.ui.MockDataBadge
import com.jp.freedom.ui.rememberReducedMotion
import kotlin.math.*

internal val DashboardWhite = Color(0xFFF4F0EB)
internal val DashboardLavender = Color(0xFFC9B5FF)
internal val DashboardSecondary = Color(0xFFBEB1DC)
internal val DashboardMuted = Color(0xFFA99DBF)
internal val DashboardGold = Color(0xFFFFC582)
internal val DashboardNight = Color(0xFF080B1B)

/** Infinite motion is lifecycle-scoped and read only by drawing/layer callbacks. */
@Composable
internal fun dashboardPhase(period: Int, reduced: Boolean): State<Float> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var active by remember { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ -> active = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    return if (active && !reduced) rememberInfiniteTransition(label = "Dashboard ambient motion").animateFloat(
        0f, 1f, infiniteRepeatable(tween(period, easing = LinearEasing)), label = "Orbital clock",
    ) else remember { mutableFloatStateOf(0f) }
}

@Composable
internal fun DashboardHeader(onSettings: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(27.dp)) {
            val r = size.minDimension * .34f
            drawCircle(Brush.radialGradient(listOf(DashboardLavender.copy(alpha = .28f), Color.Transparent)), r)
            drawCircle(DashboardLavender.copy(alpha = .8f), r, style = Stroke(.8.dp.toPx()))
            rotate(-35f) {
                drawOval(DashboardGold, Offset(0f, size.height*.31f), Size(size.width, size.height*.38f), style = Stroke(.9.dp.toPx()))
                drawCircle(DashboardGold, 1.5.dp.toPx(), Offset(size.width*.88f, size.height*.36f))
            }
        }
        Text("Tally", Modifier.padding(start = 9.dp), color = DashboardWhite, fontSize = 27.sp, lineHeight = 34.sp, fontWeight = FontWeight(650), letterSpacing = (-.7).sp)
        Canvas(Modifier.padding(start = 4.dp).size(5.dp)) { drawCircle(DashboardGold) }
        Spacer(Modifier.weight(1f))
        MockDataBadge()
        IconButton(onClick = onSettings, modifier = Modifier.size(48.dp)) {
            Box(Modifier.size(39.dp).background(DashboardLavender.copy(alpha = .055f), CircleShape).border(.7.dp, DashboardLavender.copy(alpha = .2f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Settings, "Settings", Modifier.size(19.dp), tint = DashboardSecondary)
            }
        }
    }
}

@Composable
internal fun DashboardDaySelector(tomorrow: Boolean, onToday: () -> Unit, onTomorrow: () -> Unit) {
    val reduced = rememberReducedMotion()
    Row(Modifier.fillMaxWidth().selectableGroup().background(Color(0xFF12192C).copy(alpha = .75f), RoundedCornerShape(17.dp)).border(.7.dp, DashboardLavender.copy(alpha = .15f), RoundedCornerShape(17.dp)).padding(4.dp)) {
        listOf("Today", "Tomorrow").forEachIndexed { index, title ->
            val selected = tomorrow == (index == 1)
            val background by animateColorAsState(if (selected) DashboardLavender.copy(alpha = .13f) else Color.Transparent, tween(if (reduced) 0 else 300), label = "Day selection")
            Surface(onClick = if (index == 0) onToday else onTomorrow, modifier = Modifier.weight(1f).semantics { this.selected = selected }, color = background, shape = RoundedCornerShape(13.dp), border = if (selected) BorderStroke(.7.dp, DashboardLavender.copy(alpha = .20f)) else null) {
                Row(Modifier.heightIn(min = 48.dp).padding(vertical = 11.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    if (selected) Canvas(Modifier.padding(end = 7.dp).size(5.dp)) {
                        drawCircle(Brush.radialGradient(listOf(DashboardGold.copy(alpha = .4f), Color.Transparent)), 5.dp.toPx())
                        drawCircle(DashboardGold)
                    }
                    Text(title, color = if (selected) DashboardLavender else DashboardMuted, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium)
                }
            }
        }
    }
}

internal fun clockTime(minutes: Int): String = "${minutes / 60}:${(minutes % 60).toString().padStart(2, '0')}"

@Composable
internal fun OrbitalStudyProgress(minutes: Int, goal: Int, onDailyReview: () -> Unit) {
    val reduced = rememberReducedMotion()
    val orbit = dashboardPhase(35_000, reduced)
    val breath = dashboardPhase(3_000, reduced)
    val progress by animateFloatAsState(if (goal > 0) (minutes.toFloat()/goal).coerceIn(0f,1f) else 0f, tween(if (reduced) 0 else 750), label = "Actual study progress")
    Box(Modifier.size(240.dp).clickable(role = Role.Button, onClick = onDailyReview).semantics(mergeDescendants = true) {
        contentDescription = "Open daily review"
        stateDescription = "${clockTime(minutes)} studied, ${clockTime(goal)} daily goal"
    }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            drawCircle(Brush.radialGradient(listOf(Color(0xFFB493FF).copy(alpha = .12f), Color.Transparent), c, 119.dp.toPx()), 119.dp.toPx(), c)
            drawCircle(DashboardLavender.copy(alpha = .22f), 110.dp.toPx(), c, style = Stroke(.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(.8.dp.toPx(), 4.dp.toPx()))))
            drawCircle(DashboardLavender.copy(alpha = .13f), 99.dp.toPx(), c, style = Stroke(.65.dp.toPx()))
            drawCircle(DashboardLavender.copy(alpha = .17f), 88.dp.toPx(), c, style = Stroke(3.dp.toPx()))
            drawCircle(DashboardLavender.copy(alpha = .08f), 80.dp.toPx(), c, style = Stroke(.6.dp.toPx()))
            drawCircle(DashboardLavender.copy(alpha = .10f), 71.dp.toPx(), c, style = Stroke(.6.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(1.dp.toPx(), 4.dp.toPx()))))
            repeat(4) { index ->
                val a = index*PI.toFloat()/2
                val direction = Offset(cos(a),sin(a))
                drawLine(DashboardLavender.copy(alpha = .3f), c+direction*114.dp.toPx(), c+direction*119.dp.toPx(), .8.dp.toPx())
            }
            val radius = 88.dp.toPx()
            if (progress > 0f) drawArc(Brush.sweepGradient(listOf(DashboardGold, DashboardLavender, DashboardGold), c), -90f, progress*360f, false, c-Offset(radius,radius), Size(radius*2,radius*2), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
            val angle = progress*2*PI.toFloat()-PI.toFloat()/2
            val at = c+Offset(cos(angle),sin(angle))*radius
            val pulse = if (reduced) .5f else (.5f-.5f*cos(breath.value*2*PI.toFloat()))
            val glowRadius = (9+pulse*4).dp.toPx()
            drawCircle(Brush.radialGradient(listOf(DashboardGold.copy(alpha = .28f+pulse*.10f), Color.Transparent), at, glowRadius), glowRadius, at)
            drawCircle(DashboardGold.copy(alpha = .15f), 5.dp.toPx(), at, style = Stroke(.5.dp.toPx()))
            drawCircle(Color(0xFFFFD08D), 2.6.dp.toPx(), at)
            drawLine(DashboardGold.copy(alpha = .8f), at-Offset(4.dp.toPx(),0f), at+Offset(4.dp.toPx(),0f), .6.dp.toPx())
            drawLine(DashboardGold.copy(alpha = .8f), at-Offset(0f,4.dp.toPx()), at+Offset(0f,4.dp.toPx()), .6.dp.toPx())
            repeat(2) { index ->
                val a = orbit.value*2*PI.toFloat()+index*PI.toFloat()
                val satellite = c+Offset(cos(a),sin(a))*99.dp.toPx()
                drawCircle(DashboardLavender.copy(alpha = .16f), 4.dp.toPx(), satellite)
                drawCircle(DashboardLavender.copy(alpha = .7f), 1.5.dp.toPx(), satellite)
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(clockTime(minutes), color = DashboardWhite, fontSize = 53.sp, lineHeight = 60.sp, fontWeight = FontWeight(450), letterSpacing = (-2).sp, style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"))
            Text("STUDIED", color = DashboardSecondary, fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 3.sp)
            Spacer(Modifier.height(10.dp))
            Text(androidx.compose.ui.text.buildAnnotatedString {
                append("of ")
                pushStyle(androidx.compose.ui.text.SpanStyle(color = Color(0xFFFFCB89)))
                append(clockTime(goal)); pop(); append(" daily goal")
            }, color = DashboardSecondary, fontSize = 12.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
internal fun DashboardStartButton(label: String, onStart: () -> Unit) {
    val reduced = rememberReducedMotion()
    val reflection = dashboardPhase(7_000, reduced)
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) .97f else 1f, tween(if (reduced) 0 else 160), label = "Start session press")
    Box(Modifier.fillMaxWidth().graphicsLayer { scaleX = scale; scaleY = scale }) {
        Canvas(Modifier.matchParentSize()) {
            val at = center
            val radius = size.width*.55f
            scale(1f, .22f, at) {
                drawCircle(Brush.radialGradient(listOf(DashboardGold.copy(alpha = if (pressed) .17f else .09f), Color.Transparent), at, radius), radius, at)
            }
        }
        Surface(onClick = onStart, interactionSource = source, color = Color.Transparent, shape = RoundedCornerShape(17.dp), border = BorderStroke(.7.dp, Color(0xFFFFD8A3).copy(alpha = .65f)), modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Box(Modifier.background(Brush.horizontalGradient(listOf(Color(0xFFFFCE92),Color(0xFFFFBD75)))).drawWithContent {
                drawContent()
                val phase = reflection.value
                if (!reduced && phase in .70f.. .90f) {
                    val x = ((phase-.70f)/.20f*1.7f-.35f)*size.width
                    val width = size.width*.15f
                    val band = Path().apply { moveTo(x-width,0f); lineTo(x+width,0f); lineTo(x+width-size.height*.5f,size.height); lineTo(x-width-size.height*.5f,size.height); close() }
                    drawPath(band, Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .18f), Color.Transparent), x-width, x+width))
                }
            }.padding(horizontal = 18.dp, vertical = 17.dp), contentAlignment = Alignment.Center) {
                Row(Modifier.padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    Icon(Icons.Outlined.School, null, Modifier.size(20.dp), tint = Color(0xFF342314))
                    Text(label, color = Color(0xFF342314), fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight(650))
                }
                Icon(Icons.AutoMirrored.Outlined.ArrowForward, null, Modifier.align(Alignment.CenterEnd).size(16.dp), tint = Color(0xFF342314))
            }
        }
    }
}
