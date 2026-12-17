package com.iread.engine.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterTitleBoldTest {

    private val singleLine = PageLayout(
        widthPx = 10f,
        heightPx = 1f,
        fontSizePx = 1f,
        lineHeightPx = 1f,
    )

    private val boldMeasurer = FixedWidthMeasurer(1.4f)

    private fun paginatorWithTitle() = ChapterPaginator(FixedWidthMeasurer(1f), boldMeasurer)

    private fun firstLine(text: String, paginator: ChapterPaginator): ReaderLine =
        paginator.linesOf(text, 0, text.length, singleLine).first()

    @Test
    fun `标题行用粗体度量，行尾不越出可用宽度`() {
        val text = "第一章 很长很长的标题名称"
        val line = firstLine(text, paginatorWithTitle())

        assertTrue("这一行应被识别为标题", line.isTitle)

        assertEquals("粗体行必须按 7 字断", 7, line.end - line.start)
    }

    @Test
    fun `正文行不受标题度量影响`() {
        val text = "第一章 标题\n这是正文内容，应该按常规字重断行。"
        val lines = paginatorWithTitle().linesOf(text, 0, text.length, singleLine)

        assertTrue(lines[0].isTitle)
        assertFalse("第二行是正文，不能带标题标记", lines[1].isTitle)
        assertEquals("正文按 10 字断", 10, lines[1].end - lines[1].start)
    }

    @Test
    fun `没有标题测量器时不上标题标记`() {
        val text = "第一章 标题"
        val line = firstLine(text, ChapterPaginator(FixedWidthMeasurer(1f)))
        assertFalse(line.isTitle)
    }

    @Test
    fun `不是章首的行不会被误当成标题`() {
        val text = "这是第一段正文，不是标题。\n第一章 真正的标题"
        val lines = paginatorWithTitle().linesOf(text, 0, text.length, singleLine)
        assertFalse("章首第一行是正文，不该加粗", lines[0].isTitle)
    }

    @Test
    fun `第二天这种正文词不会被当成标题`() {
        val text = "第二天他醒得很早。"
        assertFalse(firstLine(text, paginatorWithTitle()).isTitle)
    }

    @Test
    fun `带段首空白的标题也能识别`() {

        val text = "\u3000\u3000第一章 开端"
        val line = firstLine(text, paginatorWithTitle())
        assertTrue("吸收空白后仍应识别为标题", line.isTitle)
    }

    @Test
    fun `标题过长时按正文处理`() {

        val wide = singleLine.copy(widthPx = 40f)
        val text = "第一章 " + "字".repeat(ChapterTitle.MAX_TITLE_CHARS + 5)
        val line = paginatorWithTitle().linesOf(text, 0, text.length, wide).first()
        assertTrue("这一行本身就超过标题长度上限", line.end - line.start > ChapterTitle.MAX_TITLE_CHARS)
        assertFalse("超过上限的长行只可能是正文", line.isTitle)
    }

    @Test
    fun `标题按粗体断行后仍然完整覆盖全章`() {
        val text = "第一章 一个比较长的章节标题需要折行\n正文开始。"
        val layout = singleLine.copy(heightPx = 2f)
        val pages = paginatorWithTitle().paginate(text, baseOffset = 0, layout = layout)

        assertEquals(0, pages.first().startChar)
        assertEquals(text.length, pages.last().endChar)
        pages.zipWithNext().forEach { (a, b) ->
            assertEquals("页之间不能有空洞", a.endChar, b.startChar)
        }
    }

    @Test
    fun `标题与正文的行拼回去能还原原文`() {
        val text = "第三章 风起\n正文正文正文正文正文正文"
        val lines = paginatorWithTitle().linesOf(text, 0, text.length, singleLine)
        val rebuilt = lines.joinToString("") { text.substring(it.start, it.end) }
        assertEquals(text.replace("\n", ""), rebuilt)
    }
}
