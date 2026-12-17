package com.iread.parser.epub

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EpubTocDocumentSkipTest {

    @Test
    fun `nav 文档被写进 spine 时不会混入正文`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(
                spine = listOf("nav", "c1"),
                items = listOf(
                    item("nav", "nav.xhtml", properties = "nav"),
                    item("c1", "Text/ch1.xhtml"),
                ),
            ),
            "OEBPS/nav.xhtml" to
                """<?xml version="1.0" encoding="UTF-8"?>
                   <html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
                   <head><title>目录</title></head><body>
                   <nav epub:type="toc"><ol>
                     <li><a href="Text/ch1.xhtml">第一卷</a></li>
                     <li><a href="Text/ch1.xhtml">第一章 起</a></li>
                   </ol></nav></body></html>""",
            "OEBPS/Text/ch1.xhtml" to
                """<html><body><h1>第一章 起</h1><p>正文</p></body></html>""",
        )

        val result = EpubTextExtractor(open = { stream(zip) }).extract()

        assertEquals("只应剩正文那一章", 1, result.chapters.size)
        assertEquals("第一章 起", result.chapters[0].title)
        assertFalse("目录文本不该混进正文", result.text.contains("第一卷"))
    }

    @Test
    fun `文件名规则能认出常见目录页`() {
        assertTrue(isTocDocument("OEBPS/nav.xhtml", navPath = null))
        assertTrue(isTocDocument("OEBPS/Text/toc.xhtml", navPath = null))
        assertTrue(isTocDocument("OEBPS/contents.html", navPath = null))
        assertTrue(isTocDocument("OEBPS/a/b/Nav.xhtml", navPath = null))
    }

    @Test
    fun `navPath 容错匹配`() {
        assertTrue(isTocDocument("oebps/nav.xhtml", navPath = "OEBPS/nav.xhtml"))
        assertTrue(isTocDocument("book/OEBPS/tocpage.xhtml", navPath = "OEBPS/tocpage.xhtml"))
    }

    @Test
    fun `真正的正文不会被误判成目录`() {
        assertFalse(isTocDocument("OEBPS/Text/toc_intro.xhtml", navPath = null))
        assertFalse(isTocDocument("OEBPS/Text/ch1.xhtml", navPath = "OEBPS/nav.xhtml"))
    }

    private fun stream(zip: ByteArray): InputStream = ByteArrayInputStream(zip)

    private fun epubZip(vararg entries: Pair<String, String>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, content) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun container(opfPath: String) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
          <rootfiles>
            <rootfile full-path="$opfPath" media-type="application/oebps-package+xml"/>
          </rootfiles>
        </container>
    """.trimIndent()

    private fun item(id: String, href: String, properties: String = "") =
        """<item id="$id" href="$href" media-type="application/xhtml+xml"${if (properties.isEmpty()) "" else """ properties="$properties""""}/>"""

    private fun opf(spine: List<String>, items: List<String>) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="id">
          <metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>测试书</dc:title></metadata>
          <manifest>${items.joinToString("")}</manifest>
          <spine>${spine.joinToString("") { """<itemref idref="$it"/>""" }}</spine>
        </package>
    """.trimIndent()

    @Test
    fun `标题来自目录时正文首行的同名文字被剥掉`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(
                spine = listOf("c1"),

                items = listOf(
                    item("nav", "nav.xhtml", properties = "nav"),
                    item("c1", "Text/ch1.xhtml"),
                ),
            ),
            "OEBPS/nav.xhtml" to
                """<?xml version="1.0" encoding="UTF-8"?>
                   <html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
                   <body><nav epub:type="toc"><ol>
                     <li><a href="Text/ch1.xhtml">第一章 起</a></li>
                   </ol></nav></body></html>""",

            "OEBPS/Text/ch1.xhtml" to
                "<html><body><p>第一章 起</p><p>他走了出去。</p></body></html>",
        )

        val result = EpubTextExtractor(open = { stream(zip) }).extract()

        assertEquals("第一章 起", result.chapters.single().title)

        val occurrences = Regex("第一章 起").findAll(result.text).count()
        assertEquals("标题只该出现一次（章标题本身），正文那份应被剥掉", 1, occurrences)
        assertTrue("正文本身要留下", result.text.contains("他走了出去"))
    }
}
