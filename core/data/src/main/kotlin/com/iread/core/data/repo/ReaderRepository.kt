package com.iread.core.data.repo

import androidx.room.withTransaction
import com.iread.core.database.IReadDatabase
import com.iread.core.database.entity.NoteEntity
import com.iread.core.database.entity.ReadingProgressEntity
import com.iread.core.database.toDomain
import com.iread.core.database.toEntity
import com.iread.core.database.position
import com.iread.core.model.Bookmark
import com.iread.core.model.Chapter
import com.iread.core.model.Note
import com.iread.core.model.ReadingPosition
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ReaderRepository(
    private val db: IReadDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private val dao = db.readerDao()

    suspend fun chapters(bookId: String): List<Chapter> = dao.chapters(bookId).map { it.toDomain() }

    suspend fun replaceChapters(bookId: String, chapters: List<Chapter>) {
        db.withTransaction {
            dao.clearChapters(bookId)
            if (chapters.isNotEmpty()) dao.replaceChapters(chapters.map { it.toEntity() })
        }
    }

    suspend fun renameChapter(bookId: String, chapterIndex: Int, title: String) =
        dao.renameChapter(bookId, chapterIndex, title.trim())

    suspend fun progress(bookId: String): ReadingPosition? = dao.progress(bookId)?.position()

    fun observeProgress(bookId: String): Flow<ReadingPosition?> =
        dao.observeProgress(bookId).map { it?.position() }

    suspend fun saveProgress(
        bookId: String,
        position: ReadingPosition,
        progressPercent: Int,
        virtualPage: Int,
    ) {
        val now = clock()
        db.withTransaction {
            dao.saveProgress(
                ReadingProgressEntity(
                    bookId = bookId,
                    chapterIndex = position.chapterIndex,
                    charOffset = position.charOffset,
                    virtualPage = virtualPage,
                    progressPercent = progressPercent.coerceIn(0, 100),
                    updatedAt = now,
                ),
            )

            db.bookDao().updateProgressPercent(bookId, progressPercent.coerceIn(0, 100), now)
        }
    }

    fun observeBookmarks(bookId: String): Flow<List<Bookmark>> =
        dao.observeBookmarks(bookId).map { list -> list.map { it.toDomain() } }

    suspend fun addBookmark(bookmark: Bookmark) = dao.upsertBookmark(bookmark.toEntity())

    suspend fun deleteBookmark(bookmarkId: String) = dao.deleteBookmark(bookmarkId)

    fun observeNotes(bookId: String): Flow<List<Note>> =
        dao.observeNotes(bookId).map { list -> list.map { it.toDomain() } }

    suspend fun saveNote(note: Note) = dao.upsertNote(
        NoteEntity(
            id = note.id,
            bookId = note.bookId,
            chapterIndex = note.position.chapterIndex,
            charOffset = note.position.charOffset,
            quote = note.quote,
            contextBefore = note.contextBefore,
            contextAfter = note.contextAfter,
            content = note.content,

            locateState = note.locateState.name,
            createdAt = note.createdAt,
        ),
    )

    suspend fun deleteNote(noteId: String) = dao.deleteNote(noteId)

    suspend fun annotationCount(): Int = dao.bookmarkCount() + dao.noteCount()

    suspend fun clearAllAnnotations(): Int = db.withTransaction {
        dao.clearAllBookmarks() + dao.clearAllNotes()
    }
}
