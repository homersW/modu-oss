package com.iread.app.import

import com.iread.core.data.usecase.BookParsingPort
import com.iread.core.data.usecase.ParsedBook
import com.iread.core.data.usecase.ParsedChapter
import com.iread.core.model.BookFormat
import com.iread.core.storage.AccessState
import com.iread.core.storage.SourceAccess
import com.iread.core.storage.SourceStat
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.InputStream

class BookParsingRouterTest {

    private class Recorder(private val format: BookFormat) : BookParsingPort {
        var calls = 0
            private set

        override suspend fun parse(
            uri: String,
            displayName: String,
            access: SourceAccess,
            encodingOverride: String?,
            onProgress: (Float) -> Unit,
        ): ParsedBook {
            calls++
            return ParsedBook(
                format = format,
                chapters = listOf(
                    ParsedChapter(index = 0, title = "第 1 章", startChar = 0, endChar = 10, isFallback = false),
                ),
                title = displayName,
                author = null,
                encodingHint = null,
                cover = null,
            )
        }
    }

    private class FakeAccess(private val bytes: ByteArray?) : SourceAccess {
        override suspend fun checkAccess(uri: String): AccessState =
            if (bytes == null) AccessState.MISSING else AccessState.GRANTED

        override suspend fun openStream(uri: String): InputStream? =
            bytes?.let { ByteArrayInputStream(it) }

        override suspend fun stat(uri: String): SourceStat? = null
    }

    private val zipHead = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0x14, 0x00, 0x00, 0x00)
    private val textHead = "第一章 起点\r\n正文……".toByteArray()

    private fun route(displayName: String, content: ByteArray?): BookFormat = runBlocking {
        val txt = Recorder(BookFormat.TXT)
        val epub = Recorder(BookFormat.EPUB)
        val router = BookParsingRouter(txt = txt, epub = epub)
        val parsed = router.parse(
            uri = "content://test/$displayName",
            displayName = displayName,
            access = FakeAccess(content),
            encodingOverride = null,
            onProgress = {},
        )

        assertEquals("txt/epub 同时被调用", 1, txt.calls + epub.calls)
        parsed.format
    }

    @Test
    fun `epub 扩展名走 EPUB 解析器`() {
        assertEquals(BookFormat.EPUB, route("三体.epub", zipHead))
    }

    @Test
    fun `txt 扩展名走 TXT 解析器`() {
        assertEquals(BookFormat.TXT, route("平凡的世界.txt", textHead))
    }

    @Test
    fun `扩展名大小写不敏感`() {
        assertEquals(BookFormat.EPUB, route("三体.EPUB", zipHead))
    }

    @Test
    fun `没有扩展名但内容是 ZIP 时按 EPUB 处理`() {

        assertEquals(BookFormat.EPUB, route("三体", zipHead))
    }

    @Test
    fun `没有扩展名且内容是纯文本时按 TXT 处理`() {
        assertEquals(BookFormat.TXT, route("三体", textHead))
    }

    @Test
    fun `扩展名写成 zip 但内容是 ZIP 时按 EPUB 处理`() {

        assertEquals(BookFormat.EPUB, route("三体.zip", zipHead))
    }

    @Test
    fun `明确的 txt 扩展名不会被 ZIP 魔数改判`() {

        assertEquals(BookFormat.TXT, route("伪装.txt", zipHead))
    }

    @Test
    fun `读不到流时退回 TXT 而不是崩在嗅探里`() {

        assertEquals(BookFormat.TXT, route("读不到", null))
    }

    @Test
    fun `内容不足 4 字节时按 TXT 处理`() {
        assertEquals(BookFormat.TXT, route("半个字节", byteArrayOf(0x50, 0x4B)))
    }
}
