package com.jp.freedom.mascot

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest

/** Comprueba las texturas reales y el render nativo, sin sustituirlo por mocks. */
@RunWith(AndroidJUnit4::class)
class CometRigTest {
    @Test fun approvedPiecesRenderEveryStateAndBookSurvivesReducedMotion() {
        val context=ApplicationProvider.getApplicationContext<Context>()
        val assets=RigAssets.load(context)
        for(name in listOf("estela_malla","libro_textura","mano_estudio_derecha","lectura_izquierdo_iris","lectura_derecho_mask"))assertTrue("Falta $name",assets.parts.containsKey(name))
        val rig=CometRig(assets)
        val output=File(context.getExternalFilesDir(null),"mascot-qa").apply{mkdirs()}
        val fingerprints=mutableSetOf<String>()
        for(state in EstadoMascota.entries) {
            rig.target(state,1.5f)
            repeat(360){rig.update(RigConfig.STEP,false)}
            val bitmap=Bitmap.createBitmap(600,390,Bitmap.Config.ARGB_8888)
            val canvas=Canvas(bitmap);canvas.translate(RigConfig.ORIGIN_X,RigConfig.ORIGIN_Y);rig.draw(canvas)
            val pixels=IntArray(bitmap.width*bitmap.height);bitmap.getPixels(pixels,0,bitmap.width,0,0,bitmap.width,bitmap.height)
            assertTrue("Render vacío para $state",pixels.count{it ushr 24>0}>20_000)
            val digest=MessageDigest.getInstance("SHA-256")
            for(pixel in pixels){digest.update((pixel ushr 24).toByte());digest.update((pixel ushr 16).toByte());digest.update((pixel ushr 8).toByte());digest.update(pixel.toByte())}
            fingerprints.add(digest.digest().joinToString(""){"%02x".format(it)})
            File(output,"${state.name.lowercase()}.png").outputStream().use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}
            bitmap.recycle()
        }
        assertEquals("Los estados deben tener expresiones propias",EstadoMascota.entries.size,fingerprints.size)
        rig.target(EstadoMascota.ESTUDIANDO,Float.NaN)
        rig.update(0f,true)
        val reduced=Bitmap.createBitmap(600,390,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(reduced);canvas.translate(RigConfig.ORIGIN_X,RigConfig.ORIGIN_Y);rig.draw(canvas)
        var bookPixels=0
        for(y in 290..325)for(x in 385..530)if(reduced.getPixel(x,y) ushr 24>128)bookPixels++
        assertTrue("El libro debe seguir visible con animaciones desactivadas",bookPixels>800)
        reduced.recycle()
    }
}
