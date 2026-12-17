package com.iread.feature.reader

import android.graphics.BitmapFactory
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

fun interface ReaderImageProvider {
    fun bitmap(key: String): ImageBitmap?
}

val LocalReaderImages = compositionLocalOf<ReaderImageProvider> { ReaderImageProvider { null } }

@Stable
class ReaderImageLoader internal constructor(
    private val scope: CoroutineScope,
    private val load: suspend (String) -> ByteArray?,
) : ReaderImageProvider {

    private val cache = mutableStateMapOf<String, ImageBitmap>()
    private val pending = HashSet<String>()

    override fun bitmap(key: String): ImageBitmap? {
        cache[key]?.let { return it }
        if (key.isEmpty()) return null
        if (pending.add(key)) {
            scope.launch {
                val bitmap = runCatching { withContext(Dispatchers.IO) { decode(key) } }.getOrNull()
                pending.remove(key)
                if (bitmap != null) {
                    if (cache.size >= MAX_CACHED) cache.remove(cache.keys.first())
                    cache[key] = bitmap
                }
            }
        }
        return null
    }

    private suspend fun decode(key: String): ImageBitmap? {
        val bytes = load(key) ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSizeOf(bounds.outWidth, bounds.outHeight)
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    }

    private fun sampleSizeOf(width: Int, height: Int): Int {
        var sample = 1
        while (max(width, height) / sample > MAX_DECODE_EDGE) sample *= 2
        return sample
    }

    private companion object {

        const val MAX_CACHED = 6

        const val MAX_DECODE_EDGE = 2048
    }
}

@Composable
fun rememberReaderImages(images: ReaderImages?): ReaderImageProvider {
    val scope = rememberCoroutineScope()
    return remember(images, scope) {
        if (images == null || images.isEmpty) {
            ReaderImageProvider { null }
        } else {
            ReaderImageLoader(scope, images.load)
        }
    }
}
