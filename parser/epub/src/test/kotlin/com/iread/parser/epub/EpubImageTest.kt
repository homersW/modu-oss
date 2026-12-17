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

class EpubImageTest {

    @Test
    fun `图片换成占位符且偏移指向它`() = runTest {
        val result = extract(
            epubZip(
                "mimetype" to "application/epub+zip",
                "META-INF/container.xml" to container("OEBPS/content.opf"),
                "OEBPS/content.opf" to opf(listOf("c1"), listOf(item("c1", "Text/ch1.xhtml"))),
                "OEBPS/Text/ch1.xhtml" to
                    xhtml("<h1>第一章</h1><p>甲</p><p><img src='../Images/pic.png'/></p><p>乙</p>"),
                "OEBPS/Images/pic.png" to "PNG",
            ),
        )

        assertEquals(1, result.images.size)
        val anchor = result.images[0]
        assertEquals("0001.png", anchor.key)
        assertEquals(100, anchor.width)
        assertEquals(200, anchor.height)
        assertEquals(
            "偏移必须正好落在一个占位符上",
            IMAGE_PLACEHOLDER,
            result.text[anchor.charOffset],
        )

        assertEquals("第一章\n\n甲\n\n$IMAGE_PLACEHOLDER\n\n乙", result.text)
    }

    @Test
    fun `两张图各有自己的偏移`() = runTest {
        val result = extract(
            epubZip(
                "mimetype" to "application/epub+zip",
                "META-INF/container.xml" to container("OEBPS/content.opf"),
                "OEBPS/content.opf" to opf(listOf("c1"), listOf(item("c1", "Text/ch1.xhtml"))),
                "OEBPS/Text/ch1.xhtml" to
                    xhtml("<h1>章</h1><p><img src='../a.png'/></p><p>中</p><p><img src='../b.png'/></p>"),
                "OEBPS/a.png" to "A",
                "OEBPS/b.png" to "B",
            ),
        )

        assertEquals(2, result.images.size)
        assertTrue(result.images[0].charOffset < result.images[1].charOffset)

        assertTrue(result.images.all { result.text[it.charOffset] == IMAGE_PLACEHOLDER })
        assertEquals(listOf("0001.png", "0002.png"), result.images.map { it.key })
    }

    @Test
    fun `没有 sink 时正文仍有占位符但没有锚点`() = runTest {
        val zip = epubZip(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(listOf("c1"), listOf(item("c1", "Text/ch1.xhtml"))),
            "OEBPS/Text/ch1.xhtml" to xhtml("<h1>第一章</h1><p>甲</p><p><img src='pic.png'/></p>"),
            "OEBPS/pic.png" to "PNG",
        )
        val withoutSink = EpubTextExtractor(open = { stream(zip) }).extract()
        val withSink = extract(zip)

        assertTrue("占位符必须在", IMAGE_PLACEHOLDER in withoutSink.text)
        assertTrue("但没有锚点", withoutSink.images.isEmpty())
        assertEquals("正文必须与有 sink 时完全一致", withSink.text, withoutSink.text)
        assertEquals("第一章\n\n甲\n\n$IMAGE_PLACEHOLDER", withoutSink.text)
    }

    @Test
    fun `sink 拒绝时不留锚点`() = runTest {
        val result = extract(
            epubZip(
                "mimetype" to "application/epub+zip",
                "META-INF/container.xml" to container("OEBPS/content.opf"),
                "OEBPS/content.opf" to opf(listOf("c1"), listOf(item("c1", "Text/ch1.xhtml"))),
                "OEBPS/Text/ch1.xhtml" to xhtml("<h1>第一章</h1><p>甲</p><p><img src='pic.svg'/></p>"),
                "OEBPS/pic.svg" to "<svg/>",
            ),
            sink = { _, _ -> null },
        )

        assertTrue(result.images.isEmpty())
        assertTrue(IMAGE_PLACEHOLDER in result.text)
    }

    @Test
    fun `svg 里的 image 也能抽出`() = runTest {
        val result = extract(
            epubZip(
                "mimetype" to "application/epub+zip",
                "META-INF/container.xml" to container("OEBPS/content.opf"),
                "OEBPS/content.opf" to opf(listOf("c1"), listOf(item("c1", "Text/ch1.xhtml"))),
                "OEBPS/Text/ch1.xhtml" to xhtml(
                    "<h1>第一章</h1><p>前</p>" +
                        "<svg xmlns='http://www.w3.org/2000/svg' xmlns:xlink='http://www.w3.org/1999/xlink'>" +
                        "<image xlink:href='../Images/full.png' width='600' height='800'/></svg><p>后</p>",
                ),
                "OEBPS/Images/full.png" to "PNG",
            ),
        )

        assertEquals(1, result.images.size)
        assertEquals(IMAGE_PLACEHOLDER, result.text[result.images[0].charOffset])
    }

    @Test
    fun `data uri 图片被放弃`() = runTest {
        val result = extract(
            epubZip(
                "mimetype" to "application/epub+zip",
                "META-INF/container.xml" to container("OEBPS/content.opf"),
                "OEBPS/content.opf" to opf(listOf("c1"), listOf(item("c1", "Text/ch1.xhtml"))),
                "OEBPS/Text/ch1.xhtml" to xhtml(
                    "<h1>第一章</h1><p>甲</p><p><img src='data:image/png;base64,AAAA'/></p>",
                ),
            ),
        )

        assertTrue(result.images.isEmpty())
        assertTrue(IMAGE_PLACEHOLDER !in result.text)
    }

    @Test
    fun `图片资源缺失时正文偏移不变`() = runTest {
        val result = extract(
            epubZip(
                "mimetype" to "application/epub+zip",
                "META-INF/container.xml" to container("OEBPS/content.opf"),
                "OEBPS/content.opf" to opf(listOf("c1"), listOf(item("c1", "Text/ch1.xhtml"))),
                "OEBPS/Text/ch1.xhtml" to xhtml("<h1>第一章</h1><p>甲</p><p><img src='../none.png'/></p>"),
            ),
        )

        assertTrue(result.images.isEmpty())
        assertEquals("第一章\n\n甲\n\n$IMAGE_PLACEHOLDER", result.text)
    }

    @Test
    fun `缺少 container_xml 的包退化为按名字顺序抽取_图片照样落盘`() = runTest {
        val saved = mutableListOf<String>()
        val result = extract(
            epubZip(
                "mimetype" to "application/epub+zip",

                "Text/ch1.xhtml" to xhtml("<h1>第一章 起</h1><p>甲</p><p><img src='../Images/pic.png'/></p>"),
                "Text/ch2.xhtml" to xhtml("<h1>第二章 承</h1><p>乙</p>"),
                "Images/pic.png" to "PNG",
            ),
            RecordingSink(saved),
        )

        assertEquals("两篇文档各算一章", 2, result.chapters.size)
        assertEquals(1, result.images.size)
        assertTrue("图片必须落盘，否则占位符是一行空白", saved.isNotEmpty())
        assertEquals(IMAGE_PLACEHOLDER, result.text[result.images[0].charOffset])

        assertEquals("第一章 起", result.chapters[0].title)
    }

    @Test
    fun `OPF 写坏的包也能退化为暴力模式`() = runTest {
        val result = extract(
            epubZip(
                "META-INF/container.xml" to container("OEBPS/content.opf"),
                "OEBPS/content.opf" to "<package><manifest><item",
                "OEBPS/Text/ch1.xhtml" to xhtml("<h1>第一章</h1><p>正文</p>"),
            ),
        )

        assertEquals(1, result.chapters.size)
        assertEquals("第一章", result.chapters[0].title)
    }

    private suspend fun extract(
        zip: ByteArray,
        sink: ImageSink = FakeSink(),
    ): EpubExtraction = EpubTextExtractor(
        open = { stream(zip) },
        imageSink = sink,
    ).extract()

    private fun stream(zip: ByteArray): InputStream = ByteArrayInputStream(zip)

    private class RecordingSink(private val saved: MutableList<String>) : ImageSink {
        override fun save(resourcePath: String, bytes: ByteArray): SavedImage? {
            if (bytes.isEmpty()) return null
            saved += resourcePath
            return SavedImage(key = "%04d.png".format(saved.size), width = 100, height = 200)
        }
    }

    private class FakeSink : ImageSink {
        private var next = 1
        override fun save(resourcePath: String, bytes: ByteArray): SavedImage? {
            if (bytes.isEmpty()) return null
            val key = "%04d.png".format(next++)
            return SavedImage(key = key, width = 100, height = 200)
        }
    }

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

    private fun item(id: String, href: String, mediaType: String = "application/xhtml+xml") =
        """<item id="$id" href="$href" media-type="$mediaType"/>"""

    private fun opf(spine: List<String>, items: List<String>) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="uid">
          <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
            <dc:title>图册</dc:title>
          </metadata>
          <manifest>
            ${items.joinToString("\n    ")}
          </manifest>
          <spine>
            ${spine.joinToString("\n    ") { "<itemref idref=\"$it\"/>" }}
          </spine>
        </package>
    """.trimIndent().trim()

    private fun xhtml(body: String) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <html xmlns="http://www.w3.org/1999/xhtml"><head><title>t</title></head>
        <body>$body</body></html>
    """.trimIndent().trim()
}
