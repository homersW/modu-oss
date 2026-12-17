package com.iread.feature.bookshelf

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File

internal enum class CoverBucket(val targetWidthPx: Int) {
    GRID(340),
    LIST(240),
}

internal object CoverBitmaps {

    private class Entry(val image: ImageBitmap, val bytes: Int)

    private val cache = object : LruCache<String, Entry>(byteBudget(Runtime.getRuntime().maxMemory())) {
        override fun sizeOf(key: String, value: Entry): Int = value.bytes
    }

    fun cached(path: String, bucket: CoverBucket): ImageBitmap? =
        cache.get(keyOf(path, bucket))?.image

    private val broken: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    private val decodeGate = kotlinx.coroutines.sync.Semaphore(6)

    suspend fun load(path: String, bucket: CoverBucket): ImageBitmap? = withContext(Dispatchers.IO) {
        val key = keyOf(path, bucket)
        cache.get(key)?.let { return@withContext it.image }
        if (key in broken) return@withContext null

        val file = File(path)
        if (!file.isFile || file.length() == 0L) {
            broken += key
            return@withContext null
        }
        val startedNs = System.nanoTime()
        val bitmap = decodeGate.withPermit {
            runCatching {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, bounds)
                BitmapFactory.decodeFile(
                    path,
                    BitmapFactory.Options().apply {
                        inSampleSize = sampleSizeFor(bounds.outWidth, bucket.targetWidthPx)
                        inPreferredConfig = android.graphics.Bitmap.Config.RGB_565
                    },
                )
            }.getOrNull()
        }

        ShelfFrameProbe.noteDecode((System.nanoTime() - startedNs) / 1_000_000)

        if (bitmap == null) {
            broken += key
            return@withContext null
        }
        val image = bitmap.asImageBitmap()
        cache.put(key, Entry(image, bitmap.byteCount))
        image
    }

    private fun keyOf(path: String, bucket: CoverBucket): String = "${bucket.name}:$path"
}

private const val MIN_BUDGET_BYTES = 16L * 1024 * 1024
private const val MAX_BUDGET_BYTES = 40L * 1024 * 1024

internal fun byteBudget(maxHeapBytes: Long): Int =
    (maxHeapBytes / 8).coerceIn(MIN_BUDGET_BYTES, MAX_BUDGET_BYTES).toInt()

internal fun sampleSizeFor(sourceWidth: Int, targetWidth: Int): Int {
    if (sourceWidth <= 0 || targetWidth <= 0) return 1
    var sample = 1
    while (sourceWidth / (sample * 2) >= targetWidth) sample *= 2
    return sample
}

@Composable
internal fun rememberCover(coverPath: String?, bucket: CoverBucket = CoverBucket.GRID): ImageBitmap? {
    if (coverPath.isNullOrBlank()) return null

    CoverBitmaps.cached(coverPath, bucket)?.let { return it }
    return produceState<ImageBitmap?>(initialValue = null, coverPath, bucket) {
        value = CoverBitmaps.load(coverPath, bucket)
    }.value
}
