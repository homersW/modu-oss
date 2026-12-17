package com.iread.parser.epub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EpubTitleFallbackTest {

    private val toc = mapOf(
        "OEBPS/Text/Ch1.xhtml" to "第一章 起",
        "OEBPS/Text/ch2.xhtml" to "第二章 承",
    )

    @Test
    fun `精确命中`() {
        assertEquals("第一章 起", lookupTocTitle(toc, "OEBPS/Text/Ch1.xhtml"))
    }

    @Test
    fun `大小写不同也能命中`() {
        assertEquals("第一章 起", lookupTocTitle(toc, "oebps/text/ch1.xhtml"))
    }

    @Test
    fun `多一层目录前缀也能命中`() {
        assertEquals("第二章 承", lookupTocTitle(toc, "book/OEBPS/Text/ch2.xhtml"))
    }

    @Test
    fun `完全对不上时返回 null_交给下一级兜底`() {
        assertNull(lookupTocTitle(toc, "OEBPS/Text/ch99.xhtml"))
        assertNull(lookupTocTitle(emptyMap(), "a.xhtml"))
    }

    @Test
    fun `从 title 标签取标题`() {
        val xhtml = """<html><head><title>第三章 风起</title></head><body><p>正文</p></body></html>"""

        assertEquals("第三章 风起", documentTitleOf(xhtml))
    }

    @Test
    fun `title 里带标签与实体时清洗干净`() {
        val xhtml = "<head><title> 第四章 &amp; 归途 </title></head>"

        assertEquals("第四章 & 归途", documentTitleOf(xhtml))
    }

    @Test
    fun `没有 title 或标题过长时返回 null`() {
        assertNull(documentTitleOf("<html><body>正文</body></html>"))
        assertNull(documentTitleOf("<title>${"很长的标题".repeat(30)}</title>"))
    }
}
