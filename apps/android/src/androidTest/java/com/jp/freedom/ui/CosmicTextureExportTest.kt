package com.jp.freedom.ui

import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Test
import org.junit.runner.RunWith

/** Temporary build-time bake: export the existing procedural renderer without changing its pixels. */
@RunWith(AndroidJUnit4::class)
class CosmicTextureExportTest {
    @Test fun exportOriginalProceduralTextures() {
        val folder=File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null),"cosmic-bake").apply {mkdirs()}
        fun save(name:String,create:()->ImageBitmap) {
            val start=SystemClock.elapsedRealtime()
            val image=create()
            File(folder,"$name.png").outputStream().use {image.asAndroidBitmap().compress(Bitmap.CompressFormat.PNG,100,it)}
            Log.i("TextureExport","$name baked in ${SystemClock.elapsedRealtime()-start}ms")
        }
        save("cosmic_galaxy_760_26000_42") {OrganicGalaxyTexture.generate(760,26000,42)}
        save("cosmic_galaxy_840_19000_42") {OrganicGalaxyTexture.generate(840,19000,42)}
        save("cosmic_galaxy_256_700_43") {OrganicGalaxyTexture.generate(256,700,43)}
        save("cosmic_galaxy_256_500_44") {OrganicGalaxyTexture.generate(256,500,44)}
        val nebula=Class.forName("com.jp.freedom.ui.DailyReviewCosmicEnvironmentKt").getDeclaredMethod("nebulaTexture",Int::class.javaPrimitiveType).apply {isAccessible=true}
        save("cosmic_nebula_192") {nebula.invoke(null,192) as ImageBitmap}
        save("cosmic_nebula_384") {nebula.invoke(null,384) as ImageBitmap}
    }
}
