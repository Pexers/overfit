package com.pexers.overfit.data

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Lazy on-demand image cache for generated 512x512 WebP exercise illustrations in assets/exercises/.
 * List thumbnails decode at half resolution (256px, 4x less memory); only the inspector decodes full size.
 */
class ExerciseImages(private val context: Context) {
    private val cache = object : LruCache<String, ImageBitmap>(12 * 1024) {
        override fun sizeOf(key: String, value: ImageBitmap): Int =
            ((value.width.toLong() * value.height.toLong() * 4L) / 1024L).toInt().coerceAtLeast(1)
    }

    private fun key(file: String, full: Boolean) = if (full) file else "$file@2"

    fun getCached(file: String, full: Boolean): ImageBitmap? = cache.get(key(file, full))

    suspend fun load(file: String, full: Boolean): ImageBitmap? {
        val key = key(file, full)
        cache.get(key)?.let { return it }
        return withContext(Dispatchers.IO) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = if (full) 1 else 2 }
                context.assets.open("exercises/$file").use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)?.asImageBitmap()?.also { cache.put(key, it) }
                }
            }.getOrNull()
        }
    }
}
