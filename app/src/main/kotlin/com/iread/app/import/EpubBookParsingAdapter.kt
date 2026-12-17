package com.iread.app.import

import com.iread.core.data.usecase.BookParsingPort
import com.iread.core.data.usecase.DrmProtectedException
import com.iread.core.data.usecase.ParsedBook
import com.iread.core.data.usecase.ParsedChapter
import com.iread.core.data.usecase.ParsedCover
import com.iread.core.model.BookFormat
import com.iread.core.storage.SourceAccess
import com.iread.parser.epub.EpubChapter
import com.iread.parser.epub.EpubDrmProtectedException
import com.iread.parser.epub.EpubTextExtractor
import java.io.InputStream

class EpubBookParsingAdapter(
    private val extractorFactory: (suspend () -> InputStream?) -> EpubTextExtractor =
        { open -> EpubTextExtractor(open = open) },
) : BookParsingPort {

    override suspend fun parse(
        uri: String,
        displayName: String,
        access: SourceAccess,

        encodingOverride: String?,
        onProgress: (Float) -> Unit,
    ): ParsedBook {
        val extraction = try {
            extractorFactory({ access.openStream(uri) }).extract(onProgress)
        } catch (e: EpubDrmProtectedException) {

            throw DrmProtectedException()
        }
        return ParsedBook(
            format = BookFormat.EPUB,
            chapters = extraction.chapters.map { it.toParsed(displayName) },
            title = extraction.title,
            author = extraction.author,

            encodingHint = null,

            cover = extraction.cover?.let { ParsedCover(it.mediaType, it.bytes) },
        )
    }

    private fun EpubChapter.toParsed(displayName: String): ParsedChapter {
        if (startChar < 0 || endChar < startChar) {
            throw IllegalStateException("《$displayName》的章节区间不合法：$startChar..$endChar")
        }
        return ParsedChapter(
            index = index,
            title = title,
            startChar = startChar,
            endChar = endChar,
            isFallback = isFallback,
        )
    }
}
