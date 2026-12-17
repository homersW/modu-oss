package com.iread.core.data.usecase

import com.iread.core.data.policy.ChapterRebuild
import com.iread.core.model.Book
import com.iread.core.model.Chapter
import com.iread.core.storage.AccessState
import com.iread.core.storage.SourceAccess

sealed interface RebuildOutcome {

    data class Rebuilt(
        val chapterCount: Int,

        val encoding: String? = null,
    ) : RebuildOutcome

    data class Failed(val reason: Failure) : RebuildOutcome

    sealed interface Failure {
        data object BOOK_GONE : Failure
        data object SOURCE_UNAVAILABLE : Failure
        data object PARSE_ERROR : Failure
        data object EMPTY_CONTENT : Failure
        data object DRM_PROTECTED : Failure
    }
}

interface RebuildSink {
    suspend fun find(bookId: String): Book?

    suspend fun applyRebuild(
        bookId: String,
        chapters: List<Chapter>,
        encoding: String?,
        progressPercent: Int,
    )
}

class RebuildChaptersUseCase(
    private val sink: RebuildSink,
    private val parsing: BookParsingPort,
    private val access: SourceAccess,
) {

    suspend fun rebuild(bookId: String, encodingOverride: String? = null): RebuildOutcome {
        val book = sink.find(bookId) ?: return RebuildOutcome.Failed(RebuildOutcome.Failure.BOOK_GONE)

        val usable = runCatching { access.checkAccess(book.sourceUri) }.getOrNull()
        if (usable != AccessState.GRANTED) {
            return RebuildOutcome.Failed(RebuildOutcome.Failure.SOURCE_UNAVAILABLE)
        }

        val parsed = try {
            parsing.parse(
                uri = book.sourceUri,
                displayName = book.title,
                access = access,
                encodingOverride = encodingOverride,
            )
        } catch (_: DrmProtectedException) {
            return RebuildOutcome.Failed(RebuildOutcome.Failure.DRM_PROTECTED)
        } catch (_: Exception) {

            return RebuildOutcome.Failed(RebuildOutcome.Failure.PARSE_ERROR)
        }

        if (parsed.chapters.isEmpty()) {
            return RebuildOutcome.Failed(RebuildOutcome.Failure.EMPTY_CONTENT)
        }

        val chapters = parsed.chapters.map {
            Chapter(
                bookId = bookId,
                index = it.index,
                title = it.title,
                startChar = it.startChar,
                endChar = it.endChar,
                isFallback = it.isFallback,
            )
        }

        val encoding = parsed.encodingHint ?: encodingOverride

        sink.applyRebuild(
            bookId = bookId,
            chapters = chapters,
            encoding = encoding,

            progressPercent = book.progressPercent,
        )
        return RebuildOutcome.Rebuilt(chapterCount = chapters.size, encoding = encoding)
    }
}
