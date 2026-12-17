package com.iread.parser.epub

import org.junit.Assert.assertEquals
import org.junit.Test

class TocSourcePickTest {

    private fun link(title: String, level: Int) =
        EpubTocLink(path = "$title.xhtml", fragment = null, title = title, level = level)

    @Test
    fun `nav 平铺而 NCX 有层级时选 NCX`() {
        val nav = listOf(link("第一章", 0), link("第二章", 0))
        val ncx = listOf(link("第一卷", 0), link("第一章", 1), link("第二章", 1))

        assertEquals(ncx, pickRicherToc(nav, ncx))
    }

    @Test
    fun `两边都有层级时选条目更多的一套`() {
        val nav = listOf(link("第一卷", 0), link("第一章", 1))
        val ncx = listOf(link("第一卷", 0), link("第一章", 1), link("第二章", 1))

        assertEquals(ncx, pickRicherToc(nav, ncx))
    }

    @Test
    fun `只有一套可用时用那一套`() {
        val nav = listOf(link("第一章", 0))

        assertEquals(nav, pickRicherToc(nav, emptyList()))
        assertEquals(nav, pickRicherToc(emptyList(), nav))
        assertEquals(emptyList<EpubTocLink>(), pickRicherToc(emptyList(), emptyList()))
    }

    @Test
    fun `层级优先于条目数`() {

        val nav = (1..50).map { link("第${it}章", 0) }
        val ncx = listOf(link("第一卷", 0), link("第一章", 1))

        assertEquals(ncx, pickRicherToc(nav, ncx))
    }
}
