package com.iread.app.fonts

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import com.iread.core.data.font.FontImportResult
import com.iread.core.data.font.LocalFont
import com.iread.core.data.font.LocalFontStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs

class FileFontStore(
    private val context: Context,
) : LocalFontStore {

    private val root: File get() = File(context.filesDir, "fonts").apply { mkdirs() }

    override suspend fun list(): List<LocalFont> = withContext(Dispatchers.IO) {
        root.listFiles()
            ?.filter { it.isFile && it.extension.lowercase(Locale.US) in SUFFIXES }
            .orEmpty()
            .sortedBy { it.name }
            .map { file ->
                LocalFont(
                    id = idOf(file),
                    displayName = displayNameOf(file),
                    sizeBytes = file.length(),
                )
            }
    }

    override suspend fun import(uri: String, displayName: String): FontImportResult = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val parsed = Uri.parse(uri)

        val existing = list()
        if (existing.size >= LocalFontStore.MAX_FONT_COUNT) {
            return@withContext FontImportResult.Rejected(
                "最多只能导入 ${LocalFontStore.MAX_FONT_COUNT} 款字体，请先删掉一些",
            )
        }

        val declaredSize = sizeOf(parsed)
        if (declaredSize != null && declaredSize > LocalFontStore.MAX_FONT_BYTES) {
            return@withContext FontImportResult.Rejected(
                "这个字体有 ${declaredSize / 1024 / 1024} MB，超过 ${LocalFontStore.MAX_FONT_BYTES / 1024 / 1024} MB 上限",
            )
        }

        val duplicate = existing.any { font ->
            font.displayName.equals(displayName, ignoreCase = true) &&
                (declaredSize == null || font.sizeBytes == declaredSize)
        }
        if (duplicate) {
            return@withContext FontImportResult.Rejected("这款字体已经导入过了")
        }

        val suffix = suffixOf(parsed, displayName)
        if (suffix == null) {
            return@withContext FontImportResult.Rejected("只支持 .ttf / .otf 字体文件")
        }

        val id = "f_${abs(displayName.hashCode())}_${System.currentTimeMillis() % 100000}"

        val base = "$id$NAME_SEPARATOR${sanitizeName(displayName)}"
        val target = File(root, "$base.$suffix")
        val temp = File(root, "$base.part")

        try {
            val copied = resolver.openInputStream(parsed)?.use { input ->
                temp.outputStream().use { output ->

                    val buffer = ByteArray(64 * 1024)
                    var total = 0L
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        total += read
                        if (total > LocalFontStore.MAX_FONT_BYTES) {
                            return@withContext FontImportResult.Rejected(
                                "这个字体超过 ${LocalFontStore.MAX_FONT_BYTES / 1024 / 1024} MB 上限",
                            )
                        }
                        output.write(buffer, 0, read)
                    }
                    total
                }
            } ?: run {
                return@withContext FontImportResult.Rejected("打不开这个文件（授权可能已失效）")
            }

            if (copied <= 0L) {
                return@withContext FontImportResult.Rejected("这个文件是空的")
            }

            runCatching { Typeface.createFromFile(temp) }.getOrElse {
                return@withContext FontImportResult.Rejected("这个文件不是有效的字体文件")
            }

            if (!temp.renameTo(target)) {
                return@withContext FontImportResult.Rejected("保存字体失败，请检查存储空间")
            }

            FontImportResult.Done(
                LocalFont(id = id, displayName = displayName.trim().ifEmpty { "未命名字体" }, sizeBytes = copied),
            )
        } catch (e: Exception) {
            FontImportResult.Rejected("导入失败：${e.message ?: e::class.simpleName}")
        } finally {

            if (temp.exists()) temp.delete()
        }
    }

    override suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        root.listFiles()?.filter { it.nameWithoutExtension.substringBefore(NAME_SEPARATOR) == id }
            ?.forEach { it.delete() }
        Unit
    }

    override fun fileOf(id: String): File? {
        if (id.isEmpty()) return null
        return root.listFiles()
            ?.firstOrNull { it.isFile && it.nameWithoutExtension.substringBefore(NAME_SEPARATOR) == id }
    }

    private fun idOf(file: File): String = file.nameWithoutExtension.substringBefore(NAME_SEPARATOR)

    private fun displayNameOf(file: File): String {
        val raw = file.nameWithoutExtension
        val name = raw.substringAfter(NAME_SEPARATOR, "")
        return name.ifBlank { raw }
    }

    private fun sanitizeName(raw: String): String {
        val cleaned = raw
            .substringBeforeLast('.')
            .replace(Regex("[\\\\/:*?\"<>|\\s]"), "_")
            .replace(NAME_SEPARATOR, "_")
            .trim('_')
            .take(48)
        return cleaned.ifBlank { "font" }
    }

    private fun suffixOf(uri: Uri, displayName: String): String? {
        val fromName = displayName.substringAfterLast('.', "").lowercase(Locale.US)
        if (fromName in SUFFIXES) return fromName
        val fromUri = runCatching { context.contentResolver.getType(uri) }.getOrNull().orEmpty()
        return when {
            fromUri.contains("ttf", ignoreCase = true) -> "ttf"
            fromUri.contains("otf", ignoreCase = true) -> "otf"
            else -> null
        }
    }

    private fun sizeOf(uri: Uri): Long? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
        }
    }.getOrNull()

    private companion object {
        val SUFFIXES = setOf("ttf", "otf")

        const val NAME_SEPARATOR = "__"
    }
}
