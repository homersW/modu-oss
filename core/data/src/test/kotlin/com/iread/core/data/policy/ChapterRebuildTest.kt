package com.iread.core.data.policy

import com.iread.core.model.Chapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChapterRebuildTest {

    private fun chapter(index: Int, start: Int, end: Int) = Chapter(
        bookId = "b1",
        index = index,
        title = "第 $index 章",
        startChar = start,
        endChar = end,
    )

    private val threeChapters = listOf(
        chapter(0, 0, 100),
        chapter(1, 100, 200),
        chapter(2, 200, 300),
    )

    @Test
    fun `0% 落在第一章开头`() {
        val position = ChapterRebuild.relocateProgress(threeChapters, 0)
        assertEquals(0, position?.chapterIndex)
        assertEquals(0, position?.charOffset)
    }

    @Test
    fun `50% 落在第二章中间`() {

        val position = ChapterRebuild.relocateProgress(threeChapters, 50)
        assertEquals(1, position?.chapterIndex)
        assertEquals(50, position?.charOffset)
    }

    @Test
    fun `100% 落在最后一章末尾，不会越界`() {
        val position = ChapterRebuild.relocateProgress(threeChapters, 100)
        assertEquals(2, position?.chapterIndex)
        assertEquals(100, position?.charOffset)
    }

    @Test
    fun `落在章与章的间隙时归到前面那一章，不跳到最后一章`() {

        val gapped = listOf(
            chapter(0, 0, 50),
            chapter(1, 60, 110),
            chapter(2, 120, 170),
            chapter(3, 180, 230),
        )

        val position = ChapterRebuild.relocateProgress(gapped, 25)

        assertEquals(0, position?.chapterIndex)
        assertEquals(50, position?.charOffset)
    }

    @Test
    fun `章节表为空时没有可落的位置`() {
        assertNull(ChapterRebuild.relocateProgress(emptyList(), 50))
    }

    @Test
    fun `全书长度为 0 时落在第一章开头，而不是算出负数`() {
        val degenerate = listOf(chapter(0, 0, 0), chapter(1, 0, 0))
        val position = ChapterRebuild.relocateProgress(degenerate, 80)
        assertEquals(0, position?.chapterIndex)
        assertEquals(0, position?.charOffset)
    }

    @Test
    fun `百分比越界会被夹到 0 到 100`() {
        assertEquals(0, ChapterRebuild.relocateProgress(threeChapters, -20)?.charOffset)
        assertEquals(2, ChapterRebuild.relocateProgress(threeChapters, 500)?.chapterIndex)
    }
}
