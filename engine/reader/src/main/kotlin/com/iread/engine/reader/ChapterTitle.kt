package com.iread.engine.reader

object ChapterTitle {

    const val MAX_TITLE_CHARS = 24

    private val PREFIX = Regex("^\\s*第[0-9０-９一二三四五六七八九十百千零两]{1,8}[章节回]")

    fun isTitleLine(text: CharSequence, start: Int, end: Int): Boolean {
        if (start < 0 || end > text.length || end <= start) return false
        if (end - start > MAX_TITLE_CHARS) return false
        if (!isAtChapterHead(text, start)) return false
        return PREFIX.containsMatchIn(text.subSequence(start, end))
    }

    private fun isAtChapterHead(text: CharSequence, start: Int): Boolean {
        var i = start - 1
        while (i >= 0 && isBlank(text[i])) i--
        return i < 0
    }

    private fun isBlank(c: Char): Boolean = c == ' ' || c == '\u3000' || c == '\t'
}
