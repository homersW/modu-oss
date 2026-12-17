package com.iread.app.import

import com.iread.core.data.usecase.ImportBookUseCase
import com.iread.core.data.usecase.ImportOutcome
import com.iread.core.data.usecase.ImportProgress
import com.iread.core.data.usecase.ImportSink
import com.iread.core.model.Book
import com.iread.core.model.BookFormat
import com.iread.core.model.Chapter
import com.iread.core.model.SourceState
import com.iread.core.storage.LocalFileSourceAccess
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import java.io.File

class ImportChainTest {

    @Test
    fun `真实语料_端到端导入后章节原样落库`() = runBlocking {
        val file = corpus("家丁")
        val sink = FakeSink()
        val progress = mutableListOf<ImportProgress>()
        val useCase = ImportBookUseCase(
            sink = sink,
            parsing = TxtBookParsingAdapter(),
            access = LocalFileSourceAccess(),
            idFactory = { BOOK_ID },
            clock = { 1_700_000_000_000L },
        )

        val outcome = useCase.import(file.toURI().toString()) { progress += it }

        val imported = outcome as ImportOutcome.Imported

        assertEquals(553, imported.chapterCount)
        assertEquals(1, sink.insertCalls)

        val book = sink.books.single()
        assertEquals(BOOK_ID, book.id)
        assertEquals(BookFormat.TXT, book.format)
        assertEquals(SourceState.OK, book.sourceState)
        assertEquals(file.length(), book.fileSize)
        assertEquals(64, book.contentHash!!.length)

        assertTrue("编码应被记忆，实际 ${book.encoding}", book.encoding!!.startsWith("UTF16"))
        assertTrue(book.title.isNotBlank())
        assertEquals("cat_default", book.categoryId)

        val chapters = sink.chaptersByBook.getValue(BOOK_ID)
        assertEquals(553, chapters.size)

        chapters.forEachIndexed { index, chapter -> assertEquals(index, chapter.index) }

        assertTrue(chapters.all { it.endChar > it.startChar })
        assertTrue(chapters.zipWithNext().all { (a, b) -> a.endChar == b.startChar })
        assertTrue(chapters.none { it.isFallback })
        assertTrue(chapters.all { it.title.isNotBlank() })
    }

    @Test
    fun `导入进度顺序固定_先查源再算指纹再解析最后落库`() = runBlocking {
        val file = corpus("家丁")
        val progress = mutableListOf<ImportProgress>()
        val useCase = ImportBookUseCase(FakeSink(), TxtBookParsingAdapter(), LocalFileSourceAccess())

        useCase.import(file.toURI().toString()) { progress += it }

        val stages = progress.map { it::class.simpleName }
        assertEquals("Inspecting", stages.first())
        assertEquals("Writing", stages.last())

        assertTrue(stages.indexOf("Hashing") in 1 until stages.indexOf("Parsing"))

        val parsingFractions = progress.filterIsInstance<ImportProgress.Parsing>().map { it.fraction }
        assertEquals(1f, parsingFractions.last())
        assertTrue(parsingFractions.zipWithNext().all { (a, b) -> b >= a })
    }

    @Test
    fun `同一 URI 再导入_直接打开已有记录且不重复写库`() = runBlocking {
        val file = tempText("重复导入.txt", "第一章 起\n正文\n第二章 承\n正文\n")
        val sink = FakeSink()
        val useCase = ImportBookUseCase(
            sink = sink,
            parsing = TxtBookParsingAdapter(),
            access = LocalFileSourceAccess(),
            idFactory = { BOOK_ID },
        )

        useCase.import(file.toURI().toString()) as ImportOutcome.Imported
        val second = useCase.import(file.toURI().toString())

        val opened = second as ImportOutcome.OpenedExisting
        assertEquals(BOOK_ID, opened.bookId)
        assertFalse(opened.permissionLost)
        assertEquals(1, sink.insertCalls)
        assertEquals(1, sink.books.size)
    }

    @Test
    fun `内容相同路径不同_判定为重复并跳过`() = runBlocking {
        val original = tempText("原件.txt", "第一章 起\n同样的正文内容\n")
        val copy = File(original.parentFile, "副本-" + original.name).apply {
            writeBytes(original.readBytes())
        }
        val sink = FakeSink()
        val useCase = ImportBookUseCase(
            sink = sink,
            parsing = TxtBookParsingAdapter(),
            access = LocalFileSourceAccess(),
            idFactory = { BOOK_ID },
        )

        useCase.import(original.toURI().toString()) as ImportOutcome.Imported
        val second = useCase.import(copy.toURI().toString())

        val skipped = second as ImportOutcome.SkippedDuplicate
        assertEquals(BOOK_ID, skipped.bookId)
        assertEquals(1, sink.insertCalls)
    }

    @Test
    fun `内容相同但用户要求仍然导入_新建第二条记录`() = runBlocking {
        val original = tempText("原件.txt", "第一章 起\n同样的正文内容\n")
        val copy = File(original.parentFile, "副本-" + original.name).apply {
            writeBytes(original.readBytes())
        }
        val sink = FakeSink()
        var seq = 0
        val useCase = ImportBookUseCase(
            sink = sink,
            parsing = TxtBookParsingAdapter(),
            access = LocalFileSourceAccess(),
            idFactory = { "book-${++seq}" },
        )

        val first = useCase.import(original.toURI().toString()) as ImportOutcome.Imported

        assertTrue(useCase.import(copy.toURI().toString()) is ImportOutcome.SkippedDuplicate)

        val forced = useCase.import(copy.toURI().toString(), force = true)

        val second = forced as ImportOutcome.Imported
        assertNotEquals(first.bookId, second.bookId)
        assertEquals(2, sink.insertCalls)
        assertEquals(2, sink.books.size)

        assertEquals(sink.books[0].contentHash, sink.books[1].contentHash)
    }

    @Test
    fun `同一 URI 强制导入仍按打开已有处理`() = runBlocking {
        val file = tempText("同一文件.txt", "第一章 起\n正文\n")
        val sink = FakeSink()
        val useCase = ImportBookUseCase(sink, TxtBookParsingAdapter(), LocalFileSourceAccess())

        useCase.import(file.toURI().toString()) as ImportOutcome.Imported
        val again = useCase.import(file.toURI().toString(), force = true)

        assertTrue(again is ImportOutcome.OpenedExisting)
        assertEquals(1, sink.insertCalls)
    }

    @Test
    fun `源文件不存在_返回不可用而不是解析失败`() = runBlocking {
        val file = tempText("将被删除.txt", "第一章 起\n正文\n")
        val uri = file.toURI().toString()
        file.delete()

        val outcome = ImportBookUseCase(FakeSink(), TxtBookParsingAdapter(), LocalFileSourceAccess())
            .import(uri)

        assertEquals(ImportOutcome.Failure.SOURCE_UNAVAILABLE, (outcome as ImportOutcome.Failed).reason)
    }

    @Test
    fun `空文件_判定为空内容不落库`() = runBlocking {
        val file = tempText("空文件.txt", "")
        val sink = FakeSink()

        val outcome = ImportBookUseCase(sink, TxtBookParsingAdapter(), LocalFileSourceAccess())
            .import(file.toURI().toString())

        assertEquals(ImportOutcome.Failure.EMPTY_CONTENT, (outcome as ImportOutcome.Failed).reason)
        assertEquals(0, sink.insertCalls)
    }

    @Test
    fun `无章节标记的文本_走兜底分段且标题不伪造`() = runBlocking {
        val sample = sample("generated/no-chapter.txt")
        val sink = FakeSink()

        val outcome = ImportBookUseCase(sink, TxtBookParsingAdapter(), LocalFileSourceAccess())
            .import(sample.toURI().toString())

        val imported = outcome as ImportOutcome.Imported
        val chapters = sink.chaptersByBook.getValue(imported.bookId)
        assertTrue(chapters.isNotEmpty())

        assertTrue(chapters.all { it.isFallback })
        assertTrue(chapters.all { it.title.startsWith("第 ") && it.title.endsWith(" 部分") })
    }

    @Test
    fun `UTF16 无 BOM 样本_检测出 UTF16 且章节可解析`() = runBlocking {
        val sample = sample("generated/utf16-no-bom.txt")
        val adapter = TxtBookParsingAdapter()

        val parsed = adapter.parse(
            uri = sample.toURI().toString(),
            displayName = sample.name,
            access = LocalFileSourceAccess(),
        )

        assertNotNull(parsed.encodingHint)
        assertTrue(
            "期望 UTF-16 家族，实际 ${parsed.encodingHint}",
            parsed.encodingHint!!.startsWith("UTF16"),
        )
        assertTrue(parsed.chapters.isNotEmpty())
    }

    @Test
    fun `源文件读不出_适配器抛 IO 异常由编排转为 SOURCE_UNAVAILABLE`() = runBlocking {
        val file = tempText("删后调用.txt", "第一章 起\n正文\n")
        val uri = file.toURI().toString()
        file.delete()

        val adapter = TxtBookParsingAdapter()
        val thrown = runCatching {
            adapter.parse(uri, file.name, LocalFileSourceAccess())
        }.exceptionOrNull()

        assertNotNull(thrown)
        assertTrue(thrown is SourceUnavailableException)
    }

    @Test
    fun `TXT 书名作者不从正文猜_留空交给文件名启发`() = runBlocking {
        val file = tempText("《测试之书》作者：张三.txt", "第一章 起\n正文\n")
        val adapter = TxtBookParsingAdapter()

        val parsed = adapter.parse(file.toURI().toString(), file.name, LocalFileSourceAccess())

        assertNull(parsed.title)
        assertNull(parsed.author)
        assertEquals(BookFormat.TXT, parsed.format)
        assertTrue(parsed.chapters.isNotEmpty())
    }

    private class FakeSink : ImportSink {
        val books = mutableListOf<Book>()
        val chaptersByBook = mutableMapOf<String, List<Chapter>>()
        val stateUpdates = mutableMapOf<String, SourceState>()
        var insertCalls = 0

        override suspend fun findByUri(uri: String): Book? = books.firstOrNull { it.sourceUri == uri }

        override suspend fun findByHash(hash: String): Book? =
            books.firstOrNull { it.contentHash == hash }

        override suspend fun insert(book: Book, chapters: List<Chapter>) {
            insertCalls++
            books += book
            chaptersByBook[book.id] = chapters
        }

        override suspend fun updateSourceState(bookId: String, state: SourceState) {
            stateUpdates[bookId] = state
        }
    }

    private fun tempText(name: String, content: String): File {
        val dir = File(workDir(), "import-chain").apply { mkdirs() }
        return File(dir, name).apply {
            parentFile?.mkdirs()
            writeText(content, Charsets.UTF_8)
        }
    }

    private fun workDir(): File = File(userDir(), "build/tmp-test")

    private fun sample(relative: String): File {
        val root = projectRoot()
        Assume.assumeTrue("找不到工程根目录", root != null)
        val file = File(root!!, "testing/txt_samples/$relative")
        Assume.assumeTrue("缺少样本：$relative", file.isFile)
        return file
    }

    private fun corpus(keyword: String): File {
        val root = projectRoot()
        Assume.assumeTrue("找不到工程根目录", root != null)
        val dir = File(root!!.parentFile, "txt")
        Assume.assumeTrue("缺少真实语料目录：${dir.path}", dir.isDirectory)
        val file = dir.listFiles()?.firstOrNull { it.name.contains(keyword) && it.isFile }
        Assume.assumeTrue("语料中找不到关键字：$keyword", file != null)
        return file!!
    }

    private fun projectRoot(): File? {
        var dir: File? = userDir()
        repeat(4) {
            if (dir != null && File(dir, "testing/txt_samples").isDirectory) return dir
            dir = dir?.parentFile
        }
        return null
    }

    private fun userDir(): File = File(System.getProperty("user.dir") ?: ".").absoluteFile

    private companion object {
        const val BOOK_ID = "book-fixed-id"
    }
}
