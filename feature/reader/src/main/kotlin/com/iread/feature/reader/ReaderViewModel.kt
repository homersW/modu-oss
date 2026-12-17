package com.iread.feature.reader

import com.iread.core.model.ReaderPresetId
import com.iread.core.model.ReaderStyle
import com.iread.core.model.ReaderThemeMode
import com.iread.core.model.PageTurnMode
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.iread.core.data.annotate.NoteRelocator
import com.iread.core.data.export.AnnotationExporter
import com.iread.core.data.export.AnnotationFormat
import com.iread.core.data.session.ReadingSessionTracker
import com.iread.core.model.Bookmark
import com.iread.core.data.usecase.RebuildOutcome
import com.iread.core.model.BookFormat
import com.iread.core.model.Note
import com.iread.core.model.LocateState
import com.iread.core.model.ReadState
import com.iread.core.model.ReadingPosition
import com.iread.core.model.ReadingSessionRule
import com.iread.core.model.SessionClock
import com.iread.engine.reader.ChapterImages
import com.iread.engine.reader.ChapterPaginator
import com.iread.engine.reader.ChapterSpan
import com.iread.engine.reader.ChapterTextSource
import com.iread.engine.reader.PageLayout
import com.iread.engine.reader.ReaderSession
import com.iread.engine.reader.TextMeasurer
import com.iread.engine.reader.TextSearchHit
import com.iread.engine.reader.TextSearchSource
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.util.UUID
import java.util.concurrent.Executors

enum class ReaderPanel { NONE, SIDE, STYLE, SEARCH }

/** 阅读页 ViewModel：分页、进度、样式与标注等状态。 */
class ReaderViewModel constructor(
    private val bookId: String,
    private val gateway: ReaderGateway,
    private val measurerFactory: (ReaderStyle) -> TextMeasurer,

    private val titleMeasurerFactory: ((ReaderStyle) -> TextMeasurer)? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newId: () -> String = { UUID.randomUUID().toString() },

    private val sessionClock: SessionClock = SessionClock(),

    readerDispatcher: CoroutineDispatcher? = null,

    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,

    private val onBookOpened: ((com.iread.core.model.OpenTrace) -> Unit)? = null,
) : ViewModel() {

    private val ownedReaderDispatcher: ExecutorCoroutineDispatcher? =
        if (readerDispatcher == null) newReaderDispatcher() else null

    private val readerDispatcher: CoroutineDispatcher =
        readerDispatcher ?: ownedReaderDispatcher ?: Dispatchers.Default

    enum class Phase { LOADING, READY, ERROR }

    data class TurnSignal(val id: Long, val direction: Int)

    data class SeekPreview(val percent: Float, val chapterTitle: String)

    data class SearchState(
        val query: String = "",
        val running: Boolean = false,

        val progress: Float = 0f,
        val hits: List<TextSearchHit> = emptyList(),

        val truncated: Boolean = false,
        val completed: Boolean = false,

        val unsupported: Boolean = false,

        val hasOrigin: Boolean = false,
    )

    data class NoteDraft(
        val chapterIndex: Int,

        val charOffset: Int,

        val quote: String,
        val content: String = "",

        val editingId: String? = null,
    )

    data class UndoAction(
        val label: String,
        val note: Note? = null,
        val bookmark: Bookmark? = null,

        val finishedMark: Boolean = false,
    )

    data class SearchHighlight(
        val chapterIndex: Int,
        val charStart: Int,
        val charEnd: Int,
    )

    data class UiState(
        val phase: Phase = Phase.LOADING,
        val errorMessage: String? = null,

        val loadingStage: String = "正在读取章节…",
        val bookTitle: String = "",
        val author: String = "",
        val style: ReaderStyle = ReaderStyle.Default,
        val frame: ReaderFrame? = null,
        val previousFrame: ReaderFrame? = null,
        val nextFrame: ReaderFrame? = null,

    val rightFrame: ReaderFrame? = null,

    val spread: Boolean = false,

    val spreadNextLeft: ReaderFrame? = null,
    val spreadNextRight: ReaderFrame? = null,
    val spreadPrevLeft: ReaderFrame? = null,
    val spreadPrevRight: ReaderFrame? = null,
        val chapterTitle: String = "",
        val chapterIndex: Int = 0,
        val pageCount: Int = 0,
        val virtualPage: Int = 0,
        val percent: Float = 0f,
        val chapterPercent: Float = 0f,
        val atFirstPage: Boolean = false,
        val atLastPage: Boolean = false,
        val barsVisible: Boolean = true,
        val panel: ReaderPanel = ReaderPanel.NONE,
        val toc: List<TocEntry> = emptyList(),

        val tocReversed: Boolean = false,

        val autoReadOn: Boolean = false,

        val canEditChapters: Boolean = false,

        val textEncodings: List<TextEncodingOption> = emptyList(),

        val currentEncodingId: String? = null,

        val editingChapter: TocEntry? = null,

        val pickingEncoding: Boolean = false,

        val rebuildingChapters: Boolean = false,
        val bookmarked: Boolean = false,

        val bookmarks: List<Bookmark> = emptyList(),

        val sidePage: SidePanelPage = SidePanelPage.TOC,
        val message: String? = null,
        val turn: TurnSignal? = null,

        val curlDegraded: Boolean = false,
        val seekPreview: SeekPreview? = null,
        val search: SearchState = SearchState(),
        val highlight: SearchHighlight? = null,

        val selection: ReaderSelection? = null,

        val selectionText: String = "",

        val notes: List<Note> = emptyList(),

        val noteDraft: NoteDraft? = null,

        val relocatingNoteId: String? = null,

        val undo: UndoAction? = null,

        val finished: Boolean = false,

        val images: ReaderImages? = null,

        val perBookStyle: Boolean = false,

        val presets: Map<ReaderPresetId, ReaderStyle> = emptyMap(),
    ) {
        val isReady: Boolean get() = phase == Phase.READY

        val effectiveTurnMode: PageTurnMode
            get() = if (curlDegraded && style.turnMode == PageTurnMode.CURL) PageTurnMode.COVER else style.turnMode
    }

    data class ScrollWindow(
        val frames: List<ReaderFrame>,

        val initialIndex: Int,
        val generation: Int,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val _scroll = MutableStateFlow<ScrollWindow?>(null)
    val scroll: StateFlow<ScrollWindow?> = _scroll.asStateFlow()

    private val measurer = SwappableMeasurer()

    private val titleMeasurer = titleMeasurerFactory?.let { SwappableMeasurer() }
    private val turnLock = Mutex()

    @Volatile
    private var session: ReaderSession? = null
    @Volatile
    private var chapters: List<ChapterSpan> = emptyList()
    @Volatile
    private var textSource: ChapterTextSource? = null

    @Volatile
    private var images: ReaderImages? = null
    @Volatile
    private var latestLayout: PageLayout? = null
    @Volatile
    private var viewport: ViewportSpec? = null

    private val viewportLock = Any()
    @Volatile
    private var position: ReadingPosition = ReadingPosition(0, 0)
    @Volatile
    private var bookmarks: List<Bookmark> = emptyList()
    private var turnCounter = 0L
    private var scrollGeneration = 0
    private var saveJob: Job? = null

    private var searchJob: Job? = null

    private var highlightJob: Job? = null

    private var positionBeforeSearch: ReadingPosition? = null

    private data class ViewportSpec(
        val widthPx: Float,
        val heightPx: Float,
        val density: Float,
        val fontScale: Float,

        val spread: Boolean = false,

        val topInsetPx: Float = 0f,
    )

    private fun currentViewport(): ViewportSpec = synchronized(viewportLock) {
        viewport ?: FALLBACK_VIEWPORT.also { viewport = it }
    }

    init {
        load()
        observeBookmarks()
        observeNotes()
    }

    private val sessionTracker = ReadingSessionTracker(bookId = bookId, newId = newId)

    private var sessionJob: Job? = null

    fun setSessionVisible(visible: Boolean) {

        if (visible && !sessionTracker.visible) sessionClock.startSession()
        val closed = sessionTracker.setVisible(visible, sessionClock.now())
        if (closed != null) viewModelScope.launch { gateway.recordSession(closed) }
        if (visible) startSessionTicker() else stopSessionTicker()
    }

    fun noteUserInteraction() {
        sessionTracker.onInteraction(sessionClock.now())

        autoRead.pauseOnInteraction()
    }

    fun flushSession() {
        val snapshot = sessionTracker.snapshot(sessionClock.now()) ?: return
        viewModelScope.launch { gateway.recordSession(snapshot) }
    }

    private fun startSessionTicker() {
        if (sessionJob?.isActive == true) return
        sessionJob = viewModelScope.launch {
            while (isActive) {
                delay(ReadingSessionRule.TICK_MS)
                sessionTracker.tick(sessionClock.now())?.let { gateway.recordSession(it) }
            }
        }
    }

    private fun stopSessionTicker() {
        sessionJob?.cancel()
        sessionJob = null
    }

    data class PendingExport(
        val fileName: String,
        val mimeType: String,
        val content: String,
    )

    fun buildAnnotationExport(format: AnnotationFormat): PendingExport? {
        val current = _state.value
        if (current.bookmarks.isEmpty() && current.notes.isEmpty()) return null
        val request = AnnotationExporter.Request(
            bookTitle = current.bookTitle.ifBlank { "未命名" },
            author = current.author,
            chapterTitles = chapters.associate { it.index to it.title },
            bookmarks = current.bookmarks,
            notes = current.notes,
            exportedAt = clock(),
        )
        return PendingExport(
            fileName = AnnotationExporter.fileName(request, format),
            mimeType = format.mimeType,
            content = AnnotationExporter.render(request, format),
        )
    }

    private var autoFinishChecked = false

    private fun maybeAutoFinish(atLastPage: Boolean) {

        if (_state.value.finished && !atLastPage) {
            viewModelScope.launch {
                gateway.setReadState(bookId, ReadState.UNREAD)
                _state.update { it.copy(finished = false) }
            }
            return
        }
        if (!atLastPage || autoFinishChecked) return
        autoFinishChecked = true
        if (_state.value.finished) return
        viewModelScope.launch {
            if (!gateway.shouldAutoFinish(bookId)) return@launch
            gateway.setReadState(bookId, ReadState.FINISHED)
            gateway.markAutoFinished(bookId)

            _state.update { it.copy(finished = true) }
        }
    }

    fun toggleFinished() {
        val target = !_state.value.finished
        setFinished(target)
    }

    private fun setFinished(finished: Boolean) {
        _state.update {
            it.copy(
                finished = finished,

                undo = null,
                message = if (finished) "已标记为读完" else "已取消「读完」标记",
            )
        }
        viewModelScope.launch {
            gateway.setReadState(bookId, if (finished) ReadState.FINISHED else ReadState.UNREAD)
            if (finished) gateway.markAutoFinished(bookId)
        }
    }

    private var spreadColumns = false

    private var viewportTopInsetPx = 0f

    private var traceArmed = false
    private var traceStartAt = 0L
    private var traceMetaDoneAt = 0L
    private var traceTextDoneAt = 0L
    private var traceTitle = ""
    private var traceFormat = ""
    private var traceSize = 0L
    private var traceChapters = 0

    private fun load() {
        viewModelScope.launch {
            _state.update {
                it.copy(phase = Phase.LOADING, errorMessage = null, loadingStage = "正在读取章节…")
            }
            try {

                withTimeout(OPEN_TIMEOUT_MS) { openAndRenderFirstPage() }
            } catch (e: TimeoutCancellationException) {
                fail("打开超过 ${OPEN_TIMEOUT_MS / 1000} 秒仍未完成。这本书可能排版异常或文件读取受阻，可以点重试，或换一本试试。")
            } catch (e: ReaderOpenException) {
                fail(e.message)
            } catch (e: Exception) {
                fail(e.message ?: "这本书打不开（${e::class.simpleName}）")
            }
        }
    }

    private suspend fun openAndRenderFirstPage() {
        traceArmed = true
        traceStartAt = clock()
        val style = gateway.loadStyle(bookId).normalized()

        val perBook = gateway.isPerBookStyle(bookId)
        val presets = gateway.presets()
        val book = gateway.book(bookId) ?: throw ReaderOpenException("这本书已不在书架里")
        val chapterRows = gateway.chapters(bookId)
        if (chapterRows.isEmpty()) throw ReaderOpenException("这本书还没有解析出任何章节")

        chapters = chapterRows.sortedBy { it.index }.map {
            ChapterSpan(
                index = it.index,
                title = it.title,
                startChar = it.startChar,
                endChar = it.endChar,
                isFallback = it.isFallback,
            )
        }

        traceMetaDoneAt = clock()
        traceTitle = book.title
        traceFormat = book.format.name
        traceSize = book.fileSize
        traceChapters = chapters.size

        _state.update { it.copy(loadingStage = "正在打开正文…") }

        textSource = withContext(ioDispatcher) {
            gateway.openTextSource(book, chapterRows)
        }

        val tocLinks = if (book.format == BookFormat.EPUB) {
            withContext(ioDispatcher) { gateway.loadToc(book, chapterRows) }
        } else {
            emptyList()
        }

        images = withContext(ioDispatcher) { runCatching { gateway.images(book, chapterRows) }.getOrNull() }

        traceTextDoneAt = clock()

        _state.update {
            it.copy(
                style = style,
                canEditChapters = gateway.canRebuildChapters && book.format == BookFormat.TXT,
                textEncodings = if (book.format == BookFormat.TXT) gateway.textEncodings else emptyList(),
                currentEncodingId = book.encoding,
                rebuildingChapters = false,
                bookTitle = book.title,
                author = book.author,
                loadingStage = "正在准备排版…",
                toc = buildToc(tocLinks),
                finished = book.readState == ReadState.FINISHED,
                images = images,
                perBookStyle = perBook,
                presets = presets,
            )
        }

        position = gateway.progress(bookId)?.let { normalize(it) }
            ?: ReadingPosition(chapters.first().index, chapters.first().startChar)

        val provisional = viewport == null
        render(position, provisional = provisional)

        if (_state.value.phase == Phase.LOADING) {
            fail("这本书没排出任何一页（章节：${chapters.size} 个），请反馈这本书")
        }
    }

    fun retry() {
        session = null
        latestLayout = null
        _scroll.value = null
        load()
    }

    private fun fail(message: String?) {
        _state.update { it.copy(phase = Phase.ERROR, errorMessage = message ?: "无法打开这本书") }
    }

    private fun observeBookmarks() {
        viewModelScope.launch {
            gateway.observeBookmarks(bookId)
                .catch {  }
                .collect { list ->
                    bookmarks = list
                    _state.update { it.copy(bookmarks = list, bookmarked = bookmarkedIn(it.frame, list)) }

                    verifyMarksOfCurrentChapter()
                }
        }
    }

    private fun bookmarkedIn(frame: ReaderFrame?, list: List<Bookmark>): Boolean {
        if (frame == null) return false
        return list.any {
            it.position.chapterIndex == frame.chapterIndex && frame.contains(it.position.charOffset)
        }
    }

    fun onViewport(
        widthPx: Float,
        heightPx: Float,
        density: Float,
        fontScale: Float,

        spread: Boolean = false,

        force: Boolean = false,

        topInsetPx: Float = 0f,
    ) {
        spreadColumns = spread
        viewportTopInsetPx = topInsetPx
        if (widthPx <= 0f || heightPx <= 0f || density <= 0f) return
        val spec = ViewportSpec(widthPx, heightPx, density, fontScale, spread, topInsetPx)

        val changed = synchronized(viewportLock) {
            if (viewport == spec) false else { viewport = spec; true }
        }
        if (!changed && !force) return
        if (textSource == null) return
        viewModelScope.launch {
            runCatching { relayout(force = true) }.onFailure { fail(it.message) }
        }
    }

    private suspend fun relayout(force: Boolean) = withContext(readerDispatcher) { relayoutNow(force) }

    private suspend fun relayoutNow(force: Boolean) {
        val s = ensureSession() ?: return
        val spec = currentViewport()
        val style = _state.value.style
        measurer.delegate = measurerFactory(style)

        titleMeasurerFactory?.let { factory -> titleMeasurer?.delegate = factory(style) }
        val layout = readerPageLayout(
            style = style,
            widthPx = spec.widthPx,
            heightPx = spec.heightPx,
            density = spec.density,
            fontScale = spec.fontScale,
            extraTopInsetPx = viewportTopInsetPx,
        )
        val changed = layout != latestLayout
        latestLayout = layout

        if (changed) {
            s.repaginate(layout, position)

            if (_state.value.style.turnMode == PageTurnMode.SCROLL) _scroll.value = null
        }

        renderNow(position, anchorAtTop = true)
    }

    private suspend fun ensureSession(): ReaderSession? {
        session?.let { return it }
        val spec = currentViewport()
        val source = textSource ?: return null
        if (chapters.isEmpty()) return null

        val style = _state.value.style
        measurer.delegate = measurerFactory(style)
        titleMeasurerFactory?.let { factory -> titleMeasurer?.delegate = factory(style) }
        val layout = readerPageLayout(
            style = style,
            widthPx = spec.widthPx,
            heightPx = spec.heightPx,
            density = spec.density,
            fontScale = spec.fontScale,
            extraTopInsetPx = viewportTopInsetPx,
        )
        latestLayout = layout
        return ReaderSession(
            chapters = chapters,
            textSource = source,
            initialLayout = layout,
            paginator = ChapterPaginator(measurer, titleMeasurer),
            images = images?.asChapterImages(),

            paginationProgress = { fraction ->
                if (_state.value.phase == Phase.LOADING) {

                    val percent = (fraction * 100).toInt().coerceIn(1, 100)
                    _state.update { it.copy(loadingStage = "正在排版…$percent%") }
                }
            },
        ).also { session = it }
    }

    private suspend fun render(
        target: ReadingPosition,
        direction: Int = 0,
        provisional: Boolean = false,
        anchorAtTop: Boolean = false,
    ) = withContext(readerDispatcher) { renderNow(target, direction, provisional, anchorAtTop) }

    private suspend fun renderNow(
        target: ReadingPosition,
        direction: Int = 0,
        provisional: Boolean = false,
        anchorAtTop: Boolean = false,
    ) {
        val s = ensureSession() ?: return
        val fixed = normalize(target)
        val located = frameOf(fixed)
        if (located == null) {
            fail("定位失败：第 ${fixed.chapterIndex} 章第 ${fixed.charOffset} 字不在本书范围内")
            return
        }

        val frame = if (anchorAtTop) {
            val topLine = fixed.charOffset - located.chapterStart
            val tail = located.lines.filter { it.end > topLine }
            if (tail.isEmpty()) located else located.copy(
                startChar = fixed.charOffset,
                lines = tail,
            )
        } else located
        val previous = neighbor(frame, -1)
        val next = neighbor(frame, +1)

        val spreadActive = spreadColumns && _state.value.style.turnMode.isHorizontal

        val nextLeft = if (spreadActive) stepBy(frame, 2) else null
        val nextRight = nextLeft?.let { neighbor(it, 1) }
        val prevLeft = if (spreadActive) stepBy(frame, -2) else null
        val prevRight = prevLeft?.let { neighbor(it, 1) }

        if (!provisional) position = ReadingPosition(frame.chapterIndex, frame.startChar)
        val anchor = ReadingPosition(frame.chapterIndex, frame.startChar)
        val scrollMode = _state.value.style.turnMode == PageTurnMode.SCROLL

        _state.update {
            it.copy(
                phase = Phase.READY,
                errorMessage = null,
                frame = frame,
                previousFrame = if (scrollMode) null else previous,
                nextFrame = if (scrollMode) null else next,

                rightFrame = if (scrollMode || !spreadColumns) null else next,
                spread = spreadColumns && !scrollMode,
                spreadNextLeft = nextLeft,
                spreadNextRight = nextRight,
                spreadPrevLeft = prevLeft,
                spreadPrevRight = prevRight,
                chapterTitle = frame.chapterTitle,
                chapterIndex = frame.chapterIndex,
                pageCount = frame.pageCount,
                virtualPage = frame.virtualPage,
                percent = s.percentOf(anchor.charOffset),
                chapterPercent = s.chapterPercentOf(anchor.chapterIndex, anchor.charOffset),
                atFirstPage = previous == null,
                atLastPage = next == null,
                bookmarked = bookmarkedIn(frame, bookmarks),
                turn = if (direction != 0) TurnSignal(++turnCounter, direction) else it.turn,
            )
        }
        if (!provisional) {
            requestSave()
            maybeAutoFinish(atLastPage = next == null)
        }

        if (scrollMode) refreshScrollWindowNow(anchorAt = anchor, isInitial = true)

        recordOpenTraceIfArmed()
    }

    private fun recordOpenTraceIfArmed() {
        if (!traceArmed) return
        if (viewport == null) return
        val sink = onBookOpened ?: run { traceArmed = false; return }
        if (traceStartAt == 0L || traceTextDoneAt == 0L) return
        traceArmed = false
        val end = clock()
        sink(
            com.iread.core.model.OpenTrace(
                at = end,
                bookTitle = traceTitle,
                format = traceFormat,
                sizeBytes = traceSize,
                chapters = traceChapters,
                metaMs = (traceMetaDoneAt - traceStartAt).coerceAtLeast(0),
                textMs = (traceTextDoneAt - traceMetaDoneAt).coerceAtLeast(0),
                layoutMs = (end - traceTextDoneAt).coerceAtLeast(0),
            ),
        )
    }

    private suspend fun frameOf(target: ReadingPosition): ReaderFrame? {
        val s = session ?: return null
        val span = s.chapterOrNull(target.chapterIndex) ?: return null
        val pages = s.pagesOf(span.index)
        val pageIndex = pages.pageIndexOf(target.charOffset.coerceIn(span.startChar, span.endChar))
        return frameOfPage(s, pages.chapterIndex, pageIndex)
    }

    private suspend fun frameOfPage(s: ReaderSession, chapterIndex: Int, pageIndex: Int): ReaderFrame {
        val content = s.contentOf(chapterIndex)

        verifyMarksOfChapter(chapterIndex, content.text)
        val pages = content.pages
        val index = pageIndex.coerceIn(0, pages.pageCount - 1)
        val slice = pages.sliceOf(index)
        return ReaderFrame(
            chapterIndex = pages.chapterIndex,
            chapterTitle = s.chapterOrNull(pages.chapterIndex)?.title.orEmpty(),
            pageIndex = index,
            pageCount = pages.pageCount,
            chapterStart = pages.chapterStart,
            startChar = slice.startChar,
            endChar = slice.endChar,
            text = content.text,
            lines = s.linesOfPage(pages.chapterIndex, index),
            images = images?.refsOf(pages.chapterIndex).orEmpty(),
        )
    }

    private suspend fun stepBy(frame: ReaderFrame, pages: Int): ReaderFrame? {
        if (pages == 0) return frame
        val dir = if (pages > 0) 1 else -1
        var current: ReaderFrame? = frame
        repeat(kotlin.math.abs(pages)) {
            current = current?.let { neighbor(it, dir) }
        }
        return current
    }

    private suspend fun neighbor(frame: ReaderFrame, delta: Int): ReaderFrame? {
        val s = session ?: return null
        val withinChapter = frame.pageIndex + delta
        if (withinChapter in 0 until frame.pageCount) {
            return frameOfPage(s, frame.chapterIndex, withinChapter)
        }
        val chapter = (if (delta < 0) s.previousChapter(frame.chapterIndex) else s.nextChapter(frame.chapterIndex))
            ?: return null
        val pages = s.pagesOf(chapter.index)
        return frameOfPage(s, chapter.index, if (delta < 0) pages.pageCount - 1 else 0)
    }

    fun nextPage() = turn(1)

    fun previousPage() = turn(-1)

    private fun turn(direction: Int) {
        viewModelScope.launch {

            if (_state.value.barsVisible) {
                _state.update { it.copy(barsVisible = false) }
            }

            turnLock.withLock {
                val current = _state.value
                if (!current.isReady) return@withLock
                if (!current.style.turnMode.isHorizontal) return@withLock

                val spread = current.spread
                val target = if (direction > 0) {
                    if (spread) {

                        current.frame?.let { stepBy(it, 2) } ?: current.nextFrame
                    } else {
                        current.nextFrame
                    }
                } else {
                    if (spread) {

                        current.frame?.let { stepBy(it, -2) } ?: current.previousFrame
                    } else {
                        current.previousFrame
                    }
                }
                if (target == null) {
                    _state.update {
                        it.copy(message = if (direction > 0) "已经是最后一页" else "已经是第一页")
                    }
                    return@withLock
                }
                render(ReadingPosition(target.chapterIndex, target.startChar), direction)
            }
        }
    }

    fun nextChapter() = jumpChapter(1)

    fun previousChapter() = jumpChapter(-1)

    private fun jumpChapter(direction: Int) {
        viewModelScope.launch {
            turnLock.withLock {
                val s = session ?: return@withLock
                val chapter = if (direction > 0) {
                    s.nextChapter(position.chapterIndex)
                } else {
                    s.previousChapter(position.chapterIndex)
                }
                if (chapter == null) {
                    _state.update {
                        it.copy(message = if (direction > 0) "已经是最后一章" else "已经是第一章")
                    }
                    return@withLock
                }
                render(ReadingPosition(chapter.index, chapter.startChar), direction)
            }
        }
    }

    fun gotoPosition(position: ReadingPosition, anchorAtTop: Boolean = false) {
        viewModelScope.launch {
            turnLock.withLock {
                _state.update { it.copy(panel = ReaderPanel.NONE) }
                render(position, 0, anchorAtTop = anchorAtTop)
            }
        }
    }

    fun openChapter(chapterIndex: Int) {
        viewModelScope.launch {
            turnLock.withLock {
                val span = chapters.firstOrNull { it.index == chapterIndex } ?: return@withLock
                val direction = if (span.index >= position.chapterIndex) 1 else -1
                _state.update { it.copy(panel = ReaderPanel.NONE) }
                render(ReadingPosition(span.index, span.startChar), direction)
            }
        }
    }

    fun openTocEntry(entry: TocEntry) {
        viewModelScope.launch {
            turnLock.withLock {
                val span = chapters.firstOrNull { it.index == entry.chapterIndex } ?: return@withLock
                val target = entry.charOffset.coerceIn(span.startChar, maxOf(span.startChar, span.endChar - 1))
                val direction = if (span.index >= position.chapterIndex) 1 else -1
                _state.update { it.copy(panel = ReaderPanel.NONE) }
                render(ReadingPosition(span.index, target), direction)
            }
        }
    }

    private fun buildToc(links: List<ReaderTocLink>): List<TocEntry> {
        if (links.isEmpty()) {

            val levels = tocLevelsForTitles(chapters.map { it.title })
            return chapters.mapIndexed { i, span ->
                TocEntry(span.index, span.title, span, level = levels.getOrElse(i) { 0 })
            }
        }
        val out = ArrayList<TocEntry>(links.size)
        for (link in links) {
            val span = chapters.lastOrNull { it.startChar <= link.charOffset } ?: continue
            val offset = link.charOffset.coerceIn(span.startChar, maxOf(span.startChar, span.endChar - 1))
            out += TocEntry(span.index, link.title, span, offset, link.level)
        }
        return out.ifEmpty {
            val levels = tocLevelsForTitles(chapters.map { it.title })
            chapters.mapIndexed { i, span ->
                TocEntry(span.index, span.title, span, level = levels.getOrElse(i) { 0 })
            }
        }
    }

    fun openChapterRename(entry: TocEntry) {
        if (!_state.value.canEditChapters) return
        _state.update { it.copy(editingChapter = entry) }
    }

    fun dismissChapterRename() = _state.update { it.copy(editingChapter = null) }

    fun renameChapter(title: String) {
        val entry = _state.value.editingChapter ?: return
        val trimmed = title.trim()
        if (trimmed.isEmpty()) {
            showMessage("章节标题不能为空")
            return
        }
        if (trimmed == entry.title) {
            dismissChapterRename()
            return
        }
        viewModelScope.launch {
            gateway.renameChapter(bookId, entry.chapterIndex, trimmed)
            _state.update { s ->
                s.copy(
                    editingChapter = null,

                    toc = s.toc.map {
                        if (it.chapterIndex == entry.chapterIndex) it.copy(title = trimmed) else it
                    },

                    chapterTitle = if (s.chapterIndex == entry.chapterIndex) trimmed else s.chapterTitle,
                    message = "章节标题已修改",
                )
            }
        }
    }

    fun openEncodingPicker() {
        if (_state.value.textEncodings.isEmpty()) return
        _state.update { it.copy(pickingEncoding = true) }
    }

    fun dismissEncodingPicker() = _state.update { it.copy(pickingEncoding = false) }

    fun applyEncoding(encodingId: String?) {
        _state.update { it.copy(pickingEncoding = false) }
        rebuildChapters(encodingId)
    }

    fun recognizeChapters() = rebuildChapters(_state.value.currentEncodingId)

    private fun rebuildChapters(encodingId: String?) {
        if (!_state.value.canEditChapters || _state.value.rebuildingChapters) return
        _state.update {
            it.copy(
                rebuildingChapters = true,

                panel = ReaderPanel.NONE,
                pickingEncoding = false,
            )
        }
        viewModelScope.launch {
            when (val outcome = gateway.rebuildChapters(bookId, encodingId)) {
                is RebuildOutcome.Rebuilt -> {
                    _state.update {
                        it.copy(phase = Phase.LOADING, loadingStage = "正在按新章节重建…")
                    }
                    try {
                        withTimeout(OPEN_TIMEOUT_MS) { openAndRenderFirstPage() }
                    } catch (_: TimeoutCancellationException) {
                        fail("重新识别超过 ${OPEN_TIMEOUT_MS / 1000} 秒仍未完成，可以重试")
                    } catch (e: Exception) {
                        fail(e.message ?: "重新识别之后打不开这本书")
                    }
                }

                is RebuildOutcome.Failed -> {
                    _state.update { it.copy(rebuildingChapters = false) }
                    showMessage(rebuildMessage(outcome.reason))
                }
            }
        }
    }

    private fun rebuildMessage(reason: RebuildOutcome.Failure): String = when (reason) {
        RebuildOutcome.Failure.BOOK_GONE -> "这本书已不在书架里"
        RebuildOutcome.Failure.SOURCE_UNAVAILABLE -> "源文件读不到了：可能被移动或授权已失效"

        RebuildOutcome.Failure.PARSE_ERROR -> "用这个编码读不出正文，换一个编码再试"
        RebuildOutcome.Failure.EMPTY_CONTENT -> "这个文件没有可读内容"
        RebuildOutcome.Failure.DRM_PROTECTED -> "这本书有 DRM 加密保护，无法重新识别"
    }

    private val autoRead = ReaderAutoReadController(
        scope = viewModelScope,
        now = sessionClock::now,
        env = object : ReaderAutoReadController.ReaderAutoReadEnv {
            override val on: Boolean get() = _state.value.autoReadOn
            override val level: Int get() = _state.value.style.autoReadLevel
            override val turnMode: PageTurnMode get() = _state.value.style.turnMode
            override val panelOpen: Boolean get() = _state.value.panel != ReaderPanel.NONE
            override val atLastPage: Boolean get() = _state.value.atLastPage

            override fun setOn(on: Boolean) = _state.update { it.copy(autoReadOn = on) }
            override fun nextPage() = this@ReaderViewModel.nextPage()
            override fun message(text: String) = showMessage(text)
        },
    )

    fun setAutoRead(on: Boolean, message: String? = null) = autoRead.setAutoRead(on, message)

    fun toggleAutoRead() = autoRead.toggle()

    fun previewSeek(percent: Float) {
        val s = session ?: return
        val target = chapterStartAtPercent(percent) ?: return
        val title = s.chapterOrNull(target.chapterIndex)?.title.orEmpty()

        _state.update {

            it.copy(
                seekPreview = SeekPreview(
                    percent = s.percentOf(target.charOffset).coerceIn(0f, 1f),
                    chapterTitle = title,
                ),
            )
        }
    }

    fun commitSeek(percent: Float) {
        viewModelScope.launch {
            turnLock.withLock {

                val committedPercent = _state.value.seekPreview?.percent ?: percent
                val target = chapterStartAtPercent(committedPercent) ?: return@withLock

                val landed = session?.percentOf(target.charOffset)?.coerceIn(0f, 1f) ?: percent
                _state.update {
                    it.copy(seekPreview = null, percent = landed)
                }
                render(target, 0)
            }
        }
    }

    fun cancelSeek() {
        _state.update {
            it.copy(seekPreview = null, percent = session?.percentOf(position.charOffset) ?: it.percent)
        }
    }

    private fun positionAtPercent(percent: Float): ReadingPosition? {
        val s = session ?: return null
        if (s.totalChars <= 0 || chapters.isEmpty()) return null
        val target = (percent.coerceIn(0f, 1f) * s.totalChars).toInt().coerceIn(0, s.totalChars - 1)

        var lo = 0
        var hi = chapters.lastIndex
        var found = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (chapters[mid].startChar <= target) {
                found = mid
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        val chapter = chapters[found]
        return ReadingPosition(
            chapterIndex = chapter.index,
            charOffset = target.coerceIn(chapter.startChar, maxOf(chapter.startChar, chapter.endChar - 1)),
        )
    }

    private fun chapterStartAtPercent(percent: Float): ReadingPosition? {
        val raw = positionAtPercent(percent) ?: return null
        return raw.copy(charOffset = snapToChapterStart(raw.charOffset, chapters))
    }

    private suspend fun refreshScrollWindow(anchorAt: ReadingPosition, isInitial: Boolean) =
        withContext(readerDispatcher) { refreshScrollWindowNow(anchorAt, isInitial) }

    private suspend fun refreshScrollWindowNow(anchorAt: ReadingPosition, isInitial: Boolean) {
        val s = session ?: return
        val center = anchorAt.chapterIndex
        val indexes = listOfNotNull(
            s.chapterOrNull(center - 1)?.index,
            center,
            s.chapterOrNull(center + 1)?.index,
        )
        val frames = mutableListOf<ReaderFrame>()
        var initialIndex = 0
        indexes.forEach { chapterIndex ->
            val pages = s.pagesOf(chapterIndex)
            for (page in 0 until pages.pageCount) {
                val frame = frameOfPage(s, chapterIndex, page)
                if (chapterIndex == center && frame.contains(anchorAt.charOffset)) initialIndex = frames.size
                frames += frame
            }
        }
        scrollGeneration++
        _scroll.value = ScrollWindow(
            frames = frames,
            initialIndex = if (isInitial) initialIndex else -1,
            generation = scrollGeneration,
        )
    }

    fun onScrolledTo(frame: ReaderFrame) {
        val s = session ?: return
        val newPosition = ReadingPosition(frame.chapterIndex, frame.startChar)
        if (newPosition == position) return
        position = newPosition
        _state.update {
            it.copy(
                frame = frame,
                previousFrame = null,
                nextFrame = null,
                chapterTitle = frame.chapterTitle,
                chapterIndex = frame.chapterIndex,
                pageCount = frame.pageCount,
                virtualPage = frame.virtualPage,
                percent = s.percentOf(newPosition.charOffset),
                chapterPercent = s.chapterPercentOf(newPosition.chapterIndex, newPosition.charOffset),
                atFirstPage = s.previousChapter(frame.chapterIndex) == null && frame.pageIndex == 0,
                atLastPage = s.nextChapter(frame.chapterIndex) == null && frame.pageIndex == frame.pageCount - 1,
            )
        }
        requestSave()
        maybeAutoFinish(
            atLastPage = s.nextChapter(frame.chapterIndex) == null && frame.pageIndex == frame.pageCount - 1,
        )

        val window = _scroll.value ?: return
        val first = window.frames.firstOrNull()?.chapterIndex
        val last = window.frames.lastOrNull()?.chapterIndex
        if (frame.chapterIndex == first || frame.chapterIndex == last) {
            viewModelScope.launch { refreshScrollWindow(anchorAt = newPosition, isInitial = false) }
        }
    }

    fun showBars() = _state.update { it.copy(barsVisible = true) }

    fun hideBars() {
        stopSearch()
        _state.update { it.copy(barsVisible = false, panel = ReaderPanel.NONE) }
    }

    fun toggleBars() = _state.update { it.copy(barsVisible = !it.barsVisible) }

    fun togglePanel(panel: ReaderPanel) {
        val target = if (_state.value.panel == panel) ReaderPanel.NONE else panel

        if (target != ReaderPanel.SEARCH) stopSearch()
        _state.update { it.copy(panel = target, barsVisible = true) }
    }

    fun openSidePanel(page: SidePanelPage = _state.value.sidePage) {
        stopSearch()
        _state.update { it.copy(panel = ReaderPanel.SIDE, sidePage = page, barsVisible = true) }
    }

    fun selectSidePage(page: SidePanelPage) {
        if (_state.value.sidePage == page) return
        _state.update { it.copy(sidePage = page) }
    }

    fun toggleTocOrder() = _state.update { it.copy(tocReversed = !it.tocReversed) }

    fun openPanel(panel: ReaderPanel) {
        if (panel != ReaderPanel.SEARCH) stopSearch()
        _state.update { it.copy(panel = panel, barsVisible = true) }
    }

    fun closePanel() {
        stopSearch()

        _state.update { it.copy(panel = ReaderPanel.NONE, undo = null) }

        if (_state.value.autoReadOn) autoRead.restartTimer()
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    fun showMessage(text: String) = _state.update { it.copy(message = text) }

    fun setSearchQuery(query: String) {
        _state.update { it.copy(search = it.search.copy(query = query)) }
    }

    fun submitSearch() {
        val query = _state.value.search.query.trim()
        stopSearch()
        if (query.isEmpty()) {
            _state.update {
                it.copy(search = it.search.copy(hits = emptyList(), truncated = false, completed = false, progress = 0f))
            }
            return
        }

        val source = textSource as? TextSearchSource
        if (source == null) {
            _state.update {
                it.copy(search = it.search.copy(unsupported = true, running = false, completed = true, hits = emptyList()))
            }
            return
        }

        _state.update {
            it.copy(
                search = it.search.copy(
                    running = true,
                    progress = 0f,
                    completed = false,
                    unsupported = false,
                    hits = emptyList(),
                    truncated = false,
                ),
            )
        }
        searchJob = viewModelScope.launch {
            try {
                val result = source.search(query) { fraction ->

                    if (fraction - _state.value.search.progress >= SEARCH_PROGRESS_STEP || fraction >= 1f) {
                        _state.update { it.copy(search = it.search.copy(progress = fraction.coerceIn(0f, 1f))) }
                    }
                }
                _state.update {
                    it.copy(
                        search = it.search.copy(
                            running = false,
                            progress = 1f,
                            hits = result.hits,
                            truncated = result.truncated,
                            completed = true,
                        ),
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {

                _state.update {
                    it.copy(
                        search = it.search.copy(
                            running = false,
                            completed = true,
                            hits = emptyList(),
                        ),
                        message = e.message ?: "搜索失败，请重试",
                    )
                }
            }
        }
    }

    fun stopSearch() {
        searchJob?.cancel()
        searchJob = null
        if (_state.value.search.running) {
            _state.update { it.copy(search = it.search.copy(running = false)) }
        }
    }

    fun openSearchHit(hit: TextSearchHit) {
        viewModelScope.launch {
            turnLock.withLock {
                val span = chapters.firstOrNull { it.index == hit.chapterIndex } ?: return@withLock
                if (positionBeforeSearch == null) positionBeforeSearch = position
                val direction = if (hit.chapterIndex >= position.chapterIndex) 1 else -1
                _state.update { it.copy(panel = ReaderPanel.NONE, search = it.search.copy(hasOrigin = true)) }
                stopSearch()
                render(hit.positionOf(), direction)
                showHighlight(
                    SearchHighlight(
                        chapterIndex = hit.chapterIndex,
                        charStart = hit.charOffset - span.startChar,
                        charEnd = hit.charOffset - span.startChar + hit.length,
                    ),
                )
            }
        }
    }

    fun returnToSearchOrigin() {
        val origin = positionBeforeSearch ?: return
        positionBeforeSearch = null
        viewModelScope.launch {
            turnLock.withLock {
                _state.update { it.copy(panel = ReaderPanel.NONE, search = it.search.copy(hasOrigin = false)) }
                render(origin, 0)
            }
        }
    }

    private fun showHighlight(highlight: SearchHighlight) {
        highlightJob?.cancel()
        _state.update { it.copy(highlight = highlight) }
        highlightJob = viewModelScope.launch {
            delay(SEARCH_HIGHLIGHT_MS)
            _state.update { it.copy(highlight = null) }
        }
    }

    fun selectRange(chapterIndex: Int, start: Int, end: Int) {
        viewModelScope.launch {
            val text = chapterTextForSelection(chapterIndex) ?: return@launch
            applySelection(chapterIndex, start, end, text)
        }
    }

    private fun applySelection(chapterIndex: Int, start: Int, end: Int, text: String) {
        val from = start.coerceIn(0, text.length)
        val to = end.coerceIn(from, text.length)
        if (to <= from) {
            if (_state.value.selection != null) {
                _state.update { it.copy(selection = null, selectionText = "") }
            }
            return
        }
        val selection = ReaderSelection(chapterIndex, from, to)

        if (_state.value.selection == selection) return
        _state.update {
            it.copy(selection = selection, selectionText = text.substring(from, to))
        }
    }

    fun dragSelection(handle: SelectionHandle, offset: Int) {
        val current = _state.value.selection ?: return
        val next = when (handle) {
            SelectionHandle.START -> current.copy(start = offset)
            SelectionHandle.END -> current.copy(end = offset)
        }.normalized()
        val cached = selectionChapterText?.takeIf { selectionChapterIndex == next.chapterIndex }
        if (cached != null) {
            applySelection(next.chapterIndex, next.start, next.end, cached)
        } else {
            selectRange(next.chapterIndex, next.start, next.end)
        }
    }

    fun clearSelection() {
        selectionChapterText = null
        if (_state.value.selection == null) return
        _state.update { it.copy(selection = null, selectionText = "") }
    }

    private var selectionChapterText: String? = null
    private var selectionChapterIndex: Int = -1

    private suspend fun chapterTextForSelection(chapterIndex: Int): String? {
        if (chapterIndex == selectionChapterIndex) selectionChapterText?.let { return it }
        val s = session ?: return null
        val text = withContext(readerDispatcher) { s.contentOf(chapterIndex).text }
        selectionChapterText = text
        selectionChapterIndex = chapterIndex
        return text
    }

    private fun observeNotes() {
        viewModelScope.launch {
            gateway.observeNotes(bookId)
                .catch {  }
                .collect { list ->
                    _state.update { it.copy(notes = list) }

                    verifyMarksOfCurrentChapter()
                }
        }
    }

    private val notesVerifiedChapters: MutableSet<Int> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val bookmarksVerifiedChapters: MutableSet<Int> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    private fun verifyMarksOfChapter(chapterIndex: Int, text: String) {
        val state = _state.value
        val notes = state.notes.filter { it.position.chapterIndex == chapterIndex }
        val marks = state.bookmarks.filter { it.position.chapterIndex == chapterIndex }

        val checkNotes = notes.isNotEmpty() && notesVerifiedChapters.add(chapterIndex)
        val checkMarks = marks.isNotEmpty() && bookmarksVerifiedChapters.add(chapterIndex)
        if (!checkNotes && !checkMarks) return
        viewModelScope.launch {
            val span = chapters.firstOrNull { it.index == chapterIndex } ?: return@launch
            if (checkNotes) verifyNotesIn(text, span, notes)
            if (checkMarks) verifyBookmarksIn(text, span, marks)
        }
    }

    private suspend fun verifyNotesIn(text: String, span: ChapterSpan, notes: List<Note>) {
        run {
            var relocated = 0
            var orphans = 0
            val pending = ArrayList<Note>()
            for (note in notes) {
                val local = note.position.charOffset - span.startChar
                val placement = NoteRelocator.locate(
                    text = text,
                    charOffset = local,
                    quote = note.quote,
                    before = note.contextBefore,
                    after = note.contextAfter,
                )
                val fixed = when (placement) {
                    is NoteRelocator.Placement.Unchanged ->
                        if (note.locateState == LocateState.RESOLVED) null
                        else note.copy(locateState = LocateState.RESOLVED)

                    is NoteRelocator.Placement.Moved -> {
                        relocated++
                        note.copy(
                            position = note.position.copy(charOffset = span.startChar + placement.charOffset),
                            locateState = LocateState.RESOLVED,
                        )
                    }

                    NoteRelocator.Placement.NotFound -> {

                        orphans++
                        pending += note
                        null
                    }
                } ?: continue
                runCatching { gateway.saveNote(fixed) }
            }

            if (pending.isNotEmpty()) {
                val (recovered, missing) = relocateAcrossChapters(pending)
                relocated += recovered
                orphans = missing
            }
            if (relocated > 0 || orphans > 0) {
                _state.update {
                    it.copy(
                        message = when {
                            relocated > 0 && orphans > 0 ->
                                "已校正 $relocated 条笔记的位置，另有 $orphans 条找不到原文"
                            relocated > 0 -> "$relocated 条笔记的位置已按新正文校正"
                            else -> "$orphans 条笔记找不到原文，已标为待校正"
                        },
                    )
                }
            }
        }
    }

    private suspend fun verifyBookmarksIn(text: String, span: ChapterSpan, marks: List<Bookmark>) {
        var changed = 0
        var lost = 0
        for (mark in marks) {
            if (mark.quote.isEmpty()) continue
            val local = mark.position.charOffset - span.startChar
            val placement = NoteRelocator.locate(
                text = text,
                charOffset = local,
                quote = mark.quote,
                before = mark.contextBefore,
                after = mark.contextAfter,
            )
            val fixed = when (placement) {
                is NoteRelocator.Placement.Unchanged ->
                    if (mark.locateState == LocateState.RESOLVED) null
                    else mark.copy(locateState = LocateState.RESOLVED)

                is NoteRelocator.Placement.Moved -> {
                    changed++
                    mark.copy(
                        position = mark.position.copy(charOffset = span.startChar + placement.charOffset),
                        locateState = LocateState.RESOLVED,
                    )
                }

                NoteRelocator.Placement.NotFound -> {
                    if (mark.locateState == LocateState.UNRESOLVED) null
                    else {
                        lost++
                        mark.copy(locateState = LocateState.UNRESOLVED)
                    }
                }
            } ?: continue
            runCatching { gateway.saveBookmark(fixed) }
        }
        if (changed > 0 || lost > 0) {
            _state.update {
                it.copy(
                    message = when {
                        changed > 0 && lost > 0 ->
                            "$changed 个书签的位置已按新正文校正，另有 $lost 个可能不再准确"
                        changed > 0 -> "$changed 个书签的位置已按新正文校正"
                        else -> "$lost 个书签的位置可能变了，可在书签页签里校正"
                    },
                )
            }
        }
    }

    @Volatile
    private var crossChapterTried = false

    private suspend fun relocateAcrossChapters(notes: List<Note>): Pair<Int, Int> {
        var found = 0
        var missing = 0
        val source = textSource

        val canScan = !crossChapterTried && source != null
        if (canScan) crossChapterTried = true

        for (note in notes) {

            val moved = if (canScan) scanChaptersFor(source, note) else null
            if (moved != null) {
                found++
                runCatching { gateway.saveNote(moved) }
            } else {
                missing++

                if (note.locateState != LocateState.UNRESOLVED) {
                    runCatching { gateway.saveNote(note.copy(locateState = LocateState.UNRESOLVED)) }
                }
            }
        }
        return found to missing
    }

    private suspend fun scanChaptersFor(source: ChapterTextSource, note: Note): Note? {
        for (span in chapters) {
            if (span.index == note.position.chapterIndex) continue
            val text = withContext(readerDispatcher) {
                runCatching { source.textOf(span.index) }.getOrNull()
            } ?: continue

            val placement = NoteRelocator.locate(text, -1, note.quote, note.contextBefore, note.contextAfter)
            if (placement is NoteRelocator.Placement.Moved) {
                return note.copy(
                    position = ReadingPosition(span.index, span.startChar + placement.charOffset),
                    locateState = LocateState.RESOLVED,
                )
            }
        }
        return null
    }

    private fun verifyMarksOfCurrentChapter() {

        val chapterIndex = _state.value.frame?.chapterIndex ?: return
        val notesDone = chapterIndex in notesVerifiedChapters
        val marksDone = chapterIndex in bookmarksVerifiedChapters
        if (notesDone && marksDone) return
        if (_state.value.notes.none { it.position.chapterIndex == chapterIndex } &&
            _state.value.bookmarks.none { it.position.chapterIndex == chapterIndex }
        ) {
            return
        }
        viewModelScope.launch {
            val s = session ?: return@launch
            val text = withContext(readerDispatcher) {
                runCatching { s.contentOf(chapterIndex).text }.getOrNull()
            } ?: return@launch
            verifyMarksOfChapter(chapterIndex, text)
        }
    }

    fun beginNoteRelocation(noteId: String) {
        if (_state.value.notes.none { it.id == noteId }) return
        _state.update {
            it.copy(
                relocatingNoteId = noteId,
                noteDraft = null,

                selection = null,
                selectionText = "",

                barsVisible = false,

                message = null,
            )
        }
    }

    fun cancelNoteRelocation() = _state.update { it.copy(relocatingNoteId = null) }

    fun applyNoteRelocation() {
        val state = _state.value
        val noteId = state.relocatingNoteId ?: return
        val note = state.notes.firstOrNull { it.id == noteId } ?: run { cancelNoteRelocation(); return }
        val selection = state.selection ?: run {
            _state.update { it.copy(message = "先在正文里选中一段原文") }
            return
        }
        val quote = state.selectionText
        if (quote.isBlank()) return
        val span = chapters.firstOrNull { it.index == selection.chapterIndex } ?: return
        val absolute = span.startChar + selection.start
        viewModelScope.launch {
            val context = runCatching { noteContextFor(selection.chapterIndex, absolute, quote) }.getOrNull()
            gateway.saveNote(
                note.copy(
                    position = ReadingPosition(selection.chapterIndex, absolute),
                    quote = quote,
                    contextBefore = context?.before.orEmpty(),
                    contextAfter = context?.after.orEmpty(),
                    locateState = LocateState.RESOLVED,
                ),
            )
            _state.update {
                it.copy(
                    relocatingNoteId = null,
                    selection = null,
                    selectionText = "",
                    message = "已把这条笔记移到新的位置",
                )
            }
        }
    }

    fun beginNoteFromSelection() {
        val state = _state.value
        val selection = state.selection ?: return
        val quote = state.selectionText
        if (quote.isBlank()) return
        val span = chapters.firstOrNull { it.index == selection.chapterIndex } ?: return
        _state.update {
            it.copy(
                noteDraft = NoteDraft(
                    chapterIndex = selection.chapterIndex,

                    charOffset = span.startChar + selection.start,
                    quote = quote,
                ),
                selection = null,
                selectionText = "",
            )
        }
    }

    fun editNote(note: Note) {
        _state.update {
            it.copy(
                noteDraft = NoteDraft(
                    chapterIndex = note.position.chapterIndex,
                    charOffset = note.position.charOffset,
                    quote = note.quote,
                    content = note.content,
                    editingId = note.id,
                ),
            )
        }
    }

    fun updateNoteDraft(content: String) {
        _state.update { st ->
            st.noteDraft?.let { st.copy(noteDraft = it.copy(content = content)) } ?: st
        }
    }

    fun saveNoteDraft() {
        val draft = _state.value.noteDraft ?: return
        val content = draft.content.trim()
        if (content.isEmpty()) return
        viewModelScope.launch {

            val createdAt = draft.editingId
                ?.let { id -> _state.value.notes.firstOrNull { it.id == id }?.createdAt }
                ?: clock()

            val context = runCatching {
                noteContextFor(draft.chapterIndex, draft.charOffset, draft.quote)
            }.getOrNull()
            gateway.saveNote(
                Note(
                    id = draft.editingId ?: newId(),
                    bookId = bookId,
                    position = ReadingPosition(draft.chapterIndex, draft.charOffset),
                    quote = draft.quote,
                    contextBefore = context?.before.orEmpty(),
                    contextAfter = context?.after.orEmpty(),
                    content = content,

                    locateState = LocateState.RESOLVED,
                    createdAt = createdAt,
                ),
            )
            _state.update { it.copy(noteDraft = null, message = "已保存笔记") }
        }
    }

    private suspend fun noteContextFor(chapterIndex: Int, charOffset: Int, quote: String): NoteRelocator.Context? {
        val span = chapters.firstOrNull { it.index == chapterIndex } ?: return null
        val s = session ?: return null
        val text = withContext(readerDispatcher) { s.contentOf(chapterIndex).text }
        val local = (charOffset - span.startChar).coerceIn(0, text.length)
        return NoteRelocator.contextAround(text, local, local + quote.length)
    }

    fun discardNoteDraft() = _state.update { it.copy(noteDraft = null) }

    fun deleteNote(noteId: String) {
        val note = _state.value.notes.firstOrNull { it.id == noteId } ?: return
        viewModelScope.launch {
            gateway.deleteNote(noteId)
            _state.update { it.copy(undo = UndoAction("已删除笔记", note)) }
        }
    }

    fun deleteBookmark(bookmarkId: String) {
        val bookmark = _state.value.bookmarks.firstOrNull { it.id == bookmarkId } ?: return
        viewModelScope.launch {
            gateway.deleteBookmark(bookmarkId)
            _state.update { it.copy(undo = UndoAction("已删除书签", bookmark = bookmark)) }
        }
    }

    fun undoDelete() {
        val action = _state.value.undo ?: return
        viewModelScope.launch {
            action.note?.let { gateway.saveNote(it) }
            action.bookmark?.let { gateway.addBookmark(it) }

            if (action.finishedMark) {
                gateway.setReadState(bookId, ReadState.UNREAD)
                _state.update { it.copy(undo = null, finished = false, message = "已改回未读完") }
                return@launch
            }
            _state.update { it.copy(undo = null) }
        }
    }

    fun dismissUndo() = _state.update { it.copy(undo = null) }

    fun degradeCurl() {
        if (_state.value.style.turnMode == PageTurnMode.CURL && !_state.value.curlDegraded) {

            _state.update {
                it.copy(curlDegraded = true, message = "仿真翻页持续掉帧，本次已改用覆盖翻页")
            }
        }
    }

    fun toggleBookmark() {
        viewModelScope.launch {
            val frame = _state.value.frame ?: return@launch
            val existing = bookmarks.firstOrNull {
                it.position.chapterIndex == frame.chapterIndex && frame.contains(it.position.charOffset)
            }
            if (existing != null) {
                gateway.deleteBookmark(existing.id)
                _state.update { it.copy(message = "已删除书签") }
            } else {

                val anchor = runCatching { bookmarkAnchorFor(frame) }.getOrNull()
                gateway.addBookmark(
                    Bookmark(
                        id = newId(),
                        bookId = bookId,
                        position = ReadingPosition(frame.chapterIndex, frame.startChar),
                        chapterTitle = frame.chapterTitle,
                        createdAt = clock(),
                        quote = anchor?.quote.orEmpty(),
                        contextBefore = anchor?.before.orEmpty(),
                        contextAfter = anchor?.after.orEmpty(),
                    ),
                )
                _state.update { it.copy(message = "已添加书签") }
            }
        }
    }

    private data class BookmarkAnchor(val quote: String, val before: String, val after: String)

    private suspend fun bookmarkAnchorFor(frame: ReaderFrame): BookmarkAnchor? {

        val from = (frame.startChar - frame.chapterStart).coerceIn(0, frame.text.length)
        val quote = frame.text.substring(from).take(Bookmark.QUOTE_CHARS)

        if (quote.length < Bookmark.MIN_QUOTE_CHARS) return null
        val context = noteContextFor(frame.chapterIndex, frame.startChar, quote) ?: return BookmarkAnchor(quote, "", "")
        return BookmarkAnchor(quote, context.before, context.after)
    }

    fun relocateBookmarkToCurrentPage(bookmarkId: String) {
        val state = _state.value
        val mark = state.bookmarks.firstOrNull { it.id == bookmarkId } ?: return
        val frame = state.frame ?: return
        viewModelScope.launch {
            val anchor = runCatching { bookmarkAnchorFor(frame) }.getOrNull()
            gateway.saveBookmark(
                mark.copy(
                    position = ReadingPosition(frame.chapterIndex, frame.startChar),
                    chapterTitle = frame.chapterTitle,
                    quote = anchor?.quote.orEmpty(),
                    contextBefore = anchor?.before.orEmpty(),
                    contextAfter = anchor?.after.orEmpty(),
                    locateState = LocateState.RESOLVED,
                ),
            )
            _state.update { it.copy(message = "已把书签移到当前页") }
        }
    }

    fun setStyle(style: ReaderStyle) {
        val normalized = style.normalized()
        val old = _state.value.style
        if (normalized == old) return

        val repaginate = ReaderRelayout.of(old, normalized)
        val leftScroll = old.turnMode == PageTurnMode.SCROLL && normalized.turnMode != PageTurnMode.SCROLL
        if (leftScroll) _scroll.value = null

        val autoReadNeedsRestart = normalized.autoReadLevel != old.autoReadLevel ||
            normalized.turnMode != old.turnMode

        _state.update { it.copy(style = normalized) }
        if (autoReadNeedsRestart && _state.value.autoReadOn) autoRead.restartTimer()
        viewModelScope.launch {
            gateway.saveStyle(bookId, normalized)
            when {
                repaginate != Repaginate.NONE ->
                    runCatching { relayout(force = repaginate == Repaginate.GLYPH) }.onFailure { fail(it.message) }
                normalized.turnMode == PageTurnMode.SCROLL && _scroll.value == null ->
                    runCatching { refreshScrollWindow(position, isInitial = true) }

                leftScroll ->
                    runCatching { render(position) }.onFailure { fail(it.message) }
                else -> Unit
            }
        }
    }

    fun setFontSize(sp: Float) = setStyle(_state.value.style.copy(fontSizeSp = sp))

    fun setLineHeight(multiplier: Float) = setStyle(_state.value.style.copy(lineHeightMultiplier = multiplier))

    fun setTurnMode(mode: PageTurnMode) = setStyle(_state.value.style.copy(turnMode = mode))

    fun cycleTheme() = setStyle(_state.value.style.copy(themeMode = _state.value.style.themeMode.next()))

    fun toggleDayNight(currentlyDark: Boolean) = setStyle(
        _state.value.style.copy(
            themeMode = if (currentlyDark) ReaderThemeMode.DAY else ReaderThemeMode.NIGHT,
        ),
    )

    fun setPerBookStyle(perBook: Boolean) {
        val current = _state.value.style
        _state.update { it.copy(perBookStyle = perBook) }
        viewModelScope.launch {
            gateway.setPerBookStyle(bookId, perBook, current)
            _state.update {
                it.copy(
                    message = if (perBook) "本书排版已独立，改动只影响这本书" else "本书已恢复跟随全局排版",
                )
            }
        }
    }

    fun resetStyleToGlobal() {
        viewModelScope.launch {
            gateway.resetStyleToGlobal(bookId)
            val global = gateway.loadStyle(bookId).normalized()
            _state.update { it.copy(perBookStyle = false) }
            setStyle(global)
            _state.update { it.copy(message = "本书已恢复跟随全局排版") }
        }
    }

    fun applyPreset(id: ReaderPresetId) {
        val preset = _state.value.presets[id] ?: id.style
        setStyle(preset)
        _state.update { it.copy(message = "已套用「${id.label}」") }
    }

    fun savePreset(id: ReaderPresetId) {
        val current = _state.value.style
        _state.update { it.copy(presets = it.presets + (id to current)) }
        viewModelScope.launch {
            gateway.savePreset(id, current)
            _state.update { it.copy(message = "已把当前排版存为「${id.label}」") }
        }
    }

    fun resetPreset(id: ReaderPresetId) {
        _state.update { it.copy(presets = it.presets + (id to id.style)) }
        viewModelScope.launch {
            gateway.resetPreset(id)
            _state.update { it.copy(message = "「${id.label}」已恢复出厂排版") }
        }
    }

    private fun requestSave() {

        saveJob?.cancel()
        saveJob = viewModelScope.launch { persist() }
    }

    fun saveNow() {
        saveJob?.cancel()
        runBlocking(Dispatchers.IO) { runCatching { persist() } }
    }

    fun repaginateNow() {
        viewModelScope.launch {

            session?.dropCache()
            runCatching { relayout(force = true) }
                .onFailure { fail(it.message) }
                .onSuccess { _state.update { s -> s.copy(message = "已重新分页") } }
        }
    }

    private suspend fun persist() {
        val s = session ?: return
        val current = _state.value
        val virtualPage = current.frame?.virtualPage ?: return
        runCatching {
            gateway.saveProgress(bookId, position, s.percentIntOf(position.charOffset), virtualPage)
        }
    }

    override fun onCleared() {

        saveJob?.cancel()

        stopSessionTicker()

        ownedReaderDispatcher?.close()
        super.onCleared()
    }

    private fun normalize(target: ReadingPosition): ReadingPosition {
        if (chapters.isEmpty()) return target
        val byIndex = chapters.firstOrNull { it.index == target.chapterIndex }
        val span = byIndex ?: chapters.lastOrNull { it.startChar <= target.charOffset } ?: chapters.first()
        val offset = target.charOffset.coerceIn(span.startChar, maxOf(span.startChar, span.endChar - 1))
        return ReadingPosition(span.index, offset)
    }

    private class SwappableMeasurer : TextMeasurer {
        var delegate: TextMeasurer? = null

        override fun fitChars(text: CharSequence, start: Int, end: Int, maxWidthPx: Float): Int =
            delegate?.fitChars(text, start, end, maxWidthPx) ?: 1
    }

    private companion object {

        const val OPEN_TIMEOUT_MS = 60_000L

        const val SEARCH_HIGHLIGHT_MS = 3_000L

        const val SEARCH_PROGRESS_STEP = 0.01f

        val FALLBACK_VIEWPORT = ViewportSpec(
            widthPx = 1080f,
            heightPx = 1920f,
            density = 2.75f,
            fontScale = 1f,
        )
    }
}

internal fun newReaderDispatcher(): ExecutorCoroutineDispatcher =
    Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "iread-paginator").apply { isDaemon = true }
    }.asCoroutineDispatcher()

class ReaderOpenException(message: String) : Exception(message)

internal fun ReaderImages.asChapterImages(): ChapterImages =
    ChapterImages { chapterIndex, offsetInChapter ->
        refAt(chapterIndex, offsetInChapter)?.aspect
    }
