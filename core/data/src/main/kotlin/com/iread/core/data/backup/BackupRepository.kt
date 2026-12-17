package com.iread.core.data.backup

import androidx.room.withTransaction
import com.iread.core.data.usecase.BookParsingPort
import com.iread.core.data.export.AnnotationExporter
import com.iread.core.database.toDomain
import com.iread.core.data.export.AnnotationFormat
import com.iread.core.database.IReadDatabase
import com.iread.core.database.entity.BookEntity
import com.iread.core.database.entity.BookmarkEntity
import com.iread.core.database.entity.CategoryEntity
import com.iread.core.database.entity.ChapterEntity
import com.iread.core.database.entity.GroupEntity
import com.iread.core.database.entity.NoteEntity
import com.iread.core.database.entity.ReadingProgressEntity
import com.iread.core.model.SourceState
import com.iread.core.storage.AccessState
import com.iread.core.storage.SourceAccess
import kotlinx.coroutines.CancellationException
import java.util.UUID

data class RestoreReport(
    val booksAdded: Int = 0,
    val booksOverwritten: Int = 0,
    val progressApplied: Int = 0,
    val bookmarksAdded: Int = 0,
    val notesAdded: Int = 0,
    val categoriesAdded: Int = 0,
    val groupsAdded: Int = 0,

    val chaptersRebuilt: Int = 0,

    val sourcesMissing: Int = 0,

    val conflictsSkipped: Int = 0,

    val duplicatesSkipped: Int = 0,

    val failure: String? = null,
) {
    val failed: Boolean get() = failure != null

    fun summary(): String {
        if (failure != null) return "恢复失败，未改动任何数据：$failure"
        return "导入完成：书籍 ${booksAdded} 本，跳过冲突 ${conflictsSkipped} 本，" +
            "源文件缺失 ${sourcesMissing} 本；分类 ${categoriesAdded}，分组 ${groupsAdded}，" +
            "进度 ${progressApplied}，书签 ${bookmarksAdded}，笔记 ${notesAdded}"
    }
}

sealed interface RestorePreview {
    data class Ready(val plan: ImportPlan, val snapshot: BackupSnapshot) : RestorePreview

    data class Failed(val reason: BackupReadResult.Reason, val detail: String = "") : RestorePreview
}

/** 本地备份的导出与恢复。 */
class BackupRepository(
    private val db: IReadDatabase,
    private val parsing: BookParsingPort? = null,
    private val access: SourceAccess? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
    private val appVersion: String = "",
) {

    private val bookDao = db.bookDao()
    private val shelfDao = db.shelfDao()
    private val readerDao = db.readerDao()

    suspend fun export(): String = BackupCodec.encode(snapshot())

    suspend fun exportAnnotations(format: AnnotationFormat): String {
        val books = bookDao.allBooks()
        val marks = readerDao.allBookmarks().map { it.toDomain() }.groupBy { it.bookId }
        val notes = readerDao.allNotes().map { it.toDomain() }.groupBy { it.bookId }
        val requests = books.map { book ->
            AnnotationExporter.Request(
                bookTitle = book.title,
                author = book.author,
                chapterTitles = emptyMap(),
                bookmarks = marks[book.id].orEmpty(),
                notes = notes[book.id].orEmpty(),
                exportedAt = clock(),
            )
        }
        return AnnotationExporter.renderAll(requests, format)
    }

    suspend fun snapshot(): BackupSnapshot {
        val categories = shelfDao.allCategories()
        val groups = shelfDao.allGroups()
        val books = bookDao.allBooks()
        val categoryNameById = categories.associate { it.id to it.name }
        val groupById = groups.associateBy { it.id }

        return BackupSnapshot(
            createdAt = clock(),
            appVersion = appVersion,
            categories = categories.map { BackupCategory(it.name, it.sortOrder, it.isDefault) },
            groups = groups.mapNotNull { group ->
                val categoryName = categoryNameById[group.categoryId] ?: return@mapNotNull null
                BackupGroup(categoryName, group.name, group.sortOrder)
            },
            books = books.map { book ->
                val group = book.groupId?.let { groupById[it] }
                BackupBook(
                    id = book.id,
                    title = book.title,
                    author = book.author,
                    format = book.format,
                    categoryName = categoryNameById[book.categoryId]
                        ?: IReadDatabase.DEFAULT_CATEGORY_NAME,
                    groupName = group?.name,
                    sourceUri = book.sourceUri,
                    sourceState = book.sourceState,
                    coverPath = book.coverPath,
                    fileSize = book.fileSize,
                    contentHash = book.contentHash,
                    encoding = book.encoding,
                    pinned = book.pinned,
                    readState = book.readState,
                    progressPercent = book.progressPercent,
                    createdAt = book.createdAt,
                    updatedAt = book.updatedAt,
                )
            },
            progress = readerDao.allProgress().map {
                BackupProgress(it.bookId, it.chapterIndex, it.charOffset, it.virtualPage, it.progressPercent, it.updatedAt)
            },
            bookmarks = readerDao.allBookmarks().map {
                BackupBookmark(
                    it.id, it.bookId, it.chapterIndex, it.charOffset, it.chapterTitle, it.createdAt,
                    it.quote, it.contextBefore, it.contextAfter, it.locateState,
                )
            },
            notes = readerDao.allNotes().map {
                BackupNote(
                    it.id, it.bookId, it.chapterIndex, it.charOffset, it.quote,
                    it.contextBefore, it.contextAfter, it.content, it.locateState, it.createdAt,
                )
            },
        )
    }

    suspend fun preview(text: String): RestorePreview = when (val read = BackupCodec.decode(text)) {
        is BackupReadResult.Failed -> RestorePreview.Failed(read.reason, read.detail)
        is BackupReadResult.Ok -> RestorePreview.Ready(
            plan = ImportPlanner.plan(snapshot(), read.snapshot),
            snapshot = read.snapshot,
        )
    }

    suspend fun apply(plan: ImportPlan, overwriteConflicts: Boolean = false): RestoreReport {
        val restoredBookIds = mutableListOf<String>()
        val report = try {
            db.withTransaction {
                val categoryIdByName = writeCategories(plan)
                val groupIdByKey = writeGroups(plan, categoryIdByName)
                writeBooks(plan, categoryIdByName, groupIdByKey, overwriteConflicts, restoredBookIds)
                val progress = plan.progressToApply.size.also { writeProgress(plan) }
                val marks = plan.bookmarksToAdd.size.also { writeBookmarks(plan) }
                val notes = plan.notesToAdd.size.also { writeNotes(plan) }
                RestoreReport(
                    booksAdded = plan.newBooks.size,
                    booksOverwritten = if (overwriteConflicts) plan.conflictBooks.size else 0,
                    progressApplied = progress,
                    bookmarksAdded = marks,
                    notesAdded = notes,
                    categoriesAdded = plan.categoriesToCreate.size,
                    groupsAdded = plan.groupsToCreate.size,

                    conflictsSkipped = if (overwriteConflicts) 0 else plan.conflictBooks.size,
                    duplicatesSkipped = plan.duplicateBooks.size,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {

            return RestoreReport(failure = e.message ?: e::class.simpleName ?: "未知错误")
        }

        val post = rebuildAfterRestore(restoredBookIds)
        return report.copy(
            chaptersRebuilt = post.rebuilt,
            sourcesMissing = post.missing,
        )
    }

    private suspend fun writeCategories(plan: ImportPlan): Map<String, String> {
        val existing = shelfDao.allCategories()
        val idByName = existing.associate { it.name to it.id }.toMutableMap()
        var sort = existing.maxOfOrNull { it.sortOrder } ?: 0
        val toInsert = plan.categoriesToCreate.map { category ->
            sort += 1
            val id = idFactory()
            idByName[category.name] = id
            CategoryEntity(
                id = id,
                name = category.name,
                sortOrder = sort,

                isDefault = false,
            )
        }
        if (toInsert.isNotEmpty()) shelfDao.insertCategoriesIgnore(toInsert)
        return idByName
    }

    private suspend fun writeGroups(plan: ImportPlan, categoryIdByName: Map<String, String>): Map<Pair<String, String>, String> {
        val existing = shelfDao.allGroups()
        val categoryNameById = shelfDao.allCategories().associate { it.id to it.name }
        val idByKey = existing.mapNotNull { group ->
            val categoryName = categoryNameById[group.categoryId] ?: return@mapNotNull null
            (categoryName to group.name) to group.id
        }.toMap().toMutableMap()

        val inserts = mutableListOf<GroupEntity>()
        plan.groupsToCreate.forEach { group ->
            val categoryId = categoryIdByName[group.categoryName] ?: return@forEach
            val id = idFactory()
            idByKey[group.categoryName to group.name] = id
            inserts += GroupEntity(id = id, categoryId = categoryId, name = group.name, sortOrder = group.sortOrder)
        }
        if (inserts.isNotEmpty()) shelfDao.insertGroupsIgnore(inserts)
        return idByKey
    }

    private suspend fun writeBooks(
        plan: ImportPlan,
        categoryIdByName: Map<String, String>,
        groupIdByKey: Map<Pair<String, String>, String>,
        overwriteConflicts: Boolean,
        restoredIds: MutableList<String>,
    ) {
        val toWrite = buildList {
            plan.newBooks.forEach { add(it to false) }
            if (overwriteConflicts) plan.conflictBooks.forEach { add(it.incoming to true) }
        }
        if (toWrite.isEmpty()) return

        val entities = toWrite.map { (book, _) ->
            val categoryId = categoryIdByName[book.categoryName] ?: IReadDatabase.DEFAULT_CATEGORY_ID
            val groupId = book.groupName?.let { groupIdByKey[book.categoryName to it] }
            BookEntity(
                id = book.id,
                title = book.title,
                author = book.author,
                format = book.format,
                categoryId = categoryId,
                groupId = groupId,
                sourceUri = book.sourceUri,

                sourceState = if (access == null) book.sourceState else SourceState.MISSING.name,
                coverPath = book.coverPath,
                fileSize = book.fileSize,
                contentHash = book.contentHash,
                encoding = book.encoding,
                pinned = book.pinned,
                readState = book.readState,
                progressPercent = book.progressPercent,
                createdAt = book.createdAt,
                updatedAt = book.updatedAt,
            )
        }
        bookDao.upsertAll(entities)
        restoredIds += plan.newBooks.map { it.id }
    }

    private suspend fun writeProgress(plan: ImportPlan) {
        if (plan.progressToApply.isEmpty()) return
        readerDao.upsertProgressAll(
            plan.progressToApply.map {
                ReadingProgressEntity(
                    bookId = it.bookId,
                    chapterIndex = it.chapterIndex,
                    charOffset = it.charOffset,
                    virtualPage = it.virtualPage,
                    progressPercent = it.progressPercent.coerceIn(0, 100),
                    updatedAt = it.updatedAt,
                )
            },
        )
    }

    private suspend fun writeBookmarks(plan: ImportPlan) {
        if (plan.bookmarksToAdd.isEmpty()) return
        readerDao.upsertBookmarks(
            plan.bookmarksToAdd.map { planned ->
                val source = planned.source
                BookmarkEntity(
                    id = planned.id,
                    bookId = source.bookId,
                    chapterIndex = source.chapterIndex,
                    charOffset = source.charOffset,
                    chapterTitle = source.chapterTitle,
                    createdAt = source.createdAt,
                    quote = source.quote,
                    contextBefore = source.contextBefore,
                    contextAfter = source.contextAfter,
                    locateState = source.locateState,
                )
            },
        )
    }

    private suspend fun writeNotes(plan: ImportPlan) {
        if (plan.notesToAdd.isEmpty()) return
        readerDao.upsertNotes(
            plan.notesToAdd.map { planned ->
                val source = planned.source
                NoteEntity(
                    id = planned.id,
                    bookId = source.bookId,
                    chapterIndex = source.chapterIndex,
                    charOffset = source.charOffset,
                    quote = source.quote,
                    contextBefore = source.contextBefore,
                    contextAfter = source.contextAfter,
                    content = source.content,
                    locateState = source.locateState,
                    createdAt = source.createdAt,
                )
            },
        )
    }

    private suspend fun rebuildAfterRestore(bookIds: List<String>): RebuildResult {
        val sourceAccess = access ?: return RebuildResult(0, 0)
        var rebuilt = 0
        var missing = 0

        bookIds.forEach { bookId ->
            val book = bookDao.findById(bookId) ?: return@forEach
            val state = sourceAccess.checkAccess(book.sourceUri)
            bookDao.updateSourceState(bookId, state.toSourceState().name)
            if (state != AccessState.GRANTED) {
                missing++
                return@forEach
            }
            val parser = parsing ?: return@forEach
            try {
                val parsed = parser.parse(book.sourceUri, displayNameOf(book), sourceAccess)
                if (parsed.chapters.isNotEmpty()) {
                    db.withTransaction {
                        readerDao.clearChapters(bookId)
                        readerDao.replaceChapters(
                            parsed.chapters.map {
                                ChapterEntity(
                                    bookId = bookId,
                                    chapterIndex = it.index,
                                    title = it.title,
                                    startChar = it.startChar,
                                    endChar = it.endChar,
                                    isFallback = it.isFallback,
                                )
                            },
                        )
                    }

                    parsed.encodingHint?.let { hint ->
                        bookDao.setEncoding(bookId, hint)
                    }
                    rebuilt++
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {

            }
        }
        return RebuildResult(rebuilt, missing)
    }

    private fun displayNameOf(book: BookEntity): String =
        book.sourceUri.substringAfterLast('/').ifBlank { book.title }

    private data class RebuildResult(val rebuilt: Int, val missing: Int)

    private fun AccessState.toSourceState(): SourceState = when (this) {
        AccessState.GRANTED -> SourceState.OK
        AccessState.PERMISSION_LOST -> SourceState.PERMISSION_LOST
        AccessState.MISSING -> SourceState.MISSING
    }
}
