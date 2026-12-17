package com.iread.core.data.usecase

import com.iread.core.model.Book
import com.iread.core.model.BookFormat
import com.iread.core.model.Chapter
import com.iread.core.storage.ContentHash
import com.iread.core.storage.SourceAccess
import kotlinx.coroutines.CancellationException
import java.io.InputStream

fun interface DerivedContentInvalidator {
    fun invalidate(bookId: String)
}

data class RelinkedSource(
    val sourceUri: String,
    val format: BookFormat,
    val fileSize: Long,
    val contentHash: String?,
    val encoding: String?,
)

sealed interface RelinkOutcome {

    data class Relinked(
        val bookId: String,
        val chapterCount: Int,
        val formatChanged: Boolean = false,
    ) : RelinkOutcome

    data class Failed(val reason: Failure) : RelinkOutcome

    sealed interface Failure {

        data object BOOK_GONE : Failure

        data object SOURCE_UNAVAILABLE : Failure

        data class AlreadyInShelf(val title: String) : Failure

        data class SameContent(val title: String) : Failure

        data object PARSE_ERROR : Failure
        data object EMPTY_CONTENT : Failure
        data object DRM_PROTECTED : Failure
    }
}

interface RelinkSink {
    suspend fun find(bookId: String): Book?
    suspend fun findByUri(uri: String): Book?
    suspend fun findByHash(hash: String): Book?

    suspend fun replaceSource(bookId: String, source: RelinkedSource, chapters: List<Chapter>)
}

class RelinkBookUseCase(
    private val sink: RelinkSink,
    private val parsing: BookParsingPort,
    private val access: SourceAccess,
    private val invalidator: DerivedContentInvalidator,
) {

    suspend fun relink(
        bookId: String,
        newUri: String,
        onProgress: (Float) -> Unit = {},
    ): RelinkOutcome {
        val book = sink.find(bookId) ?: return fail(RelinkOutcome.Failure.BOOK_GONE)
        val stat = access.stat(newUri) ?: return fail(RelinkOutcome.Failure.SOURCE_UNAVAILABLE)

        sink.findByUri(newUri)?.let { other ->
            if (other.id != bookId) {
                return fail(RelinkOutcome.Failure.AlreadyInShelf(other.title))
            }
        }

        val hash = access.openStream(newUri)?.use { stream: InputStream -> ContentHash.of(stream) }
            ?: return fail(RelinkOutcome.Failure.SOURCE_UNAVAILABLE)

        sink.findByHash(hash)?.let { other ->
            if (other.id != bookId) {
                return fail(RelinkOutcome.Failure.SameContent(other.title))
            }
        }

        val parsed = try {
            parsing.parse(newUri, stat.displayName, access) { onProgress(it.coerceIn(0f, 1f)) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: DrmProtectedException) {
            return fail(RelinkOutcome.Failure.DRM_PROTECTED)
        } catch (_: Exception) {
            return fail(RelinkOutcome.Failure.PARSE_ERROR)
        }

        if (parsed.chapters.isEmpty()) return fail(RelinkOutcome.Failure.EMPTY_CONTENT)

        sink.replaceSource(
            bookId = bookId,
            source = RelinkedSource(
                sourceUri = newUri,

                format = parsed.format,
                fileSize = stat.sizeBytes,
                contentHash = hash,
                encoding = parsed.encodingHint,
            ),
            chapters = parsed.chapters.map {
                Chapter(
                    bookId = bookId,
                    index = it.index,
                    title = it.title,
                    startChar = it.startChar,
                    endChar = it.endChar,
                    isFallback = it.isFallback,
                )
            },
        )
        invalidator.invalidate(bookId)
        return RelinkOutcome.Relinked(
            bookId = bookId,
            chapterCount = parsed.chapters.size,
            formatChanged = parsed.format != book.format,
        )
    }

    private fun fail(reason: RelinkOutcome.Failure) = RelinkOutcome.Failed(reason)
}
