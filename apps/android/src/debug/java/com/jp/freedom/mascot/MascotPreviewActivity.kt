package com.jp.freedom.mascot

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.jp.freedom.ui.FocusTheme

/** Herramienta de verificación local, excluida de los APK de producción. */
class MascotPreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val state=runCatching { EstadoMascota.valueOf(intent.getStringExtra("state").orEmpty()) }.getOrDefault(EstadoMascota.ESTUDIANDO)
        setContent { FocusTheme { MascotaPreviewControls(state) } }
    }
}
