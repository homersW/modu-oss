package com.iread.app.reading

import com.iread.core.model.Book
import com.iread.core.storage.SourceAccess
import com.iread.parser.epub.EpubChapterStyle
import com.iread.parser.epub.EpubImageAnchor
import com.iread.parser.epub.EpubTextExtractor
import com.iread.parser.epub.EpubTocItem
import com.iread.parser.epub.ImageSink
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream

/** EPUB 解析产物缓存（filesDir/derived/epub-v2）。 */
class EpubArtifactStore(
    private val root: File,
    private val access: SourceAccess,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val extractorFactory: (suspend () -> InputStream?, ImageSink) -> EpubTextExtractor =
        { open, sink -> EpubTextExtractor(open = open, io = io, imageSink = sink) },
) {

    fun rootDir(): File = root

    fun fileFor(bookId: String): File = File(root, "$bookId$TXT_SUFFIX")

    fun tocFileFor(bookId: String): File = File(root, "$bookId$TOC_SUFFIX")

    fun imagesIndexFileFor(bookId: String): File = File(root, "$bookId$IMG_SUFFIX")

    fun styleFileFor(bookId: String): File = File(root, "$bookId$STYLE_SUFFIX")

    fun versionFileFor(bookId: String): File = File(root, "$bookId$VERSION_SUFFIX")

    fun imagesDirFor(bookId: String): File = File(File(root, IMAGES_DIR), bookId)

    fun invalidate(bookId: String) {
        runCatching { fileFor(bookId).delete() }
        runCatching { tocFileFor(bookId).delete() }
        runCatching { styleFileFor(bookId).delete() }
        runCatching { imagesIndexFileFor(bookId).delete() }
        runCatching { imagesDirFor(bookId).deleteRecursively() }
    }

    suspend fun totalBytes(): Long = withContext(io) {
        if (!root.isDirectory) return@withContext 0L
        root.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    suspend fun clearAll(): Long = purgeOrphans(emptySet())

    suspend fun purgeOrphans(existingIds: Set<String>): Long = withContext(io) {
        if (!root.isDirectory) return@withContext 0L
        var freed = 0L
        root.listFiles()?.forEach { file ->
            if (!file.isFile) {

                if (file.name == IMAGES_DIR && file.isDirectory) {
                    file.listFiles()?.forEach { dir ->
                        if (dir.name !in existingIds) freed += dir.sizeRecursively()
                    }
                    file.listFiles()?.filter { it.name !in existingIds }?.forEach { it.deleteRecursively() }
                    if (file.list()?.isEmpty() != false) file.delete()
                }
                return@forEach
            }
            val name = file.name
            val keep = when {
                name.endsWith(TMP_SUFFIX, ignoreCase = true) -> false
                name.endsWith(TXT_SUFFIX, ignoreCase = true) ->
                    name.dropLast(TXT_SUFFIX.length) in existingIds
                name.endsWith(TOC_SUFFIX, ignoreCase = true) ->
                    name.dropLast(TOC_SUFFIX.length) in existingIds
                name.endsWith(IMG_SUFFIX, ignoreCase = true) ->
                    name.dropLast(IMG_SUFFIX.length) in existingIds
                name.endsWith(STYLE_SUFFIX, ignoreCase = true) ->
                    name.dropLast(STYLE_SUFFIX.length) in existingIds
                else -> false
            }
            if (!keep) {
                val size = file.length()
                if (runCatching { file.delete() }.getOrDefault(false)) freed += size
            }
        }
        freed
    }

    suspend fun usedBytes(): Long = withContext(io) { root.sizeRecursively() }

    private fun File.sizeRecursively(): Long =
        if (isFile) length() else listFiles()?.sumOf { it.sizeRecursively() } ?: 0L

    suspend fun ensure(book: Book, onProgress: (Float) -> Unit = {}): File = withContext(io) {
        val target = fileFor(book.id)
        val tocTarget = tocFileFor(book.id)
        val imgTarget = imagesIndexFileFor(book.id)
        val versionTarget = versionFileFor(book.id)

        val versionText = if (versionTarget.isFile) versionTarget.readText().trim() else null
        if (artifactsUpToDate(
                version = versionText,
                expected = EXTRACT_VERSION,
                hasText = target.isFile && target.length() > 0L,
                hasToc = tocTarget.isFile,
            )
        ) {
            return@withContext target
        }

        root.mkdirs()

        runCatching { imagesDirFor(book.id).deleteRecursively() }
        val extraction = extractorFactory(
            { access.openStream(book.sourceUri) },
            EpubImageSink(imagesDirFor(book.id)),
        ).extract(onProgress)

        writeAtomically(book.id, TXT_SUFFIX, target, extraction.text)
        writeAtomically(book.id, TOC_SUFFIX, tocTarget, encodeToc(extraction.toc))
        writeAtomically(book.id, IMG_SUFFIX, imgTarget, encodeImages(extraction.images))
        writeAtomically(book.id, STYLE_SUFFIX, styleFileFor(book.id), encodeStyles(extraction.styles))

        writeAtomically(book.id, VERSION_SUFFIX, versionTarget, EXTRACT_VERSION.toString())
        target
    }

    suspend fun imagesFor(bookId: String): List<EpubImageAnchor> = withContext(io) {
        val file = imagesIndexFileFor(bookId)
        if (!file.isFile) return@withContext emptyList()
        runCatching { decodeImages(file.readText(Charsets.UTF_8)) }.getOrDefault(emptyList())
    }

    suspend fun stylesFor(bookId: String): List<EpubChapterStyle> = withContext(io) {
        val file = styleFileFor(bookId)
        if (!file.isFile) return@withContext emptyList()
        runCatching { decodeStyles(file.readText(Charsets.UTF_8)) }.getOrDefault(emptyList())
    }

    suspend fun imageBytes(bookId: String, key: String): ByteArray? = withContext(io) {

        if (key.isEmpty() || key.contains('/') || key.contains('\\') || key.contains("..")) {
            return@withContext null
        }
        val file = File(imagesDirFor(bookId), key)
        if (!file.isFile) return@withContext null
        runCatching { file.readBytes() }.getOrNull()
    }

    suspend fun tocFor(bookId: String): List<EpubTocItem> = withContext(io) {
        val file = tocFileFor(bookId)
        if (!file.isFile) return@withContext emptyList()
        runCatching { decodeToc(file.readText(Charsets.UTF_8)) }.getOrDefault(emptyList())
    }

    private fun writeAtomically(bookId: String, suffix: String, target: File, content: String) {
        val tmp = File(root, "$bookId$TMP_SUFFIX")
        try {
            tmp.outputStream().bufferedWriter(Charsets.UTF_8).use { it.write(content) }
            if (!tmp.renameTo(target)) {

                target.delete()
                if (!tmp.renameTo(target)) throw IOException("无法写入 EPUB 缓存文件")
            }
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    private fun encodeToc(items: List<EpubTocItem>): String = buildString {
        for (item in items) {
            val title = item.title.replace(TOC_BREAKS, " ").trim()
            if (title.isEmpty()) continue
            append(item.level).append('\t').append(item.startChar).append('\t').append(title).append('\n')
        }
    }

    private fun decodeToc(text: String): List<EpubTocItem> {
        val out = ArrayList<EpubTocItem>()
        for (line in text.lineSequence()) {
            if (line.isBlank()) continue
            val levelEnd = line.indexOf('\t')
            if (levelEnd <= 0) continue
            val offsetEnd = line.indexOf('\t', levelEnd + 1)
            if (offsetEnd <= levelEnd) continue
            val level = line.substring(0, levelEnd).toIntOrNull() ?: 0
            val offset = line.substring(levelEnd + 1, offsetEnd).toIntOrNull() ?: continue
            val title = line.substring(offsetEnd + 1)
            if (title.isBlank()) continue
            out += EpubTocItem(title = title, startChar = offset, level = level)
        }
        return out
    }

    internal fun encodeImages(images: List<EpubImageAnchor>): String = buildString {
        for (image in images) {
            if (image.key.isEmpty()) continue
            append(image.charOffset).append('\t')
                .append(image.key).append('\t')
                .append(image.width).append('\t')
                .append(image.height).append('\n')
        }
    }

    internal fun encodeStyles(styles: List<EpubChapterStyle>): String = buildString {
        for (style in styles) {
            if (style.end <= style.start || style.flags == 0) continue
            append(style.chapterIndex).append('\t')
                .append(style.start).append('\t')
                .append(style.end).append('\t')
                .append(style.flags).append('\n')
        }
    }

    internal fun decodeStyles(text: String): List<EpubChapterStyle> {
        val out = ArrayList<EpubChapterStyle>()
        for (line in text.lineSequence()) {
            if (line.isBlank()) continue
            val parts = line.split('\t')
            if (parts.size < 4) continue
            val chapter = parts[0].toIntOrNull() ?: continue
            val start = parts[1].toIntOrNull() ?: continue
            val end = parts[2].toIntOrNull() ?: continue
            val flags = parts[3].toIntOrNull() ?: continue

            if (chapter < 0 || start < 0 || end <= start || flags == 0) continue
            out += EpubChapterStyle(chapterIndex = chapter, start = start, end = end, flags = flags)
        }
        return out
    }

    internal fun decodeImages(text: String): List<EpubImageAnchor> {
        val out = ArrayList<EpubImageAnchor>()
        for (line in text.lineSequence()) {
            if (line.isBlank()) continue
            val parts = line.split('\t')
            if (parts.size < 4) continue
            val offset = parts[0].toIntOrNull() ?: continue
            val key = parts[1]
            val width = parts[2].toIntOrNull() ?: continue
            val height = parts[3].toIntOrNull() ?: continue
            if (key.isEmpty() || width <= 0 || height <= 0) continue
            if (key.contains('/') || key.contains('\\') || key.contains("..")) continue
            out += EpubImageAnchor(
                charOffset = offset,

                resourcePath = "",
                key = key,
                width = width,
                height = height,
            )
        }
        return out
    }

    private companion object {

        const val TXT_SUFFIX = ".txt"

        const val TOC_SUFFIX = ".toc"

        const val IMG_SUFFIX = ".img"

        const val STYLE_SUFFIX = ".style"

        const val IMAGES_DIR = "images"

        const val TMP_SUFFIX = ".tmp"

        const val EXTRACT_VERSION = 6

        const val VERSION_SUFFIX = ".ver"

        val TOC_BREAKS = Regex("[\t\r\n]+")
    }
}

internal fun artifactsUpToDate(
    version: String?,
    expected: Int,
    hasText: Boolean,
    hasToc: Boolean,
): Boolean = version?.trim() == expected.toString() && hasText && hasToc
