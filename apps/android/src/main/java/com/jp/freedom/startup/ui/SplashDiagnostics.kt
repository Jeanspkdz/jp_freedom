package com.jp.freedom.startup.ui

// TEMP_SPLASH_DIAGNOSTICS: only installed for the runtime investigation; remove before delivery.
import android.app.Activity
import android.util.Log
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
internal fun rememberSplashDiagnostics(reference:()->Float,ready:Boolean,canAnimate:Boolean):Boolean {
    val enabled=com.jp.freedom.BuildConfig.DEBUG&&(LocalContext.current as? Activity)?.intent?.getBooleanExtra("splash_diagnostics",false)==true
    val currentReady by rememberUpdatedState(ready)
    DisposableEffect(Unit) {
        Log.d("SplashPlayback","[DEBUG-splash] initialized diagnostic=$enabled")
        onDispose {Log.d("SplashPlayback","[DEBUG-splash] cancellation/disposal reference=${reference()}")}
    }
    LaunchedEffect(canAnimate) {Log.d("SplashPlayback","[DEBUG-splash] nativeGone=$canAnimate reference=${reference()}")}
    LaunchedEffect(Unit) {
        snapshotFlow {(reference()*10).toInt()}.distinctUntilChanged().collect {
            Log.d("SplashPlayback","[DEBUG-splash] progress=${reference()} ready=$currentReady")
            if(it==45) Log.d("SplashPlayback","[DEBUG-splash] completed")
            else if(it>0&&it<3) Log.d("SplashPlayback","[DEBUG-splash] started")
        }
    }
    return enabled
}

@Composable
internal fun SplashDiagnosticOverlay(reference:()->Float) {
    var seconds by remember {mutableFloatStateOf(0f)}
    LaunchedEffect(Unit) {
        val start=withFrameNanos {it}
        while(isActive) withFrameNanos {seconds=(it-start)/1_000_000_000f}
    }
    Column(Modifier.padding(top=40.dp).background(Color(0xEE151525)).padding(12.dp)) {
        Text("SPLASH DIAGNOSTICS · navigation disabled",color=Color.White,fontSize=13.sp)
        Text("elapsed: %.2fs · progress: %.1f%%".format(seconds,reference()/4.5f*100),color=Color.White,fontSize=13.sp)
        Text(if(seconds>=10) "10-second hold verified" else "Holding at least 10 seconds",color=Color.Yellow,fontSize=12.sp)
        Box(Modifier.size(16.dp).graphicsLayer {translationX=kotlin.math.sin(seconds*3)*80.dp.toPx()}.background(Color.Magenta))
    }
}
