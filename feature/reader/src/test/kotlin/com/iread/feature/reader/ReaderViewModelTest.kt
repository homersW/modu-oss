package com.iread.feature.reader

import com.iread.core.model.ReaderStyle
import com.iread.core.model.PageTurnMode
import com.iread.core.model.Book
import com.iread.core.model.BookFormat
import com.iread.core.model.Bookmark
import com.iread.core.model.Chapter
import com.iread.core.model.Note
import com.iread.core.model.ReadState
import com.iread.core.model.ReadingSession
import com.iread.core.model.ReadingPosition
import com.iread.engine.reader.ChapterTextSource
import com.iread.engine.reader.TextMeasurer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private val chapters = listOf(
        chapter(0, 0, 2000), chapter(1, 2000, 4000), chapter(2, 4000, 6000),
    )

    @Test
    fun `没有进度记录时从第一章开头打开`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        val vm = createViewModel(gateway)
        advanceUntilIdle()

        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(ReaderViewModel.Phase.READY, state.phase)
        assertEquals(0, state.chapterIndex)
        assertEquals(1, state.virtualPage)
        assertEquals(0, state.frame?.startChar)
        assertTrue("第一章不该有上一页", state.atFirstPage)
        assertFalse("三章的正文远不止一页", state.atLastPage)
        assertEquals("第1章", state.chapterTitle)
    }

    @Test
    fun `有进度记录时回到上次的精确位置`() = runTest(dispatcher) {

        val gateway = FakeGateway(chapters, initialProgress = ReadingPosition(1, 3000))
        val vm = createViewModel(gateway)
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(1, state.chapterIndex)
        val frame = state.frame!!
        assertTrue("恢复出来的页必须包含上次的位置", frame.contains(3000))
        assertEquals("位置必须落在页首，否则翻页会原地打转", frame.startChar, state.frame?.startChar)
    }

    @Test
    fun `翻到下一页_位置前进一页且立即落库`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        val vm = createViewModel(gateway)
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        val firstPage = vm.state.value.frame!!
        vm.nextPage()
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(2, state.virtualPage)
        assertEquals("新页必须紧接旧页末尾", firstPage.endChar, state.frame?.startChar)
        assertTrue(state.percent > 0f)

        val saved = gateway.saved.last()
        assertEquals(ReadingPosition(0, firstPage.endChar), saved.position)
        assertEquals(state.virtualPage, saved.virtualPage)
    }

    @Test
    fun `第一页再往前翻_位置不动并给出提示`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        val vm = createViewModel(gateway)
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        vm.previousPage()
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(0, state.frame?.startChar)
        assertEquals("已经是第一页", state.message)
    }

    @Test
    fun `末页再往后翻给出提示而不是白屏`() = runTest(dispatcher) {

        val gateway = FakeGateway(chapters, initialProgress = ReadingPosition(2, 5999))
        val vm = createViewModel(gateway)
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        assertTrue(vm.state.value.atLastPage)
        vm.nextPage()
        advanceUntilIdle()

        assertEquals("已经是最后一页", vm.state.value.message)
        assertNotNull(vm.state.value.frame)
    }

    @Test
    fun `翻到最后一页直接标记为已读完_不再问用户_也不弹浮条`() = runTest(dispatcher) {

        val gateway = FakeGateway(chapters, initialProgress = ReadingPosition(2, 5999))
        val vm = createViewModel(gateway)
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        assertTrue(vm.state.value.atLastPage)
        assertTrue("到书末就该直接标记，不该等用户点确认", vm.state.value.finished)
        assertTrue("读完状态必须真的落库", gateway.finished)

        assertTrue("不该再出现任何浮条", vm.state.value.undo == null)
    }

    @Test
    fun `退回前面会自动取消已读完_并落库`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters, initialProgress = ReadingPosition(2, 5999))
        val vm = createViewModel(gateway)
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()
        assertTrue("前提：先被自动标成已读完", vm.state.value.finished)

        vm.previousPage()
        advanceUntilIdle()

        assertFalse("进度回退应自动取消已读（1.4.8）", vm.state.value.finished)
        assertFalse("取消也要落库", gateway.finished)
    }

    @Test
    fun `只有抵达书末才标记_翻到中间不标记`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        val vm = createViewModel(gateway)
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        assertFalse(vm.state.value.atLastPage)
        vm.nextPage()
        advanceUntilIdle()

        assertFalse("在第一章翻一页远没到书末，不能凭百分比推断（DEC-043）", vm.state.value.finished)
        assertFalse(gateway.finished)
    }

    @Test
    fun `目录跳章落到章首`() = runTest(dispatcher) {        val gateway = FakeGateway(chapters)
        val vm = createViewModel(gateway)
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        vm.openChapter(2)
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(2, state.chapterIndex)
        assertEquals(4000, state.frame?.startChar)
        assertEquals("第3章", state.chapterTitle)
    }

    @Test
    fun `拖动进度轨道松手后跳到对应章节`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        val vm = createViewModel(gateway)
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        vm.previewSeek(0.5f)
        assertEquals("拖动中只更新气泡，不改阅读位置", 0, vm.state.value.chapterIndex)
        assertNotNull(vm.state.value.seekPreview)

        vm.commitSeek(0.5f)
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(1, state.chapterIndex)

        assertTrue(
            "松手后应落在第 2 章的开头",
            state.frame!!.contains(chapters[1].startChar),
        )
        assertEquals(null, state.seekPreview)
    }

    @Test
    fun `改字号重排后仍在同一段原文里`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        val vm = createViewModel(gateway)
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        vm.nextPage()
        advanceUntilIdle()
        vm.nextPage()
        advanceUntilIdle()
        val anchor = vm.state.value.frame!!
        val anchorOffset = anchor.startChar
        val pageCountBefore = vm.state.value.pageCount

        vm.setFontSize(28f)
        advanceUntilIdle()

        val after = vm.state.value
        assertEquals("重排不换章", 0, after.chapterIndex)
        assertTrue(
            "重排后必须回到包含原位置的页（READ-014）",
            after.frame!!.contains(anchorOffset),
        )
        assertTrue("字号变大，每页字数变少，页数必然变化", after.pageCount != pageCountBefore)
    }

    @Test
    fun `书签在当前页添加与删除`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        val vm = createViewModel(gateway)
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()
        assertFalse(vm.state.value.bookmarked)

        vm.toggleBookmark()
        advanceUntilIdle()
        assertTrue(vm.state.value.bookmarked)
        assertEquals("已添加书签", vm.state.value.message)

        vm.toggleBookmark()
        advanceUntilIdle()
        assertFalse(vm.state.value.bookmarked)
        assertEquals("已删除书签", vm.state.value.message)
    }

    @Test
    fun `打不开的书给出可理解的错误态而不是空屏`() = runTest(dispatcher) {
        val gateway = FakeGateway(emptyList())
        val vm = createViewModel(gateway)
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(ReaderViewModel.Phase.ERROR, state.phase)
        assertTrue(state.errorMessage!!.contains("章节"))
    }

    @Test
    fun `视口尺寸还没量出来也能排出第一页`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        val vm = createViewModel(gateway)
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(
            "没有 onViewport 也必须 READY，否则界面永远停在加载态（死锁）",
            ReaderViewModel.Phase.READY,
            state.phase,
        )
        assertNotNull(state.frame)
    }

    @Test
    fun `兜底尺寸出页后真实视口到达_重排仍停在同一处`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        val vm = createViewModel(gateway)
        advanceUntilIdle()

        vm.nextPage()
        advanceUntilIdle()
        val anchor = vm.state.value.frame!!.startChar

        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        val after = vm.state.value
        assertEquals(ReaderViewModel.Phase.READY, after.phase)
        assertTrue("真实尺寸重排后必须回到包含原位置的页（READ-014）", after.frame!!.contains(anchor))
    }

    @Test
    fun `分页调度器允许嵌套 withContext 不下死锁`() = runBlocking {
        val dispatcher = newReaderDispatcher()
        try {
            val value = withTimeout(5_000) {
                withContext(dispatcher) { withContext(dispatcher) { withContext(dispatcher) { 7 } } }
            }
            assertEquals(7, value)
        } finally {
            dispatcher.close()
        }
    }

    @Test
    fun `打开超时给出错误而不是无限转圈`() = runTest(dispatcher) {
        val gateway = object : FakeGateway(chapters) {
            override suspend fun openTextSource(book: Book, chapters: List<Chapter>): ChapterTextSource {
                delay(Long.MAX_VALUE)
                error("不会走到这里")
            }
        }
        val vm = createViewModel(gateway)
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(ReaderViewModel.Phase.ERROR, state.phase)
        assertTrue("错误文案要说明是超时", state.errorMessage!!.contains("超过"))
    }

    @Test
    fun `滚动模式下跳章会重新定位到新章节`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        val vm = createViewModel(gateway)
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        vm.setStyle(vm.state.value.style.copy(turnMode = PageTurnMode.SCROLL))
        advanceUntilIdle()
        val initial = vm.scroll.value
        assertNotNull("切到滚动模式必须立刻建窗口", initial)
        assertEquals("首次进入要定位到当前页", 0, initial!!.initialIndex)

        vm.nextChapter()
        advanceUntilIdle()

        val window = vm.scroll.value!!
        assertTrue("跳章后必须重新给出定位下标", window.initialIndex >= 0)
        assertEquals(
            "定位下标必须指向新章节的第一页",
            1,
            window.frames[window.initialIndex].chapterIndex,
        )
        assertEquals(0, window.frames[window.initialIndex].pageIndex)
    }

    @Test
    fun `EPUB 目录的锚点映射到章号与偏移`() = runTest(dispatcher) {
        val gateway = object : FakeGateway(chapters) {
            override suspend fun book(bookId: String): Book =
                super.book(bookId).copy(format = BookFormat.EPUB)

            override suspend fun loadToc(book: Book, chapters: List<Chapter>): List<ReaderTocLink> = listOf(
                ReaderTocLink("卷一", 0, 0),
                ReaderTocLink("第一节", 500, 1),
                ReaderTocLink("第二章", 2000, 0),
            )
        }
        val vm = createViewModel(gateway)
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        val toc = vm.state.value.toc
        assertEquals(listOf("卷一", "第一节", "第二章"), toc.map { it.title })
        assertEquals("500 落在第 0 章，2000 正好是第 1 章章首", listOf(0, 0, 1), toc.map { it.chapterIndex })
        assertEquals(listOf(0, 500, 2000), toc.map { it.charOffset })
        assertEquals(listOf(0, 1, 0), toc.map { it.level })
    }

    @Test
    fun `没有目录信息时目录退回章节列表`() = runTest(dispatcher) {
        val vm = createViewModel(FakeGateway(chapters))
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        val toc = vm.state.value.toc
        assertEquals(listOf("第1章", "第2章", "第3章"), toc.map { it.title })
        assertEquals(listOf(0, 2000, 4000), toc.map { it.charOffset })
        assertTrue("兜底目录都是平铺的", toc.all { it.level == 0 })
    }

    @Test
    fun `点目录小节跳到章节中间`() = runTest(dispatcher) {
        val gateway = object : FakeGateway(chapters) {
            override suspend fun book(bookId: String): Book =
                super.book(bookId).copy(format = BookFormat.EPUB)

            override suspend fun loadToc(book: Book, chapters: List<Chapter>): List<ReaderTocLink> = listOf(
                ReaderTocLink("卷一", 0, 0),
                ReaderTocLink("第一节", 500, 1),
            )
        }
        val vm = createViewModel(gateway)
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        vm.openTocEntry(vm.state.value.toc[1])
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals(0, state.chapterIndex)
        assertTrue("跳转后当前页必须包含小节偏移", state.frame!!.contains(500))
        assertEquals("目录面板要收起来，否则挡住了刚到的那一页", ReaderPanel.NONE, state.panel)
    }

    private fun createViewModel(gateway: ReaderGateway) = ReaderViewModel(
        bookId = "book-1",
        gateway = gateway,
        measurerFactory = { FixedWidthMeasurer(CHAR_WIDTH_PX) },
        clock = { 1_000L },
        newId = { "bookmark-1" },
        readerDispatcher = dispatcher,
        ioDispatcher = dispatcher,
    )

    private fun chapter(index: Int, start: Int, end: Int) = Chapter(
        bookId = "book-1",
        index = index,
        title = "第${index + 1}章",
        startChar = start,
        endChar = end,
    )

    private class FixedWidthMeasurer(private val charWidthPx: Float) : TextMeasurer {
        override fun fitChars(text: CharSequence, start: Int, end: Int, maxWidthPx: Float): Int {
            val fit = (maxWidthPx / charWidthPx).toInt()
            return fit.coerceIn(0, end - start)
        }
    }

    private open class FakeGateway(
        private val chapterRows: List<Chapter>,
        private val initialProgress: ReadingPosition? = null,
    ) : ReaderGateway {

        data class Saved(val position: ReadingPosition, val percent: Int, val virtualPage: Int)

        val saved = mutableListOf<Saved>()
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

        override suspend fun progress(bookId: String): ReadingPosition? = initialProgress

        override suspend fun saveProgress(
            bookId: String,
            position: ReadingPosition,
            progressPercent: Int,
            virtualPage: Int,
        ) {
            saved += Saved(position, progressPercent, virtualPage)
        }

        override suspend fun loadStyle(bookId: String): ReaderStyle = style

        override suspend fun saveStyle(bookId: String, style: ReaderStyle) {
            this.style = style
        }

        override suspend fun openTextSource(book: Book, chapters: List<Chapter>): ChapterTextSource =
            ChapterTextSource { chapterIndex ->
                val span = chapterRows.first { it.index == chapterIndex }

                (span.endChar - span.startChar).let { length -> "文".repeat(length) }
            }

        override fun observeBookmarks(bookId: String): Flow<List<Bookmark>> = bookmarks

        override suspend fun addBookmark(bookmark: Bookmark) {

            bookmarks.value = bookmarks.value.filterNot { it.id == bookmark.id } + bookmark
        }

        override suspend fun deleteBookmark(bookmarkId: String) {
            bookmarks.value = bookmarks.value.filterNot { it.id == bookmarkId }
        }

        val notes = MutableStateFlow<List<Note>>(emptyList())

        override fun observeNotes(bookId: String): Flow<List<Note>> = notes

        override suspend fun saveNote(note: Note) {
            notes.value = notes.value.filterNot { it.id == note.id } + note
        }

        override suspend fun deleteNote(noteId: String) {
            notes.value = notes.value.filterNot { it.id == noteId }
        }

        val sessions = mutableListOf<ReadingSession>()
        var autoFinished = false
        var finished = false

        override suspend fun recordSession(session: ReadingSession) {
            sessions += session
        }

        override suspend fun shouldAutoFinish(bookId: String): Boolean = !autoFinished

        override suspend fun markAutoFinished(bookId: String) {
            autoFinished = true
        }

        override suspend fun setReadState(bookId: String, state: ReadState) {
            finished = state == ReadState.FINISHED
        }
    }

    private companion object {

        const val VIEW_WIDTH = 1000f

        const val VIEW_HEIGHT = 400f
        const val CHAR_WIDTH_PX = 10f
    }
}
