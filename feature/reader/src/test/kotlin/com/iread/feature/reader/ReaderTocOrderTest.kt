package com.iread.feature.reader

import com.iread.engine.reader.ChapterSpan
import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderTocOrderTest {

    private val toc = (0 until 5).map { i ->
        TocEntry(
            chapterIndex = i,
            title = "第${i + 1}章",
            span = ChapterSpan(index = i, title = "第${i + 1}章", startChar = i * 1000, endChar = (i + 1) * 1000),
        )
    }

    private fun reversed() = toc.asReversed()

    @Test
    fun `正序时停在当前章`() {
        assertEquals(0, tocCurrentIndex(toc, currentCharOffset = 0, reversed = false))
        assertEquals(2, tocCurrentIndex(toc, currentCharOffset = 2500, reversed = false))
        assertEquals(4, tocCurrentIndex(toc, currentCharOffset = 4999, reversed = false))
    }

    @Test
    fun `倒序时停在反转后的同一条`() {

        assertEquals(2, tocCurrentIndex(reversed(), currentCharOffset = 2500, reversed = true))
        assertEquals(4, tocCurrentIndex(reversed(), currentCharOffset = 0, reversed = true))
        assertEquals(0, tocCurrentIndex(reversed(), currentCharOffset = 4999, reversed = true))
    }

    @Test
    fun `倒序不会把高亮甩到另一头`() {

        val first = tocCurrentIndex(reversed(), currentCharOffset = 100, reversed = true)
        assertEquals("读第 1 章时高亮必须落在倒序列表的最后一项", 4, first)
        assertEquals("第1章", reversed()[first].title)
    }

    @Test
    fun `偏移早于第一条时落到列表首项`() {

        assertEquals(0, tocCurrentIndex(toc, currentCharOffset = -1, reversed = false))
        assertEquals(0, tocCurrentIndex(reversed(), currentCharOffset = -1, reversed = true))
    }

    @Test
    fun `空目录返回负一`() {
        assertEquals(-1, tocCurrentIndex(emptyList(), currentCharOffset = 0, reversed = false))
        assertEquals(-1, tocCurrentIndex(emptyList(), currentCharOffset = 0, reversed = true))
    }

    @Test
    fun `单条目录两个方向都是它自己`() {
        val single = toc.take(1)
        assertEquals(0, tocCurrentIndex(single, currentCharOffset = 500, reversed = false))
        assertEquals(0, tocCurrentIndex(single.asReversed(), currentCharOffset = 500, reversed = true))
    }
}
