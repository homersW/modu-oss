package com.iread.parser.epub

import org.junit.Assert.assertEquals
import org.junit.Test

class EpubArchivePathTest {

    @Test
    fun `相对 OPF 目录解析`() {
        assertEquals("OEBPS/Text/ch1.xhtml", EpubArchive.resolve("OEBPS", "Text/ch1.xhtml"))
    }

    @Test
    fun `去掉文档内片段`() {
        assertEquals("OEBPS/Text/ch1.xhtml", EpubArchive.resolve("OEBPS", "Text/ch1.xhtml#sec2"))
    }

    @Test
    fun `消掉单点与双点`() {
        assertEquals("OEBPS/Text/ch1.xhtml", EpubArchive.resolve("OEBPS", "./Text/ch1.xhtml"))
        assertEquals("OEBPS/Text/ch1.xhtml", EpubArchive.resolve("OEBPS/Text", "../Text/ch1.xhtml"))
        assertEquals("ch1.xhtml", EpubArchive.resolve("OEBPS/Text", "../../ch1.xhtml"))
    }

    @Test
    fun `绝对路径不以斜杠开头`() {
        assertEquals("OEBPS/ch1.xhtml", EpubArchive.resolve("OEBPS", "/OEBPS/ch1.xhtml"))
    }

    @Test
    fun `百分号编码被解码`() {
        assertEquals(
            "OEBPS/Text/第1章.xhtml",
            EpubArchive.resolve("OEBPS", "Text/%E7%AC%AC1%E7%AB%A0.xhtml"),
        )
    }

    @Test
    fun `加号保持原样`() {
        assertEquals("OEBPS/Text/C++ Primer.xhtml", EpubArchive.resolve("OEBPS", "Text/C%2B%2B%20Primer.xhtml"))
        assertEquals("OEBPS/Text/C++ Primer.xhtml", EpubArchive.resolve("OEBPS", "Text/C++ Primer.xhtml"))
    }

    @Test
    fun `百分号后不是合法十六进制时原样保留`() {
        assertEquals("OEBPS/100%.xhtml", EpubArchive.resolve("OEBPS", "100%.xhtml"))
    }

    @Test
    fun `空目录与空路径`() {
        assertEquals("ch1.xhtml", EpubArchive.resolve("", "ch1.xhtml"))
        assertEquals("OEBPS", EpubArchive.dirOf("OEBPS/content.opf"))
        assertEquals("", EpubArchive.dirOf("content.opf"))
    }
}
