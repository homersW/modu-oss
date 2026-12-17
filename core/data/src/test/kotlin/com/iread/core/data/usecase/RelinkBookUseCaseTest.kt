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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.security.MessageDigest

class RelinkBookUseCaseTest {

    private val oldUri = "content://downloads/old/book.txt"
    private val newUri = "content://downloads/new/book.txt"

    private class FakeSink(initial: List<Book> = emptyList()) : RelinkSink {
        val books = initial.toMutableList()
        val chapters = mutableMapOf<String, List<Chapter>>()
        var replaceCalls = 0

        override suspend fun find(bookId: String): Book? = books.firstOrNull { it.id == bookId }

        override suspend fun findByUri(uri: String): Book? = books.firstOrNull { it.sourceUri == uri }

        override suspend fun findByHash(hash: String): Book? = books.firstOrNull { it.contentHash == hash }

        override suspend fun replaceSource(bookId: String, source: RelinkedSource, chapters: List<Chapter>) {
            replaceCalls++
            val index = books.indexOfFirst { it.id == bookId }
            check(index >= 0) { "replaceSource 收到了不存在的 bookId" }
            books[index] = books[index].copy(
                sourceUri = source.sourceUri,
                format = source.format,
                fileSize = source.fileSize,
                contentHash = source.contentHash,
                encoding = source.encoding,
                sourceState = SourceState.OK,
            )

            this.chapters[bookId] = chapters
        }
    }

    private class FakeAccess(
        private val files: Map<String, ByteArray>,
        private val names: Map<String, String> = emptyMap(),
    ) : SourceAccess {

        var openCount = 0

        override suspend fun checkAccess(uri: String): AccessState =
            if (files.containsKey(uri)) AccessState.GRANTED else AccessState.MISSING

        override suspend fun openStream(uri: String): InputStream? {
            openCount++
            return files[uri]?.let { ByteArrayInputStream(it) }
        }

        override suspend fun stat(uri: String): SourceStat? = files[uri]?.let {
            SourceStat(names[uri] ?: "book.txt", it.size.toLong(), 1_700_000_000_000)
        }
    }

    private class FakeParsing(
        private val format: BookFormat = BookFormat.TXT,
        private val chapterCount: Int = 3,
        private val encodingHint: String? = "UTF-8",
        private val failure: Throwable? = null,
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
            failure?.let { throw it }
            return ParsedBook(
                format = format,
                chapters = (0 until chapterCount).map {
                    ParsedChapter(
                        index = it,
                        title = "第${it + 1}章",
                        startChar = it * 100,
                        endChar = (it + 1) * 100,
                        isFallback = false,
                    )
                },
                encodingHint = encodingHint,
            )
        }
    }

    private class RecordingInvalidator : DerivedContentInvalidator {
        val invalidated = mutableListOf<String>()
        override fun invalidate(bookId: String) {
            invalidated += bookId
        }
    }

    private fun book(
        id: String = "b1",
        uri: String = oldUri,
        format: BookFormat = BookFormat.TXT,
        hash: String? = null,
        encoding: String? = null,
        size: Long = 10L,
    ) = Book(
        id = id,
        title = "旧书名",
        author = "张三",
        format = format,
        categoryId = "cat_default",
        sourceUri = uri,
        sourceState = if (uri == oldUri) SourceState.MISSING else SourceState.OK,
        fileSize = size,
        contentHash = hash,
        encoding = encoding,
    )

    private fun hashOf(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") {
            "%02x".format(it)
        }

    private fun useCase(
        sink: RelinkSink,
        access: SourceAccess,
        parsing: BookParsingPort,
        invalidator: DerivedContentInvalidator = RecordingInvalidator(),
    ) = RelinkBookUseCase(sink = sink, parsing = parsing, access = access, invalidator = invalidator)

    @Test
    fun `换源后五列全部更新且章节被重建`() = runBlocking {
        val sink = FakeSink(listOf(book(hash = "旧哈希", encoding = "GBK", size = 10)))
        sink.chapters["b1"] = (0 until 9).map { Chapter("b1", it, "旧章$it", it * 10, (it + 1) * 10) }
        val bytes = "新的正文".toByteArray()
        val invalidator = RecordingInvalidator()

        val outcome = useCase(sink, FakeAccess(mapOf(newUri to bytes)), FakeParsing(), invalidator)
            .relink("b1", newUri)

        assertTrue(outcome is RelinkOutcome.Relinked)
        assertEquals(3, (outcome as RelinkOutcome.Relinked).chapterCount)

        val updated = sink.books.single()
        assertEquals(newUri, updated.sourceUri)
        assertEquals(bytes.size.toLong(), updated.fileSize)
        assertEquals("UTF-8", updated.encoding)
        assertEquals(SourceState.OK, updated.sourceState)
        assertEquals(hashOf("新的正文"), updated.contentHash)
        assertNotEquals("旧哈希", updated.contentHash)

        val rebuilt = sink.chapters.getValue("b1")
        assertEquals(3, rebuilt.size)
        assertEquals(listOf(0, 1, 2), rebuilt.map { it.index })
        assertEquals("第1章", rebuilt.first().title)

        assertTrue(rebuilt.all { it.bookId == "b1" })

        assertEquals(listOf("b1"), invalidator.invalidated)
    }

    @Test
    fun `格式跟着新文件走并如实标记已变化`() = runBlocking {
        val sink = FakeSink(listOf(book(format = BookFormat.EPUB)))
        val outcome = useCase(sink, FakeAccess(mapOf(newUri to "x".toByteArray())), FakeParsing(format = BookFormat.TXT))
            .relink("b1", newUri)

        val relinked = outcome as RelinkOutcome.Relinked
        assertTrue(relinked.formatChanged)

        assertEquals(BookFormat.TXT, sink.books.single().format)
    }

    @Test
    fun `同一本书重新选回同一个 URI 可以修复失效状态`() = runBlocking {

        val sink = FakeSink(listOf(book()))
        val outcome = useCase(sink, FakeAccess(mapOf(oldUri to "abc".toByteArray())), FakeParsing())
            .relink("b1", oldUri)

        assertTrue(outcome is RelinkOutcome.Relinked)
        assertEquals(SourceState.OK, sink.books.single().sourceState)
        assertEquals(1, sink.replaceCalls)
    }

    @Test
    fun `格式没变化时不标记`() = runBlocking {
        val sink = FakeSink(listOf(book(format = BookFormat.TXT)))
        val outcome = useCase(sink, FakeAccess(mapOf(newUri to "x".toByteArray())), FakeParsing(format = BookFormat.TXT))
            .relink("b1", newUri)
        assertEquals(false, (outcome as RelinkOutcome.Relinked).formatChanged)
    }

    @Test
    fun `新文件属于书架里另一本书时拒绝`() = runBlocking {
        val sink = FakeSink(
            listOf(
                book(id = "b1"),
                book(id = "b2", uri = newUri, hash = null).copy(title = "另一本"),
            ),
        )
        val parsing = FakeParsing()
        val invalidator = RecordingInvalidator()

        val outcome = useCase(sink, FakeAccess(mapOf(newUri to "x".toByteArray())), parsing, invalidator)
            .relink("b1", newUri)

        val failed = outcome as RelinkOutcome.Failed
        assertEquals("另一本", (failed.reason as RelinkOutcome.Failure.AlreadyInShelf).title)

        assertEquals(0, parsing.parseCount)
        assertEquals(0, sink.replaceCalls)
        assertTrue(invalidator.invalidated.isEmpty())
        assertEquals(oldUri, sink.books.first { it.id == "b1" }.sourceUri)
    }

    @Test
    fun `内容与另一本书完全相同时拒绝`() = runBlocking {
        val sink = FakeSink(
            listOf(
                book(id = "b1"),
                book(id = "b2", uri = "content://downloads/other/book.txt", hash = hashOf("同一份内容"))
                    .copy(title = "重复的那本"),
            ),
        )
        val outcome = useCase(sink, FakeAccess(mapOf(newUri to "同一份内容".toByteArray())), FakeParsing())
            .relink("b1", newUri)

        val failed = outcome as RelinkOutcome.Failed
        assertEquals("重复的那本", (failed.reason as RelinkOutcome.Failure.SameContent).title)
        assertEquals(0, sink.replaceCalls)
    }

    @Test
    fun `解析失败时一条都不改`() = runBlocking {
        val sink = FakeSink(listOf(book(hash = "旧哈希")))
        val invalidator = RecordingInvalidator()
        val outcome = useCase(
            sink,
            FakeAccess(mapOf(newUri to "x".toByteArray())),
            FakeParsing(failure = IllegalStateException("编码识别不了")),
            invalidator,
        ).relink("b1", newUri)

        assertEquals(RelinkOutcome.Failure.PARSE_ERROR, (outcome as RelinkOutcome.Failed).reason)
        assertEquals(0, sink.replaceCalls)
        assertEquals(oldUri, sink.books.single().sourceUri)
        assertEquals("旧哈希", sink.books.single().contentHash)

        assertTrue(invalidator.invalidated.isEmpty())
    }

    @Test
    fun `DRM 书单独报 DRM 而不是解析失败`() = runBlocking {
        val sink = FakeSink(listOf(book()))
        val outcome = useCase(
            sink,
            FakeAccess(mapOf(newUri to "x".toByteArray())),
            FakeParsing(failure = DrmProtectedException()),
        ).relink("b1", newUri)

        assertEquals(RelinkOutcome.Failure.DRM_PROTECTED, (outcome as RelinkOutcome.Failed).reason)
        assertEquals(0, sink.replaceCalls)
    }

    @Test
    fun `解析不出章节时按空内容处理`() = runBlocking {
        val sink = FakeSink(listOf(book()))
        val outcome = useCase(sink, FakeAccess(mapOf(newUri to "x".toByteArray())), FakeParsing(chapterCount = 0))
            .relink("b1", newUri)

        assertEquals(RelinkOutcome.Failure.EMPTY_CONTENT, (outcome as RelinkOutcome.Failed).reason)
        assertEquals(0, sink.replaceCalls)
    }

    @Test
    fun `选中的文件打不开时不用算哈希也不用解析`() = runBlocking {
        val sink = FakeSink(listOf(book()))
        val parsing = FakeParsing()
        val access = FakeAccess(emptyMap())

        val outcome = useCase(sink, access, parsing).relink("b1", newUri)

        assertEquals(RelinkOutcome.Failure.SOURCE_UNAVAILABLE, (outcome as RelinkOutcome.Failed).reason)
        assertEquals(0, parsing.parseCount)
        assertEquals(0, access.openCount)
        assertEquals(0, sink.replaceCalls)
    }

    @Test
    fun `记录已被删掉时如实报告`() = runBlocking {
        val sink = FakeSink(emptyList())
        val outcome = useCase(sink, FakeAccess(mapOf(newUri to "x".toByteArray())), FakeParsing())
            .relink("b1", newUri)

        assertEquals(RelinkOutcome.Failure.BOOK_GONE, (outcome as RelinkOutcome.Failed).reason)
        assertEquals(0, sink.replaceCalls)
    }

    @Test
    fun `失败不会留下半改状态`() = runBlocking {

        val failureCases = listOf<Pair<FakeAccess, FakeParsing>>(
            FakeAccess(emptyMap()) to FakeParsing(),
            FakeAccess(mapOf(newUri to "x".toByteArray())) to FakeParsing(failure = IllegalStateException()),
            FakeAccess(mapOf(newUri to "x".toByteArray())) to FakeParsing(chapterCount = 0),
        )
        failureCases.forEach { (access, parsing) ->
            val sink = FakeSink(listOf(book()))
            val outcome = useCase(sink, access, parsing).relink("b1", newUri)
            assertTrue("这一组本应失败：$outcome", outcome is RelinkOutcome.Failed)
            assertEquals(0, sink.replaceCalls)
            assertNull(sink.chapters["b1"])
            assertNotNull(sink.books.single().sourceUri)
        }
    }
}
