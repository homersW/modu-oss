package com.iread.feature.reader

import com.iread.core.model.ReaderStyle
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
import com.iread.engine.reader.TextSearchHit
import com.iread.engine.reader.TextSearchResult
import com.iread.engine.reader.TextSearchSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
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
class ReaderSearchTest {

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

    private val hit = TextSearchHit(
        chapterIndex = 1,
        charOffset = 2500,
        length = 3,
        snippet = "前后的字目标词后面的字",
        snippetHitStart = 4,
        snippetHitEnd = 7,
    )

    @Test
    fun `搜索能拿到命中列表`() = runTest(dispatcher) {
        val vm = createViewModel(SearchableGateway(chapters, listOf(hit)))
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        vm.setSearchQuery("目标词")
        vm.submitSearch()
        advanceUntilIdle()

        val search = vm.state.value.search
        assertFalse("搜索结束后不能再显示进行中", search.running)
        assertTrue(search.completed)
        assertEquals(1, search.hits.size)
        assertEquals(2500, search.hits.single().charOffset)
    }

    @Test
    fun `跳到命中后落在同一页且高亮区间是章内相对`() = runTest(dispatcher) {
        val vm = createViewModel(SearchableGateway(chapters, listOf(hit)))
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        vm.openSearchHit(hit)

        runCurrent()

        val state = vm.state.value
        assertEquals("必须跳到命中所在章节", 1, state.chapterIndex)
        assertTrue("落点页必须真的包含命中位置，否则高亮会画在看不见的地方", state.frame!!.contains(2500))

        val highlight = state.highlight
        assertNotNull("跳转后必须有临时高亮", highlight)
        assertEquals(1, highlight!!.chapterIndex)

        assertEquals(500, highlight.charStart)
        assertEquals(503, highlight.charEnd)
    }

    @Test
    fun `高亮约 3 秒后自动消失`() = runTest(dispatcher) {
        val vm = createViewModel(SearchableGateway(chapters, listOf(hit)))
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        vm.openSearchHit(hit)
        runCurrent()
        assertNotNull(vm.state.value.highlight)

        advanceTimeBy(3_100)
        runCurrent()

        assertNull("ANNO-008：临时提示约 3000ms 后必须消失，不能留在正文上", vm.state.value.highlight)
    }

    @Test
    fun `跳转后能返回搜索前的位置`() = runTest(dispatcher) {
        val vm = createViewModel(SearchableGateway(chapters, listOf(hit)))
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()
        val origin = vm.state.value.frame!!.startChar
        assertEquals(0, origin)

        vm.openSearchHit(hit)
        advanceUntilIdle()
        assertTrue(vm.state.value.search.hasOrigin)

        vm.returnToSearchOrigin()
        advanceUntilIdle()

        assertEquals(0, vm.state.value.chapterIndex)
        assertEquals(origin, vm.state.value.frame!!.startChar)
        assertFalse("回到原位后不该再提示「返回原位置」", vm.state.value.search.hasOrigin)
    }

    @Test
    fun `空关键词不启动搜索`() = runTest(dispatcher) {
        val vm = createViewModel(SearchableGateway(chapters, listOf(hit)))
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        vm.setSearchQuery("   ")
        vm.submitSearch()
        advanceUntilIdle()

        val search = vm.state.value.search
        assertTrue(search.hits.isEmpty())
        assertFalse("空白关键词不该被当成「搜过了但没结果」", search.completed)
        assertFalse(search.running)
    }

    @Test
    fun `正文来源不支持搜索时明确标记而不是显示没找到`() = runTest(dispatcher) {

        val vm = createViewModel(FakeGateway(chapters, searchable = false))
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        vm.setSearchQuery("目标词")
        vm.submitSearch()
        advanceUntilIdle()

        val search = vm.state.value.search
        assertTrue("必须让界面能说「这本书暂不支持搜索」", search.unsupported)
        assertTrue("不能把它当成「找到了 0 条」", search.hits.isEmpty())
    }

    @Test
    fun `离开搜索面板会停下扫描`() = runTest(dispatcher) {
        val vm = createViewModel(SearchableGateway(chapters, listOf(hit)))
        advanceUntilIdle()
        vm.onViewport(VIEW_WIDTH, VIEW_HEIGHT, 1f, 1f)
        advanceUntilIdle()

        vm.setSearchQuery("目标词")
        vm.submitSearch()

        vm.closePanel()
        advanceUntilIdle()

        assertFalse("关掉面板后不该继续显示正在搜索", vm.state.value.search.running)
        assertTrue("面板必须已经关掉", vm.state.value.panel != ReaderPanel.SEARCH)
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
        private val searchable: Boolean,
    ) : ReaderGateway {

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

        override suspend fun openTextSource(book: Book, chapters: List<Chapter>): ChapterTextSource {
            val plain = ChapterTextSource { chapterIndex ->
                val span = chapterRows.first { it.index == chapterIndex }
                "文".repeat(span.endChar - span.startChar)
            }
            return if (searchable) SearchableSource(plain, emptyList()) else plain
        }

        override fun observeBookmarks(bookId: String): Flow<List<Bookmark>> = bookmarks

        override suspend fun addBookmark(bookmark: Bookmark) {

            bookmarks.value = bookmarks.value.filterNot { it.id == bookmark.id } + bookmark
        }

        override suspend fun deleteBookmark(bookmarkId: String) {
            bookmarks.value = bookmarks.value.filterNot { it.id == bookmarkId }
        }

        private val notes = MutableStateFlow<List<Note>>(emptyList())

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

    private class SearchableGateway(
        chapterRows: List<Chapter>,
        private val hits: List<TextSearchHit>,
    ) : FakeGateway(chapterRows, searchable = false) {

        override suspend fun openTextSource(book: Book, chapters: List<Chapter>): ChapterTextSource =
            SearchableSource(super.openTextSource(book, chapters), hits)
    }

    private class SearchableSource(
        delegate: ChapterTextSource,
        private val hits: List<TextSearchHit>,
    ) : ChapterTextSource by delegate,
        TextSearchSource {

        override suspend fun search(
            query: String,
            limit: Int,
            onProgress: (Float) -> Unit,
        ): TextSearchResult {
            onProgress(1f)
            return TextSearchResult(hits.filter { query.isNotBlank() }, truncated = false)
        }
    }

    private companion object {
        const val VIEW_WIDTH = 1000f
        const val VIEW_HEIGHT = 400f
        const val CHAR_WIDTH_PX = 10f
    }
}
