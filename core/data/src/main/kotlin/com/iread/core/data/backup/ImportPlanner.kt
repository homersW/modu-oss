package com.iread.core.data.backup

object ImportPlanner {

    fun plan(current: BackupSnapshot, incoming: BackupSnapshot): ImportPlan {
        val localBooksById = current.books.associateBy { it.id }
        val localHashes = current.books.mapNotNull { it.contentHash?.takeIf { h -> h.isNotBlank() } }.toSet()

        val newBooks = mutableListOf<BackupBook>()
        val duplicates = mutableListOf<BackupBook>()
        val conflicts = mutableListOf<BookConflict>()
        val lookalikes = mutableListOf<BackupBook>()

        incoming.books.forEach { book ->
            val local = localBooksById[book.id]
            when {
                local == null -> {
                    newBooks += book
                    val hash = book.contentHash

                    if (hash != null && hash.isNotBlank() && hash in localHashes) lookalikes += book
                }

                sameFingerprint(local, book) -> duplicates += book

                else -> conflicts += BookConflict(
                    incoming = book,
                    local = local,
                    reason = conflictReason(local, book),
                )
            }
        }

        val booksAfter = localBooksById.keys + newBooks.map { it.id }
        val localProgress = current.progress.associateBy { it.bookId }

        val progressToApply = mutableListOf<BackupProgress>()
        val progressKeptLocal = mutableListOf<BackupProgress>()
        var orphanProgress = 0

        incoming.progress.forEach { row ->
            if (row.bookId !in booksAfter) {
                orphanProgress++
                return@forEach
            }
            val local = localProgress[row.bookId]
            when {
                local == null -> progressToApply += row
                row.updatedAt > local.updatedAt -> progressToApply += row
                local.updatedAt > row.updatedAt -> progressKeptLocal += row

                local.chapterIndex == row.chapterIndex && local.charOffset == row.charOffset ->
                    progressKeptLocal += row

                else -> progressKeptLocal += row
            }
        }

        val localBookmarks = current.bookmarks.associateBy { it.id }
        val plannedBookmarks = mutableListOf<PlannedBookmark>()
        var orphanBookmarks = 0
        incoming.bookmarks.forEach { mark ->
            if (mark.bookId !in booksAfter) {
                orphanBookmarks++
                return@forEach
            }
            val local = localBookmarks[mark.id]
            when {
                local == null -> plannedBookmarks += PlannedBookmark(mark.id, mark)

                local.bookId == mark.bookId && local.chapterIndex == mark.chapterIndex &&
                    local.charOffset == mark.charOffset -> Unit

                else -> plannedBookmarks += PlannedBookmark(freshId("bookmark", mark.id, plannedBookmarks.size), mark)
            }
        }

        val localNotes = current.notes.associateBy { it.id }
        val plannedNotes = mutableListOf<PlannedNote>()
        var orphanNotes = 0
        incoming.notes.forEach { note ->
            if (note.bookId !in booksAfter) {
                orphanNotes++
                return@forEach
            }
            val local = localNotes[note.id]
            when {
                local == null -> plannedNotes += PlannedNote(note.id, note)

                local.quote == note.quote && local.content == note.content && local.charOffset == note.charOffset -> Unit

                else -> plannedNotes += PlannedNote(freshId("note", note.id, plannedNotes.size), note)
            }
        }

        val localCategoryNames = current.categories.map { it.name }.toSet()
        val categoriesToCreate = incoming.categories.filter { it.name !in localCategoryNames }

        val localGroupKeys = current.groups.map { it.categoryName to it.name }.toSet()
        val groupsToCreate = incoming.groups.filter { (it.categoryName to it.name) !in localGroupKeys }

        return ImportPlan(
            backupCreatedAt = incoming.createdAt,
            appVersion = incoming.appVersion,
            newBooks = newBooks,
            duplicateBooks = duplicates,
            conflictBooks = conflicts,
            lookalikeBooks = lookalikes,
            categoriesToCreate = categoriesToCreate,
            groupsToCreate = groupsToCreate,
            progressToApply = progressToApply,
            progressKeptLocal = progressKeptLocal,
            bookmarksToAdd = plannedBookmarks,
            notesToAdd = plannedNotes,
            orphanProgress = orphanProgress,
            orphanBookmarks = orphanBookmarks,
            orphanNotes = orphanNotes,
        )
    }

    private fun sameFingerprint(local: BackupBook, incoming: BackupBook): Boolean {
        val a = local.contentHash?.takeIf { it.isNotBlank() }
        val b = incoming.contentHash?.takeIf { it.isNotBlank() }
        if (a != null && b != null) return a == b
        return local.title == incoming.title && local.fileSize == incoming.fileSize
    }

    private fun conflictReason(local: BackupBook, incoming: BackupBook): String = when {
        local.title != incoming.title -> "书名不同"
        local.fileSize != incoming.fileSize -> "文件体积不同"
        local.contentHash != incoming.contentHash -> "内容指纹不同"
        else -> "元数据不同"
    }

    private fun freshId(prefix: String, originalId: String, index: Int): String =
        "$prefix-imported-$originalId-$index"
}

data class PlannedBookmark(val id: String, val source: BackupBookmark)

data class PlannedNote(val id: String, val source: BackupNote)

data class BookConflict(
    val incoming: BackupBook,
    val local: BackupBook,
    val reason: String,
)

data class ImportPlan(
    val backupCreatedAt: Long,
    val appVersion: String,
    val newBooks: List<BackupBook>,
    val duplicateBooks: List<BackupBook>,
    val conflictBooks: List<BookConflict>,
    val lookalikeBooks: List<BackupBook>,
    val categoriesToCreate: List<BackupCategory>,
    val groupsToCreate: List<BackupGroup>,
    val progressToApply: List<BackupProgress>,
    val progressKeptLocal: List<BackupProgress>,
    val bookmarksToAdd: List<PlannedBookmark>,
    val notesToAdd: List<PlannedNote>,
    val orphanProgress: Int,
    val orphanBookmarks: Int,
    val orphanNotes: Int,
) {
    val hasAnythingToApply: Boolean
        get() = newBooks.isNotEmpty() || progressToApply.isNotEmpty() ||
            bookmarksToAdd.isNotEmpty() || notesToAdd.isNotEmpty() ||
            categoriesToCreate.isNotEmpty() || groupsToCreate.isNotEmpty()

    fun headline(): String = buildString {
        append("新增 ${newBooks.size} 本")
        if (duplicateBooks.isNotEmpty()) append(" · 已有 ${duplicateBooks.size} 本")
        if (conflictBooks.isNotEmpty()) append(" · 冲突 ${conflictBooks.size} 本")
        if (bookmarksToAdd.isNotEmpty()) append(" · 书签 ${bookmarksToAdd.size} 条")
        if (notesToAdd.isNotEmpty()) append(" · 笔记 ${notesToAdd.size} 条")
        if (progressToApply.isNotEmpty()) append(" · 进度 ${progressToApply.size} 项")
    }
}
