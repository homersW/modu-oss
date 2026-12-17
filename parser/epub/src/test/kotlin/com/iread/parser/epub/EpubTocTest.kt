package com.iread.parser.epub

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EpubTocTest {

    @Test
    fun `同一文档里的多个锚点各自落在对应的小节`() = runTest {
        val result = extract(multiSectionEpub())

        assertEquals(
            listOf("第一章", "第一节", "第二节"),
            result.toc.map { it.title },
        )
        assertEquals(
            "第一节应落在第二个段落开头",
            result.chapters[1].startChar,
            result.toc[1].startChar,
        )
        assertEquals(
            "第二节应落在第三个段落开头",
            result.chapters[2].startChar,
            result.toc[2].startChar,
        )
    }

    @Test
    fun `层级来自 NCX 的嵌套`() = runTest {
        val result = extract(multiSectionEpub())
        assertEquals(listOf(0, 1, 1), result.toc.map { it.level })
    }

    @Test
    fun `段落中间的锚点落到该段开头`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(
                items = listOf(item("c1", "Text/all.xhtml"), item("ncx", "toc.ncx", NCX_TYPE)),
                spineToc = "ncx",
            ),
            "OEBPS/Text/all.xhtml" to xhtml(
                "<h1>第一章</h1><p>甲</p><h2>第一节</h2><p id=\"mid\">乙</p><p>丙</p>",
            ),
            "OEBPS/toc.ncx" to ncx(
                entry("第一章", "Text/all.xhtml"),
                entry("段落中间", "Text/all.xhtml#mid", level = 1),
            ),
        )
        val result = extract(zip)
        val second = result.chapters[1]
        assertEquals(second.startChar, result.toc[1].startChar)
    }

    @Test
    fun `锚点找不到时退到文档开头`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(
                items = listOf(item("c1", "Text/all.xhtml"), item("ncx", "toc.ncx", NCX_TYPE)),
                spineToc = "ncx",
            ),
            "OEBPS/Text/all.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>"),
            "OEBPS/toc.ncx" to ncx(entry("第一章", "Text/all.xhtml#nope")),
        )
        val result = extract(zip)
        assertEquals(1, result.toc.size)
        assertEquals(0, result.toc.single().startChar)
    }

    @Test
    fun `目录没提到的章节被补进目录`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(
                items = listOf(item("c1", "Text/all.xhtml"), item("ncx", "toc.ncx", NCX_TYPE)),
                spineToc = "ncx",
            ),
            "OEBPS/Text/all.xhtml" to xhtml(
                "<h1>第一章</h1><p>甲</p><h2>第二节</h2><p>乙</p><h2>第三节</h2><p>丙</p>",
            ),

            "OEBPS/toc.ncx" to ncx(entry("卷一 起风了", "Text/all.xhtml")),
        )
        val result = extract(zip)

        assertEquals(listOf("卷一 起风了", "第二节", "第三节"), result.toc.map { it.title })
        assertEquals(
            "补齐的行就用章节自己的偏移",
            result.chapters.map { it.startChar },
            result.toc.map { it.startChar },
        )
    }

    @Test
    fun `同一偏移的重复条目只留第一条`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(
                items = listOf(item("c1", "Text/all.xhtml"), item("ncx", "toc.ncx", NCX_TYPE)),
                spineToc = "ncx",
            ),
            "OEBPS/Text/all.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>"),
            "OEBPS/toc.ncx" to ncx(
                entry("第一卷", "Text/all.xhtml"),
                entry("第一章 起风了", "Text/all.xhtml"),
            ),
        )
        val result = extract(zip)
        assertEquals(listOf("第一卷"), result.toc.map { it.title })
    }

    @Test
    fun `没有目录时返回空表`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(items = listOf(item("c1", "Text/ch1.xhtml"))),
            "OEBPS/Text/ch1.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>"),
        )
        assertTrue(extract(zip).toc.isEmpty())
    }

    @Test
    fun `EPUB3 的 nav 目录同样能定位到锚点`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(
                items = listOf(item("c1", "Text/all.xhtml"), item("nav", "nav.xhtml", properties = "nav")),
            ),
            "OEBPS/Text/all.xhtml" to xhtml(
                "<h1>第一章</h1><p>甲</p><h2 id=\"s1\">第一节</h2><p>乙</p>",
            ),
            "OEBPS/nav.xhtml" to navToc(
                "<li><a href=\"Text/all.xhtml\">第一章</a><ol>" +
                    "<li><a href=\"Text/all.xhtml#s1\">第一节</a></li></ol></li>",
            ),
        )
        val result = extract(zip)
        assertEquals(listOf("第一章", "第一节"), result.toc.map { it.title })
        assertEquals(listOf(0, 1), result.toc.map { it.level })
        assertEquals(result.chapters[1].startChar, result.toc[1].startChar)
    }

    @Test
    fun `nav 里的地标导航不算目录`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(
                items = listOf(item("c1", "Text/all.xhtml"), item("nav", "nav.xhtml", properties = "nav")),
            ),
            "OEBPS/Text/all.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>"),
            "OEBPS/nav.xhtml" to """
                <?xml version="1.0" encoding="UTF-8"?>
                <html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
                <head><title>nav</title></head>
                <body>
                  <nav epub:type="toc"><ol>
                    <li><a href="Text/all.xhtml">第一章</a></li>
                  </ol></nav>
                  <nav epub:type="landmarks"><ol>
                    <li><a href="Text/all.xhtml#top">Start</a></li>
                    <li><a href="Text/all.xhtml#toc">Contents</a></li>
                  </ol></nav>
                </body></html>
            """.trimIndent(),
        )
        assertEquals(listOf("第一章"), extract(zip).toc.map { it.title })
    }

    private suspend fun extract(zip: ByteArray): EpubExtraction =
        EpubTextExtractor(open = { ByteArrayInputStream(zip) as InputStream }).extract()

    private fun multiSectionEpub(): ByteArray = epubZip(
        "mimetype" to "application/epub+zip",
        "META-INF/container.xml" to container("OEBPS/content.opf"),
        "OEBPS/content.opf" to opf(
            items = listOf(item("c1", "Text/all.xhtml"), item("ncx", "toc.ncx", NCX_TYPE)),
            spineToc = "ncx",
        ),
        "OEBPS/Text/all.xhtml" to xhtml(
            "<h1>第一章</h1><p>甲</p><h2 id=\"s1\">第一节</h2><p>乙</p><h2 id=\"s2\">第二节</h2><p>丙</p>",
        ),
        "OEBPS/toc.ncx" to ncx(
            entry("第一章", "Text/all.xhtml"),
            entry("第一节", "Text/all.xhtml#s1", level = 1),
            entry("第二节", "Text/all.xhtml#s2", level = 1),
        ),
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

    private fun opf(items: List<String>, spineToc: String? = null) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="uid">
          <metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>测试书</dc:title></metadata>
          <manifest>
            ${items.joinToString("\n    ")}
          </manifest>
          <spine${if (spineToc == null) "" else " toc=\"$spineToc\""}><itemref idref="c1"/></spine>
        </package>
    """.trimIndent().trim()

    private fun xhtml(body: String) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <html xmlns="http://www.w3.org/1999/xhtml"><head><title>t</title></head>
        <body>$body</body></html>
    """.trimIndent().trim()

    private data class NcxEntry(val title: String, val src: String, val level: Int)

    private fun entry(title: String, src: String, level: Int = 0) = NcxEntry(title, src, level)

    private fun ncx(vararg entries: NcxEntry): String {
        val out = StringBuilder()
        var index = 0
        fun emit(level: Int) {
            while (index < entries.size && entries[index].level == level) {
                val e = entries[index]
                out.append("<navPoint id=\"n$index\" playOrder=\"${index + 1}\">")
                out.append("<navLabel><text>${e.title}</text></navLabel><content src=\"${e.src}\"/>")
                index++
                val child = entries.getOrNull(index)
                if (child != null && child.level > level) emit(child.level)
                out.append("</navPoint>")
            }
        }
        if (entries.isNotEmpty()) emit(entries.first().level)
        return """
            <?xml version="1.0" encoding="UTF-8"?>
            <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">
              <navMap>$out</navMap>
            </ncx>
        """.trimIndent()
    }

    private fun navToc(items: String) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
        <head><title>nav</title></head>
        <body><nav epub:type="toc"><ol>$items</ol></nav></body></html>
    """.trimIndent().trim()

    private companion object {
        const val NCX_TYPE = "application/x-dtbncx+xml"
    }
}
