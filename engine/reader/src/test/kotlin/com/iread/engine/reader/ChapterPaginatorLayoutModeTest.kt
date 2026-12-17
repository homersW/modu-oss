package com.iread.engine.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterPaginatorLayoutModeTest {

    private val bodyMeasurer = FixedWidthMeasurer(1f)

    private val boldMeasurer = FixedWidthMeasurer(1.4f)

    private val paginator = ChapterPaginator(bodyMeasurer, boldMeasurer)

    private fun layout(
        standard: Boolean,
        paragraphSpacingPx: Float = 0f,
    ): PageLayout = PageLayout(
        widthPx = 10f,
        heightPx = 3f,
        fontSizePx = 1f,
        lineHeightPx = 1f,
        firstLineIndentPx = if (standard) 2f else 0f,
        paragraphSpacingPx = paragraphSpacingPx,
        absorbLeadingBlanks = standard,
        styleChapterTitle = standard,
    )

    private fun firstLine(text: String, standard: Boolean): ReaderLine =
        paginator.linesOf(text, 0, text.length, layout(standard)).first()

    @Test
    fun `标准模式吸收段首空白，缩进由引擎施加`() {
        val text = "\u3000\u3000这是第一段正文"
        val line = firstLine(text, standard = true)

        assertEquals("段首两个全角空格不进显示区间", 2, line.start)
        assertEquals("缩进来自 layout.firstLineIndentPx", 2f, line.indentPx, 0f)
    }

    @Test
    fun `保留原书模式不吸收段首空白`() {
        val text = "\u3000\u3000这是第一段正文"
        val line = firstLine(text, standard = false)

        assertEquals("原书自带的两格空白必须原样保留", 0, line.start)
        assertEquals("引擎不再额外加缩进", 0f, line.indentPx, 0f)
    }

    @Test
    fun `两种模式下整章都被完整覆盖`() {
        val text = "\u3000\u3000第一段。\n\u3000\u3000第二段，长一点的内容。\n第三段。"
        val pageLayout = layout(standard = true)

        val standard = paginator.paginate(text, baseOffset = 0, layout = pageLayout)
        val original = paginator.paginate(text, baseOffset = 0, layout = pageLayout.copy(
            absorbLeadingBlanks = false,
            firstLineIndentPx = 0f,
        ))

        listOf(standard, original).forEach { pages ->
            assertEquals(0, pages.first().startChar)
            assertEquals(text.length, pages.last().endChar)
            pages.zipWithNext().forEach { (a, b) -> assertEquals("页之间不能有空洞", a.endChar, b.startChar) }
        }
    }

    @Test
    fun `保留原书模式不把章首行当标题`() {
        val text = "第一章 开端"

        assertTrue("标准模式下应识别为标题", firstLine(text, standard = true).isTitle)
        assertFalse("保留原书模式下标题与正文同字重", firstLine(text, standard = false).isTitle)
    }

    @Test
    fun `保留原书模式标题行按正文字重断行`() {
        val text = "第一章 一个很长的标题需要折行处理"
        val line = firstLine(text, standard = false)

        assertEquals(10, line.end - line.start)
    }

    @Test
    fun `段距折算进实际行高，每页行数变少`() {
        val noSpacing = layout(standard = true)
        val withSpacing = layout(standard = true, paragraphSpacingPx = 1f)

        assertEquals("3 格高度、行高 1 → 3 行", 3, noSpacing.linesPerPage)
        assertEquals("行高变成 2 → 只剩 1 行", 1, withSpacing.linesPerPage)
        assertEquals(2f, withSpacing.effectiveLineHeight, 0f)
    }

    @Test
    fun `段距调大后页数变多且内容不丢`() {

        val text = (1..70).joinToString("") { "字" }
        val base = paginator.paginate(text, baseOffset = 0, layout = layout(standard = true))
        val spaced = paginator.paginate(
            text,
            baseOffset = 0,
            layout = layout(standard = true, paragraphSpacingPx = 0.5f),
        )

        assertTrue("段距让每页行数从 3 降到 2，页数必须增加", spaced.size > base.size)
        assertEquals("总覆盖长度不变", text.length, spaced.last().endChar - spaced.first().startChar)
    }
}
