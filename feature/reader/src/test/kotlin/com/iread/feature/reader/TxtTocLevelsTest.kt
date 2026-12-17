package com.iread.feature.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TxtTocLevelsTest {

    @Test
    fun `卷本身是顶层_其后的章缩进一级`() {
        val levels = tocLevelsForTitles(listOf("第一卷 少年", "第一章 起", "第二章 承"))

        assertEquals(listOf(0, 1, 1), levels)
    }

    @Test
    fun `换卷时层级回到顶层_下一卷的章继续缩进`() {
        val levels = tocLevelsForTitles(
            listOf("第一卷 上", "第一章 甲", "第二卷 下", "第一章 乙"),
        )

        assertEquals(listOf(0, 1, 0, 1), levels)
    }

    @Test
    fun `第一卷之前的序章保持顶层`() {
        val levels = tocLevelsForTitles(listOf("序章", "第一章 甲", "第一卷 起", "第一章 乙"))

        assertEquals(listOf(0, 0, 0, 1), levels)
    }

    @Test
    fun `没有卷的书全部顶层_与以前一致`() {
        val levels = tocLevelsForTitles(listOf("第一章", "第二章", "第三章"))

        assertEquals(listOf(0, 0, 0), levels)
    }

    @Test
    fun `卷的各种写法都能认出来`() {
        assertEquals(0, tocLevelsForTitles(listOf("卷二 风起"))[0])
        assertEquals(0, tocLevelsForTitles(listOf("  第 3 卷 归途"))[0])
        assertEquals(0, tocLevelsForTitles(listOf("卷1 开端"))[0])
    }

    @Test
    fun `末卷装了全书大半章时末卷及其子项都顶层`() {
        val titles = buildList {
            add("第一卷 起")
            repeat(30) { add("第${it + 1}章 甲") }
            add("第二卷 承")
            repeat(120) { add("第${it + 1}章 乙") }
        }

        val levels = tocLevelsForTitles(titles)

        assertEquals("第一卷仍是顶层", 0, levels[0])
        assertEquals("第一卷的章仍缩进", 1, levels[1])
        assertEquals("末卷行本身顶层", 0, levels[31])
        assertTrue("末卷的章不再缩进", levels.drop(31).all { it == 0 })
    }

    @Test
    fun `末卷占比正常时仍然缩进`() {
        val titles = buildList {
            add("第一卷 起")
            repeat(60) { add("第${it + 1}章 甲") }
            add("第二卷 承")
            repeat(40) { add("第${it + 1}章 乙") }
        }

        val levels = tocLevelsForTitles(titles)

        assertEquals(1, levels[1])

        assertEquals(0, levels[61])
        assertTrue("末卷的章仍缩进一级", levels.drop(62).all { it == 1 })
    }

    @Test
    fun `短书即使只有一卷也保持缩进`() {
        val titles = buildList {
            add("第一卷")
            repeat(20) { add("第${it + 1}章") }
        }

        val levels = tocLevelsForTitles(titles)

        assertTrue("50 章以下不判断摊平", levels.drop(1).all { it == 1 })
    }
}
