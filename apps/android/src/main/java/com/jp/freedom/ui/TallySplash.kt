package com.jp.freedom.ui

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.jp.freedom.startup.ui.CosmicSplashHost

/** The destination initializes below the entrance and becomes available as soon as it is ready. */
@Composable
fun TallySplashHost(ready:Boolean,enabled:Boolean,content:@Composable ()->Unit) {
    CosmicSplashHost(ready,enabled,content=content)
}

/** Android's Remove animations setting is the native equivalent of prefers-reduced-motion. */
@Composable
internal fun rememberReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    fun disabled() = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    var disabled by remember(resolver) { mutableStateOf(disabled()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { disabled = disabled() }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return disabled
}
