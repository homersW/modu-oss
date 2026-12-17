package com.iread.app.reading

import com.iread.core.model.ReadingPosition
import com.iread.core.storage.LocalFileSourceAccess
import com.iread.engine.reader.ChapterPaginator
import com.iread.engine.reader.ChapterSpan
import com.iread.engine.reader.PageLayout
import com.iread.engine.reader.ReaderSession
import com.iread.engine.reader.TextMeasurer
import com.iread.parser.txt.FileTxtInput
import com.iread.parser.txt.StreamingTxtParser
import com.iread.parser.txt.TxtDocument
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import java.io.File

class TxtReadingSessionTest {

    @Test
    fun `真实语料_分页拼接后与整章文本一致`() = runBlocking {
        val fixture = fixture()
        val chapterText = fixture.source.textOf(0)
        val pages = fixture.session.pagesOf(0)

        assertTrue("首章应该有内容", chapterText.isNotEmpty())
        assertTrue("首章应该被分成多页", pages.pageCount > 1)
        assertEquals(fixture.spans[0].startChar, pages.chapterStart)
        assertEquals(fixture.spans[0].endChar, pages.pages.last().endChar)

        val base = pages.chapterStart
        val joined = buildString {
            pages.pages.forEach { append(chapterText.substring(it.startChar - base, it.endChar - base)) }
        }
        assertEquals(chapterText, joined)
    }

    @Test
    fun `真实语料_落库编码优先于重新检测`() = runBlocking {
        val file = corpus()
        val access = LocalFileSourceAccess()
        val uri = file.toURI().toString()
        val parser = StreamingTxtParser()
        val document = parser.parse(FileTxtInput(file), parser.detect(FileTxtInput(file)).encoding)
        val spans = document.chapters.map {
            ChapterSpan(it.index, it.title, it.startChar.toInt(), it.endChar.toInt(), it.isFallback)
        }

        val source = TxtChapterTextSource.open(
            access = access,
            uri = uri,
            displayName = file.name,
            sizeBytes = file.length(),
            chapters = spans,
            storedEncoding = document.encoding.name,
        )

        assertEquals(fixture().source.textOf(0), source.textOf(0))
    }

    @Test
    fun `真实语料_首章文本以章节标题开头`() = runBlocking {
        val fixture = fixture()
        val firstLine = fixture.source.textOf(0).lineSequence().first()

        assertEquals(fixture.spans[0].title, firstLine.trim())
    }

    @Test
    fun `真实语料_字号变大后位置不漂移`() = runBlocking {
        val fixture = fixture()
        val anchor = fixture.session.positionAtPage(0, 2)

        val before = fixture.session.describe(anchor)
        val after = fixture.session.repaginate(fixture.layout.copy(fontSizePx = 60f, lineHeightPx = 96f), anchor)

        assertEquals(before.charOffset, after.charOffset)
        assertEquals(before.chapterIndex, after.chapterIndex)
        assertTrue("字号变大后每页字数变少，页数应变多", after.chapterPageCount >= before.chapterPageCount)
    }

    @Test
    fun `真实语料_跨章翻页落在下一章章首`() = runBlocking {
        val fixture = fixture()
        val lastPage = fixture.session.pagesOf(0).pages.last().startChar

        val next = fixture.session.nextPage(ReadingPosition(chapterIndex = 0, charOffset = lastPage))

        assertNotNull(next)
        assertEquals(1, next!!.chapterIndex)
        assertEquals(fixture.spans[1].startChar, next.charOffset)
    }

    @Test
    fun `真实语料_全书百分比由位置正向计算`() = runBlocking {
        val fixture = fixture()
        val middle = fixture.spans[fixture.spans.size / 2]

        val percent = fixture.session.percentOf(middle.startChar)

        assertTrue("中段章节的进度应在 0.3..0.7 之间，实际 $percent", percent in 0.3f..0.7f)
        assertEquals(0, fixture.session.percentIntOf(0))
        assertEquals(100, fixture.session.percentIntOf(fixture.session.totalChars))
    }

    private class Fixture(
        val spans: List<ChapterSpan>,
        val source: TxtChapterTextSource,
        val session: ReaderSession,
        val layout: PageLayout,
    )

    private fun fixture(): Fixture {
        val file = corpus()
        val access = LocalFileSourceAccess()
        val uri = file.toURI().toString()
        val parser = StreamingTxtParser()

        val document: TxtDocument = runBlocking { parser.parse(FileTxtInput(file), parser.detect(FileTxtInput(file)).encoding) }
        val spans = document.chapters.map {
            ChapterSpan(
                index = it.index,
                title = it.title,
                startChar = it.startChar.toInt(),
                endChar = it.endChar.toInt(),
                isFallback = it.isFallback,
            )
        }
        val source = runBlocking {
            TxtChapterTextSource.open(
                access = access,
                uri = uri,
                displayName = file.name,
                sizeBytes = file.length(),
                chapters = spans,
                parser = parser,
            )
        }

        val layout = PageLayout(
            widthPx = 800f,
            heightPx = 1200f,
            fontSizePx = 48f,
            lineHeightPx = 76f,
        )
        val session = ReaderSession(
            chapters = spans,
            textSource = source,
            initialLayout = layout,
            paginator = ChapterPaginator(CharWidthMeasurer(48f)),
            cacheCapacity = 2,
        )
        return Fixture(spans, source, session, layout)
    }

    private fun corpus(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(5) {
            val candidate = dir?.let { File(it, "txt") }
            if (candidate != null && candidate.isDirectory) {
                val file = candidate.listFiles()?.firstOrNull { it.isFile && it.name.contains("家丁") }
                if (file != null) return file
            }
            dir = dir?.parentFile
        }
        Assume.assumeTrue("缺少真实语料 txt/家丁后续", false)
        error("不可达")
    }
}

private class CharWidthMeasurer(private val charWidthPx: Float) : TextMeasurer {
    override fun fitChars(text: CharSequence, start: Int, end: Int, maxWidthPx: Float): Int {
        val fit = (maxWidthPx / charWidthPx).toInt()
        return fit.coerceIn(0, end - start)
    }
}
