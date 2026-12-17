package com.iread.engine.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterPaginatorTest {

    private val layout = PageLayout(
        widthPx = 10f,
        heightPx = 5f,
        fontSizePx = 1f,
        lineHeightPx = 1f,
    )

    private val singleLine = layout.copy(heightPx = 1f)

    private val paginator = ChapterPaginator(FixedWidthMeasurer())

    @Test
    fun `无换行文本按 行数×每行字数 切页`() {
        val pages = paginator.paginate("字".repeat(120), baseOffset = 100, layout = layout)

        assertEquals(3, pages.size)
        assertEquals(100, pages[0].startChar)
        assertEquals(150, pages[0].endChar)
        assertEquals(150, pages[1].startChar)
        assertEquals(200, pages[1].endChar)
        assertEquals(200, pages[2].startChar)
        assertEquals(220, pages[2].endChar)
    }

    @Test
    fun `页区间首尾相接且完整覆盖整章`() {
        val text = buildString {
            repeat(40) { append("第${it}行的正文内容，含标点。\n") }
        }
        val pages = paginator.paginate(text, baseOffset = 7, layout = layout)

        assertEquals(7, pages.first().startChar)
        assertEquals(7 + text.length, pages.last().endChar)
        pages.zipWithNext().forEach { (a, b) ->
            assertEquals("页与页之间不能有空洞：${a.endChar} != ${b.startChar}", a.endChar, b.startChar)
        }
        assertTrue(pages.all { it.length > 0 })
    }

    @Test
    fun `行内遇到换行提前断行`() {
        val text = "一二三\n后面还有很多很多字"

        val page = paginator.paginate(text, baseOffset = 0, layout = singleLine)[0]

        assertEquals("一二三\n", textOf(text, page))
    }

    @Test
    fun `行首禁则_标点不被推到行首`() {

        val text = "一二三四五六七八九十。后面还有很多很多字"

        val lines = paginator.paginate(text, baseOffset = 0, layout = singleLine)

        assertEquals("一二三四五六七八九", textOf(text, lines[0]))
        assertTrue("第二行应为「十。」：标点跟着上一行最后一个字一起下来", textOf(text, lines[1]).startsWith("十。"))
        assertTrue(
            "任何一行都不许以标点开头",
            lines.all { page ->
                val line = textOf(text, page)
                line.isEmpty() || line[0] !in "。，、；：？！"
            },
        )
    }

    @Test
    fun `行尾不留开引号`() {
        val text = "一二三四五六七八九「后面还有很多很多字"

        val lines = paginator.paginate(text, baseOffset = 0, layout = singleLine)

        assertFalse("行尾不允许出现开引号", textOf(text, lines[0]).contains("「"))
        assertTrue(textOf(text, lines[1]).startsWith("「"))
    }

    @Test
    fun `段首缩进只作用于段落第一行`() {

        val text = "字".repeat(30)

        val lines = paginator.paginate(text, baseOffset = 0, layout = singleLine.copy(firstLineIndentPx = 2f))

        assertEquals(8, lines[0].length)
        assertEquals(10, lines[1].length)
        assertEquals(10, lines[2].length)
    }

    @Test
    fun `换行之后的下一行重新缩进`() {
        val text = "一段话\n二段话\n"

        val lines = paginator.paginate(text, baseOffset = 0, layout = singleLine.copy(firstLineIndentPx = 2f))

        assertEquals("一段话\n", textOf(text, lines[0]))
        assertEquals("二段话\n", textOf(text, lines[1]))
    }

    @Test
    fun `空章节也返回一页`() {
        val pages = paginator.paginate("", baseOffset = 30, layout = layout)

        assertEquals(1, pages.size)
        assertEquals(30, pages[0].startChar)
        assertEquals(30, pages[0].endChar)
    }

    @Test
    fun `测量器返回零也能前进而不是死循环`() {

        val stubborn = ChapterPaginator(object : TextMeasurer {
            override fun fitChars(text: CharSequence, start: Int, end: Int, maxWidthPx: Float): Int = 0
        })
        val text = "字".repeat(30)

        val pages = stubborn.paginate(text, baseOffset = 0, layout = layout)

        assertEquals(0, pages.first().startChar)
        assertEquals(30, pages.last().endChar)
        assertEquals(6, pages.size)
    }

    @Test
    fun `有换行的长文本每页字符数不会超过上限`() {
        val text = buildString {
            repeat(200) { append("这一行的内容比较长，大约二十来个字。\n") }
        }
        val pages = paginator.paginate(text, baseOffset = 0, layout = layout)

        assertTrue(pages.all { it.length <= 50 })
        assertEquals(text.length, pages.sumOf { it.length })
    }

    private fun textOf(source: String, page: PageSlice): String =
        source.substring(page.startChar, page.endChar)
}

class ChapterLinesConsistencyTest {

    private val layout = PageLayout(
        widthPx = 10f,
        heightPx = 5f,
        fontSizePx = 1f,
        lineHeightPx = 1f,
        firstLineIndentPx = 2f,
    )

    private val paginator = ChapterPaginator(FixedWidthMeasurer())

    private val text = buildString {
        repeat(120) { append("第${it}段的内容写得长一些，用来跨越好几行。\n") }
        append("最后一段没有换行结尾")
    }

    @Test
    fun `逐页断行的总行数等于整章一次断行`() {
        val pages = paginator.paginate(text, baseOffset = 0, layout = layout)
        val whole = paginator.linesOf(text, 0, text.length, layout).size

        val perPage = pages.sumOf { page ->
            paginator.linesOf(text, page.startChar, page.endChar, layout).size
        }

        assertEquals("切页不能改变行数，否则界面会少画或多画行", whole, perPage)
    }

    @Test
    fun `每页的行数不超过每页行数上限`() {
        val pages = paginator.paginate(text, baseOffset = 0, layout = layout)

        pages.forEach { page ->
            val lines = paginator.linesOf(text, page.startChar, page.endChar, layout)
            assertTrue("第 ${page.startChar} 页有 ${lines.size} 行，超过上限 ${layout.linesPerPage}", lines.size <= layout.linesPerPage)
        }
    }

    @Test
    fun `页首落在段落中间时不缩进`() {

        val pages = paginator.paginate(text, baseOffset = 0, layout = layout)
        val midParagraph = pages.first { it.startChar > 0 && text[it.startChar - 1] != '\n' }

        val firstLine = paginator.linesOf(text, midParagraph.startChar, midParagraph.endChar, layout).first()

        assertEquals("页首在段中间若还缩进，读者会看到半段被推了一下", 0f, firstLine.indentPx, 0f)
    }

    @Test
    fun `段落首行缩进且只缩进一次`() {

        val oneParagraph = "字".repeat(30)
        val lines = paginator.linesOf(oneParagraph, 0, oneParagraph.length, layout)

        assertEquals(2f, lines[0].indentPx, 0f)
        assertEquals("首行要让出缩进宽度：10 - 2 = 8", 8, lines[0].length)
        assertTrue("同一段的续行不应缩进", lines.drop(1).all { it.indentPx == 0f })
        assertEquals(10, lines[1].length)
    }

    @Test
    fun `单次测量只扫描一行范围而不是整章`() {

        var maxWindow = 0
        val inner = FixedWidthMeasurer()
        val spy = object : TextMeasurer {
            override fun fitChars(text: CharSequence, start: Int, end: Int, maxWidthPx: Float): Int {
                maxWindow = maxOf(maxWindow, end - start)
                return inner.fitChars(text, start, end, maxWidthPx)
            }
        }

        val longText = "字".repeat(200_000)
        ChapterPaginator(spy).paginate(longText, baseOffset = 0, layout = layout)

        assertTrue(
            "单次测量窗口是 $maxWindow 字符；必须是一行量级（≤4096），不能接近全文 ${longText.length}",
            maxWindow <= 4096,
        )
    }

    @Test
    fun `空行保留为一行但不含字符`() {
        val blankText = "第一段\n\n第二段\n"
        val lines = paginator.linesOf(blankText, 0, blankText.length, layout)

        assertEquals(3, lines.size)
        assertTrue("中间的段落空行必须占一行，否则整页会往上错一格", lines[1].isBlank)
        assertEquals("第二段", blankText.substring(lines[2].start, lines[2].end))
    }

    @Test
    fun `段首自带的空格被吸收_缩进不会叠加`() {

        val mixed = "\u3000\u3000带空格的段落内容\n不带空格的段落\n"

        val lines = paginator.linesOf(mixed, 0, mixed.length, layout)

        assertEquals(2, lines.size)
        assertEquals("缩进只能由引擎给，与原文有没有空格无关", 2f, lines[0].indentPx, 0f)
        assertEquals(2f, lines[1].indentPx, 0f)
        assertEquals("带空格的段落内容", mixed.substring(lines[0].start, lines[0].end))
        assertEquals("段首空格不上屏", '带', mixed[lines[0].start])
    }

    @Test
    fun `段首空格不占用首行行宽`() {

        val withBlank = "\u3000\u3000" + "字".repeat(20) + "\n"
        val without = "字".repeat(20) + "\n"

        val a = paginator.linesOf(withBlank, 0, withBlank.length, layout).first()
        val b = paginator.linesOf(without, 0, without.length, layout).first()

        assertEquals("首行能放几个字必须与原文有没有段首空格无关", b.length, a.length)
        assertEquals(8, a.length)
    }

    @Test
    fun `行区间接起来能还原原文且不含换行`() {
        val lines = paginator.linesOf(text, 0, 300, layout)
        val rebuilt = buildString {
            lines.forEachIndexed { index, line ->
                if (index > 0) append('\n')
                append(text, line.start, line.end)
            }
        }

        val original = text.substring(0, lines.last().end)
        assertEquals(original.replace("\n", ""), rebuilt.replace("\n", ""))
        assertTrue("行内不该带换行符", lines.none { text.substring(it.start, it.end).contains('\n') })
    }
}

internal class FixedWidthMeasurer(private val charWidthPx: Float = 1f) : TextMeasurer {
    override fun fitChars(text: CharSequence, start: Int, end: Int, maxWidthPx: Float): Int {
        val fit = (maxWidthPx / charWidthPx).toInt()
        return fit.coerceIn(0, end - start)
    }
}
