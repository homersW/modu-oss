package com.iread.engine.reader

import com.iread.core.model.IMAGE_PLACEHOLDER
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChapterPaginatorImageTest {

    private val layout = PageLayout(
        widthPx = 10f,
        heightPx = 5f,
        fontSizePx = 1f,
        lineHeightPx = 1f,
    )

    private val paginator = ChapterPaginator(FixedWidthMeasurer())

    private val withImage = "前\n\n$IMAGE_PLACEHOLDER\n\n后"

    private fun rowsOf(rows: Int) = ImageRowCounter { rows }

    @Test
    fun `图片独占一行且下方补齐 N-1 个空行`() {
        val lines = paginator.linesOf(withImage, 0, withImage.length, layout, rowsOf(3))

        assertEquals(7, lines.size)
        assertFalse(lines[0].isImage)
        assertTrue(lines[2].isImage)
        assertEquals("图片行恰好覆盖那一个占位符", 1, lines[2].length)
        assertEquals(IMAGE_PLACEHOLDER, withImage[lines[2].start])

        assertTrue(lines[3].isBlank)
        assertTrue(lines[4].isBlank)
        assertFalse(lines[5].isImage)
        assertTrue(lines[5].isBlank)
    }

    @Test
    fun `没有插图表时退化成一行并仍然标记为图片`() {
        val lines = paginator.linesOf(withImage, 0, withImage.length, layout, imageRows = null)

        assertEquals(5, lines.size)
        assertTrue(lines[2].isImage)

        assertEquals(1, lines[2].length)
    }

    @Test
    fun `一行的图不产生多余空行`() {
        val lines = paginator.linesOf(withImage, 0, withImage.length, layout, rowsOf(1))

        assertEquals(5, lines.size)
        assertTrue(lines[2].isImage)
    }

    @Test
    fun `图片整体不跨页`() {

        val text = "字\n字\n字\n字\n\n$IMAGE_PLACEHOLDER\n\n尾"
        val pages = paginator.paginate(text, baseOffset = 0, layout = layout, imageRows = rowsOf(3))

        assertEquals(2, pages.size)
        assertEquals(
            "第一页必须在图片之前结束",
            text.indexOf(IMAGE_PLACEHOLDER),
            pages[0].endChar,
        )
        assertEquals(text.indexOf(IMAGE_PLACEHOLDER), pages[1].startChar)
        assertEquals(text.length, pages[1].endChar)
    }

    @Test
    fun `图片比一页还高时按一页算`() {

        assertEquals(5, imageRowsOf(0.2f, layout))
    }

    @Test
    fun `宽高比非法时按一行算`() {
        assertEquals(1, imageRowsOf(0f, layout))
        assertEquals(1, imageRowsOf(-1f, layout))
        assertEquals(1, imageRowsOf(Float.NaN, layout))
        assertEquals(1, imageRowsOf(Float.POSITIVE_INFINITY, layout))
    }

    @Test
    fun `宽图占一行`() {

        assertEquals(1, imageRowsOf(20f, layout))
    }

    @Test
    fun `分页与断行对图片占几行的判断一致`() {
        val text = "字\n\n$IMAGE_PLACEHOLDER\n\n尾"
        val rows = rowsOf(2)
        val pages = paginator.paginate(text, baseOffset = 0, layout = layout, imageRows = rows)

        for (page in pages) {
            val lines = paginator.linesOf(text, page.startChar, page.endChar, layout, rows)
            assertTrue("第 ${page.startChar} 页排出 ${lines.size} 行，超出一页 $page", lines.size <= layout.linesPerPage)
        }

        val total = pages.sumOf { paginator.linesOf(text, it.startChar, it.endChar, layout, rows).size }
        assertEquals(paginator.linesOf(text, 0, text.length, layout, rows).size, total)
    }
}
