package com.iread.feature.reader

import com.iread.engine.reader.ChapterSpan
import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderSeekSnapTest {

    private val chapters = listOf(
        ChapterSpan(index = 0, title = "第一章", startChar = 0, endChar = 100),
        ChapterSpan(index = 1, title = "第二章", startChar = 100, endChar = 260),
        ChapterSpan(index = 2, title = "第三章", startChar = 260, endChar = 400),
    )

    @Test
    fun `章中间的位置吸到本章开头`() {
        assertEquals(100, snapToChapterStart(180, chapters))
    }

    @Test
    fun `章首位置保持不动`() {
        assertEquals(260, snapToChapterStart(260, chapters))
    }

    @Test
    fun `最后一章的末尾仍吸到该章开头`() {
        assertEquals(260, snapToChapterStart(399, chapters))
    }

    @Test
    fun `超出全书范围时吸附到最后章开头`() {
        assertEquals(260, snapToChapterStart(99_999, chapters))
    }

    @Test
    fun `没有章节时原样返回`() {
        assertEquals(42, snapToChapterStart(42, emptyList()))
    }
}
