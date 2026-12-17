package com.iread.parser.txt

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class StreamingTxtParser(

    private val fallbackChunkChars: Long = 10_000L,
) : TxtParser {

    override suspend fun detect(input: TxtInput): TxtDetection = withContext(Dispatchers.IO) {
        TxtEncodingDetector.detect(input)
    }

    override suspend fun parse(
        input: TxtInput,
        encoding: TxtEncoding,
        onProgress: (Float) -> Unit,
    ): TxtDocument = withContext(Dispatchers.IO) {
        val chapters = mutableListOf<ChapterDraft>()
        val volumes = mutableListOf<TxtVolume>()
        val line = StringBuilder(256)

        var totalChars = 0L
        var lineStart = 0L
        var readChars = 0L

        fun flushLine() {
            if (line.isEmpty()) return
            considerLine(line.toString(), lineStart, chapters, volumes)
            line.setLength(0)
        }

        streamNormalized(
            open = { input.openStream() },
            encoding = encoding,
            onBytesRead = { n ->
                readChars += n
                if (input.sizeBytes > 0) {
                    onProgress((readChars.toDouble() / input.sizeBytes).toFloat().coerceIn(0f, 1f))
                }
            },
        ) { ch, offset ->
            totalChars = offset + 1
            if (ch == '\n') {
                flushLine()
                lineStart = offset + 1
            } else {
                line.append(ch)
            }
            true
        }

        flushLine()

        val usedFallback = chapters.isEmpty()
        val finalChapters = if (usedFallback) {
            buildFallbackChapters(totalChars)
        } else {
            chapters.mapIndexed { index, draft ->
                val end = chapters.getOrNull(index + 1)?.startChar ?: totalChars
                TxtChapter(
                    index = index,
                    title = draft.title,
                    startChar = draft.startChar,
                    endChar = end,
                    isFallback = false,
                )
            }
        }

        onProgress(1f)
        TxtDocument(
            encoding = encoding,
            totalChars = totalChars,
            chapters = finalChapters,
            volumes = volumes,
            usedFallback = usedFallback,
        )
    }

    private fun considerLine(
        text: String,
        startChar: Long,
        chapters: MutableList<ChapterDraft>,
        volumes: MutableList<TxtVolume>,
    ) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        if (trimmed.length > MAX_TITLE_LENGTH) return

        val first = trimmed[0]

        if (first != '第' && first != 'C' && first != 'c' && first !in SPECIAL_CHAPTER_STARTS) return
        if (first in SPECIAL_CHAPTER_STARTS && !isSpecialChapterTitle(trimmed)) return

        val stripped = stripVolumePrefix(trimmed)
        if (CHAPTER_REGEX.find(stripped) != null || isSpecialChapterTitle(stripped)) {
            chapters += ChapterDraft(title = stripped, startChar = startChar)
            return
        }
        if (VOLUME_REGEX.find(trimmed) != null) {
            volumes += TxtVolume(title = trimmed, startChar = startChar)
        }
    }

    private fun buildFallbackChapters(totalChars: Long): List<TxtChapter> {
        if (totalChars <= 0) return emptyList()
        val result = mutableListOf<TxtChapter>()
        var start = 0L
        var index = 0
        while (start < totalChars) {
            val end = minOf(start + fallbackChunkChars, totalChars)
            result += TxtChapter(
                index = index,

                title = "第 ${index + 1} 部分",
                startChar = start,
                endChar = end,
                isFallback = true,
            )
            start = end
            index++
        }
        return result
    }

    private data class ChapterDraft(val title: String, val startChar: Long)

    private companion object {

        const val MAX_TITLE_LENGTH = 60

        val CHAPTER_REGEX = TXT_CHAPTER_REGEX
        val VOLUME_REGEX = TXT_VOLUME_REGEX
    }
}

internal val TXT_VOLUME_REGEX = Regex(
    """^\s{0,6}(第\s*[0-9零一二三四五六七八九十百千万两〇]+\s*[卷部册季]|卷\s*[0-9零一二三四五六七八九十]+|[上中下终]部)""",
)

internal val TXT_CHAPTER_REGEX = Regex(
    """^\s{0,6}(第\s*[0-9零一二三四五六七八九十百千万两〇]+\s*[章回节篇集])(?![0-9])""",
)

internal fun stripVolumePrefix(line: String): String {
    val match = TXT_VOLUME_REGEX.find(line) ?: return line
    val group = match.groups[1] ?: return line
    val rest = line.substring(group.range.last + 1)
        .trim()
        .trimStart('，', ',', '、', '·', '-', '—', '｜', '|', ' ', '　')
        .trim()
    return if (rest.isEmpty()) line else rest
}

internal val SPECIAL_CHAPTER_STARTS = setOf('序', '楔', '引', '终', '尾', '后', '番', '大')

internal val TXT_SPECIAL_CHAPTER = Regex("^(序章|序言|楔子|引子|终章|大结局|尾声|后记|番外)")

private const val MAX_SPECIAL_TITLE_LENGTH = 30

internal fun isSpecialChapterTitle(line: String): Boolean {
    val text = line.trim()
    if (text.isEmpty() || text.length > MAX_SPECIAL_TITLE_LENGTH) return false
    if (text.last() in "。！？；，、：:!?;,") return false
    return TXT_SPECIAL_CHAPTER.find(text) != null
}
