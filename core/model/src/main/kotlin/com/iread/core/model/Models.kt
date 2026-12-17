package com.iread.core.model

/** 阅读进度定位：章节索引 + 章节内字符偏移。 */
data class ReadingPosition(
    val chapterIndex: Int,
    val charOffset: Int,
)

enum class BookFormat { TXT, EPUB }

enum class SourceState { OK, PERMISSION_LOST, MISSING }

enum class LocateState { RESOLVED, UNRESOLVED }

enum class ReadState { UNREAD, FINISHED }

/** 书架中的一本书。 */
data class Book(
    val id: String,
    val title: String,
    val author: String,
    val format: BookFormat,
    val categoryId: String,
    val groupId: String? = null,
    val sourceUri: String,
    val sourceState: SourceState = SourceState.OK,
    val coverPath: String? = null,
    val fileSize: Long = 0L,
    val contentHash: String? = null,

    val encoding: String? = null,
    val pinned: Boolean = false,
    val readState: ReadState = ReadState.UNREAD,
    val progressPercent: Int = 0,
    val createdAt: Long = 0L,
    val updatedAt: Long = 0L,

    val chapterCount: Int = 0,
    val lastChapterIndex: Int? = null,
    val lastChapterTitle: String? = null,
)

data class Category(
    val id: String,
    val name: String,
    val sortOrder: Int = 0,
    val isDefault: Boolean = false,
)

data class Group(
    val id: String,
    val categoryId: String,
    val name: String,
    val sortOrder: Int = 0,
    val memberCount: Int = 0,
)

data class Chapter(
    val bookId: String,
    val index: Int,
    val title: String,
    val startChar: Int,
    val endChar: Int,
    val isFallback: Boolean = false,
)

data class Bookmark(
    val id: String,
    val bookId: String,
    val position: ReadingPosition,
    val chapterTitle: String,
    val createdAt: Long,
    val quote: String = "",
    val contextBefore: String = "",
    val contextAfter: String = "",
    val locateState: LocateState = LocateState.RESOLVED,
) {
    companion object {

        const val QUOTE_CHARS = 32

        const val MIN_QUOTE_CHARS = 8
    }
}

data class Note(
    val id: String,
    val bookId: String,
    val position: ReadingPosition,
    val quote: String,
    val contextBefore: String = "",
    val contextAfter: String = "",
    val content: String,
    val locateState: LocateState = LocateState.RESOLVED,
    val createdAt: Long,
)

data class ReadingSession(
    val id: String,
    val bookId: String,
    val startAt: Long,
    val endAt: Long,
    val durationMs: Long,
    val valid: Boolean = true,
)

data class SearchHistoryItem(
    val scope: String,
    val keyword: String,
    val lastUsedAt: Long,
)
