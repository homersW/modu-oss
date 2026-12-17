package com.iread.feature.reader

import com.iread.core.model.ReaderStyle
import com.iread.core.model.Book
import com.iread.core.model.BookFormat
import com.iread.core.model.Bookmark
import com.iread.core.model.Chapter
import com.iread.core.model.Note
import com.iread.core.model.ReadState
import com.iread.core.model.ReadingSession
import com.iread.core.model.LocateState
import com.iread.core.model.ReadingPosition
import com.iread.engine.reader.ChapterTextSource
import com.iread.engine.reader.TextMeasurer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderSelectionTest {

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
    fun `长按选区取出原文_区间是章内相对`() = runTest(dispatcher) {
        val vm = readyViewModel()
        vm.selectRange(0, 10, 25)
        advanceUntilIdle()

        val state = vm.state.value
        val selection = state.selection
        assertNotNull("选区必须落到状态里", selection)
        assertEquals(0, selection!!.chapterIndex)
        assertEquals(10, selection.start)
        assertEquals(25, selection.end)
        assertEquals("浮栏四个动作都读这份原文", "文".repeat(15), state.selectionText)
    }

    @Test
    fun `空选区不进入选中态`() = runTest(dispatcher) {
        val vm = readyViewModel()
        vm.selectRange(0, 30, 30)
        advanceUntilIdle()

        assertNull("起止相同等于没选", vm.state.value.selection)
        assertEquals("", vm.state.value.selectionText)
    }

    @Test
    fun `从选区新建笔记_锚点换算成全书绝对偏移`() = runTest(dispatcher) {
        val vm = readyViewModel()

        vm.selectRange(1, 5, 15)
        advanceUntilIdle()
        vm.beginNoteFromSelection()
        advanceUntilIdle()

        val draft = vm.state.value.noteDraft
        assertNotNull("应该开出草稿", draft)
        assertEquals(
            "落库偏移必须是全书绝对（章起点 + 章内偏移），写成 5 会让笔记挂到第 1 章",
            2005,
            draft!!.charOffset,
        )
        assertEquals(1, draft.chapterIndex)
        assertEquals("文".repeat(10), draft.quote)
        assertNull("开笔记后选区要收起，否则浮栏压在编辑器下面", vm.state.value.selection)
    }

    @Test
    fun `摘录不截断_长度就是正文虚线的长度`() = runTest(dispatcher) {
        val vm = readyViewModel()
        vm.selectRange(0, 0, 120)
        advanceUntilIdle()
        vm.beginNoteFromSelection()
        advanceUntilIdle()

        assertEquals(120, vm.state.value.noteDraft!!.quote.length)
    }

    @Test
    fun `保存笔记落库为已定位状态`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        val vm = readyViewModel(gateway)
        vm.selectRange(1, 5, 15)
        advanceUntilIdle()
        vm.beginNoteFromSelection()
        vm.updateNoteDraft("  这句写得真好  ")
        vm.saveNoteDraft()
        advanceUntilIdle()

        val note = gateway.notes.value.single()
        assertEquals(ReadingPosition(1, 2005), note.position)
        assertEquals("内容要去掉首尾空白", "这句写得真好", note.content)
        assertEquals("从选区建的笔记，摘录必然与原文一致", LocateState.RESOLVED, note.locateState)
        assertNull("保存后编辑器要关掉", vm.state.value.noteDraft)
        assertEquals("已保存笔记", vm.state.value.message)
    }

    @Test
    fun `空内容不落库`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        val vm = readyViewModel(gateway)
        vm.selectRange(0, 0, 10)
        advanceUntilIdle()
        vm.beginNoteFromSelection()
        vm.updateNoteDraft("   ")
        vm.saveNoteDraft()
        advanceUntilIdle()

        assertTrue("只有锚点没有内容的记录没有意义", gateway.notes.value.isEmpty())
        assertNotNull("草稿不该被悄悄丢掉，用户还停在编辑器上", vm.state.value.noteDraft)
    }

    @Test
    fun `删除笔记后可以撤销`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        val vm = readyViewModel(gateway)
        vm.selectRange(0, 0, 10)
        advanceUntilIdle()
        vm.beginNoteFromSelection()
        vm.updateNoteDraft("要记住")
        vm.saveNoteDraft()
        advanceUntilIdle()

        val noteId = gateway.notes.value.single().id
        vm.deleteNote(noteId)
        advanceUntilIdle()
        assertTrue("删除要真的落库", gateway.notes.value.isEmpty())
        assertNotNull("误删读书笔记不可逆，必须给撤销", vm.state.value.undo)

        vm.undoDelete()
        advanceUntilIdle()
        assertEquals("撤销要把原笔记原样写回", noteId, gateway.notes.value.single().id)
        assertNull(vm.state.value.undo)
    }

    @Test
    fun `拖手柄反向拖动自动归一化`() = runTest(dispatcher) {
        val vm = readyViewModel()
        vm.selectRange(0, 10, 30)
        advanceUntilIdle()

        vm.dragSelection(SelectionHandle.END, 4)
        advanceUntilIdle()

        val selection = vm.state.value.selection!!
        assertEquals(4, selection.start)
        assertEquals(10, selection.end)
    }

    @Test
    fun `切页签不改阅读位置`() = runTest(dispatcher) {
        val vm = readyViewModel()
        val before = vm.state.value.frame!!.startChar

        vm.openSidePanel(SidePanelPage.TOC)
        advanceUntilIdle()
        assertEquals(ReaderPanel.SIDE, vm.state.value.panel)
        assertEquals(SidePanelPage.TOC, vm.state.value.sidePage)

        vm.selectSidePage(SidePanelPage.NOTE)
        advanceUntilIdle()
        assertEquals(SidePanelPage.NOTE, vm.state.value.sidePage)
        assertEquals("翻一下笔记页回来位置不能跑", before, vm.state.value.frame?.startChar)
    }

    @Test
    fun `横滑切页签后下次打开停在那一页`() = runTest(dispatcher) {
        val vm = readyViewModel()
        vm.selectSidePage(SidePanelPage.BOOKMARK)
        vm.closePanel()
        advanceUntilIdle()
        assertEquals(ReaderPanel.NONE, vm.state.value.panel)

        vm.openSidePanel()
        advanceUntilIdle()
        assertEquals(SidePanelPage.BOOKMARK, vm.state.value.sidePage)
    }

    @Test
    fun `点书签跳转会关掉面板并落在目标章`() = runTest(dispatcher) {
        val vm = readyViewModel()
        vm.openSidePanel(SidePanelPage.BOOKMARK)
        advanceUntilIdle()

        vm.gotoPosition(ReadingPosition(2, 4100))
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals("跳转后必须收面板，否则用户看不到落点", ReaderPanel.NONE, state.panel)
        assertEquals(2, state.chapterIndex)
        assertTrue("落点必须包含目标偏移", state.frame!!.contains(4100))
    }

    private fun pendingNote() = Note(
        id = "note-1",
        bookId = "book-1",
        position = ReadingPosition(0, 5),
        quote = "这是待校正的摘录",
        content = "我当时的想法",
        locateState = LocateState.UNRESOLVED,
        createdAt = 900L,
    )

    @Test
    fun `进入重新定位模式会清掉残留选区并收起工具栏`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        gateway.notes.value = listOf(pendingNote())
        val vm = readyViewModel(gateway)
        vm.selectRange(0, 10, 25)
        vm.showBars()
        advanceUntilIdle()

        vm.beginNoteRelocation("note-1")
        advanceUntilIdle()

        val state = vm.state.value
        assertEquals("note-1", state.relocatingNoteId)
        assertNull(
            "旧选区必须清掉：留着它，「校正到此」会立刻把笔记钉到用户随手选的位置，还回报成功",
            state.selection,
        )
        assertEquals("", state.selectionText)
        assertFalse("接下来是长按选字，工具栏必须让位", state.barsVisible)
    }

    @Test
    fun `重新定位不存在的笔记不会进入模式`() = runTest(dispatcher) {
        val vm = readyViewModel()
        vm.beginNoteRelocation("没有这条")
        advanceUntilIdle()

        assertNull("点不到的东西别把界面切进一个退不出来的模式", vm.state.value.relocatingNoteId)
    }

    @Test
    fun `取消重新定位只退出模式_笔记一个字段都不动`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        gateway.notes.value = listOf(pendingNote())
        val vm = readyViewModel(gateway)
        vm.beginNoteRelocation("note-1")
        advanceUntilIdle()

        vm.cancelNoteRelocation()
        advanceUntilIdle()

        assertNull(vm.state.value.relocatingNoteId)
        val note = gateway.notes.value.single()
        assertEquals("取消不是「还原」，它什么都不该改", LocateState.UNRESOLVED, note.locateState)
        assertEquals(ReadingPosition(0, 5), note.position)
        assertEquals("这是待校正的摘录", note.quote)
    }

    @Test
    fun `校正到此把笔记挪到新选区并换掉摘录`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        gateway.notes.value = listOf(pendingNote())
        val vm = readyViewModel(gateway)
        vm.beginNoteRelocation("note-1")
        advanceUntilIdle()

        vm.selectRange(1, 100, 120)
        advanceUntilIdle()
        vm.applyNoteRelocation()
        advanceUntilIdle()

        val note = gateway.notes.value.single()
        assertEquals("偏移必须换算成全书绝对", ReadingPosition(1, 2100), note.position)
        assertEquals("摘录要跟着新选区走，否则虚线长度与摘录永久对不上", 20, note.quote.length)
        assertEquals("用户写下的内容一个字都不能动", "我当时的想法", note.content)
        assertEquals("手动校正完就是已定位，下划线该回来了", LocateState.RESOLVED, note.locateState)

        val state = vm.state.value
        assertNull("校正完要退出模式，否则下一次选字还会被当成校正", state.relocatingNoteId)
        assertNull(state.selection)
        assertEquals("已把这条笔记移到新的位置", state.message)
    }

    @Test
    fun `校正模式下没选字就点校正_只提示且留在模式里`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        gateway.notes.value = listOf(pendingNote())
        val vm = readyViewModel(gateway)
        vm.beginNoteRelocation("note-1")
        advanceUntilIdle()

        vm.applyNoteRelocation()
        advanceUntilIdle()

        assertEquals("先在正文里选中一段原文", vm.state.value.message)
        assertEquals("Note 不能被悄悄改掉", ReadingPosition(0, 5), gateway.notes.value.single().position)
        assertEquals("留在模式里，用户可以接着选", "note-1", vm.state.value.relocatingNoteId)
    }

    @Test
    fun `本章找不到的笔记会去别的章节找回`() = runTest(dispatcher) {
        val unique = "这段摘录在别处没有"
        val filler = "文".repeat(2000)
        val gateway = FakeGateway(chapters) { index ->
            if (index == 1) filler.substring(0, 1000) + unique + filler.substring(1000) else filler
        }
        gateway.notes.value = listOf(
            pendingNote().copy(quote = unique, locateState = LocateState.RESOLVED),
        )
        val vm = readyViewModel(gateway)
        advanceUntilIdle()

        val note = gateway.notes.value.single()
        assertEquals("笔记记在第 0 章，原文却在第 1 章", 1, note.position.chapterIndex)
        assertEquals("落到第 1 章里命中的那一处", 3000, note.position.charOffset)
        assertEquals("找回来了就是已定位", LocateState.RESOLVED, note.locateState)
        assertTrue(
            "必须告诉用户笔记被挪过，否则他会以为原来看的那段话自己跑了",
            vm.state.value.message?.contains("校正") == true,
        )
    }

    private fun brokenBookmark(offset: Int = 0) = Bookmark(
        id = "bookmark-1",
        bookId = "book-1",
        position = ReadingPosition(0, offset),
        chapterTitle = "第1章",
        createdAt = 800L,
        quote = "这段书签摘录在正文里没有",
        locateState = LocateState.RESOLVED,
    )

    @Test
    fun `新建书签会记下页首原文作为锚点`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        val vm = readyViewModel(gateway)
        vm.toggleBookmark()
        advanceUntilIdle()

        val mark = gateway.bookmarks.value.single()
        assertEquals(
            "书签必须自带一段原文，否则正文一变就永远找不回来",
            "文".repeat(Bookmark.QUOTE_CHARS),
            mark.quote,
        )
        assertEquals("锚点位置就是页首", vm.state.value.frame!!.startChar, mark.position.charOffset)
        assertEquals(LocateState.RESOLVED, mark.locateState)
    }

    @Test
    fun `书签摘录比正文长时截到正文长度`() = runTest(dispatcher) {

        val shortChapters = listOf(chapter(0, 0, 10))
        val gateway = FakeGateway(shortChapters)
        val vm = readyViewModel(gateway)
        vm.toggleBookmark()
        advanceUntilIdle()

        assertEquals("文".repeat(10), gateway.bookmarks.value.single().quote)
    }

    @Test
    fun `正文没变时书签保持已定位`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)

        gateway.bookmarks.value = listOf(
            brokenBookmark().copy(quote = "文".repeat(Bookmark.QUOTE_CHARS)),
        )
        val vm = readyViewModel(gateway)
        advanceUntilIdle()

        assertEquals(LocateState.RESOLVED, gateway.bookmarks.value.single().locateState)
        assertNull("没问题就不要弹提示", vm.state.value.message)
    }

    @Test
    fun `正文变化后书签标为待校正_并保留旧偏移`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        gateway.bookmarks.value = listOf(brokenBookmark(offset = 500))
        val vm = readyViewModel(gateway)
        advanceUntilIdle()

        val mark = gateway.bookmarks.value.single()
        assertEquals("跳不到原来那句就得说出来", LocateState.UNRESOLVED, mark.locateState)
        assertEquals("位置照旧留着，用户手动校正时还有个参照", 500, mark.position.charOffset)
        assertTrue(
            "提示要让用户知道去哪儿修",
            vm.state.value.message?.contains("书签") == true,
        )
    }

    @Test
    fun `书签在章内移位时自动跟上`() = runTest(dispatcher) {

        val unique = "这段书签摘录在别处没有"
        val body = "文".repeat(1000) + unique + "文".repeat(1000)
        val gateway = FakeGateway(chapters) { body }
        gateway.bookmarks.value = listOf(
            brokenBookmark(offset = 0).copy(quote = unique),
        )
        val vm = readyViewModel(gateway)
        advanceUntilIdle()

        val mark = gateway.bookmarks.value.single()
        assertEquals(1000, mark.position.charOffset)
        assertEquals(LocateState.RESOLVED, mark.locateState)
        assertTrue(vm.state.value.message?.contains("书签") == true)
    }

    @Test
    fun `没有摘录的老书签不判死刑`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        gateway.bookmarks.value = listOf(brokenBookmark(offset = 500).copy(quote = ""))
        val vm = readyViewModel(gateway)
        advanceUntilIdle()

        assertEquals(LocateState.RESOLVED, gateway.bookmarks.value.single().locateState)
        assertNull(vm.state.value.message)
    }

    @Test
    fun `校正到当前页会把书签挪过来并重取摘录`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        gateway.bookmarks.value = listOf(brokenBookmark(offset = 500))
        val vm = readyViewModel(gateway)
        advanceUntilIdle()

        vm.nextPage()
        advanceUntilIdle()
        val frame = vm.state.value.frame!!

        vm.relocateBookmarkToCurrentPage("bookmark-1")
        advanceUntilIdle()

        val mark = gateway.bookmarks.value.single()
        assertEquals(frame.startChar, mark.position.charOffset)
        assertEquals("已把书签移到当前页", vm.state.value.message)
        assertEquals("手动校正完就是已定位", LocateState.RESOLVED, mark.locateState)
        assertEquals("摘录要按新位置重取，不能留着旧的", "文".repeat(Bookmark.QUOTE_CHARS), mark.quote)
    }

    @Test
    fun `校正不存在的书签不会崩`() = runTest(dispatcher) {
        val gateway = FakeGateway(chapters)
        val vm = readyViewModel(gateway)
        vm.relocateBookmarkToCurrentPage("没有这个书签")
        advanceUntilIdle()

        assertTrue(gateway.bookmarks.value.isEmpty())
    }

    @Test
    fun `长按选中整句且带上句末标点`() {
        val text = "第一句。第二句在这里。第三句！"
        val range = sentenceRangeAt(text, 6)

        assertEquals("第二句在这里。", text.substring(range.first, range.last + 1))
    }

    @Test
    fun `长按落在换行上时按段落切`() {
        val text = "上一段\n下一段"
        val range = sentenceRangeAt(text, 4)

        assertEquals("下一段", text.substring(range.first, range.last + 1))
    }

    @Test
    fun `超长段落只取光标周围_不整屏变蓝`() {
        val text = "字".repeat(400)
        val range = sentenceRangeAt(text, 200)

        assertTrue("长度必须有上限", range.last - range.first + 1 <= 80)
        assertTrue("光标必须落在区间内", 200 in range.first..range.last)
    }

    @Test
    fun `空正文不崩`() {
        val range = sentenceRangeAt("", 0)
        assertTrue(range.isEmpty())
    }

    private suspend fun kotlinx.coroutines.test.TestScope.readyViewModel(
        gateway: FakeGateway = FakeGateway(chapters),
    ): ReaderViewModel {
        val vm = ReaderViewModel(
            bookId = "book-1",
            gateway = gateway,
            measurerFactory = { FixedWidthMeasurer(CHAR_WIDTH_PX) },
            clock = { 1_000L },
            newId = { "note-1" },
            readerDispatcher = dispatcher,
            ioDispatcher = dispatcher,
        )

        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()
        return vm
    }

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

        private val textOf: (Int) -> String = { index ->
            val span = chapterRows.first { it.index == index }
            "文".repeat(span.endChar - span.startChar)
        },
    ) : ReaderGateway {

        val notes = MutableStateFlow<List<Note>>(emptyList())
        val bookmarks = MutableStateFlow<List<Bookmark>>(emptyList())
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
            ChapterTextSource { chapterIndex -> textOf(chapterIndex) }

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
