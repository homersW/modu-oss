package com.iread.engine.reader

import com.iread.core.model.ReadingPosition
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderSessionTest {

    private val layout = PageLayout(widthPx = 10f, heightPx = 5f, fontSizePx = 1f, lineHeightPx = 1f)

    private val largerLayout = PageLayout(widthPx = 5f, heightPx = 3f, fontSizePx = 2f, lineHeightPx = 2f)

    private val chapters = (0 until 3).map { index ->
        ChapterSpan(
            index = index,
            title = "第${index + 1}章 测试",
            startChar = index * CHAPTER_LENGTH,
            endChar = (index + 1) * CHAPTER_LENGTH,
        )
    }

    private val session = ReaderSession(
        chapters = chapters,
        textSource = { index -> "字".repeat(CHAPTER_LENGTH) },
        initialLayout = layout,
        paginator = ChapterPaginator(FixedWidthMeasurer()),
    )

    @Test
    fun `每章按排版切页`() = runBlocking {
        val pages = session.pagesOf(0)

        assertEquals(2, pages.pageCount)
        assertEquals(0, pages.pages[0].startChar)
        assertEquals(50, pages.pages[0].endChar)
        assertEquals(100, pages.pages[1].endChar)
    }

    @Test
    fun `位置到页与页到位置可以往返`() = runBlocking {
        repeat(3) { chapterIndex ->
            val pages = session.pagesOf(chapterIndex)
            repeat(pages.pageCount) { pageIndex ->
                val position = session.positionAtPage(chapterIndex, pageIndex)
                assertEquals(chapterIndex, position.chapterIndex)
                assertEquals(pageIndex, pages.pageIndexOf(position.charOffset))
            }
        }
    }

    @Test
    fun `章节中间的位置落在正确的页且页码是 1 基`() = runBlocking {

        val snapshot = session.describe(ReadingPosition(chapterIndex = 1, charOffset = 170))

        assertEquals(1, snapshot.chapterIndex)
        assertEquals("第2章 测试", snapshot.chapterTitle)
        assertEquals(2, snapshot.virtualPage)
        assertEquals(2, snapshot.chapterPageCount)
        assertEquals(70, snapshot.charOffset - chapters[1].startChar)
    }

    @Test
    fun `重排后同一位置仍是同一位置_只有页码变化`() = runBlocking {
        val anchor = ReadingPosition(chapterIndex = 0, charOffset = 80)
        val before = session.describe(anchor)
        assertEquals(2, before.virtualPage)

        val after = session.repaginate(largerLayout, anchor)

        assertEquals(anchor.charOffset, after.charOffset)
        assertEquals(anchor.chapterIndex, after.chapterIndex)
        assertTrue("字号变大后每页字数变少，页码应变大", after.virtualPage > before.virtualPage)
        assertEquals(largerLayout, session.layout)
        assertEquals(1, session.cachedChapterCount())
    }

    @Test
    fun `翻到章末进入下一章第一页`() = runBlocking {
        val lastPageOfFirst = session.positionAtPage(0, 1)
        val next = session.nextPage(lastPageOfFirst)

        assertEquals(1, next!!.chapterIndex)
        assertEquals(chapters[1].startChar, next.charOffset)
    }

    @Test
    fun `章节第一页往前翻进入上一章最后一页`() = runBlocking {
        val firstPageOfSecond = session.positionAtPage(1, 0)
        val previous = session.previousPage(firstPageOfSecond)

        assertEquals(0, previous!!.chapterIndex)
        assertEquals(50, previous.charOffset)
    }

    @Test
    fun `全书首页往前翻与末页往后翻都返回 null`() = runBlocking {
        assertNull(session.previousPage(ReadingPosition(0, 0)))

        val lastChapter = chapters.last()
        val lastPage = session.pagesOf(lastChapter.index).pages.last().startChar
        assertNull(session.nextPage(ReadingPosition(lastChapter.index, lastPage)))
    }

    @Test
    fun `百分比由位置正向计算且单调`() = runBlocking {
        assertEquals(0, session.percentIntOf(0))
        assertEquals(100, session.percentIntOf(session.totalChars))

        val samples = listOf(0, 50, 150, 299).map { session.percentOf(it) }
        assertEquals(samples.sorted(), samples)

        assertEquals(50, session.percentIntOf(150))
    }

    @Test
    fun `缓存只保留最近几章`() = runBlocking {
        val many = (0 until 6).map { index ->
            ChapterSpan(index, "第${index + 1}章", index * CHAPTER_LENGTH, (index + 1) * CHAPTER_LENGTH)
        }
        val bigSession = ReaderSession(
            chapters = many,
            textSource = { index -> "字".repeat(CHAPTER_LENGTH) },
            initialLayout = layout,
            paginator = ChapterPaginator(FixedWidthMeasurer()),
            cacheCapacity = 3,
        )

        many.forEach { bigSession.pagesOf(it.index) }

        assertEquals(3, bigSession.cachedChapterCount())
    }

    @Test
    fun `不存在的章节给出明确异常而不是静默空白`() = runBlocking {
        val thrown = runCatching { session.pagesOf(99) }.exceptionOrNull()

        assertTrue(thrown is NoSuchElementException)
    }

    private companion object {
        const val CHAPTER_LENGTH = 100
    }
}
