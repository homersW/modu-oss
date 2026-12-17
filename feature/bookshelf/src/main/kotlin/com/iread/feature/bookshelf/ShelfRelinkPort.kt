package com.iread.feature.bookshelf

import com.iread.core.data.usecase.RelinkOutcome

fun interface ShelfRelinkPort {
    suspend fun relink(bookId: String, uri: String): RelinkOutcome
}

fun relinkMessage(outcome: RelinkOutcome): String = when (outcome) {
    is RelinkOutcome.Relinked -> buildString {
        append("已重新关联，共 ${outcome.chapterCount} 章")

        if (outcome.formatChanged) append("（文件格式已变化）")
    }
    is RelinkOutcome.Failed -> when (val reason = outcome.reason) {
        RelinkOutcome.Failure.BOOK_GONE -> "这本书的记录已不存在，请刷新后重试"
        RelinkOutcome.Failure.SOURCE_UNAVAILABLE -> "打不开这个文件：可能已被移动或授权已失效"
        is RelinkOutcome.Failure.AlreadyInShelf -> "这个文件已经是书架上「${reason.title}」的源文件"
        is RelinkOutcome.Failure.SameContent -> "这个文件与书架上「${reason.title}」是同一份内容"
        RelinkOutcome.Failure.PARSE_ERROR -> "解析失败：编码无法识别或文件已损坏，未做任何改动"
        RelinkOutcome.Failure.EMPTY_CONTENT -> "这个文件没有可读内容，未做任何改动"
        RelinkOutcome.Failure.DRM_PROTECTED -> "这本书有 DRM 加密保护，无法打开"
    }
}
