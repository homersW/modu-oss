package com.iread.app.reading

import com.iread.core.data.usecase.CoverStore
import com.iread.core.data.usecase.ParsedCover
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** 本地封面缓存（filesDir/covers）。 */
class FileCoverStore(
    private val root: File,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : CoverStore {

    suspend fun totalBytes(): Long = withContext(io) {
        if (!root.isDirectory) return@withContext 0L
        root.listFiles()?.filter { it.isFile }?.sumOf { it.length() } ?: 0L
    }

    override suspend fun save(bookId: String, cover: ParsedCover): String? = withContext(io) {
        val extension = extensionOf(cover.mimeType) ?: return@withContext null
        if (cover.bytes.isEmpty()) return@withContext null
        root.mkdirs()

        val target = File(root, "$bookId.$extension")
        val tmp = File(root, "${bookId}${TMP_SUFFIX}")
        try {
            tmp.writeBytes(cover.bytes)
            if (!tmp.renameTo(target)) {

                target.delete()
                if (!tmp.renameTo(target)) return@withContext null
            }

            removeOtherExtensions(bookId, keep = target)
            target.absolutePath
        } catch (_: IOException) {

            null
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    fun invalidate(bookId: String) {
        root.listFiles()?.forEach { file ->

            if (file.isFile && file.name.substringBefore('.') == bookId) {
                runCatching { file.delete() }
            }
        }
    }

    suspend fun purgeOrphans(existingIds: Set<String>): Long = withContext(io) {
        if (!root.isDirectory) return@withContext 0L
        var freed = 0L
        root.listFiles()?.forEach { file ->
            if (!file.isFile) return@forEach
            val name = file.name
            val bookId = name.substringBefore('.').ifBlank { name }
            val keep = !name.endsWith(TMP_SUFFIX, ignoreCase = true) && bookId in existingIds
            if (!keep) {
                val size = file.length()
                if (runCatching { file.delete() }.getOrDefault(false)) freed += size
            }
        }
        freed
    }

    fun rootDir(): File = root

    private fun removeOtherExtensions(bookId: String, keep: File) {
        root.listFiles()?.forEach { file ->
            if (!file.isFile || file == keep) return@forEach

            if (file.name.endsWith(TMP_SUFFIX, ignoreCase = true)) return@forEach
            if (file.name.substringBefore('.') == bookId) {
                runCatching { file.delete() }
            }
        }
    }

    private fun extensionOf(mimeType: String): String? = when (mimeType.lowercase()) {
        "image/jpeg" -> "jpg"
        "image/png" -> "png"
        "image/gif" -> "gif"
        "image/webp" -> "webp"
        "image/bmp" -> "bmp"

        else -> null
    }

    private companion object {
        const val TMP_SUFFIX = ".tmp"
    }
}
