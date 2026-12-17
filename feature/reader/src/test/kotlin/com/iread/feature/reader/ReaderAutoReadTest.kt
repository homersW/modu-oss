package com.iread.feature.reader

import com.iread.core.model.Book
import com.iread.core.model.BookFormat
import com.iread.core.model.Bookmark
import com.iread.core.model.Chapter
import com.iread.core.model.Note
import com.iread.core.model.ReadState
import com.iread.core.model.ReaderStyle
import com.iread.core.model.ReaderStyleCodec
import com.iread.core.model.ReadingPosition
import com.iread.core.model.ReadingSession
import com.iread.core.model.SessionClock
import com.iread.engine.reader.ChapterTextSource
import com.iread.engine.reader.TextMeasurer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderAutoReadTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private var now = 10_000L
    private val clock = SessionClock(wallNow = { now }, monotonicNow = { now })

    private val chapters = listOf(
        Chapter(bookId = "book-1", index = 0, title = "第1章", startChar = 0, endChar = 4000),
    )

    @Test
    fun `开启自动阅读后状态为运行中`() = runTest(dispatcher) {
        val vm = readyViewModel()

        assertFalse("重开一本书必须一定是停着的", vm.state.value.autoReadOn)

        vm.setAutoRead(true)
        runCurrent()
        assertTrue(vm.state.value.autoReadOn)

        stopAutoReadAtEnd(vm)
    }

    @Test
    fun `暂停不会丢掉刚调好的速度`() = runTest(dispatcher) {
        val vm = readyViewModel()

        vm.setStyle(vm.state.value.style.copy(autoReadLevel = 3))
        advanceUntilIdle()

        vm.setAutoRead(true)
        runCurrent()
        assertTrue(vm.state.value.autoReadOn)

        vm.setAutoRead(false)
        advanceUntilIdle()

        assertFalse(vm.state.value.autoReadOn)
        assertEquals(
            "暂停保留档位：下次开启应该还是「很快」，而不是回落到默认档",
            3,
            vm.state.value.style.autoReadLevel,
        )

        vm.setAutoRead(true)
        runCurrent()
        assertTrue("一键回到同一速度", vm.state.value.autoReadOn)
        assertEquals(3, vm.state.value.style.autoReadLevel)

        stopAutoReadAtEnd(vm)
    }

    @Test
    fun `点正文暂停后档位仍在`() = runTest(dispatcher) {
        val vm = readyViewModel()
        vm.setStyle(vm.state.value.style.copy(autoReadLevel = 3))
        advanceUntilIdle()
        vm.setAutoRead(true)
        runCurrent()

        now += 2_000L
        vm.noteUserInteraction()
        runCurrent()

        assertFalse(vm.state.value.autoReadOn)
        assertEquals("一碰就停，但速度要留着", 3, vm.state.value.style.autoReadLevel)
    }

    @Test
    fun `面板开着时调参数不会关掉开关`() = runTest(dispatcher) {
        val vm = readyViewModel()
        vm.setAutoRead(true)
        runCurrent()

        vm.togglePanel(ReaderPanel.STYLE)
        runCurrent()
        now += 5_000L

        vm.setStyle(vm.state.value.style.copy(autoReadLevel = 2))
        vm.noteUserInteraction()
        runCurrent()

        assertTrue(
            "在设置里每调一次速度就把自动阅读关一次，用户会以为开关坏了",
            vm.state.value.autoReadOn,
        )
        assertEquals(2, vm.state.value.style.autoReadLevel)

        stopAutoReadAtEnd(vm)
    }

    @Test
    fun `切换翻页模式后开关保持`() = runTest(dispatcher) {
        val vm = readyViewModel()
        vm.setAutoRead(true)
        runCurrent()

        vm.setStyle(vm.state.value.style.copy(turnMode = com.iread.core.model.PageTurnMode.SCROLL))
        advanceUntilIdle()

        assertTrue(
            "换模式只该换驱动方式（定时器 / 逐帧滚动），不是替用户关掉自动阅读",
            vm.state.value.autoReadOn,
        )
    }

    @Test
    fun `旧配置里的 0 档解到第一档`() {

        val legacy = ReaderStyleCodec.encode(ReaderStyle.Default).replace("ar=2", "ar=0")
        assertTrue("前提：确实拼出了旧值", legacy.contains("ar=0"))

        assertEquals(
            "旧配置不能解出 0 档，否则面板上一个选项都不选中",
            1,
            ReaderStyleCodec.decode(legacy).autoReadLevel,
        )
    }

    @Test
    fun `五档旧配置按比例收到三档`() {
        fun legacy(ar: Int): Int {
            val v8 = ReaderStyleCodec.encode(ReaderStyle.Default)
            val v7 = v8.replaceFirst("8;", "7;").replace(Regex("ar=\\d+"), "ar=$ar")
            assertTrue("前提：确实拼出了 v7 的 ar=$ar", v7.contains("ar=$ar") && v7.startsWith("7;"))
            return ReaderStyleCodec.decode(v7).autoReadLevel
        }

        assertEquals("很慢 → 慢", 1, legacy(1))
        assertEquals("偏慢 → 慢", 1, legacy(2))
        assertEquals("适中 → 适中", 2, legacy(3))
        assertEquals("偏快 → 快", 3, legacy(4))
        assertEquals("很快 → 快", 3, legacy(5))
    }

    @Test
    fun `新版本配置不参与五档迁移`() {
        val fresh = ReaderStyleCodec.encode(ReaderStyle.Default).replace(Regex("ar=\\d+"), "ar=1")

        assertEquals(
            "同一个 ar=1，在 v8 里就是「慢」，不该被再映射一次",
            1,
            ReaderStyleCodec.decode(fresh).autoReadLevel,
        )
    }

    @Test
    fun `旧配置里的越界档位夹到范围内`() {
        val broken = ReaderStyleCodec.encode(ReaderStyle.Default).replace("ar=2", "ar=99")

        assertEquals(
            ReaderStyle.AUTO_READ_LABELS.size,
            ReaderStyleCodec.decode(broken).autoReadLevel,
        )
    }

    private fun kotlinx.coroutines.test.TestScope.stopAutoReadAtEnd(vm: ReaderViewModel) {
        vm.closePanel()
        vm.setAutoRead(false)
        runCurrent()
    }

    private suspend fun kotlinx.coroutines.test.TestScope.readyViewModel(): ReaderViewModel {
        val vm = ReaderViewModel(
            bookId = "book-1",
            gateway = FakeGateway(chapters),
            measurerFactory = { FixedWidthMeasurer(CHAR_WIDTH_PX) },
            clock = { now },
            newId = { "note-1" },
            sessionClock = clock,
            readerDispatcher = dispatcher,
            ioDispatcher = dispatcher,
        )
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()
        return vm
    }

    private class FixedWidthMeasurer(private val charWidthPx: Float) : TextMeasurer {
        override fun fitChars(text: CharSequence, start: Int, end: Int, maxWidthPx: Float): Int {
            val fit = (maxWidthPx / charWidthPx).toInt()
            return fit.coerceIn(0, end - start)
        }
    }

    private class FakeGateway(private val chapterRows: List<Chapter>) : ReaderGateway {
        private val notes = MutableStateFlow<List<Note>>(emptyList())
        private val bookmarks = MutableStateFlow<List<Bookmark>>(emptyList())
        private var style = ReaderStyle.Default

        override suspend fun book(bookId: String): Book = Book(
            id = bookId,
            title = "测试之书",
            author = "",
            format = BookFormat.TXT,
            categoryId = "default",
            sourceUri = "content://test/book",
            fileSize = 6000,
        )

        override suspend fun chapters(bookId: String): List<Chapter> = chapterRows

        override suspend fun progress(bookId: String): ReadingPosition? = null

        override suspend fun saveProgress(
            bookId: String,
            position: ReadingPosition,
            progressPercent: Int,
            virtualPage: Int,
        ) = Unit

        override suspend fun loadStyle(bookId: String): ReaderStyle = style

        override suspend fun saveStyle(bookId: String, style: ReaderStyle) {
            this.style = style
        }

        override suspend fun openTextSource(book: Book, chapters: List<Chapter>): ChapterTextSource =
            ChapterTextSource { "文".repeat(4000) }

        override fun observeBookmarks(bookId: String): Flow<List<Bookmark>> = bookmarks

        override suspend fun addBookmark(bookmark: Bookmark) {
            bookmarks.value = bookmarks.value.filterNot { it.id == bookmark.id } + bookmark
        }

        override suspend fun deleteBookmark(bookmarkId: String) {
            bookmarks.value = bookmarks.value.filterNot { it.id == bookmarkId }
        }

        override fun observeNotes(bookId: String): Flow<List<Note>> = notes

        override suspend fun saveNote(note: Note) {
            notes.value = notes.value.filterNot { it.id == note.id } + note
        }

        override suspend fun deleteNote(noteId: String) {
            notes.value = notes.value.filterNot { it.id == noteId }
        }

        override suspend fun recordSession(session: ReadingSession) = Unit

        override suspend fun shouldAutoFinish(bookId: String): Boolean = false

        override suspend fun markAutoFinished(bookId: String) = Unit

        override suspend fun setReadState(bookId: String, state: ReadState) = Unit
    }

    private companion object {
        const val VIEW_WIDTH = 1000f
        const val VIEW_HEIGHT = 400f
        const val CHAR_WIDTH_PX = 10f
    }
}
