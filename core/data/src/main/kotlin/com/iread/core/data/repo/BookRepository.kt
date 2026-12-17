package com.iread.core.data.repo

import androidx.room.withTransaction
import com.iread.core.data.usecase.DerivedContentInvalidator
import com.iread.core.data.usecase.RelinkSink
import com.iread.core.data.usecase.RelinkedSource
import com.iread.core.database.IReadDatabase
import com.iread.core.database.toDomain
import com.iread.core.database.toEntity
import com.iread.core.model.Book
import com.iread.core.model.Chapter
import com.iread.core.model.ReadState
import com.iread.core.model.SourceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

class BookRepository(
    private val db: IReadDatabase,
    private val clock: () -> Long = System::currentTimeMillis,

    private val derived: DerivedContentInvalidator = DerivedContentInvalidator { },
) : RelinkSink {

    private val dao = db.bookDao()

    fun observeAll(): Flow<List<Book>> = dao.observeAll()
        .map { list -> list.map { it.toDomain() } }
        .flowOn(Dispatchers.Default)

    fun observeByCategory(categoryId: String): Flow<List<Book>> =
        dao.observeByCategoryWithMeta(categoryId)
            .map { list -> list.map { it.toDomain() } }
            .flowOn(Dispatchers.Default)

    override suspend fun find(bookId: String): Book? = dao.findById(bookId)?.toDomain()

    override suspend fun findByUri(uri: String): Book? = dao.findByUri(uri)?.toDomain()

    override suspend fun findByHash(hash: String): Book? = dao.findByHash(hash)?.toDomain()

    suspend fun insert(book: Book) = dao.upsert(book.toEntity())

    suspend fun updateSourceState(bookId: String, state: SourceState) =
        dao.updateSourceState(bookId, state.name)

    suspend fun setPinned(bookId: String, pinned: Boolean) = dao.setPinned(bookId, pinned)

    suspend fun setCoverPath(bookId: String, coverPath: String?) = dao.setCoverPath(bookId, coverPath)

    suspend fun renameTitle(bookId: String, title: String) =
        dao.updateTitle(bookId, title)

    suspend fun updateSourceUri(bookId: String, uri: String) = dao.updateSourceUri(bookId, uri)

    suspend fun setEncoding(bookId: String, encoding: String?) =
        dao.setEncoding(bookId, encoding)

    suspend fun setReadState(bookId: String, state: ReadState) =
        dao.setReadState(bookId, state.name)

    suspend fun updateProgressPercent(bookId: String, percent: Int) =
        dao.updateProgressPercent(bookId, percent.coerceIn(0, 100), clock())

    suspend fun deleteRecords(bookIds: List<String>) {
        if (bookIds.isEmpty()) return
        db.withTransaction {
            val reader = db.readerDao()
            bookIds.forEach { id ->
                reader.clearChapters(id)
                reader.clearBookmarksOf(id)
                reader.clearNotesOf(id)
                reader.clearProgress(id)
                db.statsDao().clearSessionsOf(id)
            }
            dao.deleteRecords(bookIds)
        }
        bookIds.forEach { derived.invalidate(it) }
    }

    suspend fun allIds(): List<String> = dao.allIds()

    override suspend fun replaceSource(bookId: String, source: RelinkedSource, chapters: List<Chapter>) {
        db.withTransaction {
            dao.updateSource(
                bookId = bookId,
                uri = source.sourceUri,
                format = source.format.name,
                fileSize = source.fileSize,
                contentHash = source.contentHash,
                encoding = source.encoding,
                state = SourceState.OK.name,
            )
            db.readerDao().clearChapters(bookId)
            if (chapters.isNotEmpty()) db.readerDao().replaceChapters(chapters.map { it.toEntity() })
        }
    }
}
