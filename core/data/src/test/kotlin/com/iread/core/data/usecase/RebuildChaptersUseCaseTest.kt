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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.InputStream

class RebuildChaptersUseCaseTest {

    private val book = Book(
        id = "b1",
        title = "三体",
        author = "",
        format = BookFormat.TXT,
        categoryId = "cat_default",
        groupId = null,
        sourceUri = "content://docs/1",
        sourceState = SourceState.OK,
        fileSize = 1024,
        contentHash = "h1",
        encoding = "UTF8",
        coverPath = null,
        createdAt = 1L,
        updatedAt = 2L,
        progressPercent = 40,
        readState = com.iread.core.model.ReadState.UNREAD,
        pinned = false,
    )

    private class FakeSink(var book: Book?) : RebuildSink {
        var applied: Triple<List<Chapter>, String?, Int>? = null
        override suspend fun find(bookId: String): Book? = book
        override suspend fun applyRebuild(
            bookId: String,
            chapters: List<Chapter>,
            encoding: String?,
            progressPercent: Int,
        ) {
            applied = Triple(chapters, encoding, progressPercent)
        }
    }

    private class FakeAccess(private val state: AccessState) : SourceAccess {
        override suspend fun checkAccess(uri: String): AccessState = state
        override suspend fun openStream(uri: String): InputStream? = null
        override suspend fun stat(uri: String): SourceStat? = null
    }

    private class FakeParsing(
        private val result: ParsedBook?,
        private val failure: Exception? = null,
        val seenEncoding: MutableList<String?> = mutableListOf(),
    ) : BookParsingPort {
        override suspend fun parse(
            uri: String,
            displayName: String,
            access: SourceAccess,
            encodingOverride: String?,
            onProgress: (Float) -> Unit,
        ): ParsedBook {
            seenEncoding += encodingOverride
            failure?.let { throw it }
            return result ?: throw IllegalStateException("测试没有给结果")
        }
    }

    private fun parsed(encodingHint: String? = "GB18030") = ParsedBook(
        format = BookFormat.TXT,
        chapters = listOf(
            ParsedChapter(index = 0, title = "第一章", startChar = 0, endChar = 100, isFallback = false),
            ParsedChapter(index = 1, title = "第二章", startChar = 100, endChar = 200, isFallback = false),
        ),
        encodingHint = encodingHint,
    )

    @Test
    fun `指定编码会被传给解析器，并写回记忆`() = runBlocking {
        val sink = FakeSink(book)
        val parsing = FakeParsing(parsed(encodingHint = "GB18030"))

        val outcome = RebuildChaptersUseCase(sink, parsing, FakeAccess(AccessState.GRANTED))
            .rebuild("b1", encodingOverride = "GB18030")

        assertEquals(listOf("GB18030"), parsing.seenEncoding)
        assertTrue(outcome is RebuildOutcome.Rebuilt)
        assertEquals("GB18030", sink.applied?.second)
        assertEquals(2, sink.applied?.first?.size)

        assertEquals(40, sink.applied?.third)
    }

    @Test
    fun `解析失败时一个字节都不写`() = runBlocking {
        val sink = FakeSink(book)
        val parsing = FakeParsing(result = null, failure = IllegalStateException("坏文件"))

        val outcome = RebuildChaptersUseCase(sink, parsing, FakeAccess(AccessState.GRANTED))
            .rebuild("b1", encodingOverride = "UTF8")

        assertTrue(outcome is RebuildOutcome.Failed)
        assertEquals(
            RebuildOutcome.Failure.PARSE_ERROR,
            (outcome as RebuildOutcome.Failed).reason,
        )

        assertNull(sink.applied)
    }

    @Test
    fun `源文件读不到时不去解析`() = runBlocking {
        val sink = FakeSink(book)
        val parsing = FakeParsing(parsed())

        val outcome = RebuildChaptersUseCase(sink, parsing, FakeAccess(AccessState.MISSING))
            .rebuild("b1")

        assertEquals(
            RebuildOutcome.Failure.SOURCE_UNAVAILABLE,
            (outcome as RebuildOutcome.Failed).reason,
        )
        assertTrue("不该白读一遍整本书", parsing.seenEncoding.isEmpty())
        assertNull(sink.applied)
    }

    @Test
    fun `书已经不在书架里时立刻返回`() = runBlocking {
        val sink = FakeSink(book = null)
        val outcome = RebuildChaptersUseCase(sink, FakeParsing(parsed()), FakeAccess(AccessState.GRANTED))
            .rebuild("b1")

        assertEquals(RebuildOutcome.Failure.BOOK_GONE, (outcome as RebuildOutcome.Failed).reason)
        assertNull(sink.applied)
    }

    @Test
    fun `解析出 0 章时不覆盖原有章节`() = runBlocking {
        val sink = FakeSink(book)
        val empty = ParsedBook(format = BookFormat.TXT, chapters = emptyList(), encodingHint = "UTF8")

        val outcome = RebuildChaptersUseCase(sink, FakeParsing(empty), FakeAccess(AccessState.GRANTED))
            .rebuild("b1")

        assertEquals(
            RebuildOutcome.Failure.EMPTY_CONTENT,
            (outcome as RebuildOutcome.Failed).reason,
        )

        assertNull(sink.applied)
    }

    @Test
    fun `DRM 与解析失败要分开报`() = runBlocking {
        val sink = FakeSink(book)
        val parsing = FakeParsing(result = null, failure = DrmProtectedException())

        val outcome = RebuildChaptersUseCase(sink, parsing, FakeAccess(AccessState.GRANTED)).rebuild("b1")

        assertEquals(
            RebuildOutcome.Failure.DRM_PROTECTED,
            (outcome as RebuildOutcome.Failed).reason,
        )
        assertNull(sink.applied)
    }
}
