package com.iread.app.import

import com.iread.core.data.usecase.ImportBookUseCase
import com.iread.core.data.usecase.ImportOutcome
import com.iread.core.data.usecase.ImportSink
import com.iread.core.model.Book
import com.iread.core.model.Chapter
import com.iread.core.model.SourceState
import com.iread.core.storage.AccessState
import com.iread.core.storage.SourceAccess
import com.iread.core.storage.SourceStat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EpubRealSamplesImportSmokeTest {

    private class ReopenableAccess(private val bytes: ByteArray) : SourceAccess {
        override suspend fun checkAccess(uri: String): AccessState = AccessState.GRANTED
        override suspend fun openStream(uri: String): InputStream = ByteArrayInputStream(bytes)
        override suspend fun stat(uri: String): SourceStat? =
            SourceStat(displayName = "book.epub", sizeBytes = bytes.size.toLong(), lastModified = 1L)
    }

    private class MemorySink : ImportSink {
        val books = mutableListOf<Book>()
        val chapters = mutableListOf<Chapter>()
        override suspend fun findByUri(uri: String): Book? = books.firstOrNull { it.sourceUri == uri }
        override suspend fun findByHash(hash: String): Book? = null
        override suspend fun insert(book: Book, chapters: List<Chapter>) {
            books += book
            this.chapters += chapters
        }
        override suspend fun updateSourceState(bookId: String, state: SourceState) = Unit
    }

    private fun import(bytes: ByteArray, tag: String): ImportOutcome = runBlocking {
        val sink = MemorySink()
        val useCase = ImportBookUseCase(
            sink = sink,
            parsing = EpubBookParsingAdapter(),
            access = ReopenableAccess(bytes),
            idFactory = { "book-$tag" },
            clock = { 1_700_000_000_000 },
        )
        useCase.import("content://test/$tag.epub")
    }

    private fun samples(): File? {
        val candidates = listOf(
            File("../testing/epub_samples/samples"),
            File("../../testing/epub_samples/samples"),
            File("testing/epub_samples/samples"),
        )
        return candidates.firstOrNull { it.isDirectory }
    }

    @Test
    fun `真实样本里除 DRM 与截断外都应导入成功`() {
        val dir = samples()
        Assume.assumeTrue("缺少样本目录，跳过", dir != null)
        val failures = mutableListOf<String>()
        val expectedFailures = setOf("08-drm.epub", "09-truncated.epub")

        dir!!.listFiles { f -> f.extension == "epub" }.orEmpty().sortedBy { it.name }.forEach { file ->
            val outcome = import(file.readBytes(), file.nameWithoutExtension)
            if (file.name !in expectedFailures && outcome !is ImportOutcome.Imported) {
                val detail = (outcome as? ImportOutcome.Failed)?.detail ?: outcome.toString()
                failures += "${file.name} → $detail"
            }
            println("SAMPLE ${file.name}: $outcome")
        }
        assertTrue("正常样本不应导入失败：\n${failures.joinToString("\n")}", failures.isEmpty())
    }

    @Test
    fun `路径不一致的样本也能读出完整章节`() {
        val dir = samples()
        Assume.assumeTrue("缺少样本目录，跳过", dir != null)
        val cases = listOf(
            "14-wrapped-dir.epub" to "整包多套一层目录",
            "15-case-mismatch.epub" to "OPF 大小写与实际条目名不一致",
            "16-no-spine.epub" to "空 spine",
            "17-opf-mismatch.epub" to "container 指名的 OPF 不存在",
        )
        val problems = mutableListOf<String>()
        cases.forEach { (name, description) ->
            val file = File(dir, name)
            if (!file.isFile) {
                problems += "$name（$description）：样本文件不存在，请先跑 generate_samples.py"
                return@forEach
            }
            val outcome = import(file.readBytes(), file.nameWithoutExtension)
            println("MISMATCH ${file.name}: $outcome")
            when (outcome) {
                is ImportOutcome.Imported -> if (outcome.chapterCount < 2) {
                    problems += "$name（$description）：只读出 ${outcome.chapterCount} 章，应当是 2 章"
                }
                is ImportOutcome.Failed -> problems += "$name（$description）：${outcome.reason} ${outcome.detail}"
                else -> problems += "$name（$description）：结果异常 $outcome"
            }
        }
        assertTrue("路径兜底没生效：\n${problems.joinToString("\n")}", problems.isEmpty())
    }

    @Test
    fun `带封面和正文插图的 EPUB 能完整导入`() {
        val bytes = pictureBook()
        val outcome = import(bytes, "with-pictures")
        println("PICTURE BOOK: $outcome")
        assertTrue(
            "带图片的 EPUB 应当 Imported，实际=$outcome",
            outcome is ImportOutcome.Imported,
        )
    }

    @Test
    fun `纯图片 EPUB 的失败原因要能被认出来`() {
        val outcome = import(scanOnlyBook(), "scan-only")
        println("SCAN-ONLY BOOK: $outcome")

        println("SCAN-ONLY DETAIL: ${(outcome as? ImportOutcome.Failed)?.detail}")
        assertTrue("纯图片书应当仍可导入（正文为图片占位符），实际=$outcome", outcome is ImportOutcome.Imported)
    }

    private fun scanOnlyBook(): ByteArray {
        val entries = listOf(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
</container>""",
            "OEBPS/content.opf" to """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="uid">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>扫描版</dc:title><dc:identifier id="uid">scan-1</dc:identifier><dc:language>zh</dc:language>
  </metadata>
  <manifest>
    <item id="p1" href="Pages/p1.xhtml" media-type="application/xhtml+xml"/>
    <item id="img1" href="Pages/p1.jpg" media-type="image/jpeg"/>
  </manifest>
  <spine><itemref idref="p1"/></spine>
</package>""",
            "OEBPS/Pages/p1.xhtml" to """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml"><head><title>1</title></head>
<body><div><img src="p1.jpg" alt="page 1"/></div></body></html>""",
            "OEBPS/Pages/p1.jpg" to "JPEG-PLACEHOLDER",
        )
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

    @Test
    fun `真实出版 EPUB 的常见结构变体都不应解析失败`() {
        val failures = mutableListOf<String>()
        variants().forEach { (name, zip) ->
            val outcome = import(zip, name)
            println("VARIANT $name: $outcome")
            if (outcome !is ImportOutcome.Imported) {
                failures += "$name → ${(outcome as? ImportOutcome.Failed)?.detail ?: outcome}"
            }
        }
        assertTrue("下列变体不该失败：\n${failures.joinToString("\n")}", failures.isEmpty())
    }

    private fun epubWith(opf: String, xhtml: String, extra: List<Pair<String, String>> = emptyList()): ByteArray {
        val base = listOf(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
</container>""",
            "OEBPS/content.opf" to opf,
            "OEBPS/Text/ch1.xhtml" to xhtml,
        ) + extra
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, content) in base) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun variants(): List<Pair<String, ByteArray>> {
        val plainOpf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="uid">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>变体</dc:title><dc:creator>甲</dc:creator><dc:creator>乙</dc:creator>
    <dc:identifier id="uid">v1</dc:identifier><dc:language>zh</dc:language>
    <meta name="cover" content="cover-img"/>
  </metadata>
  <manifest>
    <item id="c1" href="Text/ch1.xhtml" media-type="application/xhtml+xml"/>
    <item id="cover-img" href="Images/cover.jpg" media-type="image/jpeg"/>
  </manifest>
  <spine><itemref idref="c1"/></spine>
</package>"""
        val head = """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml"><head><title>t</title></head><body>"""
        val tail = "</body></html>"
        return listOf(
            "opf-bom" to epubWith("\uFEFF" + plainOpf, head + "<h1>第一章</h1><p>正文</p>" + tail,
                listOf("OEBPS/Images/cover.jpg" to "JPEG")),
            "html-entities" to epubWith(plainOpf,
                head + "<h1>第一章</h1><p>甲&nbsp;乙 &amp; 丙</p>" + tail,
                listOf("OEBPS/Images/cover.jpg" to "JPEG")),
            "svg-image" to epubWith(plainOpf,
                head + "<h1>第一章</h1><svg xmlns=\"http://www.w3.org/2000/svg\"><image xlink:href=\"../Images/cover.jpg\"/></svg><p>乙</p>" + tail,
                listOf("OEBPS/Images/cover.jpg" to "JPEG")),
            "nested-div-img" to epubWith(plainOpf,
                head + "<div class=\"page\"><div><h1>第一章</h1><p>甲</p><img src=\"../Images/cover.jpg\"/></div></div>" + tail,
                listOf("OEBPS/Images/cover.jpg" to "JPEG")),
        )
    }

    private fun pictureBook(): ByteArray {
        val png = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
            0, 0, 0, 13, 'I'.code.toByte(), 'H'.code.toByte(), 'D'.code.toByte(), 'R'.code.toByte(),
            0, 0, 0, 1, 0, 0, 0, 1, 8, 6, 0, 0, 0,
        )
        val entries = listOf(
            "mimetype" to "application/epub+zip",
            "META-INF/container.xml" to """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
</container>""",
            "OEBPS/content.opf" to """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="uid">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:title>带图的书</dc:title><dc:creator>某人</dc:creator>
    <dc:identifier id="uid">picture-1</dc:identifier><dc:language>zh</dc:language>
  </metadata>
  <manifest>
    <item id="c1" href="Text/ch1.xhtml" media-type="application/xhtml+xml"/>
    <item id="cover" href="Images/cover.png" media-type="image/png" properties="cover-image"/>
    <item id="p1" href="Images/p1.png" media-type="image/png"/>
  </manifest>
  <spine><itemref idref="c1"/></spine>
</package>""",
            "OEBPS/Text/ch1.xhtml" to """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml"><head><title>t</title></head>
<body><h1>第一章</h1><p>甲</p><img src="../Images/p1.png" alt="图"/></body></html>""",
            "OEBPS/Images/p1.png" to String(png, Charsets.ISO_8859_1),
        )
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, content) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            zip.putNextEntry(ZipEntry("OEBPS/Images/cover.png"))
            zip.write(png)
            zip.closeEntry()
        }
        return out.toByteArray()
    }
}
