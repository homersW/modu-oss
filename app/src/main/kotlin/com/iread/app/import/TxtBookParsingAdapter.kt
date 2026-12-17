package com.iread.app.import

import com.iread.core.data.usecase.BookParsingPort
import com.iread.core.data.usecase.ParsedBook
import com.iread.core.data.usecase.ParsedChapter
import com.iread.core.model.BookFormat
import com.iread.core.storage.SourceAccess
import com.iread.parser.txt.StreamingTxtParser
import com.iread.parser.txt.TxtEncoding
import com.iread.parser.txt.TxtInput
import com.iread.parser.txt.TxtParser
import com.iread.parser.txt.TxtVolume

class TxtBookParsingAdapter(
    private val parser: TxtParser = StreamingTxtParser(),
) : BookParsingPort {

    override suspend fun parse(
        uri: String,
        displayName: String,
        access: SourceAccess,
        encodingOverride: String?,
        onProgress: (Float) -> Unit,
    ): ParsedBook {

        val sizeBytes = access.stat(uri)?.sizeBytes ?: 0L

        val chosen = TxtEncoding.fromName(encodingOverride)
        val encoding = if (chosen != null) {
            chosen
        } else {
            val detection = withInput(uri, displayName, sizeBytes, access) { parser.detect(it) }
                ?: throw SourceUnavailableException(uri)

            if (detection.encoding == TxtEncoding.UNKNOWN) {

                throw UndetectableEncodingException(displayName)
            }

            detection.encoding
        }

        val document = withInput(uri, displayName, sizeBytes, access) {
            parser.parse(it, encoding, onProgress)
        } ?: throw SourceUnavailableException(uri)

        val drafts = ArrayList<ChapterDraftForMerge>(document.chapters.size + document.volumes.size)
        document.chapters.forEach { chapter ->
            drafts += ChapterDraftForMerge(
                startChar = chapter.startChar,
                title = chapter.title,
                isFallback = chapter.isFallback,
            )
        }
        distinctVolumes(document.volumes).forEach { volume ->
            drafts += ChapterDraftForMerge(
                startChar = volume.startChar,
                title = volume.title,
                isFallback = false,
            )
        }
        drafts.sortBy { it.startChar }
        val lastEnd = document.chapters.lastOrNull()?.endChar ?: 0L

        val chapters = drafts.mapIndexed { index, draft ->
            val end = drafts.getOrNull(index + 1)?.startChar ?: lastEnd
            ParsedChapter(
                index = index,
                title = draft.title,
                startChar = draft.startChar.toCharOffset(displayName),
                endChar = end.toCharOffset(displayName),
                isFallback = draft.isFallback,
            )
        }

        return ParsedBook(
            format = BookFormat.TXT,
            chapters = chapters,

            title = null,
            author = null,

            encodingHint = encoding.name,
        )
    }

    private suspend fun <T> withInput(
        uri: String,
        displayName: String,
        sizeBytes: Long,
        access: SourceAccess,
        block: suspend (TxtInput) -> T,
    ): T? {
        val stream = access.openStream(uri) ?: return null
        return block(SingleUseTxtInput(stream, sizeBytes, displayName))
    }
}

private const val MAX_CHAR_OFFSET = Int.MAX_VALUE.toLong()

private fun Long.toCharOffset(displayName: String): Int {
    if (this < 0L || this > MAX_CHAR_OFFSET) {
        throw BookTooLargeException(displayName, this)
    }
    return toInt()
}

class SourceUnavailableException(uri: String) : java.io.IOException("无法读取源文件：$uri")

class UndetectableEncodingException(displayName: String) :
    IllegalStateException("无法识别文本编码：$displayName")

class BookTooLargeException(displayName: String, val charOffset: Long) :
    IllegalStateException("《$displayName》字符数 $charOffset 超出上限 $MAX_CHAR_OFFSET，无法建立位置索引")

private data class ChapterDraftForMerge(
    val startChar: Long,
    val title: String,
    val isFallback: Boolean,
)

internal fun distinctVolumes(volumes: List<TxtVolume>): List<TxtVolume> {
    val seen = HashSet<String>()
    return volumes.filter { volume ->
        val title = volume.title.trim()
        title.isNotEmpty() &&
            title.length <= MAX_VOLUME_TITLE_LENGTH &&
            seen.add(title)
    }
}

internal const val MAX_VOLUME_TITLE_LENGTH = 40
