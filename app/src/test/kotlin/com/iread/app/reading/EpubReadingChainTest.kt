package com.iread.app.reading

import com.iread.app.import.BookParsingRouter
import com.iread.app.import.EpubBookParsingAdapter
import com.iread.core.data.usecase.BookParsingPort
import com.iread.core.data.usecase.DrmProtectedException
import com.iread.core.data.usecase.ParsedBook
import com.iread.core.model.Book
import com.iread.core.model.BookFormat
import com.iread.core.storage.LocalFileSourceAccess
import com.iread.core.storage.SourceAccess
import com.iread.engine.reader.ChapterSpan
import com.iread.parser.epub.EpubTextExtractor
import com.iread.parser.epub.ImageSink
import com.iread.parser.txt.TxtEncoding
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class EpubReadingChainTest {

    @Test
    fun `EPUB 适配器给出元数据与章节`() = runBlocking {
        val zip = writeZip(simpleEpub())
        val parsed = EpubBookParsingAdapter().parse(zip.toURI().toString(), "book.epub", LocalFileSourceAccess()) {}

        assertEquals(BookFormat.EPUB, parsed.format)
        assertEquals("测试书", parsed.title)
        assertEquals("张三", parsed.author)
        assertEquals(listOf(0, 1), parsed.chapters.map { it.index })
        assertEquals(listOf("第一章", "第二章"), parsed.chapters.map { it.title })

        assertEquals(null, parsed.encodingHint)
    }

    @Test
    fun `路由按扩展名分流，未知扩展名走 TXT`() = runBlocking {
        val recorder = RecordingPorts()
        val router = BookParsingRouter(txt = recorder.txt, epub = recorder.epub)
        val access = LocalFileSourceAccess()

        router.parse("u", "书.EPUB", access) {}
        router.parse("u", "书.txt", access) {}
        router.parse("u", "书没有扩展名", access) {}

        assertEquals(2, recorder.txtCalls)
        assertEquals(1, recorder.epubCalls)
    }

    @Test
    fun `DRM 的 EPUB 翻译成加密异常而不是解析失败`() = runBlocking {
        val zip = writeZip(drmEpub())
        val error = runCatching {
            EpubBookParsingAdapter().parse(zip.toURI().toString(), "book.epub", LocalFileSourceAccess()) {}
        }.exceptionOrNull()

        assertTrue("应翻译成 DrmProtectedException，实际：$error", error is DrmProtectedException)
    }

    @Test
    fun `产物是无 BOM 的 UTF-8`() = runBlocking {
        val fixture = Fixture()
        val artifact = fixture.store.ensure(fixture.book)
        val bytes = artifact.readBytes()

        assertFalse("产物不能带 BOM", bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte())
        assertEquals(fixture.expected.text, bytes.toString(Charsets.UTF_8))
    }

    @Test
    fun `已有产物时不再重新抽取`() = runBlocking {
        var extractCalls = 0
        val fixture = Fixture(extractorFactory = { open, _ ->
            extractCalls++
            EpubTextExtractor(open = open)
        })

        val first = fixture.store.ensure(fixture.book)
        val second = fixture.store.ensure(fixture.book)

        assertEquals(1, extractCalls)
        assertEquals(first.absolutePath, second.absolutePath)
    }

    @Test
    fun `产物被删掉后能重新生成`() = runBlocking {
        val fixture = Fixture()
        val first = fixture.store.ensure(fixture.book)
        assertTrue(first.isFile)

        fixture.store.invalidate(fixture.book.id)
        assertFalse(first.isFile)

        val rebuilt = fixture.store.ensure(fixture.book)
        assertTrue(rebuilt.isFile)
        assertEquals(fixture.expected.text, rebuilt.readText(Charsets.UTF_8))
    }

    @Test
    fun `源文件打不开时不留半份产物`() = runBlocking {
        val root = Files.createTempDirectory("epub-artifact").toFile()
        val store = EpubArtifactStore(root = File(root, "epubtext"), access = LocalFileSourceAccess())
        val book = book(format = BookFormat.EPUB, sourceUri = "file:/definitely/not/here.epub")

        val error = runCatching { store.ensure(book) }.exceptionOrNull()

        assertTrue("应报结构错误，实际：$error", error != null)
        assertEquals(false, File(root, "epubtext/${book.id}.txt").exists())
        assertEquals(false, File(root, "epubtext/${book.id}.tmp").exists())
    }

    @Test
    fun `产物落盘后按偏移读出的正文与抽取结果一致`() = runBlocking {
        val fixture = Fixture()
        val artifact = fixture.store.ensure(fixture.book)
        val source = openAsTxt(fixture, artifact, fixture.expected.chapters.map { it.toSpan() })

        fixture.expected.chapters.forEach { chapter ->
            assertEquals(
                "第 ${chapter.index} 章的正文与偏移对不上",
                fixture.expected.text.substring(chapter.startChar, chapter.endChar),
                source.textOf(chapter.index),
            )
        }
    }

    @Test
    fun `逐章读出的内容拼起来就是全文`() = runBlocking {
        val fixture = Fixture()
        val artifact = fixture.store.ensure(fixture.book)
        val chapters = fixture.expected.chapters
        val source = openAsTxt(fixture, artifact, chapters.map { it.toSpan() })

        val joined = StringBuilder()
        for (chapter in chapters) joined.append(source.textOf(chapter.index))
        assertEquals(fixture.expected.text, joined.toString())
    }

    @Test
    fun `目录产物随文本一起落盘且偏移指向对应文字`() = runBlocking {
        val dir = Files.createTempDirectory("epub-toc").toFile()
        val zip = File(dir, "book.epub").apply { writeBytes(tocEpub()) }
        val store = EpubArtifactStore(root = File(dir, "epubtext"), access = LocalFileSourceAccess())
        val book = book(format = BookFormat.EPUB, sourceUri = zip.toURI().toString())

        val artifact = store.ensure(book)
        val toc = store.tocFor(book.id)
        val text = artifact.readText(Charsets.UTF_8)

        assertEquals(listOf("第一章", "第一节", "第二章"), toc.map { it.title })
        assertEquals(listOf(0, 1, 0), toc.map { it.level })
        for (item in toc) {
            assertTrue(
                "「${item.title}」的偏移 ${item.startChar} 没落在对应文字上",
                text.startsWith(item.title, item.startChar),
            )
        }
    }

    @Test
    fun `缺目录产物的老书会重新抽取一次`() = runBlocking {
        var extractCalls = 0
        val fixture = Fixture(extractorFactory = { open, _ ->
            extractCalls++
            EpubTextExtractor(open = open)
        })

        fixture.store.ensure(fixture.book)
        assertEquals(1, extractCalls)

        fixture.store.tocFileFor(fixture.book.id).delete()
        fixture.store.ensure(fixture.book)

        assertEquals("缺 .toc 时应自愈一次", 2, extractCalls)
        assertTrue(fixture.store.tocFileFor(fixture.book.id).isFile)
    }

    @Test
    fun `目录产物不存在时返回空表而不是抛异常`() = runBlocking {
        val fixture = Fixture()
        assertTrue(fixture.store.tocFor("never-imported").isEmpty())
    }

    private suspend fun openAsTxt(
        fixture: Fixture,
        artifact: File,
        spans: List<ChapterSpan>,
    ) = TxtChapterTextSource.open(
        access = LocalFileSourceAccess(root = fixture.artifactRoot),
        uri = artifact.toURI().toString(),
        displayName = fixture.book.title,
        sizeBytes = artifact.length(),
        chapters = spans,

        storedEncoding = TxtEncoding.UTF8.name,
    )

    private class Fixture(
        extractorFactory: ((suspend () -> java.io.InputStream?, ImageSink) -> EpubTextExtractor)? = null,
    ) {
        private val dir: File = Files.createTempDirectory("epub-chain").toFile()
        private val zip: File = File(dir, "book.epub").apply { writeBytes(simpleEpub()) }
        val artifactRoot: File = File(dir, "epubtext")
        val book: Book = book(format = BookFormat.EPUB, sourceUri = zip.toURI().toString())
        val expected = runBlocking { EpubTextExtractor(open = { zip.inputStream() }).extract() }
        val store: EpubArtifactStore = if (extractorFactory == null) {
            EpubArtifactStore(root = artifactRoot, access = LocalFileSourceAccess())
        } else {
            EpubArtifactStore(root = artifactRoot, access = LocalFileSourceAccess(), extractorFactory = extractorFactory)
        }
    }

    private class RecordingPorts {
        var txtCalls = 0
        var epubCalls = 0
        val txt: BookParsingPort = object : BookParsingPort {
            override suspend fun parse(uri: String, displayName: String, access: SourceAccess, encodingOverride: String?, onProgress: (Float) -> Unit): ParsedBook {
                txtCalls++
                return ParsedBook(format = BookFormat.TXT, chapters = emptyList())
            }
        }
        val epub: BookParsingPort = object : BookParsingPort {
            override suspend fun parse(uri: String, displayName: String, access: SourceAccess, encodingOverride: String?, onProgress: (Float) -> Unit): ParsedBook {
                epubCalls++
                return ParsedBook(format = BookFormat.EPUB, chapters = emptyList())
            }
        }
    }
}

private fun book(format: BookFormat, sourceUri: String) = Book(
    id = "book-1",
    title = "测试书",
    author = "张三",
    format = format,
    categoryId = "default",
    sourceUri = sourceUri,
)

private fun com.iread.parser.epub.EpubChapter.toSpan() = ChapterSpan(
    index = index,
    title = title,
    startChar = startChar,
    endChar = endChar,
    isFallback = isFallback,
)

private fun writeZip(bytes: ByteArray): File =
    Files.createTempFile("epub", ".epub").toFile().apply { writeBytes(bytes) }

private fun simpleEpub(): ByteArray {
    val entries = linkedMapOf(
        "mimetype" to "application/epub+zip",
        "META-INF/container.xml" to """
            <?xml version="1.0" encoding="UTF-8"?>
            <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
              <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
            </container>
        """.trimIndent().trim(),
        "OEBPS/content.opf" to """
            <?xml version="1.0" encoding="UTF-8"?>
            <package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="uid">
              <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
                <dc:title>测试书</dc:title>
                <dc:creator>张三</dc:creator>
              </metadata>
              <manifest>
                <item id="c1" href="Text/ch1.xhtml" media-type="application/xhtml+xml"/>
                <item id="c2" href="Text/ch2.xhtml" media-type="application/xhtml+xml"/>
              </manifest>
              <spine>
                <itemref idref="c1"/>
                <itemref idref="c2"/>
              </spine>
            </package>
        """.trimIndent().trim(),
        "OEBPS/Text/ch1.xhtml" to """
            <?xml version="1.0" encoding="UTF-8"?>
            <html xmlns="http://www.w3.org/1999/xhtml"><head><title>t</title></head>
            <body><h1>第一章</h1><p>甲段第一句。甲段第二句。</p><p>甲段第二段。</p></body></html>
        """.trimIndent().trim(),
        "OEBPS/Text/ch2.xhtml" to """
            <?xml version="1.0" encoding="UTF-8"?>
            <html xmlns="http://www.w3.org/1999/xhtml"><head><title>t</title></head>
            <body><h1>第二章</h1><p>乙段第一句。</p></body></html>
        """.trimIndent().trim(),
    )
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        entries.forEach { (name, content) ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(content.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }
    return out.toByteArray()
}

private fun tocEpub(): ByteArray {
    val entries = linkedMapOf(
        "mimetype" to "application/epub+zip",
        "META-INF/container.xml" to """
            <?xml version="1.0" encoding="UTF-8"?>
            <container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
              <rootfiles><rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/></rootfiles>
            </container>
        """.trimIndent().trim(),
        "OEBPS/content.opf" to """
            <?xml version="1.0" encoding="UTF-8"?>
            <package xmlns="http://www.idpf.org/2007/opf" version="2.0" unique-identifier="uid">
              <metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>测试书</dc:title></metadata>
              <manifest>
                <item id="c1" href="Text/ch1.xhtml" media-type="application/xhtml+xml"/>
                <item id="c2" href="Text/ch2.xhtml" media-type="application/xhtml+xml"/>
                <item id="ncx" href="toc.ncx" media-type="application/x-dtbncx+xml"/>
              </manifest>
              <spine toc="ncx">
                <itemref idref="c1"/>
                <itemref idref="c2"/>
              </spine>
            </package>
        """.trimIndent().trim(),
        "OEBPS/Text/ch1.xhtml" to """
            <?xml version="1.0" encoding="UTF-8"?>
            <html xmlns="http://www.w3.org/1999/xhtml"><head><title>t</title></head>
            <body><h1>第一章</h1><p>甲段。</p><h2 id="s1">第一节</h2><p>乙段。</p></body></html>
        """.trimIndent().trim(),
        "OEBPS/Text/ch2.xhtml" to """
            <?xml version="1.0" encoding="UTF-8"?>
            <html xmlns="http://www.w3.org/1999/xhtml"><head><title>t</title></head>
            <body><h1>第二章</h1><p>丙段。</p></body></html>
        """.trimIndent().trim(),
        "OEBPS/toc.ncx" to """
            <?xml version="1.0" encoding="UTF-8"?>
            <ncx xmlns="http://www.daisy.org/z3986/2005/ncx/" version="2005-1">
              <navMap>
                <navPoint id="n1" playOrder="1">
                  <navLabel><text>第一章</text></navLabel><content src="Text/ch1.xhtml"/>
                  <navPoint id="n2" playOrder="2">
                    <navLabel><text>第一节</text></navLabel><content src="Text/ch1.xhtml#s1"/>
                  </navPoint>
                </navPoint>
                <navPoint id="n3" playOrder="3">
                  <navLabel><text>第二章</text></navLabel><content src="Text/ch2.xhtml"/>
                </navPoint>
              </navMap>
            </ncx>
        """.trimIndent().trim(),
    )
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
        entries.forEach { (name, content) ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(content.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }
    return out.toByteArray()
}

private fun drmEpub(): ByteArray {
    val epub = simpleEpub()
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->

        val extra = linkedMapOf(
            "META-INF/encryption.xml" to """
                <?xml version="1.0" encoding="UTF-8"?>
                <encryption xmlns="urn:oasis:names:tc:opendocument:xmlns:container"
                            xmlns:enc="http://www.w3.org/2001/04/xmlenc#">
                  <enc:EncryptedData>
                    <enc:EncryptionMethod Algorithm="http://www.w3.org/2001/04/xmlenc#aes128-cbc"/>
                    <enc:CipherData><enc:CipherReference URI="OEBPS/Text/ch1.xhtml"/></enc:CipherData>
                  </enc:EncryptedData>
                </encryption>
            """.trimIndent().trim(),
        )
        val source = java.util.zip.ZipInputStream(epub.inputStream())
        while (true) {
            val entry = source.nextEntry ?: break
            zip.putNextEntry(ZipEntry(entry.name))
            source.readBytes().takeIf { !entry.isDirectory }?.let { zip.write(it) }
            zip.closeEntry()
        }
        extra.forEach { (name, content) ->
            zip.putNextEntry(ZipEntry(name))
            zip.write(content.toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
    }
    return out.toByteArray()
}
