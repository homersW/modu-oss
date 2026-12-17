package com.iread.core.data.policy

import com.iread.core.model.Chapter
import com.iread.core.model.ReadingPosition

object ChapterRebuild {

    fun relocateProgress(chapters: List<Chapter>, progressPercent: Int): ReadingPosition? {
        if (chapters.isEmpty()) return null

        val total = chapters.last().endChar
        if (total <= 0) return ReadingPosition(chapters.first().index, 0)

        val percent = progressPercent.coerceIn(0, 100)
        val target = (total.toLong() * percent / 100L).toInt()

        val chapter = chapters.lastOrNull { it.startChar <= target } ?: chapters.first()
        val offset = (target - chapter.startChar)
            .coerceIn(0, (chapter.endChar - chapter.startChar).coerceAtLeast(0))
        return ReadingPosition(chapter.index, offset)
    }
}
