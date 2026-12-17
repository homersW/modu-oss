package com.iread.parser.epub

import org.junit.Assert.assertEquals
import org.junit.Test

class EpubHeadingStripTest {

    @Test
    fun `完全相等时剥掉首行`() {
        assertEquals("正文", stripLeadingHeadingOf("第一章 起\n正文", "第一章 起"))
    }

    @Test
    fun `只差空白和标点时也剥掉`() {
        assertEquals(
            "他走了出去。",
            stripLeadingHeadingOf("第一章：起。\n他走了出去。", "第一章 起"),
        )
        assertEquals(
            "正文",
            stripLeadingHeadingOf("第一章　起\n正文", "第一章 起"),
        )
    }

    @Test
    fun `正文句子以标题开头时不误剥`() {
        val body = "第一章 起 他走了出去，外面下着雨。"

        assertEquals(body, stripLeadingHeadingOf(body, "第一章 起"))
    }

    @Test
    fun `没有标题时原样返回`() {
        assertEquals("正文", stripLeadingHeadingOf("正文", null))
    }

    @Test
    fun `首行不是标题时不动正文`() {
        assertEquals("他走了出去。\n第一章 起", stripLeadingHeadingOf("他走了出去。\n第一章 起", "第一章 起"))
    }
}
