package com.iread.core.data.usecase

import androidx.room.withTransaction
import com.iread.core.database.IReadDatabase
import com.iread.core.database.toDomain
import com.iread.core.database.toEntity
import com.iread.core.model.Book
import com.iread.core.model.Chapter
import com.iread.core.model.SourceState

class RoomImportSink(private val db: IReadDatabase) : ImportSink {

    override suspend fun findByUri(uri: String): Book? = db.bookDao().findByUri(uri)?.toDomain()

    override suspend fun findByHash(hash: String): Book? = db.bookDao().findByHash(hash)?.toDomain()

    override suspend fun insert(book: Book, chapters: List<Chapter>) {
        db.withTransaction {
            db.bookDao().upsert(book.toEntity())
            db.readerDao().replaceChapters(chapters.map { it.toEntity() })
        }
    }

    override suspend fun updateSourceState(bookId: String, state: SourceState) {
        db.bookDao().updateSourceState(bookId, state.name)
    }
}
