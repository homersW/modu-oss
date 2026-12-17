package com.iread.parser.epub

import com.iread.core.model.IMAGE_PLACEHOLDER
import com.iread.parser.epub.XhtmlText.InlineStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class XhtmlTextStyleTest {

    private fun text(xhtml: String) = XhtmlText.toTextWithImages(xhtml)

    @Test
    fun `粗体被记成区间且正文一个字都不多`() {
        val marked = text("<p>他说：<strong>别回头</strong>。</p>")
        val plain = text("<p>他说：别回头。</p>")

        assertEquals(plain.text, marked.text)
        assertEquals(1, marked.styles.size)
        assertEquals("别回头", marked.text.substring(marked.styles[0].start, marked.styles[0].end))
        assertTrue(marked.styles[0].isBold)
        assertTrue(!marked.styles[0].isItalic)
    }

    @Test
    fun `斜体与 b i 两个简写标签同效`() {
        val em = text("<p>书名<em>三体</em>很好看</p>")
        val i = text("<p>书名<i>三体</i>很好看</p>")

        assertEquals(em.text, i.text)
        assertEquals(em.styles, i.styles)
        assertTrue(em.styles.single().isItalic)
    }

    @Test
    fun `嵌套时内外两段都要记下`() {

        val marked = text("<p><strong>书名<em>三体</em></strong>，很好看</p>")
        val plain = text("<p>书名三体，很好看</p>")

        assertEquals(plain.text, marked.text)

        val bold = marked.styles.filter { it.isBold }
        assertEquals(2, bold.size)
        assertTrue(bold.any { it.isItalic })
    }

    @Test
    fun `没有强调标签时样式为空且不影响正文`() {
        val marked = text("<p>普通的一段话</p>")
        assertEquals("普通的一段话", marked.text)
        assertTrue(marked.styles.isEmpty())
    }

    @Test
    fun `未闭合的标签只丢样式，正文照常`() {

        val marked = text("<p>前面<strong>后面没有闭合</p>")
        assertEquals("前面后面没有闭合", marked.text)
        assertTrue(marked.styles.isEmpty())
    }

    @Test
    fun `区间互不重叠且按顺序排列`() {
        val marked = text("<p><strong>甲</strong>乙<em>丙</em>丁</p>")
        assertEquals("甲乙丙丁", marked.text)

        val sorted = marked.styles.sortedBy { it.start }
        assertEquals(sorted, marked.styles)
        for (i in 0 until marked.styles.size - 1) {
            assertTrue("区间不能重叠", marked.styles[i].end <= marked.styles[i + 1].start)
        }
        assertEquals(listOf(InlineStyle.BOLD, InlineStyle.ITALIC), marked.styles.map { it.flags })
    }

    @Test
    fun `样式与插图可以共存`() {
        val marked = text("<p><strong>图注</strong><img src=\"a.jpg\"/></p>")
        assertEquals(1, marked.images.size)
        assertEquals(1, marked.styles.size)

        assertTrue(marked.styles[0].end <= marked.text.indexOf(IMAGE_PLACEHOLDER))
    }
}
