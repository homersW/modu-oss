package com.iread.parser.epub

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EpubCoverTest {

    @Test
    fun `properties 标记的 cover-image 被当作封面`() = runTest {
        val cover = extract(
            epubZip(
                "mimetype" to "application/epub+zip",
                "META-INF/container.xml" to container("OEBPS/content.opf"),
                "OEBPS/content.opf" to opf(
                    items = listOf(
                        item("ch1", "Text/ch1.xhtml"),
                        item("img", "Images/main.png", "image/png", properties = "cover-image"),
                    ),
                ),
                "OEBPS/Text/ch1.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>"),
                "OEBPS/Images/main.png" to JPEG,
            ),
        ).cover

        assertEquals("OEBPS/Images/main.png", cover?.path)
        assertEquals("image/png", cover?.mediaType)
        assertArrayEquals(JPEG, cover?.bytes)
    }

    @Test
    fun `meta name cover 指向的图被当作封面`() = runTest {
        val cover = extract(
            epubZip(
                "mimetype" to "application/epub+zip",
                "META-INF/container.xml" to container("OEBPS/content.opf"),
                "OEBPS/content.opf" to opf(
                    items = listOf(
                        item("ch1", "Text/ch1.xhtml"),
                        item("cover-img", "Images/pic1.jpeg", "image/jpeg"),
                    ),
                    metadataExtra = """<meta name="cover" content="cover-img"/>""",
                ),
                "OEBPS/Text/ch1.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>"),
                "OEBPS/Images/pic1.jpeg" to JPEG,
            ),
        ).cover

        assertEquals("OEBPS/Images/pic1.jpeg", cover?.path)
        assertEquals("image/jpeg", cover?.mediaType)
    }

    @Test
    fun `properties 与 meta 冲突时以 properties 为准`() = runTest {
        val cover = extract(
            epubZip(
                "mimetype" to "application/epub+zip",
                "META-INF/container.xml" to container("OEBPS/content.opf"),
                "OEBPS/content.opf" to opf(
                    items = listOf(
                        item("ch1", "Text/ch1.xhtml"),
                        item("old", "Images/thumb.jpg", "image/jpeg"),
                        item("new", "Images/新封面.png", "image/png", properties = "cover-image"),
                    ),
                    metadataExtra = """<meta name="cover" content="old"/>""",
                ),
                "OEBPS/Text/ch1.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>"),
                "OEBPS/Images/thumb.jpg" to JPEG,
                "OEBPS/Images/新封面.png" to PNG,
            ),
        ).cover

        assertEquals("OEBPS/Images/新封面.png", cover?.path)
        assertEquals("image/png", cover?.mediaType)
    }

    @Test
    fun `前两种都没有时退到文件名含 cover 的图`() = runTest {
        val cover = extract(
            epubZip(
                "mimetype" to "application/epub+zip",
                "META-INF/container.xml" to container("OEBPS/content.opf"),
                "OEBPS/content.opf" to opf(
                    items = listOf(
                        item("ch1", "Text/ch1.xhtml"),
                        item("a", "Images/fig1.jpg", "image/jpeg"),
                        item("b", "Images/Cover.jpg", "image/jpeg"),
                    ),
                ),
                "OEBPS/Text/ch1.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>"),
                "OEBPS/Images/fig1.jpg" to JPEG,
                "OEBPS/Images/Cover.jpg" to PNG,
            ),
        ).cover

        assertEquals("OEBPS/Images/Cover.jpg", cover?.path)
    }

    @Test
    fun `书里没有图片时不给封面`() = runTest {
        assertNull(extract(simpleEpub()).cover)
    }

    @Test
    fun `封面文件是空的时当作没有封面`() = runTest {
        val cover = extract(
            epubZip(
                "mimetype" to "application/epub+zip",
                "META-INF/container.xml" to container("OEBPS/content.opf"),
                "OEBPS/content.opf" to opf(
                    items = listOf(
                        item("ch1", "Text/ch1.xhtml"),
                        item("img", "Images/cover.jpg", "image/jpeg", properties = "cover-image"),
                    ),
                ),
                "OEBPS/Text/ch1.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>"),
                "OEBPS/Images/cover.jpg" to ByteArray(0),
            ),
        ).cover

        assertNull(cover)
    }

    @Test
    fun `cover-image 标在正文上不算封面`() = runTest {
        val cover = extract(
            epubZip(
                "mimetype" to "application/epub+zip",
                "META-INF/container.xml" to container("OEBPS/content.opf"),
                "OEBPS/content.opf" to opf(
                    items = listOf(
                        item("ch1", "Text/ch1.xhtml", properties = "cover-image"),
                        item("img", "Images/cover.jpg", "image/jpeg", properties = "cover-image"),
                    ),
                ),
                "OEBPS/Text/ch1.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>"),
                "OEBPS/Images/cover.jpg" to JPEG,
            ),
        ).cover

        assertEquals("OEBPS/Images/cover.jpg", cover?.path)
    }

    @Test
    fun `meta 指向不存在的 id 时当作没有封面`() = runTest {
        val result = extract(
            epubZip(
                "mimetype" to "application/epub+zip",
                "META-INF/container.xml" to container("OEBPS/content.opf"),
                "OEBPS/content.opf" to opf(
                    items = listOf(item("ch1", "Text/ch1.xhtml")),
                    metadataExtra = """<meta name="cover" content="ghost"/>""",
                ),
                "OEBPS/Text/ch1.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>"),
            ),
        )

        assertNull(result.cover)
        assertEquals("正文照样要能读", listOf("第一章"), result.chapters.map { it.title })
    }

    @Test
    fun `mediaTypeOf 按扩展名识别`() {
        assertEquals("image/jpeg", EpubPackageReader.mediaTypeOf("OEBPS/Images/cover.jpg"))
        assertEquals("image/jpeg", EpubPackageReader.mediaTypeOf("a/b/COVER.JPEG"))
        assertEquals("image/png", EpubPackageReader.mediaTypeOf("cover.PNG"))
        assertEquals("image/gif", EpubPackageReader.mediaTypeOf("x/cover.gif"))
        assertEquals("image/webp", EpubPackageReader.mediaTypeOf("x/cover.webp"))
        assertEquals("image/bmp", EpubPackageReader.mediaTypeOf("x/cover.bmp"))
    }

    @Test
    fun `认不出的扩展名给 octet-stream`() {
        assertEquals("application/octet-stream", EpubPackageReader.mediaTypeOf("Images/cover.svg"))
        assertEquals("application/octet-stream", EpubPackageReader.mediaTypeOf("Images/cover"))
        assertEquals("application/octet-stream", EpubPackageReader.mediaTypeOf("Images/cover."))
    }

    @Test
    fun `封面在子目录里也能取到`() = runTest {
        val cover = extract(
            epubZip(
                "mimetype" to "application/epub+zip",
                "META-INF/container.xml" to container("EPUB/package.opf"),
                "EPUB/package.opf" to opf(
                    items = listOf(
                        item("ch1", "text/ch1.xhtml"),
                        item("img", "../art/封面.jpg", "image/jpeg", properties = "cover-image"),
                    ),
                ),
                "EPUB/text/ch1.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>"),
                "art/封面.jpg" to JPEG,
            ),
        ).cover

        assertEquals("art/封面.jpg", cover?.path)
    }

    private suspend fun extract(zip: ByteArray): EpubExtraction =
        EpubTextExtractor(open = { ByteArrayInputStream(zip) as InputStream }).extract()

    private fun simpleEpub(): ByteArray = epubZip(
        "mimetype" to "application/epub+zip",
        "META-INF/container.xml" to container("OEBPS/content.opf"),
        "OEBPS/content.opf" to opf(items = listOf(item("ch1", "Text/ch1.xhtml"))),
        "OEBPS/Text/ch1.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>"),
    )

    private fun epubZip(vararg entries: Pair<String, Any>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, content) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(if (content is ByteArray) content else content.toString().toByteArray(Charsets.UTF_8))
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

    private fun opf(items: List<String>, metadataExtra: String = "") = """
        <?xml version="1.0" encoding="UTF-8"?>
        <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="uid">
          <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
            <dc:title>测试书</dc:title>
            <dc:creator>张三</dc:creator>
            $metadataExtra
          </metadata>
          <manifest>
            ${items.joinToString("\n    ")}
          </manifest>
          <spine>
            <itemref idref="ch1"/>
          </spine>
        </package>
    """.trimIndent().trim()

    private fun xhtml(body: String) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <html xmlns="http://www.w3.org/1999/xhtml"><head><title>t</title></head>
        <body>$body</body></html>
    """.trimIndent().trim()

    private companion object {

        val JPEG = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte(), 1, 2, 3)
        val PNG = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3)
    }
}
