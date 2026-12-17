package com.iread.feature.reader

import com.iread.engine.reader.ChapterSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TocVolumeScopeTest {

    private fun entry(index: Int, title: String, level: Int) = TocEntry(
        chapterIndex = index,
        title = title,
        span = ChapterSpan(index = index, title = title, startChar = index * 100, endChar = index * 100 + 99),
        level = level,
    )

    private val twoVolumes = listOf(
        entry(0, "第一卷 少年游", 0),
        entry(1, "第一章 起", 1),
        entry(2, "第二章 承", 1),
        entry(3, "第二卷 风雨路", 0),
        entry(4, "第一章 转", 1),
    )

    @Test
    fun `卷的判定与折叠箭头一致_只有后面层级更深的才算卷`() {
        assertEquals(listOf(0, 3), volumeRowIndexes(twoVolumes))
    }

    @Test
    fun `平铺目录没有卷`() {
        val flat = listOf(entry(0, "第一章", 0), entry(1, "第二章", 0))

        assertTrue(volumeRowIndexes(flat).isEmpty())

        assertTrue(volumeRowIndexes(flat).size < 2)
    }

    @Test
    fun `只有一个卷时也不显示下拉`() {
        val oneVolume = listOf(entry(0, "第一卷", 0), entry(1, "第一章", 1))

        assertEquals(1, volumeRowIndexes(oneVolume).size)
    }

    @Test
    fun `三层目录时下拉只取顶层`() {
        val threeLevels = listOf(
            entry(0, "第一部", 0),
            entry(1, "第一卷", 1),
            entry(2, "第一章", 2),
            entry(3, "第二卷", 1),
            entry(4, "第一章", 2),
        )

        assertEquals(listOf(0), volumeRowIndexes(threeLevels))
    }
}
