package com.iread.core.data.usecase

import com.iread.core.data.policy.BookMetaGuesser
import com.iread.core.data.policy.ImportDecision
import com.iread.core.data.policy.ImportDedupPolicy
import com.iread.core.data.policy.ShelfPolicy
import com.iread.core.model.Book
import com.iread.core.model.BookFormat
import com.iread.core.model.Chapter
import com.iread.core.model.SourceState
import com.iread.core.storage.AccessState
import com.iread.core.storage.ContentHash
import com.iread.core.storage.SourceAccess
import com.iread.core.storage.SourceStat
import java.util.UUID

sealed interface ImportProgress {
    data object Inspecting : ImportProgress
    data class Hashing(val fraction: Float) : ImportProgress
    data class Parsing(val fraction: Float) : ImportProgress
    data object Writing : ImportProgress
}

sealed interface ImportOutcome {

    data class Imported(val bookId: String, val chapterCount: Int) : ImportOutcome

    data class OpenedExisting(val bookId: String, val permissionLost: Boolean) : ImportOutcome

    data class SkippedDuplicate(val bookId: String) : ImportOutcome

    data class Failed(
        val reason: Failure,

        val detail: String? = null,
    ) : ImportOutcome

    enum class Failure {

        SOURCE_UNAVAILABLE,

        PARSE_ERROR,

        EMPTY_CONTENT,

        DRM_PROTECTED,
    }
}

class DrmProtectedException : Exception("内容受 DRM 保护")

fun Throwable.importDiagnostic(): String {
    val name = javaClass.simpleName.ifEmpty { "异常" }
    val text = message?.trim().orEmpty()
    val joined = if (text.isEmpty()) name else "$name: $text"
    return joined.take(160)
}

data class ParsedChapter(
    val index: Int,
    val title: String,
    val startChar: Int,
    val endChar: Int,
    val isFallback: Boolean,
)

data class ParsedBook(
    val format: BookFormat,
    val chapters: List<ParsedChapter>,

    val title: String? = null,
    val author: String? = null,
    val encodingHint: String? = null,

    val cover: ParsedCover? = null,
)

data class ParsedCover(val mimeType: String, val bytes: ByteArray) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ParsedCover) return false
        return mimeType == other.mimeType && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int = mimeType.hashCode() * 31 + bytes.contentHashCode()
}

fun interface CoverStore {
    suspend fun save(bookId: String, cover: ParsedCover): String?

    companion object {

        val None: CoverStore = CoverStore { _, _ -> null }
    }
}

interface BookParsingPort {

    suspend fun parse(
        uri: String,
        displayName: String,
        access: SourceAccess,
        encodingOverride: String? = null,
        onProgress: (Float) -> Unit = {},
    ): ParsedBook
}

interface ImportSink {
    suspend fun findByUri(uri: String): Book?
    suspend fun findByHash(hash: String): Book?
    suspend fun insert(book: Book, chapters: List<Chapter>)
    suspend fun updateSourceState(bookId: String, state: SourceState)
}

data class PreparedImport(
    val uri: String,
    val categoryId: String,
    val stat: SourceStat,
    val hash: String,
    val parsed: ParsedBook,

    val force: Boolean = false,
)

sealed interface ImportPreparation {

    data class Ready(val prepared: PreparedImport) : ImportPreparation

    data class Settled(val outcome: ImportOutcome) : ImportPreparation
}

/** 书籍导入用例：解析、判重并写入数据库。 */
class ImportBookUseCase(
    private val sink: ImportSink,
    private val parsing: BookParsingPort,
    private val access: SourceAccess,
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
    private val clock: () -> Long = System::currentTimeMillis,

    private val covers: CoverStore = CoverStore.None,
) {

    suspend fun import(
        uri: String,
        categoryId: String = ShelfPolicy.DEFAULT_CATEGORY_ID,
        force: Boolean = false,
        onProgress: (ImportProgress) -> Unit = {},
    ): ImportOutcome = settle(prepare(uri, categoryId, force, onProgress), onProgress)

    suspend fun prepare(
        uri: String,
        categoryId: String = ShelfPolicy.DEFAULT_CATEGORY_ID,

        force: Boolean = false,
        onProgress: (ImportProgress) -> Unit = {},
    ): ImportPreparation {
        onProgress(ImportProgress.Inspecting)
        val stat = access.stat(uri)
            ?: return ImportPreparation.Settled(
                ImportOutcome.Failed(ImportOutcome.Failure.SOURCE_UNAVAILABLE),
            )

        sink.findByUri(uri)?.let { existing ->
            val accessible = access.checkAccess(uri) == AccessState.GRANTED
            if (!accessible) sink.updateSourceState(existing.id, SourceState.PERMISSION_LOST)
            return ImportPreparation.Settled(
                ImportOutcome.OpenedExisting(existing.id, permissionLost = !accessible),
            )
        }

        onProgress(ImportProgress.Hashing(0f))
        val hash = access.openStream(uri)?.use { stream ->
            ContentHash.of(stream) { read ->
                if (stat.sizeBytes > 0) {
                    onProgress(ImportProgress.Hashing((read.toDouble() / stat.sizeBytes).toFloat().coerceIn(0f, 1f)))
                }
            }
        } ?: return ImportPreparation.Settled(
            ImportOutcome.Failed(ImportOutcome.Failure.SOURCE_UNAVAILABLE),
        )

        if (!force) {
            contentDuplicate(hash, stat.sizeBytes)?.let { return ImportPreparation.Settled(it) }
        }

        onProgress(ImportProgress.Parsing(0f))
        val parsed = try {
            parsing.parse(uri, stat.displayName, access) { p ->
                onProgress(ImportProgress.Parsing(p.coerceIn(0f, 1f)))
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: DrmProtectedException) {
            return ImportPreparation.Settled(ImportOutcome.Failed(ImportOutcome.Failure.DRM_PROTECTED))
        } catch (e: Exception) {
            return ImportPreparation.Settled(
                ImportOutcome.Failed(
                    ImportOutcome.Failure.PARSE_ERROR,
                    detail = e.importDiagnostic(),
                ),
            )
        }

        if (parsed.chapters.isEmpty()) {
            return ImportPreparation.Settled(ImportOutcome.Failed(ImportOutcome.Failure.EMPTY_CONTENT))
        }

        return ImportPreparation.Ready(
            PreparedImport(
                uri = uri,
                categoryId = categoryId,
                stat = stat,
                hash = hash,
                parsed = parsed,
                force = force,
            ),
        )
    }

    suspend fun settle(
        preparation: ImportPreparation,
        onProgress: (ImportProgress) -> Unit = {},
    ): ImportOutcome {
        val prepared = when (preparation) {
            is ImportPreparation.Settled -> return preparation.outcome
            is ImportPreparation.Ready -> preparation.prepared
        }

        if (!prepared.force) {
            contentDuplicate(prepared.hash, prepared.stat.sizeBytes)?.let { return it }
        }

        onProgress(ImportProgress.Writing)
        val guessed = BookMetaGuesser.guess(prepared.stat.displayName)
        val now = clock()
        val bookId = idFactory()

        val coverPath = prepared.parsed.cover?.let { cover ->
            runCatching { covers.save(bookId, cover) }.getOrNull()
        }
        val book = Book(
            id = bookId,
            title = prepared.parsed.title?.takeIf { it.isNotBlank() } ?: guessed.title,
            author = prepared.parsed.author?.takeIf { it.isNotBlank() } ?: guessed.author,
            format = prepared.parsed.format,
            categoryId = prepared.categoryId,
            groupId = null,
            sourceUri = prepared.uri,
            sourceState = SourceState.OK,
            fileSize = prepared.stat.sizeBytes,
            contentHash = prepared.hash,

            encoding = prepared.parsed.encodingHint,
            coverPath = coverPath,
            createdAt = now,
            updatedAt = now,
        )
        val chapters = prepared.parsed.chapters.map {
            Chapter(
                bookId = bookId,
                index = it.index,
                title = it.title,
                startChar = it.startChar,
                endChar = it.endChar,
                isFallback = it.isFallback,
            )
        }
        sink.insert(book, chapters)
        return ImportOutcome.Imported(bookId, chapters.size)
    }

    private suspend fun contentDuplicate(hash: String, incomingSize: Long): ImportOutcome? {
        val byHash = sink.findByHash(hash)
        return when (
            val decision = ImportDedupPolicy.decide(
                sameUriBook = null,
                hashMatchBook = byHash,
                incomingSize = incomingSize,
                hashComputed = true,
            )
        ) {
            is ImportDecision.SkipDuplicate -> ImportOutcome.SkippedDuplicate(decision.bookId)
            is ImportDecision.OpenExisting -> ImportOutcome.OpenedExisting(
                decision.bookId,
                permissionLost = decision.reason == ImportDecision.OpenExisting.Reason.SAME_URI_PERMISSION_LOST,
            )
            ImportDecision.ImportNew -> null
        }
    }
}
