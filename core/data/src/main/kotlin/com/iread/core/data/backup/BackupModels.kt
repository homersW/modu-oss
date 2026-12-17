package com.iread.core.data.backup

data class BackupSnapshot(
    val createdAt: Long,
    val appVersion: String,
    val categories: List<BackupCategory>,
    val groups: List<BackupGroup>,
    val books: List<BackupBook>,
    val progress: List<BackupProgress>,
    val bookmarks: List<BackupBookmark>,
    val notes: List<BackupNote>,
) {
    val isEmpty: Boolean
        get() = books.isEmpty() && bookmarks.isEmpty() && notes.isEmpty() && progress.isEmpty()

    companion object {
        val Empty = BackupSnapshot(0L, "", emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList())
    }
}

data class BackupCategory(
    val name: String,
    val sortOrder: Int,
    val isDefault: Boolean,
)

data class BackupGroup(
    val categoryName: String,
    val name: String,
    val sortOrder: Int,
)

data class BackupBook(
    val id: String,
    val title: String,
    val author: String,
    val format: String,
    val categoryName: String,
    val groupName: String?,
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

data class BackupProgress(
    val bookId: String,
    val chapterIndex: Int,
    val charOffset: Int,
    val virtualPage: Int,
    val progressPercent: Int,
    val updatedAt: Long,
)

data class BackupBookmark(
    val id: String,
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

data class BackupNote(
    val id: String,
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

object BackupFormat {
    const val MAGIC = "iread.backup"
    const val VERSION = 1

    const val MAX_ITEMS_PER_KIND = 20_000
}

sealed interface BackupReadResult {
    data class Ok(val snapshot: BackupSnapshot) : BackupReadResult

    enum class Reason {
        NOT_JSON,
        NOT_BACKUP,
        VERSION_TOO_NEW,
        CHECKSUM_MISMATCH,
        EMPTY,
        UNKNOWN,
    }

    data class Failed(val reason: Reason, val detail: String = "") : BackupReadResult
}
