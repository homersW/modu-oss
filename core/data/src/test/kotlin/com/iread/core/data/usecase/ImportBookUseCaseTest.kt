package com.iread.core.data.usecase

import com.iread.core.model.Book
import com.iread.core.model.BookFormat
import com.iread.core.model.Chapter
import com.iread.core.model.SourceState
import com.iread.core.storage.AccessState
import com.iread.core.storage.SourceAccess
import com.iread.core.storage.SourceStat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

class ImportBookUseCaseTest {

    private val uri = "content://downloads/book.txt"

    private class FakeSink : ImportSink {
        val books = mutableListOf<Book>()
        val chapters = mutableMapOf<String, List<Chapter>>()
        var insertedWithChapters = 0
        val stateUpdates = mutableMapOf<String, SourceState>()

        override suspend fun findByUri(uri: String): Book? = books.firstOrNull { it.sourceUri == uri }

        override suspend fun findByHash(hash: String): Book? =
            books.firstOrNull { it.contentHash == hash }

        override suspend fun insert(book: Book, chapters: List<Chapter>) {
            insertedWithChapters++
            books += book
            this.chapters[book.id] = chapters
        }

        override suspend fun updateSourceState(bookId: String, state: SourceState) {
            stateUpdates[bookId] = state
        }
    }

    private class FakeAccess(
        private val bytes: ByteArray,
        private val name: String = "《测试之书》作者：张三.txt",
        private val accessible: Boolean = true,
        private val present: Boolean = true,
    ) : SourceAccess {

        var openCount = 0

        override suspend fun checkAccess(uri: String): AccessState = when {
            !present -> AccessState.MISSING
            !accessible -> AccessState.PERMISSION_LOST
            else -> AccessState.GRANTED
        }

        override suspend fun openStream(uri: String): InputStream? {
            openCount++
            return if (present && accessible) ByteArrayInputStream(bytes) else null
        }

        override suspend fun stat(uri: String): SourceStat? =
            if (present) SourceStat(name, bytes.size.toLong(), 1_700_000_000_000) else null
    }

    private class FakeParsing(
        private val chapters: Int = 3,
        private val throwOnParse: Boolean = false,
        private val title: String? = null,
        private val cover: ParsedCover? = null,
    ) : BookParsingPort {
        var parseCount = 0

        override suspend fun parse(
            uri: String,
            displayName: String,
            access: SourceAccess,
            encodingOverride: String?,
            onProgress: (Float) -> Unit,
        ): ParsedBook {
            parseCount++
            if (throwOnParse) throw IllegalStateException("解析炸了")
            onProgress(1f)
            return ParsedBook(
                format = BookFormat.TXT,
                chapters = (0 until chapters).map {
                    ParsedChapter(
                        index = it,
                        title = "第${it + 1}章",
                        startChar = it * 100,
                        endChar = it * 100 + 100,
                        isFallback = false,
                    )
                },
                title = title,
                cover = cover,
            )
        }
    }

    private fun useCase(
        sink: FakeSink,
        access: FakeAccess,
        parsing: FakeParsing,
        covers: CoverStore = CoverStore.None,
    ) = ImportBookUseCase(
        sink = sink,
        parsing = parsing,
        access = access,
        idFactory = { "book-1" },
        clock = { 1_700_000_000_000 },
        covers = covers,
    )

    @Test
    fun `首次导入新建记录并落库章节`() = runBlocking {
        val sink = FakeSink()
        val access = FakeAccess("第一章 正文".toByteArray())
        val parsing = FakeParsing(chapters = 3)

        val outcome = useCase(sink, access, parsing).import(uri)

        outcome as ImportOutcome.Imported
        assertEquals("book-1", outcome.bookId)
        assertEquals(3, outcome.chapterCount)
        assertEquals(1, sink.books.size)
        assertTrue(sink.chapters.getValue("book-1").all { it.bookId == "book-1" })
    }

    @Test
    fun `书名作者缺省时用文件名猜`() = runBlocking {
        val sink = FakeSink()
        val outcome = useCase(sink, FakeAccess("x".toByteArray()), FakeParsing()).import(uri) as ImportOutcome.Imported
        val book = sink.books.single()
        assertEquals("book-1", outcome.bookId)
        assertEquals("测试之书", book.title)
        assertEquals("张三", book.author)
        assertEquals(BookFormat.TXT, book.format)
        assertEquals(SourceState.OK, book.sourceState)
        assertNotNull(book.contentHash)
    }

    @Test
    fun `同一 URI 再次导入直接打开且不计算哈希不提章节`() = runBlocking {
        val sink = FakeSink()
        val access = FakeAccess("内容".toByteArray())
        val parsing = FakeParsing()
        val uc = useCase(sink, access, parsing)
        uc.import(uri)

        access.openCount = 0
        val second = uc.import(uri)

        second as ImportOutcome.OpenedExisting
        assertEquals("book-1", second.bookId)
        assertEquals(false, second.permissionLost)
        assertEquals("命中 URI 后不应再读整本算哈希", 0, access.openCount)
        assertEquals(1, parsing.parseCount)
        assertEquals(1, sink.insertedWithChapters)
    }

    @Test
    fun `URI 命中但授权失效时标记记录失效而不是报错`() = runBlocking {
        val sink = FakeSink()
        val parsing = FakeParsing()
        useCase(sink, FakeAccess("内容".toByteArray()), parsing).import(uri)

        val lostAccess = FakeAccess("内容".toByteArray(), accessible = false)
        val outcome = useCase(sink, lostAccess, parsing).import(uri) as ImportOutcome.OpenedExisting

        assertTrue(outcome.permissionLost)
        assertEquals(SourceState.PERMISSION_LOST, sink.stateUpdates["book-1"])
    }

    @Test
    fun `内容相同但 URI 不同时按重复跳过`() = runBlocking {
        val sink = FakeSink()
        val parsing = FakeParsing()
        val bytes = "同一份内容".toByteArray()
        useCase(sink, FakeAccess(bytes), parsing).import(uri)

        val other = FakeAccess(bytes, name = "另一份副本.txt")
        val outcome = useCase(sink, other, parsing).import("content://downloads/copy.txt")

        outcome as ImportOutcome.SkippedDuplicate
        assertEquals("book-1", outcome.bookId)
        assertEquals("重复不应新增记录", 1, sink.books.size)
    }

    @Test
    fun `源文件不存在时失败且不落库`() = runBlocking {
        val sink = FakeSink()
        val outcome = useCase(sink, FakeAccess(ByteArray(0), present = false), FakeParsing()).import(uri)
        assertEquals(ImportOutcome.Failed(ImportOutcome.Failure.SOURCE_UNAVAILABLE), outcome)
        assertTrue(sink.books.isEmpty())
    }

    @Test
    fun `解析异常时失败且不留半本书`() = runBlocking {
        val sink = FakeSink()
        val parsing = FakeParsing(throwOnParse = true)
        val outcome = useCase(sink, FakeAccess("内容".toByteArray()), parsing).import(uri)

        val failed = outcome as ImportOutcome.Failed
        assertEquals(ImportOutcome.Failure.PARSE_ERROR, failed.reason)
        assertTrue("应带上原始异常消息，实际=${failed.detail}", failed.detail?.contains("解析炸了") == true)
        assertTrue(sink.books.isEmpty())
        assertEquals(0, sink.insertedWithChapters)
    }

    @Test
    fun `解析出零章节时按空内容失败`() = runBlocking {
        val sink = FakeSink()
        val outcome = useCase(sink, FakeAccess("内容".toByteArray()), FakeParsing(chapters = 0)).import(uri)
        assertEquals(ImportOutcome.Failed(ImportOutcome.Failure.EMPTY_CONTENT), outcome)
        assertTrue(sink.books.isEmpty())
    }

    @Test
    fun `进度按 检查-哈希-解析-落库 的顺序上报`() = runBlocking {
        val stages = mutableListOf<String>()
        val sink = FakeSink()
        useCase(sink, FakeAccess("内容".toByteArray()), FakeParsing()).import(uri) { progress ->
            val stage = when (progress) {
                ImportProgress.Inspecting -> "inspect"
                is ImportProgress.Hashing -> "hash"
                is ImportProgress.Parsing -> "parse"
                ImportProgress.Writing -> "write"
            }
            if (stages.lastOrNull() != stage) stages += stage
        }
        assertEquals(listOf("inspect", "hash", "parse", "write"), stages)
    }

    @Test
    fun `解析器给出书名时优先于文件名`() = runBlocking {
        val sink = FakeSink()
        useCase(sink, FakeAccess("内容".toByteArray()), FakeParsing(title = "元数据书名")).import(uri)
        assertEquals("元数据书名", sink.books.single().title)
    }

    private val coverBytes = byteArrayOf(1, 2, 3)
    private val parsedCover = ParsedCover("image/jpeg", coverBytes)

    @Test
    fun `解析器给出封面时先落盘再写库并记下路径`() = runBlocking {
        val sink = FakeSink()
        var seenBookId: String? = null
        val covers = CoverStore { bookId, got ->
            assertEquals("封面字节要原样交给落盘端口", parsedCover, got)
            assertEquals("封面必须先于写库落盘", 0, sink.insertedWithChapters)
            seenBookId = bookId
            "covers/$bookId.jpg"
        }

        val outcome = useCase(sink, FakeAccess("内容".toByteArray()), FakeParsing(cover = parsedCover), covers)
            .import(uri) as ImportOutcome.Imported

        assertEquals("book-1", seenBookId)
        assertEquals("covers/book-1.jpg", sink.books.single().coverPath)
        assertEquals("book-1", outcome.bookId)
    }

    @Test
    fun `解析器没给封面时不调用落盘端口`() = runBlocking {
        val sink = FakeSink()
        var called = false
        val covers = CoverStore { _, _ ->
            called = true
            null
        }

        useCase(sink, FakeAccess("内容".toByteArray()), FakeParsing(), covers).import(uri)

        assertEquals(false, called)
        assertNull(sink.books.single().coverPath)
    }

    @Test
    fun `封面落盘返回空时导入照常成功且没有封面`() = runBlocking {
        val sink = FakeSink()
        val covers = CoverStore { _, _ -> null }

        val outcome = useCase(sink, FakeAccess("内容".toByteArray()), FakeParsing(cover = parsedCover), covers)
            .import(uri)

        outcome as ImportOutcome.Imported
        assertEquals(3, outcome.chapterCount)
        assertNull(sink.books.single().coverPath)
    }

    @Test
    fun `封面落盘抛异常时导入照常成功`() = runBlocking {
        val sink = FakeSink()
        val covers = CoverStore { _, _ -> throw java.io.IOException("存储空间不足") }

        val outcome = useCase(sink, FakeAccess("内容".toByteArray()), FakeParsing(cover = parsedCover), covers)
            .import(uri)

        outcome as ImportOutcome.Imported
        assertEquals(1, sink.books.size)
        assertNull(sink.books.single().coverPath)
    }
}
