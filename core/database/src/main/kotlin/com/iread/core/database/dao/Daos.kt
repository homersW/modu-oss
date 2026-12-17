package com.iread.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.iread.core.database.entity.BookEntity
import com.iread.core.database.entity.BookWithMetaRow
import com.iread.core.database.entity.BookmarkEntity
import com.iread.core.database.entity.BookStyleOverrideEntity
import com.iread.core.database.entity.CategoryEntity
import com.iread.core.database.entity.ChapterEntity
import com.iread.core.database.entity.GroupEntity
import com.iread.core.database.entity.NoteEntity
import com.iread.core.database.entity.PreferenceEntity
import com.iread.core.database.entity.ReadingProgressEntity
import com.iread.core.database.entity.ReadingSessionEntity
import com.iread.core.database.entity.SearchHistoryEntity
import com.iread.core.model.ReadingSessionSlice
import kotlinx.coroutines.flow.Flow

@Dao
interface BookDao {

    @Query("SELECT * FROM books ORDER BY pinned DESC, updatedAt DESC, title ASC")
    fun observeAll(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE categoryId = :categoryId ORDER BY pinned DESC, updatedAt DESC, title ASC")
    fun observeByCategory(categoryId: String): Flow<List<BookEntity>>

    @Query(
        """
        SELECT b.*,
            (SELECT COUNT(*) FROM chapters c WHERE c.bookId = b.id) AS chapterCount,
            (SELECT p.chapterIndex FROM reading_progress p WHERE p.bookId = b.id) AS lastChapterIndex,
            (SELECT c.title FROM chapters c
                JOIN reading_progress p ON p.bookId = c.bookId AND p.chapterIndex = c.chapterIndex
                WHERE p.bookId = b.id) AS lastChapterTitle
        FROM books b
        WHERE b.categoryId = :categoryId
        ORDER BY b.pinned DESC, b.updatedAt DESC, b.title ASC
        """,
    )
    fun observeByCategoryWithMeta(categoryId: String): Flow<List<BookWithMetaRow>>

    @Query("SELECT * FROM books WHERE id = :bookId")
    suspend fun findById(bookId: String): BookEntity?

    @Query("SELECT * FROM books WHERE sourceUri = :uri LIMIT 1")
    suspend fun findByUri(uri: String): BookEntity?

    @Query("SELECT * FROM books WHERE contentHash = :hash LIMIT 1")
    suspend fun findByHash(hash: String): BookEntity?

    @Upsert
    suspend fun upsert(book: BookEntity)

    @Query("UPDATE books SET sourceState = :state WHERE id = :bookId")
    suspend fun updateSourceState(bookId: String, state: String)

    @Query("UPDATE books SET pinned = :pinned WHERE id = :bookId")
    suspend fun setPinned(bookId: String, pinned: Boolean)

    @Query("UPDATE books SET encoding = :encoding WHERE id = :bookId")
    suspend fun setEncoding(bookId: String, encoding: String?)

    @Query("UPDATE books SET coverPath = :coverPath WHERE id = :bookId")
    suspend fun setCoverPath(bookId: String, coverPath: String?)

    @Query(
        """
        UPDATE books SET sourceUri = :uri, format = :format, fileSize = :fileSize,
               contentHash = :contentHash, encoding = :encoding, sourceState = :state
        WHERE id = :bookId
        """,
    )
    suspend fun updateSource(
        bookId: String,
        uri: String,
        format: String,
        fileSize: Long,
        contentHash: String?,
        encoding: String?,
        state: String,
    )

    @Query("UPDATE books SET readState = :state WHERE id = :bookId")
    suspend fun setReadState(bookId: String, state: String)

    @Query("UPDATE books SET progressPercent = :percent, updatedAt = :now WHERE id = :bookId")
    suspend fun updateProgressPercent(bookId: String, percent: Int, now: Long)

    @Query("UPDATE books SET sourceUri = :uri WHERE id = :bookId")
    suspend fun updateSourceUri(bookId: String, uri: String)

    @Query("UPDATE books SET title = :title WHERE id = :bookId")
    suspend fun updateTitle(bookId: String, title: String)

    @Query("UPDATE books SET categoryId = :categoryId, groupId = NULL WHERE id IN (:bookIds)")
    suspend fun moveToCategory(bookIds: List<String>, categoryId: String)

    @Query("UPDATE books SET groupId = :groupId WHERE id IN (:bookIds)")
    suspend fun moveToGroup(bookIds: List<String>, groupId: String?)

    @Query("DELETE FROM books WHERE id IN (:bookIds)")
    suspend fun deleteRecords(bookIds: List<String>)

    @Query("SELECT id FROM books")
    suspend fun allIds(): List<String>

    @Query("SELECT * FROM books ORDER BY createdAt ASC")
    suspend fun allBooks(): List<BookEntity>

    @Upsert
    suspend fun upsertAll(books: List<BookEntity>)
}

@Dao
interface ShelfDao {

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, name ASC")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE id = :categoryId")
    suspend fun findCategory(categoryId: String): CategoryEntity?

    @Query("SELECT * FROM categories WHERE name = :name LIMIT 1")
    suspend fun findCategoryByName(name: String): CategoryEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCategory(category: CategoryEntity)

    @Query("UPDATE categories SET name = :name WHERE id = :categoryId AND isDefault = 0")
    suspend fun renameCategory(categoryId: String, name: String)

    @Query("DELETE FROM categories WHERE id = :categoryId AND isDefault = 0")
    suspend fun deleteCategory(categoryId: String)

    @Query("SELECT * FROM groups WHERE categoryId = :categoryId ORDER BY sortOrder ASC, name ASC")
    fun observeGroups(categoryId: String): Flow<List<GroupEntity>>

    @Query(
        """
        SELECT g.id AS id, g.categoryId AS categoryId, g.name AS name, g.sortOrder AS sortOrder,
               (SELECT COUNT(*) FROM books b WHERE b.groupId = g.id) AS memberCount
        FROM groups g
        WHERE g.categoryId = :categoryId
        ORDER BY g.sortOrder ASC, g.name ASC
        """,
    )
    fun observeGroupsWithCount(categoryId: String): Flow<List<GroupWithCount>>

    @Query("SELECT * FROM groups WHERE id = :groupId")
    suspend fun findGroup(groupId: String): GroupEntity?

    @Query("SELECT COUNT(*) FROM books WHERE groupId = :groupId")
    suspend fun countGroupMembers(groupId: String): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertGroup(group: GroupEntity)

    @Query("UPDATE groups SET name = :name WHERE id = :groupId")
    suspend fun renameGroup(groupId: String, name: String)

    @Query("UPDATE groups SET sortOrder = :sortOrder WHERE id = :groupId")
    suspend fun updateGroupSort(groupId: String, sortOrder: Int)

    @Query("UPDATE categories SET sortOrder = :sortOrder WHERE id = :categoryId")
    suspend fun updateCategorySort(categoryId: String, sortOrder: Int)

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM categories")
    suspend fun nextCategorySort(): Int

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM groups WHERE categoryId = :categoryId")
    suspend fun nextGroupSort(categoryId: String): Int

    @Query("DELETE FROM groups WHERE id = :groupId")
    suspend fun deleteGroup(groupId: String)

    @Query("DELETE FROM groups WHERE categoryId = :categoryId")
    suspend fun deleteGroupsOfCategory(categoryId: String)

    @Query("UPDATE books SET groupId = NULL WHERE groupId = :groupId")
    suspend fun clearGroupRelation(groupId: String)

    @Query("UPDATE books SET categoryId = :targetCategoryId, groupId = NULL WHERE categoryId = :fromCategoryId")
    suspend fun migrateCategoryBooks(fromCategoryId: String, targetCategoryId: String)

    @Query("SELECT * FROM categories ORDER BY sortOrder ASC, name ASC")
    suspend fun allCategories(): List<CategoryEntity>

    @Query("SELECT * FROM groups ORDER BY categoryId ASC, sortOrder ASC")
    suspend fun allGroups(): List<GroupEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategoriesIgnore(categories: List<CategoryEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertGroupsIgnore(groups: List<GroupEntity>)
}

data class GroupWithCount(
    val id: String,
    val categoryId: String,
    val name: String,
    val sortOrder: Int,
    val memberCount: Int,
)

@Dao
interface ReaderDao {

    @Query("SELECT * FROM reading_progress WHERE bookId = :bookId")
    suspend fun progress(bookId: String): ReadingProgressEntity?

    @Query("SELECT * FROM reading_progress WHERE bookId = :bookId")
    fun observeProgress(bookId: String): Flow<ReadingProgressEntity?>

    @Upsert
    suspend fun saveProgress(progress: ReadingProgressEntity)

    @Query("SELECT * FROM chapters WHERE bookId = :bookId ORDER BY chapterIndex ASC")
    suspend fun chapters(bookId: String): List<ChapterEntity>

    @Upsert
    suspend fun replaceChapters(chapters: List<ChapterEntity>)

    @Query("DELETE FROM chapters WHERE bookId = :bookId")
    suspend fun clearChapters(bookId: String)

    @Query("UPDATE chapters SET title = :title WHERE bookId = :bookId AND chapterIndex = :chapterIndex")
    suspend fun renameChapter(bookId: String, chapterIndex: Int, title: String)

    @Query("SELECT * FROM bookmarks WHERE bookId = :bookId ORDER BY chapterIndex ASC, charOffset ASC")
    fun observeBookmarks(bookId: String): Flow<List<BookmarkEntity>>

    @Upsert
    suspend fun upsertBookmark(bookmark: BookmarkEntity)

    @Query("DELETE FROM bookmarks WHERE id = :bookmarkId")
    suspend fun deleteBookmark(bookmarkId: String)

    @Query("UPDATE bookmarks SET locateState = 'UNRESOLVED' WHERE bookId = :bookId")
    suspend fun markBookmarksUnresolved(bookId: String)

    @Query("SELECT * FROM notes WHERE bookId = :bookId ORDER BY chapterIndex ASC, charOffset ASC")
    fun observeNotes(bookId: String): Flow<List<NoteEntity>>

    @Upsert
    suspend fun upsertNote(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :noteId")
    suspend fun deleteNote(noteId: String)

    @Query("UPDATE notes SET locateState = 'UNRESOLVED' WHERE bookId = :bookId")
    suspend fun markNotesUnresolved(bookId: String)

    @Query("DELETE FROM bookmarks WHERE bookId = :bookId")
    suspend fun clearBookmarksOf(bookId: String)

    @Query("DELETE FROM notes WHERE bookId = :bookId")
    suspend fun clearNotesOf(bookId: String)

    @Query("SELECT COUNT(*) FROM bookmarks")
    suspend fun bookmarkCount(): Int

    @Query("SELECT COUNT(*) FROM notes")
    suspend fun noteCount(): Int

    @Query("DELETE FROM bookmarks")
    suspend fun clearAllBookmarks(): Int

    @Query("DELETE FROM notes")
    suspend fun clearAllNotes(): Int

    @Query("DELETE FROM reading_progress WHERE bookId = :bookId")
    suspend fun clearProgress(bookId: String)

    @Query("SELECT * FROM reading_progress")
    suspend fun allProgress(): List<ReadingProgressEntity>

    @Query("SELECT * FROM bookmarks")
    suspend fun allBookmarks(): List<BookmarkEntity>

    @Query("SELECT * FROM notes")
    suspend fun allNotes(): List<NoteEntity>

    @Upsert
    suspend fun upsertProgressAll(rows: List<ReadingProgressEntity>)

    @Upsert
    suspend fun upsertBookmarks(rows: List<BookmarkEntity>)

    @Upsert
    suspend fun upsertNotes(rows: List<NoteEntity>)
}

@Dao
interface StatsDao {

    @Upsert
    suspend fun saveSession(session: ReadingSessionEntity)

    @Query("SELECT COALESCE(SUM(durationMs), 0) FROM reading_sessions WHERE valid = 1 AND startAt >= :from AND startAt < :to")
    fun observeDuration(from: Long, to: Long): Flow<Long>

    @Query("SELECT COUNT(*) FROM books WHERE readState = 'FINISHED'")
    fun observeFinishedCount(): Flow<Int>

    @Query("SELECT startAt, durationMs FROM reading_sessions WHERE valid = 1 AND startAt >= :from ORDER BY startAt")
    fun observeSlicesSince(from: Long): Flow<List<ReadingSessionSlice>>

    @Query(
        """
        SELECT b.id AS bookId, b.title AS title,
               SUM(s.durationMs) AS durationMs, MAX(s.startAt) AS lastReadAt
        FROM reading_sessions s
        JOIN books b ON b.id = s.bookId
        WHERE s.valid = 1 AND s.startAt >= :from
        GROUP BY b.id
        ORDER BY durationMs DESC
        LIMIT :limit
        """,
    )
    fun observeBookDurations(from: Long, limit: Int): Flow<List<BookDurationSlice>>

    @Query("DELETE FROM reading_sessions WHERE bookId = :bookId")
    suspend fun clearSessionsOf(bookId: String)

    @Query("DELETE FROM reading_sessions")
    suspend fun clearAllSessions(): Int

    @Query("SELECT COUNT(*) FROM reading_sessions")
    suspend fun sessionCount(): Int
}

data class BookDurationSlice(
    val bookId: String,
    val title: String,
    val durationMs: Long,
    val lastReadAt: Long,
)

@Dao
interface PrefsDao {

    @Query("SELECT prefValue FROM app_prefs WHERE prefKey = :key")
    suspend fun read(key: String): String?

    @Query("SELECT prefValue FROM app_prefs WHERE prefKey = :key")
    fun observe(key: String): Flow<String?>

    @Upsert
    suspend fun write(preference: PreferenceEntity)

    @Query("SELECT * FROM search_history WHERE scope = :scope ORDER BY lastUsedAt DESC LIMIT 10")
    fun observeSearchHistory(scope: String): Flow<List<SearchHistoryEntity>>

    @Upsert
    suspend fun upsertSearchHistory(item: SearchHistoryEntity)

    @Query(
        """
        DELETE FROM search_history WHERE scope = :scope AND keyword NOT IN (
            SELECT keyword FROM search_history WHERE scope = :scope ORDER BY lastUsedAt DESC LIMIT :keep
        )
        """,
    )
    suspend fun trimSearchHistory(scope: String, keep: Int)

    @Query("DELETE FROM search_history WHERE scope = :scope AND keyword = :keyword")
    suspend fun deleteSearchHistory(scope: String, keyword: String)

    @Query("DELETE FROM search_history WHERE scope = :scope")
    suspend fun clearSearchHistory(scope: String)
}

@Dao
interface BookStyleOverrideDao {

    @Query("SELECT styleKey, styleValue FROM book_style_overrides WHERE bookId = :bookId")
    suspend fun overridesOf(bookId: String): List<BookStyleOverrideRow>

    @Query("SELECT styleKey, styleValue FROM book_style_overrides WHERE bookId = :bookId")
    fun observe(bookId: String): Flow<List<BookStyleOverrideRow>>

    @Upsert
    suspend fun upsert(rows: List<BookStyleOverrideEntity>)

    @Query("DELETE FROM book_style_overrides WHERE bookId = :bookId")
    suspend fun clear(bookId: String)
}

data class BookStyleOverrideRow(
    val styleKey: String,
    val styleValue: String,
)
