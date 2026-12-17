package com.iread.core.data.usecase

import androidx.room.withTransaction
import com.iread.core.data.policy.ChapterRebuild
import com.iread.core.database.IReadDatabase
import com.iread.core.database.entity.ReadingProgressEntity
import com.iread.core.database.toDomain
import com.iread.core.database.toEntity
import com.iread.core.model.Book
import com.iread.core.model.Chapter

class RoomRebuildSink(
    private val db: IReadDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) : RebuildSink {

    override suspend fun find(bookId: String): Book? = db.bookDao().findById(bookId)?.toDomain()

    override suspend fun applyRebuild(
        bookId: String,
        chapters: List<Chapter>,
        encoding: String?,
        progressPercent: Int,
    ) {
        db.withTransaction {
            val reader = db.readerDao()

            reader.clearChapters(bookId)
            reader.replaceChapters(chapters.map { it.toEntity() })

            db.bookDao().setEncoding(bookId, encoding)

            ChapterRebuild.relocateProgress(chapters, progressPercent)?.let { position ->
                reader.saveProgress(
                    ReadingProgressEntity(
                        bookId = bookId,
                        chapterIndex = position.chapterIndex,
                        charOffset = position.charOffset,

                        virtualPage = 0,
                        progressPercent = progressPercent.coerceIn(0, 100),
                        updatedAt = clock(),
                    ),
                )
            }

            reader.markBookmarksUnresolved(bookId)
            reader.markNotesUnresolved(bookId)
        }
    }
}
