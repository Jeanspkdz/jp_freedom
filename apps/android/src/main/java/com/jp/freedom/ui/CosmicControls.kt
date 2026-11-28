package com.jp.freedom.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

internal val CosmicNight=Color(0xFF080B1B)
internal val CosmicIvory=Color(0xFFF4F0EB)
internal val CosmicGold=Color(0xFFFFC582)
internal val CosmicLavender=Color(0xFFC9B5FF)
internal val CosmicSecondary=Color(0xFFB9ABD7)
internal val CosmicMuted=Color(0xFFA295BF)

@Composable
internal fun CosmicTheme(content:@Composable ()->Unit) {
    MaterialTheme(colorScheme=MaterialTheme.colorScheme.copy(background=CosmicNight,onBackground=CosmicIvory,
        surface=Color(0xFF12192C),onSurface=CosmicIvory,surfaceVariant=Color(0xFF22223E),onSurfaceVariant=CosmicSecondary,
        primary=CosmicGold,onPrimary=Color(0xFF342314),secondary=CosmicLavender,
        outline=CosmicLavender.copy(alpha=.24f),outlineVariant=CosmicLavender.copy(alpha=.14f)),content=content)
}

/** Drawing-only time; stops off-screen and honours Android's motion preference. */
@Composable
internal fun rememberCosmicAnimationTime(enabled:Boolean=true): State<Float> {
    val owner=LocalLifecycleOwner.current
    val reduced=rememberReducedMotion()
    val renderingEnabled=LocalCosmicRenderingEnabled.current
    var active by remember {mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))}
    DisposableEffect(owner) {
        val observer=LifecycleEventObserver {_,_->active=owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)}
        owner.lifecycle.addObserver(observer)
        onDispose {owner.lifecycle.removeObserver(observer)}
    }
    val time=remember {mutableFloatStateOf(0f)}
    LaunchedEffect(active,reduced,enabled,renderingEnabled) {
        if(reduced) {time.floatValue=0f;return@LaunchedEffect}
        if(!active||!enabled||!renderingEnabled) return@LaunchedEffect
        var previous=withFrameNanos {it}
        while(true) withInfiniteAnimationFrameNanos { now ->
            time.floatValue+=((now-previous)/1_000_000_000f).coerceIn(0f,.05f)
            previous=now
        }
    }
    return time
}

@Composable
internal fun CosmicPrimaryButton(label:String,enabled:Boolean=true,shimmer:Boolean=true,tag:String="cosmic-primary-action",leadingIcon:ImageVector?=null,trailingArrow:Boolean=false,onClick:()->Unit) {
    val time=rememberCosmicAnimationTime(shimmer)
    val source=remember {MutableInteractionSource()}
    val pressed by source.collectIsPressedAsState()
    val reduced=rememberReducedMotion()
    val scale by animateFloatAsState(if(pressed&&!reduced) .97f else 1f,tween(170),label="Create press")
    Surface(onClick=onClick,enabled=enabled,interactionSource=source,shape=RoundedCornerShape(17.dp),color=Color.Transparent,
        border=BorderStroke(.7.dp,CosmicGold.copy(alpha=if(enabled) .7f else .18f)),
        modifier=Modifier.fillMaxWidth().heightIn(min=54.dp).testTag(tag).shadow(if(pressed) 13.dp else 9.dp,RoundedCornerShape(17.dp),ambientColor=CosmicGold.copy(alpha=.12f),spotColor=CosmicGold.copy(alpha=.08f)).graphicsLayer {scaleX=scale;scaleY=scale}) {
        Box(Modifier.background(Brush.linearGradient(listOf(Color(0xFFFFCE92),Color(0xFFFFBD75)))).drawWithContent {
            drawContent()
            if(shimmer&&!reduced&&enabled) {
                val phase=(time.value%7f)/7f
                if(phase>.7f) {
                    val x=(-.5f+(phase-.7f)/.3f*2f)*size.width
                    drawRect(Brush.linearGradient(listOf(Color.Transparent,Color.White.copy(alpha=.21f),Color.Transparent),Offset(x-80.dp.toPx(),0f),Offset(x+30.dp.toPx(),size.height)))
                }
            }
            if(!enabled) drawRect(CosmicNight.copy(alpha=.55f))
        }.padding(horizontal=18.dp,vertical=16.dp),contentAlignment=Alignment.Center) {
            Row(horizontalArrangement=Arrangement.spacedBy(9.dp),verticalAlignment=Alignment.CenterVertically) {
                if(leadingIcon!=null) Icon(leadingIcon,null,Modifier.size(18.dp),tint=Color(0xFF342314))
                Text(label,color=if(enabled) Color(0xFF342314) else CosmicSecondary,fontSize=14.sp,fontWeight=FontWeight(650))
            }
            if(trailingArrow) Icon(Icons.AutoMirrored.Outlined.ArrowForward,null,Modifier.align(Alignment.CenterEnd).size(15.dp),tint=Color(0xFF342314))
        }
    }
}

