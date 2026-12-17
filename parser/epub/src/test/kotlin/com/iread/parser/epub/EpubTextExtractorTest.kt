package com.iread.parser.epub

import com.iread.core.model.IMAGE_PLACEHOLDER
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EpubTextExtractorTest {

    @Test
    fun `两章的 EPUB 抽出两章且区间连续`() = runTest {
        val result = extract(simpleEpub())

        assertEquals("测试书", result.title)
        assertEquals("张三", result.author)
        assertEquals(listOf("第一章", "第二章"), result.chapters.map { it.title })
        assertEquals("第一章\n\n甲\n\n第二章\n\n乙", result.text)
    }

    @Test
    fun `章节区间首尾相接没有空洞`() = runTest {
        val result = extract(simpleEpub())
        val chapters = result.chapters

        assertEquals(0, chapters.first().startChar)
        assertEquals(result.text.length, chapters.last().endChar)
        for (i in 0 until chapters.lastIndex) {
            assertEquals(
                "第 $i 章与第 ${i + 1} 章之间不应有空洞",
                chapters[i].endChar,
                chapters[i + 1].startChar,
            )
        }
    }

    @Test
    fun `区间切出来的就是该章正文`() = runTest {
        val result = extract(simpleEpub())
        val first = result.chapters[0]

        assertEquals(
            "第一章\n\n甲",
            result.text.substring(first.startChar, first.endChar).trimEnd(),
        )
    }

    @Test
    fun `章节索引从零开始连续`() = runTest {
        val result = extract(simpleEpub())
        assertEquals(listOf(0, 1), result.chapters.map { it.index })
    }

    @Test
    fun `章节顺序由 spine 决定`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(
                spine = listOf("c2", "c1"),
                items = listOf(
                    item("c1", "Text/ch1.xhtml"),
                    item("c2", "Text/ch2.xhtml"),
                ),
            ),
            "OEBPS/Text/ch1.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>"),
            "OEBPS/Text/ch2.xhtml" to xhtml("<h1>第二章</h1><p>乙</p>"),
        )
        val result = extract(zip)
        assertEquals(listOf("第二章", "第一章"), result.chapters.map { it.title })
    }

    @Test
    fun `没有标题时用 NCX 目录标题`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(
                spine = listOf("c1"),
                items = listOf(
                    item("c1", "Text/ch01.xhtml"),
                    item("ncx", "toc.ncx", "application/x-dtbncx+xml"),
                ),
                spineToc = "ncx",
            ),
            "OEBPS/Text/ch01.xhtml" to xhtml("<p>只有正文</p>"),
            "OEBPS/toc.ncx" to ncx("Text/ch01.xhtml" to "第一卷 起风了"),
        )
        val result = extract(zip)
        assertEquals(listOf("第一卷 起风了"), result.chapters.map { it.title })
        assertEquals(false, result.chapters[0].isFallback)
    }

    @Test
    fun `EPUB3 用 nav 文档取标题`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(
                spine = listOf("c1"),
                items = listOf(
                    item("c1", "Text/ch01.xhtml"),
                    item("nav", "nav.xhtml", properties = "nav"),
                ),
            ),
            "OEBPS/Text/ch01.xhtml" to xhtml("<p>只有正文</p>"),
            "OEBPS/nav.xhtml" to nav("Text/ch01.xhtml" to "导航来的标题"),
        )
        val result = extract(zip)
        assertEquals(listOf("导航来的标题"), result.chapters.map { it.title })
    }

    @Test
    fun `文件名像工具生成且没有 title 时用兜底标题并标记`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(
                spine = listOf("c1"),
                items = listOf(item("c1", "Text/ch01.xhtml")),
            ),
            "OEBPS/Text/ch01.xhtml" to "<html><body><p>只有正文</p></body></html>",
        )
        val chapter = extract(zip).chapters.single()
        assertEquals("第 1 部分", chapter.title)
        assertTrue(chapter.isFallback)
    }

    @Test
    fun `文件名可读时直接用文件名当标题`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(
                spine = listOf("c1"),
                items = listOf(item("c1", "Text/序章.xhtml")),
            ),
            "OEBPS/Text/序章.xhtml" to xhtml("<p>只有正文</p>"),
        )
        assertEquals("序章", extract(zip).chapters.single().title)
    }

    @Test
    fun `一个文档里的多个标题被切成多章`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(
                spine = listOf("all"),
                items = listOf(item("all", "Text/all.xhtml")),
            ),
            "OEBPS/Text/all.xhtml" to xhtml(
                "<h1>第一章</h1><p>甲</p><h1>第二章</h1><p>乙</p><h1>第三章</h1><p>丙</p>",
            ),
        )
        val result = extract(zip)
        assertEquals(listOf("第一章", "第二章", "第三章"), result.chapters.map { it.title })
        assertEquals("第一章\n\n甲", result.text.substring(0, result.chapters[0].endChar).trimEnd())
    }

    @Test
    fun `章首标题不会出现两次`() = runTest {
        val result = extract(simpleEpub())
        val first = result.chapters[0]
        val body = result.text.substring(first.startChar, first.endChar).trimEnd()
        assertEquals(1, Regex("第一章").findAll(body).count())
    }

    @Test
    fun `百分号编码的中文文件名能被找到`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(
                spine = listOf("c1"),
                items = listOf(item("c1", "Text/%E7%AC%AC1%E7%AB%A0.xhtml")),
            ),
            "OEBPS/Text/第1章.xhtml" to xhtml("<h1>起风了</h1><p>甲</p>"),
        )
        assertEquals(listOf("起风了"), extract(zip).chapters.map { it.title })
    }

    @Test
    fun `包文件放在子目录里也能解析相对路径`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("EPUB/package.opf"),
            "EPUB/package.opf" to opf(
                spine = listOf("c1"),
                items = listOf(item("c1", "text/ch1.xhtml")),
            ),
            "EPUB/text/ch1.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>"),
        )
        assertEquals(listOf("第一章"), extract(zip).chapters.map { it.title })
    }

    @Test
    fun `缺少 container 时报结构错误`() = runTest {
        val zip = epubZip("mimetype" to "application/epub+zip")
        val error = runCatching { extract(zip) }.exceptionOrNull()
        assertTrue("应报结构错误，实际：$error", error is EpubNotValidException)
    }

    @Test
    fun `spine 为空时报结构错误`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(spine = emptyList(), items = emptyList()),
        )
        val error = runCatching { extract(zip) }.exceptionOrNull()
        assertTrue("应报结构错误，实际：$error", error is EpubNotValidException)
    }

    @Test
    fun `纯图册不再报无文字`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(
                spine = listOf("c1"),
                items = listOf(item("c1", "Text/page1.xhtml")),
            ),
            "OEBPS/Text/page1.xhtml" to xhtml("<div><img src=\"p1.jpg\"/></div>"),
        )
        val result = extract(zip)
        assertEquals(1, result.chapters.size)
        assertTrue("正文里应留下图片占位符", result.text.contains(IMAGE_PLACEHOLDER))
    }

    @Test
    fun `既无文字也无图片时报没有文字`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(
                spine = listOf("c1"),
                items = listOf(item("c1", "Text/blank.xhtml")),
            ),
            "OEBPS/Text/blank.xhtml" to xhtml("<div>   </div>"),
        )
        val error = runCatching { extract(zip) }.exceptionOrNull()
        assertTrue("应报无文字，实际：$error", error is EpubNoTextException)
    }

    @Test
    fun `只混淆字体不算 DRM`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "META-INF/encryption.xml" to encryption("OEBPS/Fonts/simsun.ttf"),
            "OEBPS/content.opf" to opf(
                spine = listOf("c1"),
                items = listOf(item("c1", "Text/ch1.xhtml")),
            ),
            "OEBPS/Text/ch1.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>"),
        )
        assertEquals(listOf("第一章"), extract(zip).chapters.map { it.title })
    }

    @Test
    fun `正文被加密时报 DRM`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "META-INF/encryption.xml" to encryption("OEBPS/Text/ch1.xhtml"),
            "OEBPS/content.opf" to opf(
                spine = listOf("c1"),
                items = listOf(item("c1", "Text/ch1.xhtml")),
            ),
            "OEBPS/Text/ch1.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>"),
        )
        val error = runCatching { extract(zip) }.exceptionOrNull()
        assertTrue("应报 DRM，实际：$error", error is EpubDrmProtectedException)
    }

    @Test
    fun `spine 里缺文件时跳过该章`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(
                spine = listOf("c1", "missing", "c2"),
                items = listOf(
                    item("c1", "Text/ch1.xhtml"),
                    item("missing", "Text/none.xhtml"),
                    item("c2", "Text/ch2.xhtml"),
                ),
            ),
            "OEBPS/Text/ch1.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>"),
            "OEBPS/Text/ch2.xhtml" to xhtml("<h1>第二章</h1><p>乙</p>"),
        )
        assertEquals(listOf("第一章", "第二章"), extract(zip).chapters.map { it.title })
    }

    @Test
    fun `源文件打不开时报结构错误`() = runTest {
        val extractor = EpubTextExtractor(open = { null })
        val error = runCatching { extractor.extract() }.exceptionOrNull()
        assertTrue("应报结构错误，实际：$error", error is EpubNotValidException)
    }

    private suspend fun extract(zip: ByteArray): EpubExtraction =
        EpubTextExtractor(open = { ByteArrayInputStream(zip) as InputStream }).extract()

    private fun simpleEpub(): ByteArray = epubZip(
        "mimetype" to "application/epub+zip",
        "META-INF/container.xml" to container("OEBPS/content.opf"),
        "OEBPS/content.opf" to opf(
            spine = listOf("c1", "c2"),
            items = listOf(
                item("c1", "Text/ch1.xhtml"),
                item("c2", "Text/ch2.xhtml"),
            ),
        ),
        "OEBPS/Text/ch1.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>"),
        "OEBPS/Text/ch2.xhtml" to xhtml("<h1>第二章</h1><p>乙</p>"),
    )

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
    """.trimIndent().trim()

    private fun item(id: String, href: String, mediaType: String = "application/xhtml+xml", properties: String = "") =
        """<item id="$id" href="$href" media-type="$mediaType"${if (properties.isEmpty()) "" else " properties=\"$properties\""}/>"""

    private fun opf(
        spine: List<String>,
        items: List<String>,
        spineToc: String? = null,
    ) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="uid">
          <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
            <dc:title>测试书</dc:title>
            <dc:creator>张三</dc:creator>
          </metadata>
          <manifest>
            ${items.joinToString("\n    ")}
          </manifest>
          <spine${if (spineToc == null) "" else " toc=\"$spineToc\""}>
            ${spine.joinToString("\n    ") { "<itemref idref=\"$it\"/>" }}
          </spine>
        </package>
    """.trimIndent().trim()

    private fun xhtml(body: String) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <html xmlns="http://www.w3.org/1999/xhtml"><head><title>t</title></head>
        <body>$body</body></html>
    """.trimIndent().trim()

    private fun ncx(vararg entries: Pair<String, String>) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">
          <navMap>
            ${entries.joinToString("\n    ") { (src, title) ->
        "<navPoint id=\"n\" playOrder=\"1\"><navLabel><text>$title</text></navLabel><content src=\"$src\"/></navPoint>"
    }}
          </navMap>
        </ncx>
    """.trimIndent().trim()

    private fun nav(vararg entries: Pair<String, String>) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
        <head><title>nav</title></head>
        <body><nav epub:type="toc"><ol>
          ${entries.joinToString("\n      ") { (href, title) -> "<li><a href=\"$href\">$title</a></li>" }}
        </ol></nav></body></html>
    """.trimIndent().trim()

    private fun encryption(uri: String) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <encryption xmlns="urn:oasis:names:tc:opendocument:xmlns:container"
                    xmlns:enc="http://www.w3.org/2001/04/xmlenc#">
          <enc:EncryptedData>
            <enc:EncryptionMethod Algorithm="http://www.idpf.org/2008/embedding"/>
            <enc:CipherData><enc:CipherReference URI="$uri"/></enc:CipherData>
          </enc:EncryptedData>
        </encryption>
    """.trimIndent().trim()
}
