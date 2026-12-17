package com.iread.parser.epub

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.charset.Charset
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EpubGbkEntryNamesTest {

    private val gbk: Charset = Charset.forName("GBK")

    @Test
    fun `GBK 条目名的 EPUB 也能抽出正文`() = runBlocking {
        val zip = zipWithNames(
            gbk,
            "mimetype" to "application/epub+zip".toByteArray(),
            "META-INF/container.xml" to container("OEBPS/content.opf").toByteArray(),
            "OEBPS/content.opf" to opf(
                spine = listOf("c1", "c2"),
                items = listOf(
                    item("c1", "正文/第1章.xhtml"),
                    item("c2", "正文/第2章.xhtml"),
                ),
            ).toByteArray(),
            "OEBPS/正文/第1章.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>").toByteArray(),
            "OEBPS/正文/第2章.xhtml" to xhtml("<h1>第二章</h1><p>乙</p>").toByteArray(),
        )

        val result = extract(zip)

        assertEquals(2, result.chapters.size)
        assertTrue("正文里应有第一章的文本：${result.text}", result.text.contains("甲"))
        assertTrue("正文里应有第二章的文本：${result.text}", result.text.contains("乙"))
    }

    @Test
    fun `GBK 条目名的封面也能取到`() = runBlocking {

        val zip = zipWithNames(
            gbk,
            "mimetype" to "application/epub+zip".toByteArray(),
            "META-INF/container.xml" to container("OEBPS/content.opf").toByteArray(),
            "OEBPS/content.opf" to opf(
                spine = listOf("c1"),
                items = listOf(
                    item("c1", "正文/第1章.xhtml"),

                    item("cover", "图片/封面.png", mediaType = "image/png", properties = "cover-image"),
                ),
            ).toByteArray(),
            "OEBPS/正文/第1章.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>").toByteArray(),
            "OEBPS/图片/封面.png" to byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 1, 2, 3, 4),
        )

        val result = extract(zip)

        assertTrue("GBK 命名的封面应该能被抽出来", result.cover != null)
        assertEquals("image/png", result.cover?.mediaType)
    }

    @Test
    fun `归档层直接扫描也能读出 GBK 名称的条目`() = runBlocking {
        val zip = zipWithNames(
            gbk,
            "mimetype" to "application/epub+zip".toByteArray(),
            "META-INF/container.xml" to container("OEBPS/content.opf").toByteArray(),
            "OEBPS/正文/第1章.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>").toByteArray(),
        )
        val scanned = runCatching { EpubArchive.scan({ ByteArrayInputStream(zip) }, { true }) }
        assertEquals(setOf("mimetype", "META-INF/container.xml", "OEBPS/正文/第1章.xhtml"), scanned.getOrNull()?.keys)
    }

    @Test
    fun `UTF-8 条目名的书行为不变`() = runBlocking {

        val out = ByteArrayOutputStream()
        val entries = listOf(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to container("OEBPS/content.opf"),
            "OEBPS/content.opf" to opf(
                spine = listOf("c1"),
                items = listOf(item("c1", "正文/第1章.xhtml")),
            ),
            "OEBPS/正文/第1章.xhtml" to xhtml("<h1>第一章</h1><p>甲</p>"),
        )
        ZipOutputStream(out).use { zip ->
            for ((name, content) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }

        val result = extract(out.toByteArray())

        assertEquals(1, result.chapters.size)
        assertTrue(result.text.contains("甲"))
    }

    private suspend fun extract(zip: ByteArray): EpubExtraction {
        val bytes = zip
        return EpubTextExtractor(open = { ByteArrayInputStream(bytes) as InputStream }).extract()
    }

    private fun zipWithNames(charset: Charset, vararg entries: Pair<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        val central = ByteArrayOutputStream()

        fun le16(value: Int) = byteArrayOf((value and 0xFF).toByte(), ((value shr 8) and 0xFF).toByte())
        fun le32(value: Long) = byteArrayOf(
            (value and 0xFF).toByte(),
            ((value shr 8) and 0xFF).toByte(),
            ((value shr 16) and 0xFF).toByte(),
            ((value shr 24) and 0xFF).toByte(),
        )

        data class Record(val name: ByteArray, val crc: Long, val size: Int, val localOffset: Int)

        val records = entries.map { (name, content) ->
            val nameBytes = name.toByteArray(charset)
            val crc = CRC32().apply { update(content) }.value
            val localOffset = out.size()
            out.write(le32(0x04034b50L)); out.write(le16(20))
            out.write(le16(0))
            out.write(le16(0))
            out.write(le16(0)); out.write(le16(0))
            out.write(le32(crc)); out.write(le32(content.size.toLong())); out.write(le32(content.size.toLong()))
            out.write(le16(nameBytes.size)); out.write(le16(0))
            out.write(nameBytes)
            out.write(content)
            Record(nameBytes, crc, content.size, localOffset)
        }

        val cdStart = out.size()
        for (r in records) {
            central.write(le32(0x02014b50L))
            central.write(le16(20)); central.write(le16(20))
            central.write(le16(0)); central.write(le16(0))
            central.write(le16(0)); central.write(le16(0))
            central.write(le32(r.crc)); central.write(le32(r.size.toLong())); central.write(le32(r.size.toLong()))
            central.write(le16(r.name.size)); central.write(le16(0)); central.write(le16(0))
            central.write(le16(0)); central.write(le16(0)); central.write(le32(0))
            central.write(le32(r.localOffset.toLong()))
            central.write(r.name)
        }
        val cdBytes = central.toByteArray()
        out.write(cdBytes)

        out.write(le32(0x06054b50L))
        out.write(le16(0)); out.write(le16(0))
        out.write(le16(records.size)); out.write(le16(records.size))
        out.write(le32(cdBytes.size.toLong())); out.write(le32(cdStart.toLong())); out.write(le16(0))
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

    private fun item(
        id: String,
        href: String,
        mediaType: String = "application/xhtml+xml",
        properties: String = "",
    ) = """<item id="$id" href="$href" media-type="$mediaType"${if (properties.isEmpty()) "" else " properties=\"$properties\""}/>"""

    private fun opf(spine: List<String>, items: List<String>) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="uid">
          <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
            <dc:title>GBK 名测试</dc:title>
            <dc:creator>某人</dc:creator>
            <dc:identifier id="uid">test-gbk</dc:identifier>
            <dc:language>zh</dc:language>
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
        <html xmlns="http://www.w3.org/1999/xhtml"><head><title>t</title></head><body>$body</body></html>
    """.trimIndent().trim()
}
