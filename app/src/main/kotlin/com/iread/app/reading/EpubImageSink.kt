package com.iread.app.reading

import android.graphics.BitmapFactory
import com.iread.parser.epub.ImageSink
import com.iread.parser.epub.SavedImage
import java.io.File

internal class EpubImageSink(private val dir: File) : ImageSink {

    private var next = 0

    override fun save(resourcePath: String, bytes: ByteArray): SavedImage? {
        if (bytes.size > MAX_IMAGE_BYTES) return null
        val size = boundsOf(bytes) ?: return null
        val key = "%04d.%s".format(next, extensionOf(resourcePath))
        if (!runCatching { dir.mkdirs() }.getOrDefault(false) && !dir.isDirectory) return null
        val written = runCatching { File(dir, key).writeBytes(bytes) }.isSuccess
        if (!written) return null
        next++
        return SavedImage(key = key, width = size.first, height = size.second)
    }

    private fun boundsOf(bytes: ByteArray): Pair<Int, Int>? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) }
        val width = options.outWidth
        val height = options.outHeight
        if (width <= 0 || height <= 0) return null
        return width to height
    }

    private fun extensionOf(resourcePath: String): String {
        val raw = resourcePath.substringAfterLast('/', "").substringAfterLast('.', "").lowercase()

        return if (raw in SUPPORTED) raw else "img"
    }

    private companion object {

        const val MAX_IMAGE_BYTES = 12 * 1024 * 1024

        val SUPPORTED = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")
    }
}
