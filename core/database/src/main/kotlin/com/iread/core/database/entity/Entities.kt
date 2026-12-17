package com.iread.core.database.entity

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "books",
    indices = [Index("categoryId"), Index("groupId"), Index("contentHash"), Index("sourceUri")],
)
data class BookEntity(
    @PrimaryKey val id: String,
    val title: String,
    val author: String,
    val format: String,
    val categoryId: String,
    val groupId: String?,
    val sourceUri: String,
    val sourceState: String,
    val coverPath: String?,
    val fileSize: Long,
    val contentHash: String?,

    val encoding: String?,
    val pinned: Boolean,
    val readState: String,
    val progressPercent: Int,
    val createdAt: Long,
    val updatedAt: Long,
)

data class BookWithMetaRow(
    @Embedded val book: BookEntity,

    val chapterCount: Int,
    val lastChapterIndex: Int?,
    val lastChapterTitle: String?,
)

@Entity(tableName = "categories", indices = [Index(value = ["name"], unique = true)])data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val sortOrder: Int,
    val isDefault: Boolean,
)

@Entity(tableName = "groups", indices = [Index("categoryId")])
data class GroupEntity(
    @PrimaryKey val id: String,
    val categoryId: String,
    val name: String,
    val sortOrder: Int,
)

@Entity(tableName = "chapters", primaryKeys = ["bookId", "chapterIndex"], indices = [Index("bookId")])
data class ChapterEntity(
    val bookId: String,
    val chapterIndex: Int,
    val title: String,
    val startChar: Int,
    val endChar: Int,
    val isFallback: Boolean,
)

@Entity(tableName = "reading_progress")
data class ReadingProgressEntity(
    @PrimaryKey val bookId: String,
    val chapterIndex: Int,
    val charOffset: Int,
    val virtualPage: Int,
    val progressPercent: Int,
    val updatedAt: Long,
)

@Entity(tableName = "bookmarks", indices = [Index("bookId"), Index(value = ["bookId", "chapterIndex", "charOffset"])])
data class BookmarkEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val chapterIndex: Int,
    val charOffset: Int,
    val chapterTitle: String,
    val createdAt: Long,
    val quote: String = "",
    val contextBefore: String = "",
    val contextAfter: String = "",

    val locateState: String = "RESOLVED",
)

@Entity(tableName = "notes", indices = [Index("bookId"), Index(value = ["bookId", "chapterIndex"])])
data class NoteEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val chapterIndex: Int,
    val charOffset: Int,
    val quote: String,
    val contextBefore: String,
    val contextAfter: String,
    val content: String,
    val locateState: String,
    val createdAt: Long,
)

@Entity(tableName = "reading_sessions", indices = [Index("bookId"), Index("startAt")])
data class ReadingSessionEntity(
    @PrimaryKey val id: String,
    val bookId: String,
    val startAt: Long,
    val endAt: Long,
    val durationMs: Long,
    val valid: Boolean,
)

@Entity(tableName = "search_history", primaryKeys = ["scope", "keyword"], indices = [Index("lastUsedAt")])
data class SearchHistoryEntity(
    val scope: String,
    val keyword: String,
    val lastUsedAt: Long,
)

@Entity(tableName = "app_prefs")
data class PreferenceEntity(
    @PrimaryKey val prefKey: String,
    val prefValue: String,
)

@Entity(tableName = "book_style_overrides", primaryKeys = ["bookId", "styleKey"])
data class BookStyleOverrideEntity(
    val bookId: String,
    val styleKey: String,
    val styleValue: String,
)
