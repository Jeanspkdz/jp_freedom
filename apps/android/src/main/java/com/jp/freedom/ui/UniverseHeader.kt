package com.jp.freedom.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.*

/** Shared navigation for the personal-universe screens. The planet is decorative. */
@Composable
internal fun UniverseHeader(onBack:()->Unit,backDescription:String="Back") {
    val lavender=Color(0xFFC9B5FF)
    val source=remember {MutableInteractionSource()}
    val pressed by source.collectIsPressedAsState()
    val reduced=rememberReducedMotion()
    val scale by animateFloatAsState(if(pressed&&!reduced) .94f else 1f,tween(160),label="Universe back press")
    Row(Modifier.fillMaxWidth().padding(top=4.dp,bottom=17.dp),verticalAlignment=Alignment.CenterVertically) {
        IconButton(onClick=onBack,interactionSource=source,modifier=Modifier.size(48.dp).graphicsLayer {scaleX=scale;scaleY=scale}) {
            Box(Modifier.size(39.dp).background(lavender.copy(alpha=.04f),CircleShape).border(.7.dp,lavender.copy(alpha=.16f),CircleShape),contentAlignment=Alignment.Center) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack,backDescription,Modifier.size(18.dp),tint=lavender)
            }
        }
        Text("YOUR UNIVERSE",Modifier.weight(1f).padding(start=10.dp),color=Color(0xFFB9ABD7),fontSize=10.sp,lineHeight=14.sp,letterSpacing=2.sp)
        RingedPlanetMark()
    }
}

@Composable
internal fun RingedPlanetMark(modifier:Modifier=Modifier.size(30.dp)) {
    val lavender=Color(0xFFC9B5FF)
    Canvas(modifier) {
            val gold=Color(0xFFFFC582)
            val radius=size.minDimension*.29f
            drawCircle(lavender.copy(alpha=.05f),radius,center)
            drawCircle(lavender.copy(alpha=.9f),radius,center,style=Stroke(1.dp.toPx()))
            rotate(-30f,center) {
                drawOval(gold,center-Offset(size.width*.47f,size.height*.14f),Size(size.width*.94f,size.height*.28f),style=Stroke(1.dp.toPx()))
            }
        }
}
