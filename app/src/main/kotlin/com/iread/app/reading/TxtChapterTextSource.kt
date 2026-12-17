package com.iread.app.reading

import com.iread.app.import.SingleUseTxtInput
import com.iread.app.import.SourceUnavailableException
import com.iread.app.import.UndetectableEncodingException
import com.iread.core.storage.SourceAccess
import com.iread.engine.reader.ChapterSpan
import com.iread.engine.reader.ChapterTextSource
import com.iread.engine.reader.TextSearchHit
import com.iread.engine.reader.TextSearchResult
import com.iread.engine.reader.TextSearchSource
import com.iread.parser.txt.StreamingTxtParser
import com.iread.parser.txt.StreamingTxtSearcher
import com.iread.parser.txt.StreamingTxtTextReader
import com.iread.parser.txt.SuspendInputStreamSource
import com.iread.parser.txt.TxtEncoding
import com.iread.parser.txt.TxtParser
import com.iread.parser.txt.TxtSearcher
import com.iread.parser.txt.TxtTextReader

class TxtChapterTextSource private constructor(
    private val reader: TxtTextReader,
    private val open: SuspendInputStreamSource,
    private val encoding: TxtEncoding,
    private val chapters: Map<Int, ChapterSpan>,

    private val sizeBytes: Long,
    private val searcher: TxtSearcher,
) : ChapterTextSource, TextSearchSource {

    private val ordered: List<ChapterSpan> = chapters.values.sortedBy { it.startChar }

    override suspend fun textOf(chapterIndex: Int): String {
        val span = chapters[chapterIndex]
            ?: throw NoSuchElementException("章节表里没有第 $chapterIndex 章")
        return reader.read(open, encoding, span.startChar.toLong(), span.endChar.toLong())
    }

    override suspend fun search(
        query: String,
        limit: Int,
        onProgress: (Float) -> Unit,
    ): TextSearchResult {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return TextSearchResult.Empty

        val raw = searcher.search(
            source = open,
            encoding = encoding,
            query = trimmed,
            limit = limit,
            onBytesRead = { read ->
                if (sizeBytes > 0L) onProgress((read.toFloat() / sizeBytes).coerceIn(0f, 1f))
            },
        )

        val hits = raw.matches.mapNotNull { match ->
            val chapterIndex = chapterIndexOf(match.startChar) ?: return@mapNotNull null
            TextSearchHit(
                chapterIndex = chapterIndex,

                charOffset = match.startChar.toInt(),
                length = (match.endChar - match.startChar).toInt(),
                snippet = match.snippet,
                snippetHitStart = match.snippetHitStart,
                snippetHitEnd = match.snippetHitEnd,
            )
        }
        return TextSearchResult(hits, raw.truncated)
    }

    private fun chapterIndexOf(globalOffset: Long): Int? {
        if (ordered.isEmpty()) return null
        var low = 0
        var high = ordered.lastIndex
        var found: ChapterSpan? = null
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (ordered[mid].startChar <= globalOffset) {
                found = ordered[mid]
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        val span = found ?: return null
        return if (globalOffset < span.endChar) span.index else null
    }

    companion object {

        suspend fun open(
            access: SourceAccess,
            uri: String,
            displayName: String,
            sizeBytes: Long,
            chapters: List<ChapterSpan>,
            storedEncoding: String? = null,
            parser: TxtParser = StreamingTxtParser(),
            searcher: TxtSearcher = StreamingTxtSearcher(),
        ): TxtChapterTextSource {
            require(chapters.isNotEmpty()) { "章节表为空：《$displayName》没有可读内容" }

            val encoding = TxtEncoding.fromName(storedEncoding) ?: run {
                val stream = access.openStream(uri) ?: throw SourceUnavailableException(uri)
                val detection = parser.detect(SingleUseTxtInput(stream, sizeBytes, displayName))
                if (detection.encoding == TxtEncoding.UNKNOWN) {
                    throw UndetectableEncodingException(displayName)
                }
                detection.encoding
            }

            return TxtChapterTextSource(
                reader = StreamingTxtTextReader(),
                open = { access.openStream(uri) },
                encoding = encoding,
                chapters = chapters.associateBy { it.index },
                sizeBytes = sizeBytes,
                searcher = searcher,
            )
        }
    }
}
