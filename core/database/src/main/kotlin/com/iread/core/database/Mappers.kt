package com.iread.core.database

import com.iread.core.database.dao.GroupWithCount
import com.iread.core.database.entity.BookEntity
import com.iread.core.database.entity.BookWithMetaRow
import com.iread.core.database.entity.BookmarkEntity
import com.iread.core.database.entity.CategoryEntity
import com.iread.core.database.entity.ChapterEntity
import com.iread.core.database.entity.GroupEntity
import com.iread.core.database.entity.NoteEntity
import com.iread.core.database.entity.ReadingProgressEntity
import com.iread.core.database.entity.ReadingSessionEntity
import com.iread.core.model.Book
import com.iread.core.model.BookFormat
import com.iread.core.model.Bookmark
import com.iread.core.model.Category
import com.iread.core.model.Chapter
import com.iread.core.model.Group
import com.iread.core.model.Note
import com.iread.core.model.LocateState
import com.iread.core.model.ReadState
import com.iread.core.model.ReadingPosition
import com.iread.core.model.ReadingSession
import com.iread.core.model.SourceState

fun BookEntity.toDomain(): Book = Book(
    id = id,
    title = title,
    author = author,
    format = runCatching { BookFormat.valueOf(format) }.getOrDefault(BookFormat.TXT),
    categoryId = categoryId,
    groupId = groupId,
    sourceUri = sourceUri,
    sourceState = runCatching { SourceState.valueOf(sourceState) }.getOrDefault(SourceState.MISSING),
    coverPath = coverPath,
    fileSize = fileSize,
    contentHash = contentHash,
    encoding = encoding,
    pinned = pinned,
    readState = runCatching { ReadState.valueOf(readState) }.getOrDefault(ReadState.UNREAD),
    progressPercent = progressPercent,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun BookWithMetaRow.toDomain(): Book = book.toDomain().copy(
    chapterCount = chapterCount,
    lastChapterIndex = lastChapterIndex,
    lastChapterTitle = lastChapterTitle,
)

fun Book.toEntity(): BookEntity = BookEntity(
    id = id,
    title = title,
    author = author,
    format = format.name,
    categoryId = categoryId,
    groupId = groupId,
    sourceUri = sourceUri,
    sourceState = sourceState.name,
    coverPath = coverPath,
    fileSize = fileSize,
    contentHash = contentHash,
    encoding = encoding,
    pinned = pinned,
    readState = readState.name,
    progressPercent = progressPercent,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

fun CategoryEntity.toDomain(): Category = Category(id, name, sortOrder, isDefault)

fun GroupEntity.toDomain(memberCount: Int = 0): Group = Group(id, categoryId, name, sortOrder, memberCount)

fun GroupWithCount.toDomain(): Group = Group(id, categoryId, name, sortOrder, memberCount)

fun ChapterEntity.toDomain(): Chapter = Chapter(bookId, chapterIndex, title, startChar, endChar, isFallback)

fun Chapter.toEntity(): ChapterEntity = ChapterEntity(bookId, index, title, startChar, endChar, isFallback)

fun ReadingProgressEntity.position(): ReadingPosition = ReadingPosition(chapterIndex, charOffset)

fun BookmarkEntity.toDomain(): Bookmark = Bookmark(
    id = id,
    bookId = bookId,
    position = ReadingPosition(chapterIndex, charOffset),
    chapterTitle = chapterTitle,
    createdAt = createdAt,
    quote = quote,
    contextBefore = contextBefore,
    contextAfter = contextAfter,

    locateState = runCatching { LocateState.valueOf(locateState) }
        .getOrDefault(LocateState.UNRESOLVED),
)

fun Bookmark.toEntity(): BookmarkEntity = BookmarkEntity(
    id = id,
    bookId = bookId,
    chapterIndex = position.chapterIndex,
    charOffset = position.charOffset,
    chapterTitle = chapterTitle,
    createdAt = createdAt,
    quote = quote,
    contextBefore = contextBefore,
    contextAfter = contextAfter,
    locateState = locateState.name,
)

fun NoteEntity.toDomain(): Note = Note(
    id = id,
    bookId = bookId,
    position = ReadingPosition(chapterIndex, charOffset),
    quote = quote,
    contextBefore = contextBefore,
    contextAfter = contextAfter,
    content = content,
    locateState = runCatching { LocateState.valueOf(locateState) }
        .getOrDefault(LocateState.UNRESOLVED),
    createdAt = createdAt,
)

fun ReadingSessionEntity.toDomain(): ReadingSession =
    ReadingSession(id, bookId, startAt, endAt, durationMs, valid)
