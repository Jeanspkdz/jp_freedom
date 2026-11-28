package com.jp.freedom.startup.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import kotlin.math.*

private val Lavender = Color(0xFFC9B5FF)
private val Gold = Color(0xFFFFD08D)

@Composable
internal fun AnimatedPlanetaryEmblem(seconds: () -> Float, exit: () -> Float, modifier: Modifier, reduced: Boolean, ambientSeconds: () -> Float = {0f}) {
    // Start angles match the traced energy: planet at the top, orbit at its leftmost point.
    // Two semicircles avoid backends normalizing a 360-degree arc to an empty path.
    val planet = remember { Path().apply {
        arcTo(Rect(37f,37f,105f,105f),-90f,180f,true)
        arcTo(Rect(37f,37f,105f,105f),90f,180f,false)
    } }
    val ellipse = remember { Path().apply {
        arcTo(Rect(8f,50f,134f,92f),180f,180f,true)
        arcTo(Rect(8f,50f,134f,92f),0f,180f,false)
    } }
    val planetMeasure = remember { PathMeasure().apply { setPath(planet,false) } }
    val orbitMeasure = remember { PathMeasure().apply { setPath(ellipse,false) } }
    val segment = remember { Path() }
    val star = remember { Path().apply {
        moveTo(71f,60f); quadraticTo(71f,71f,82f,71f); quadraticTo(71f,71f,71f,82f)
        quadraticTo(71f,71f,60f,71f); quadraticTo(71f,71f,71f,60f); close()
    } }
    val planetBrush = remember { Brush.linearGradient(listOf(Color(0xFF8873BE),Lavender,Color(0xFFE4D7FF)),Offset(37f,105f),Offset(105f,37f)) }
    val orbitBrush = remember { Brush.linearGradient(listOf(Color(0xFF8E7AD1),Color(0xFFC6A6EC),Gold),Offset(8f,92f),Offset(134f,50f)) }
    val dashedRing = remember { Stroke(.75f,pathEffect=PathEffect.dashPathEffect(floatArrayOf(1f,5f))) }
    Canvas(modifier.graphicsLayer { scaleX=if(reduced) 1f else 1+exit()*.12f; scaleY=scaleX }) {
        scale(size.minDimension/SplashVisualConfiguration.EmblemSize,pivot=Offset.Zero) {
            val t=seconds()
            val center=Offset(71f,71f)
            val halo=splashSmooth(splashPhase(t,1.4f,2f))
            val haloOpacity=halo*(.8f-.5f*halo)*(if(reduced) 1f else .92f+.08f*sin(ambientSeconds()*.8f))
            // Both halos dissolve to transparent; they never form an independent disc.
            drawCircle(Brush.radialGradient(listOf(Color(0xFF644BB2).copy(alpha=halo*.11f),Color.Transparent),center,110f),110f,center)
            scale(if(reduced) 1f else .45f+halo*.55f,pivot=center) {
                drawCircle(Brush.radialGradient(listOf(Color(0xFF9E83E5).copy(alpha=.85f*haloOpacity),Color.Transparent),center,70f),70f,center)
                drawCircle(Lavender.copy(alpha=.2f*halo),66f,center,style=dashedRing)
                drawCircle(Lavender.copy(alpha=.15f*halo),57f,center,style=Stroke(.7f))
            }
            if(!reduced) {
                val ripple=splashPhase(t,1.45f,1.35f)
                val opacity=(sin(ripple*PI)*.12).toFloat().coerceAtLeast(0f)
                val radius=20+ripple*115
                drawCircle(Lavender.copy(alpha=opacity),radius,center,style=Stroke(1f))
                drawCircle(Color(0xFF9E83E5).copy(alpha=opacity*.35f),radius+3f,center,style=Stroke(2f))
            }
            val planetProgress=splashSmooth(splashPhase(t,1.1f,1.35f))
            segment.reset()
            planetMeasure.getSegment(0f,planetMeasure.length*planetProgress,segment,true)
            drawPath(segment,planetBrush,style=Stroke(1.65f,cap=StrokeCap.Round))
            if(planetProgress>0f&&planetProgress<1f) {
                val endpoint=planetMeasure.getPosition(planetMeasure.length*planetProgress)
                drawCircle(Brush.radialGradient(listOf(Lavender.copy(alpha=.48f),Color.Transparent),endpoint,8f),8f,endpoint)
            }
            segment.reset()
            orbitMeasure.getSegment(0f,orbitMeasure.length*splashEaseOut(splashPhase(t,1.45f,1.5f)),segment,true)
            rotate(SplashVisualConfiguration.OrbitRotation,center) {
                drawPath(segment,orbitBrush,alpha=.07f,style=Stroke(5f,cap=StrokeCap.Round))
                drawPath(segment,orbitBrush,style=Stroke(1.7f,cap=StrokeCap.Round))
            }
            val ignition=splashPhase(t,1.2f,1.5f)
            val starScale=if(reduced) 1f else if(ignition<.6f) splashEaseOut(ignition/.6f)*1.6f else 1.6f-splashSmooth((ignition-.6f)/.4f)*.6f
            val starOpacity=splashEaseOut(ignition*2)
            scale(starScale,pivot=center) {
                drawCircle(Brush.radialGradient(listOf(Color(0xFFBE9EFF).copy(alpha=.43f*starOpacity),Color.Transparent),center,38.5f),38.5f,center)
                drawPath(star,Color(0xFFE5D6FF).copy(alpha=starOpacity))
            }
            val travel=splashEaseOut(splashPhase(t,1.3f,1.9f))
            if(travel>0f) {
                val point=splashSatellitePosition(t)
                val at=Offset(point.x,point.y)
                val opacity=splashSmooth(travel*5)
                drawCircle(Brush.radialGradient(listOf(Color(0xFFFFC582).copy(alpha=.57f*opacity),Color.Transparent),at,17f),17f,at)
                drawCircle(Brush.radialGradient(listOf(Gold.copy(alpha=.55f*opacity),Color.Transparent),at,9f),9f,at)
                drawCircle(Gold.copy(alpha=opacity),3.8f,at)
                drawCircle(Color(0xFFFFF5E1).copy(alpha=opacity),1.4f,at-Offset(.7f,.7f))
            }
            val decorative=splashSmooth(splashPhase(t,2.9f,.8f))
            fun decorativeStar(at: Offset, radius: Float, opacity: Float) {
                translate(at.x-71f,at.y-71f) {
                    scale(radius/11f,pivot=center) { drawPath(star,Lavender.copy(alpha=decorative*opacity)) }
                }
            }
            decorativeStar(center+Offset(-54f,-47f),4.5f,.85f)
            decorativeStar(center+Offset(57f,43f),3.2f,.70f)
            decorativeStar(center+Offset(16f,-69f),2.8f,.60f)
            drawCircle(Lavender.copy(alpha=decorative*.65f),1.1f,center+Offset(-46f,39f))
        }
    }
}
