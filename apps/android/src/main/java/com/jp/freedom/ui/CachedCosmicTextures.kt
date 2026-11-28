package com.jp.freedom.ui

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

/** Lossless, transparent procedural layers baked with the same renderer; never a full-screen image. */
internal object CachedCosmicTextures {
    private data class Key(val resource: Int, val sample: Int)
    private val images = object : LruCache<Key, ImageBitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: Key, value: ImageBitmap) = value.width * value.height * 4
    }
    fun load(resources: Resources, resource: Int, sample: Int = 1): ImageBitmap {
        val key = Key(resource, sample)
        images.get(key)?.let { return it }
        val options = BitmapFactory.Options().apply { inScaled = false; inSampleSize = sample }
        val bitmap = requireNotNull(BitmapFactory.decodeResource(resources, resource, options))
        return bitmap.asImageBitmap().also { images.put(key, it) }
    }
}
