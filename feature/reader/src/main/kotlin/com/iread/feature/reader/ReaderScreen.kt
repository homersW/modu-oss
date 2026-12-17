package com.iread.feature.reader

import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import com.iread.core.designsystem.component.GlyphMore
import com.iread.core.designsystem.component.GlyphSearch
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.delay
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import com.iread.core.data.export.AnnotationFormat
import com.iread.core.designsystem.theme.IReadTheme
import com.iread.core.designsystem.token.IReadSize
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadType
import com.iread.core.designsystem.token.ReaderBehavior
import com.iread.core.designsystem.token.ReaderPalette
import com.iread.core.model.LocateState
import com.iread.core.model.PageTurnMode
import com.iread.core.model.PageNumberStyle
import com.iread.core.model.ReaderStyle
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 全屏阅读页。 */
@Composable
fun ReaderScreen(
    bookId: String,
    gateway: ReaderGateway,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},

    onBookOpened: ((com.iread.core.model.OpenTrace) -> Unit)? = null,
) {
    val density = LocalDensity.current
    val systemDark = isSystemInDarkTheme()

    val viewModel: ReaderViewModel = viewModel(key = bookId) {
        ReaderViewModel(
            bookId = bookId,
            gateway = gateway,

            measurerFactory = { style -> ReaderPaint.measurer(style, density.density, density.fontScale) },

            titleMeasurerFactory = { style ->
                ReaderPaint.measurer(style, density.density, density.fontScale, bold = true)
            },
            onBookOpened = onBookOpened,
        )
    }
    val state by viewModel.state.collectAsState()
    val scrollWindow by viewModel.scroll.collectAsState()

    val dark = state.style.themeMode.isDark(systemDark)

    val palette = ReaderPalette.of(state.style.paletteId(dark))

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(state.search.query, state.panel) {
        if (state.panel != ReaderPanel.SEARCH) return@LaunchedEffect
        if (state.search.query.isNotBlank()) delay(SEARCH_TYPING_DEBOUNCE_MS)
        viewModel.submitSearch()
    }

    val onCopySelection: () -> Unit = {
        clipboard.setText(AnnotatedString(state.selectionText))
        viewModel.clearSelection()
        viewModel.showMessage("已复制")
    }
    val onSearchSelection: () -> Unit = {
        val query = searchQueryOf(state.selectionText)
        viewModel.clearSelection()
        viewModel.setSearchQuery(query)
        viewModel.openPanel(ReaderPanel.SEARCH)
        viewModel.submitSearch()
    }

    val relocatingNoteId = state.relocatingNoteId
    val noteActionLabel = if (relocatingNoteId != null) "校正到此" else "笔记"
    val onNoteSelection: () -> Unit = {
        if (relocatingNoteId != null) viewModel.applyNoteRelocation() else viewModel.beginNoteFromSelection()
    }
    val onShareSelection: () -> Unit = {
        context.shareToSystem(
            shareTextOf(
                text = state.selectionText,
                bookTitle = state.bookTitle,
                chapterTitle = state.chapterTitle,
            ),
        )
    }

    var exportDialog by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<ReaderViewModel.PendingExport?>(null) }
    val scope = rememberCoroutineScope()

    val writeExport: (Uri?) -> Unit = { uri ->
        val payload = pendingExport

        pendingExport = null
        if (uri != null && payload != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use {
                            it.write(payload.content.toByteArray(Charsets.UTF_8))
                        } ?: error("输出流打不开")
                    }.isSuccess
                }
                viewModel.showMessage(if (ok) "已导出 ${payload.fileName}" else "导出失败：无法写入所选位置")
            }
        }
    }
    val exportMarkdownLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(AnnotationFormat.MARKDOWN.mimeType),
    ) { uri -> writeExport(uri) }
    val exportTextLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(AnnotationFormat.PLAIN_TEXT.mimeType),
    ) { uri -> writeExport(uri) }

    var noteBubbleRange by remember { mutableStateOf<IntRange?>(null) }

    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    var sidePadding by remember { mutableStateOf(0.dp) }

    var contentWidthPx by remember { mutableStateOf(0f) }

    val topInsetPx = WindowInsets.safeDrawing.only(WindowInsetsSides.Top)
        .getTop(density).toFloat()

    val metrics = remember(state.style, contentWidthPx, viewportSize.height, density.density, density.fontScale, topInsetPx) {
        readerMetrics(
            style = state.style,
            widthPx = if (contentWidthPx > 0f) contentWidthPx else PLACEHOLDER_WIDTH_PX,
            heightPx = if (viewportSize.height > 0) viewportSize.height.toFloat() else PLACEHOLDER_HEIGHT_PX,
            density = density.density,
            fontScale = density.fontScale,
            extraTopInsetPx = topInsetPx,
        )
    }

    val horizontalPaging = state.effectiveTurnMode.isHorizontal
    LaunchedEffect(
        viewportSize,
        state.style.fontSizeSp,
        state.style.landscapeDoublePage,
        horizontalPaging,
        density.density,
    ) {
        if (viewportSize.width <= 0) return@LaunchedEffect
        val columns = com.iread.core.model.AdaptiveLayout.readerColumns(
            viewportWidthPx = viewportSize.width.toFloat(),
            density = density.density,
            fontSizeSp = state.style.fontSizeSp,

            doublePageEnabled = state.style.landscapeDoublePage && horizontalPaging,

            viewportHeightPx = viewportSize.height.toFloat(),
        )
        val totalWidthPx = if (columns.spread) {
            columns.columnWidthPx * 2f +
                with(density) { com.iread.core.model.AdaptiveLayout.SPREAD_GUTTER_DP.dp.toPx() }
        } else {
            columns.columnWidthPx
        }
        sidePadding = with(density) {
            ((viewportSize.width - totalWidthPx) / 2f).coerceAtLeast(0f).toDp()
        }

        contentWidthPx = columns.columnWidthPx
        viewModel.onViewport(
            widthPx = columns.columnWidthPx,
            heightPx = viewportSize.height.toFloat(),
            density = density.density,
            fontScale = density.fontScale,
            spread = columns.spread,
            topInsetPx = topInsetPx,

            force = true,
        )
    }

    var interactionTick by remember { mutableIntStateOf(0) }
    val onUserInteraction: () -> Unit = {
        interactionTick++
        viewModel.noteUserInteraction()
    }

    LaunchedEffect(state.barsVisible, state.panel, interactionTick, state.seekPreview) {
        if (!state.barsVisible || state.panel != ReaderPanel.NONE) return@LaunchedEffect
        if (state.seekPreview != null) return@LaunchedEffect
        delay(ReaderBehavior.TOOLBAR_AUTO_HIDE_MS)
        viewModel.hideBars()
    }

    BackHandler(enabled = state.panel != ReaderPanel.NONE || state.barsVisible) {
        if (state.panel != ReaderPanel.NONE) viewModel.closePanel() else viewModel.hideBars()
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.flushSession()
            viewModel.saveNow()
        }
    }

    var foreground by remember { mutableStateOf(true) }
    DisposableEffect(Unit) {

        val lifecycle = (context.findActivity() as? LifecycleOwner)?.lifecycle
        foreground = lifecycle?.currentState?.isAtLeast(Lifecycle.State.STARTED) ?: true
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> foreground = true
                Lifecycle.Event.ON_STOP -> foreground = false
                else -> Unit
            }
        }
        lifecycle?.addObserver(observer)
        onDispose { lifecycle?.removeObserver(observer) }
    }

    val bodyVisible = state.phase == ReaderViewModel.Phase.READY &&
        state.panel == ReaderPanel.NONE &&
        state.noteDraft == null
    LaunchedEffect(foreground, bodyVisible) {
        viewModel.setSessionVisible(foreground && bodyVisible)
    }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val imageProvider = rememberReaderImages(state.images)

    var zoomedImage by remember { mutableStateOf<String?>(null) }

    val view = LocalView.current
    DisposableEffect(dark, state.style.statusBarAlwaysVisible) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.apply {

            if (state.style.statusBarAlwaysVisible) {
                show(WindowInsetsCompat.Type.statusBars())
            } else {
                hide(WindowInsetsCompat.Type.statusBars())
            }
            hide(WindowInsetsCompat.Type.navigationBars())

            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

            isAppearanceLightStatusBars = !dark
        }

        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())

            controller?.isAppearanceLightStatusBars = !systemDark

        }
    }

    DisposableEffect(state.style.keepScreenOn) {

        val window = view.context.findActivity()?.window
        if (state.style.keepScreenOn) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    IReadTheme(darkTheme = dark) {

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background),
    ) {
    Box(
        modifier = Modifier
            .fillMaxSize()

            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal),
            )

            .onSizeChanged { size -> viewportSize = size }
            .focusRequester(focusRequester)
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || !state.style.volumeKeyPaging) {
                    return@onPreviewKeyEvent false
                }
                when (event.key) {

                    Key.VolumeUp -> { viewModel.previousPage(); true }
                    Key.VolumeDown -> { viewModel.nextPage(); true }
                    else -> false
                }
            }
            .focusable(),
    ) {
        when {
            state.phase == ReaderViewModel.Phase.ERROR -> ReaderErrorState(
                message = state.errorMessage.orEmpty(),
                palette = palette,
                onRetry = viewModel::retry,
                onBack = onBack,
                modifier = Modifier.align(Alignment.Center),
            )

            state.frame == null || viewportSize == IntSize.Zero -> ReaderLoadingState(
                palette = palette,
                text = state.loadingStage,
                modifier = Modifier.align(Alignment.Center),
            )

            else -> CompositionLocalProvider(LocalReaderImages provides imageProvider) {

                if (sidePadding > 0.dp) {
                    val stripPx = with(density) { sidePadding.toPx() }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(stripPx) {
                                detectTapGestures { offset ->
                                    when {
                                        offset.x < stripPx -> viewModel.previousPage()
                                        offset.x > size.width - stripPx -> viewModel.nextPage()
                                    }
                                }
                            },
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = sidePadding),
                ) {
                    val window = scrollWindow
                    val scrollMode = state.effectiveTurnMode == PageTurnMode.SCROLL

                    if (scrollMode && window != null) {

                        val bottomInset by animateDpAsState(
                            targetValue = if (state.barsVisible) {
                                READER_BOTTOM_BAR_HEIGHT
                            } else {
                                READER_INFO_LINE_RESERVE
                            },
                            label = "scrollBottomInset",
                        )
                        ContinuousReader(
                            window = window,
                            style = state.style,
                            metrics = metrics,
                            palette = palette,
                            onVisibleFrame = viewModel::onScrolledTo,
                            onTap = {
                                onUserInteraction()

                                if (state.autoReadOn) {
                                    viewModel.setAutoRead(false)
                                } else if (state.barsVisible) {
                                    viewModel.hideBars()
                                } else {
                                    viewModel.showBars()
                                }
                            },
                            bottomInset = bottomInset,

                            autoScrollDpPerSec = state.style.autoReadLevel.let { level ->
                                val speed = ReaderStyle.AUTO_READ_SCROLL_DP_PER_SEC[
                                    level.coerceIn(1, ReaderStyle.AUTO_READ_SCROLL_DP_PER_SEC.size) - 1
                                ]
                                if (state.autoReadOn && state.panel == ReaderPanel.NONE) speed else 0f
                            },
                            onAutoScrollFinished = {

                                if (state.autoReadOn) {
                                    viewModel.setAutoRead(false, message = "已到末尾，自动阅读停止")
                                }
                            },
                            highlight = state.highlight,
                            notes = state.notes,
                            selection = state.selection,
                            onLongPressAt = { frame, offset ->

                                val range = sentenceRangeAt(frame.text, offset)
                                viewModel.selectRange(frame.chapterIndex, range.first, range.last + 1)
                                viewModel.hideBars()
                            },
                            onDragHandle = viewModel::dragSelection,
                            onClearSelection = viewModel::clearSelection,
                            onCopy = onCopySelection,
                            onSearch = onSearchSelection,
                            onNote = onNoteSelection,
                            onShare = onShareSelection,
                            noteLabel = noteActionLabel,
                            onImageTap = { zoomedImage = it },
                        )
                    } else {
                        ReaderPager(
                            state = state,
                            palette = palette,
                            metrics = metrics,
                            onNext = {
                                onUserInteraction()
                                viewModel.nextPage()
                            },
                            onPrevious = {
                                onUserInteraction()
                                viewModel.previousPage()
                            },
                            onCenterTap = {
                                onUserInteraction()
                                if (state.barsVisible) viewModel.hideBars() else viewModel.showBars()
                            },
                            onUserInteraction = onUserInteraction,
                            selectionActive = state.selection != null,
                            onNoteBubbleClick = { range -> noteBubbleRange = range },
                            onLongPressAt = { chapterIndex, offset ->

                                val frame = listOfNotNull(state.frame, state.rightFrame)
                                    .firstOrNull { it.chapterIndex == chapterIndex }
                                if (frame != null) {
                                    val range = sentenceRangeAt(frame.text, offset)
                                    viewModel.selectRange(frame.chapterIndex, range.first, range.last + 1)
                                    viewModel.hideBars()
                                }
                            },
                            onClearSelection = viewModel::clearSelection,
                            onCurlSlow = viewModel::degradeCurl,
                            onImageTap = { zoomedImage = it },

                            leftHandMode = state.style.singleHandMode && state.style.leftHandMode,
                            pullDownBookmarkEnabled = state.style.pullDownBookmark,
                            onPullDownBookmark = {
                                onUserInteraction()

                                viewModel.toggleBookmark()
                            },
                        )
                    }
                }

                if (!state.barsVisible && state.frame != null && state.selection == null) {
                    val info = state.style

                    if (info.showImmersiveInfo &&
                        (info.showChapterHint || info.showPageNumber || info.showClock || info.showBattery)
                    ) {
                        ReaderInfoLine(
                            chapterTitle = state.chapterTitle,
                            progressLabel = progressLabel(state),
                            showChapterHint = info.showChapterHint,
                            showPageNumber = info.showPageNumber,
                            showClock = info.showClock,
                            showBattery = info.showBattery,
                            palette = palette,
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = IReadSpacing.md),
                        )
                    }
                }

                ReaderOverlays(style = state.style)

                val selection = state.selection

                val overlaySelection = state.effectiveTurnMode != PageTurnMode.SCROLL || scrollWindow == null
                val spreadPx = with(density) {
                    com.iread.core.model.AdaptiveLayout.SPREAD_GUTTER_DP.dp.toPx()
                }
                val leftFrame = state.frame
                val rightFrame = state.rightFrame

                fun fitOf(frame: ReaderFrame?, range: ReaderSelection?): FrameSelectionFit? {
                    if (frame == null || range == null) return null
                    if (frame.chapterIndex != range.chapterIndex) return null
                    return fitSelectionToFrame(
                        chapterStart = frame.chapterStart,
                        frameStartChar = frame.startChar,
                        frameEndChar = frame.endChar,
                        selectionStart = range.start,
                        selectionEnd = range.end,
                    )
                }

                fun covers(frame: ReaderFrame?, range: ReaderSelection?): Boolean =
                    fitOf(frame, range)?.covers == true

                fun holdsStart(frame: ReaderFrame?, range: ReaderSelection?): Boolean =
                    fitOf(frame, range)?.holdsStart == true

                fun holdsEnd(frame: ReaderFrame?, range: ReaderSelection?): Boolean =
                    fitOf(frame, range)?.holdsEnd == true

                val selectionPaint = remember(state.style, metrics, density.density, density.fontScale) {
                    ReaderPaint.create(state.style, density.density, density.fontScale, 0xFF000000.toInt())
                }
                val mapHandleOffset: (Float, Float) -> Int = { x, y ->
                    val target = when {
                        rightFrame != null && x > contentWidthPx + spreadPx -> rightFrame
                        x <= contentWidthPx -> leftFrame

                        rightFrame != null && x > contentWidthPx + spreadPx / 2f -> rightFrame
                        else -> leftFrame
                    }
                    val localX = if (target != null && target.key == rightFrame?.key) {
                        x - contentWidthPx - spreadPx
                    } else {
                        x
                    }
                    target?.offsetAt(selectionPaint, metrics, state.style, localX, y) ?: 0
                }

                if (overlaySelection && selection != null) {
                    val rightIsVisible = covers(rightFrame, selection) &&
                        rightFrame?.key != leftFrame?.key
                    val leftIsVisible = covers(leftFrame, selection)

                    val layers = handleLayers(
                        leftVisible = leftIsVisible,
                        rightVisible = rightIsVisible,
                        leftHoldsStart = holdsStart(leftFrame, selection),
                        leftHoldsEnd = holdsEnd(leftFrame, selection),
                        rightHoldsStart = holdsStart(rightFrame, selection),
                        rightHoldsEnd = holdsEnd(rightFrame, selection),
                    )

                    if (leftIsVisible && leftFrame != null) {
                        ReaderSelectionLayer(
                            frame = leftFrame,
                            leftOffsetPx = 0f,
                            showStartHandle = layers.startOnLeft,
                            showEndHandle = layers.endOnLeft,
                            showBar = layers.barOnLeft,
                            mapHandleOffset = mapHandleOffset,
                            selection = selection,
                            style = state.style,
                            metrics = metrics,
                            palette = palette,
                            onDragHandle = viewModel::dragSelection,
                            onCopy = onCopySelection,
                            onSearch = onSearchSelection,
                            onNote = onNoteSelection,
                            onShare = onShareSelection,
                            noteLabel = noteActionLabel,
                        )
                    }
                    if (rightIsVisible && rightFrame != null) {
                        ReaderSelectionLayer(
                            frame = rightFrame,
                            leftOffsetPx = contentWidthPx + spreadPx,
                            showStartHandle = layers.startOnRight,
                            showEndHandle = layers.endOnRight,
                            showBar = layers.barOnRight,
                            mapHandleOffset = mapHandleOffset,
                            selection = selection,
                            style = state.style,
                            metrics = metrics,
                            palette = palette,
                            onDragHandle = viewModel::dragSelection,
                            onCopy = onCopySelection,
                            onSearch = onSearchSelection,
                            onNote = onNoteSelection,
                            onShare = onShareSelection,
                            noteLabel = noteActionLabel,
                        )
                    }
                }

                zoomedImage?.let { key ->
                    ReaderImageZoom(key = key, palette = palette, onDismiss = { zoomedImage = null })
                }

                AnimatedVisibility(
                    visible = state.barsVisible,
                    enter = slideInVertically { -it },
                    exit = slideOutVertically { -it },

                    modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding(),
                ) {
                    ReaderTopBar(
                        chapterTitle = state.chapterTitle,
                        bookmarked = state.bookmarked,
                        palette = palette,

                        singleHandMode = state.style.singleHandMode,
                        onBack = {
                            viewModel.saveNow()
                            onBack()
                        },
                        onToggleBookmark = {
                            onUserInteraction()
                            viewModel.toggleBookmark()
                        },
                    ) {

                        if (!state.style.singleHandMode) {
                            IconButton(
                                onClick = {
                                    onUserInteraction()
                                    viewModel.togglePanel(ReaderPanel.SEARCH)
                                },
                            ) {
                                GlyphSearch(contentDescription = "在本书内搜索", tint = palette.chromeContent)
                            }
                        }
                        MoreMenu(
                            palette = palette,
                            autoReadOn = state.autoReadOn,
                            autoReadLabel = ReaderStyle.AUTO_READ_LABELS[
                                state.style.autoReadLevel.coerceIn(
                                    1,
                                    ReaderStyle.AUTO_READ_LABELS.size,
                                ) - 1
                            ],
                            onToggleAutoRead = {
                                onUserInteraction()
                                viewModel.toggleAutoRead()
                            },
                            onRepaginate = {
                                onUserInteraction()
                                viewModel.repaginateNow()
                            },
                            onJumpToStart = {
                                onUserInteraction()
                                state.toc.firstOrNull()?.let { viewModel.openChapter(it.chapterIndex) }
                            },

                            onToggleFinished = {
                                onUserInteraction()
                                viewModel.toggleFinished()
                            },
                            finished = state.finished,
                            exportCount = state.bookmarks.size + state.notes.size,
                            onExport = { exportDialog = true },
                        )
                    }
                }

                AnimatedVisibility(
                    visible = state.barsVisible,
                    enter = slideInVertically(tween(ReaderBehavior.TOOLBAR_ANIM_MS)) { it },
                    exit = slideOutVertically(tween(ReaderBehavior.TOOLBAR_ANIM_MS)) { it },
                    modifier = Modifier.align(Alignment.BottomCenter),
                ) {
                    ReaderBottomBar(
                        percent = state.percent,
                        seeking = state.seekPreview,
                        palette = palette,
                        onPreviousChapter = {
                            onUserInteraction()
                            viewModel.previousChapter()
                        },
                        onNextChapter = {
                            onUserInteraction()
                            viewModel.nextChapter()
                        },
                        onPreviewSeek = {
                            onUserInteraction()
                            viewModel.previewSeek(it)
                        },
                        onCommitSeek = {
                            onUserInteraction()
                            viewModel.commitSeek(it)
                        },
                        onCancelSeek = viewModel::cancelSeek,
                        onOpenToc = { viewModel.openSidePanel(SidePanelPage.TOC) },

                        onToggleDayNight = {
                            onUserInteraction()
                            viewModel.toggleDayNight(currentlyDark = palette.dark)
                        },
                        onOpenStyle = { viewModel.togglePanel(ReaderPanel.STYLE) },

                        canPreviousChapter = state.chapterIndex > 0,
                        canNextChapter = state.toc.isEmpty() || state.chapterIndex < state.toc.lastIndex,

                        singleHandMode = state.style.singleHandMode,
                        leftHandMode = state.style.leftHandMode,
                        bookmarked = state.bookmarked,
                        onBack = {
                            viewModel.saveNow()
                            onBack()
                        },
                        onToggleBookmark = {
                            onUserInteraction()
                            viewModel.toggleBookmark()
                        },
                        onSearch = { viewModel.togglePanel(ReaderPanel.SEARCH) },
                    )
                }

                if (state.relocatingNoteId != null) {
                    ReaderRelocationHint(
                        palette = palette,
                        onCancel = viewModel::cancelNoteRelocation,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = if (state.barsVisible) BAR_RESERVED else IReadSpacing.lg),
                    )
                }

                state.message?.let { message ->
                    LaunchedEffect(message) {
                        delay(READER_MESSAGE_MS)
                        viewModel.consumeMessage()
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)

                            .padding(
                                bottom = if (state.undo != null) {
                                    BAR_RESERVED + UNDO_BAR_RESERVED + IReadSpacing.sm
                                } else {
                                    BAR_RESERVED + IReadSpacing.lg
                                },
                            ),
                    ) {
                        ReaderMessage(text = message, palette = palette)
                    }
                }

                if (state.panel == ReaderPanel.SIDE) {
                    ReaderSidePanel(
                        initialPage = state.sidePage,
                        toc = state.toc,

                        currentCharOffset = state.frame?.startChar ?: 0,
                        bookmarks = state.bookmarks,
                        notes = state.notes,
                        palette = palette,
                        onOpenToc = {
                            onUserInteraction()
                            viewModel.openTocEntry(it)
                        },

                        onOpenBookmark = { viewModel.gotoPosition(it.position, anchorAtTop = true) },

                        onRelocateBookmark = { viewModel.relocateBookmarkToCurrentPage(it.id) },

                        onOpenNote = { viewModel.gotoPosition(it.position) },
                        onEditNote = { note ->

                            viewModel.closePanel()
                            viewModel.editNote(note)
                        },
                        onRelocateNote = { note ->
                            viewModel.closePanel()
                            viewModel.beginNoteRelocation(note.id)
                        },
                        onDeleteBookmark = { viewModel.deleteBookmark(it.id) },
                        onDeleteNote = { viewModel.deleteNote(it.id) },

                        undoLabel = state.undo?.label,
                        onUndo = {
                            onUserInteraction()
                            viewModel.undoDelete()
                        },
                        onPageChanged = viewModel::selectSidePage,
                        onDismiss = viewModel::closePanel,
                        tocReversed = state.tocReversed,
                        onToggleTocOrder = viewModel::toggleTocOrder,

                        canEditChapters = state.canEditChapters,
                        rebuilding = state.rebuildingChapters,
                        currentEncodingLabel = state.textEncodings
                            .firstOrNull { it.id == state.currentEncodingId }?.label,
                        onRenameChapter = { entry ->
                            viewModel.closePanel()
                            viewModel.openChapterRename(entry)
                        },
                        onRecognizeChapters = {
                            onUserInteraction()
                            viewModel.recognizeChapters()
                        },
                        onPickEncoding = {
                            viewModel.closePanel()
                            viewModel.openEncodingPicker()
                        },
                    )
                }

                if (state.pickingEncoding) {
                    EncodingPickerSheet(
                        options = state.textEncodings,
                        currentId = state.currentEncodingId,
                        palette = palette,
                        onPick = { viewModel.applyEncoding(it) },
                        onDismiss = viewModel::dismissEncodingPicker,
                    )
                }

                state.editingChapter?.let { entry ->
                    ChapterRenameDialog(
                        entry = entry,
                        palette = palette,
                        onConfirm = { viewModel.renameChapter(it) },
                        onDismiss = viewModel::dismissChapterRename,
                    )
                }
                if (state.panel == ReaderPanel.STYLE) {

                    val spreadHint = remember(
                        viewportSize,
                        state.style.fontSizeSp,
                        state.style.landscapeDoublePage,
                        state.effectiveTurnMode,
                        density,
                    ) {
                        if (viewportSize.width <= 0) {
                            null
                        } else {
                            val w = viewportSize.width / density.density
                            val h = viewportSize.height / density.density
                            val short = minOf(w, h)
                            val cols = com.iread.core.model.AdaptiveLayout.readerColumns(
                                viewportWidthPx = viewportSize.width.toFloat(),
                                density = density.density,
                                fontSizeSp = state.style.fontSizeSp,
                                doublePageEnabled = state.style.landscapeDoublePage &&
                                    state.effectiveTurnMode.isHorizontal,
                                viewportHeightPx = viewportSize.height.toFloat(),
                            )
                            val verdict = when {
                                !state.style.landscapeDoublePage -> "开关已关闭"
                                !state.effectiveTurnMode.isHorizontal -> "滚动模式不分栏"
                                cols.spread ->
                                    "已生效，每列 ${(cols.columnWidthPx / density.density).toInt()}dp"
                                short < com.iread.core.model.AdaptiveLayout.TABLET_SHORT_SIDE_DP ->
                                    "未生效：短边 ${short.toInt()}dp（需 ≥520）"
                                w <= h -> "未生效：竖屏"
                                else -> "未生效：宽 ${w.toInt()}dp（需 ≥860）"
                            }
                            "当前 ${w.toInt()}×${h.toInt()}dp · 字号 " +
                                "${state.style.fontSizeSp.toInt()} → $verdict"
                        }
                    }
                    ReaderStyleSheet(
                        spreadHint = spreadHint,
                        style = state.style,
                        palette = palette,
                        onStyleChange = {
                            onUserInteraction()
                            viewModel.setStyle(it)
                        },
                        onDismiss = viewModel::closePanel,
                        presets = state.presets,
                        onApplyPreset = {
                            onUserInteraction()
                            viewModel.applyPreset(it)
                        },
                        onSavePreset = viewModel::savePreset,
                        onResetPreset = viewModel::resetPreset,
                        perBookStyle = state.perBookStyle,

                        onPerBookStyleChange = { perBook ->
                            onUserInteraction()
                            if (perBook) viewModel.setPerBookStyle(true) else viewModel.resetStyleToGlobal()
                        },

                        autoReadOn = state.autoReadOn,
                        onToggleAutoRead = {
                            onUserInteraction()
                            viewModel.toggleAutoRead()
                        },
                    )
                }
                if (state.panel == ReaderPanel.SEARCH) {
                    ReaderSearchSheet(
                        state = state.search,
                        toc = state.toc,
                        palette = palette,
                        onQueryChange = viewModel::setSearchQuery,
                        onSubmit = {
                            onUserInteraction()
                            viewModel.submitSearch()
                        },
                        onOpenHit = {
                            onUserInteraction()
                            viewModel.openSearchHit(it)
                        },
                        onReturnToOrigin = {
                            onUserInteraction()
                            viewModel.returnToSearchOrigin()
                        },
                        onDismiss = viewModel::closePanel,
                    )
                }

                state.undo?.let { undo ->

                    LaunchedEffect(undo) {
                        delay(UNDO_BAR_MS)
                        viewModel.dismissUndo()
                    }

                    if (state.panel != ReaderPanel.SIDE) ReaderUndoBar(
                        undo = undo,
                        palette = palette,
                        onUndo = {
                            onUserInteraction()
                            viewModel.undoDelete()
                        },
                        onDismiss = viewModel::dismissUndo,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = BAR_RESERVED + IReadSpacing.sm),
                    )
                }

                state.noteDraft?.let { draft ->
                    ReaderNoteEditor(
                        draft = draft,
                        palette = palette,
                        onChange = viewModel::updateNoteDraft,
                        onSave = viewModel::saveNoteDraft,
                        onCancel = viewModel::discardNoteDraft,
                    )
                }

                val bubbleNotes = noteBubbleRange?.let { range ->
                    state.notes.filter {
                        it.position.chapterIndex == state.chapterIndex &&
                            it.locateState == LocateState.RESOLVED &&
                            it.position.charOffset in range
                    }
                }.orEmpty()
                if (noteBubbleRange != null) {
                    AlertDialog(
                        onDismissRequest = { noteBubbleRange = null },
                        title = { Text("这段有 ${bubbleNotes.size} 条笔记", style = IReadType.CardTitle) },
                        text = {
                            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                                bubbleNotes.forEachIndexed { i, note ->
                                    if (i > 0) HorizontalDivider(color = palette.subtle.copy(alpha = 0.3f))
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                noteBubbleRange = null
                                                viewModel.gotoPosition(note.position)
                                            }
                                            .padding(vertical = IReadSpacing.sm),
                                    ) {
                                        if (note.quote.isNotBlank()) {
                                            Text(
                                                text = note.quote,
                                                style = IReadType.Body,
                                                color = palette.chromeContent,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Text(
                                            text = note.content.ifBlank { "（无内容）" },
                                            style = IReadType.Caption,
                                            color = palette.subtle,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(top = IReadSpacing.xxs),
                                        )
                                    }
                                }
                            }
                        },
                        confirmButton = {
                            TextButton(onClick = { noteBubbleRange = null }) { Text("关闭") }
                        },
                    )
                }

                if (exportDialog) {
                    ReaderExportDialog(
                        itemCount = state.bookmarks.size + state.notes.size,
                        onSelect = { format ->
                            exportDialog = false
                            onUserInteraction()
                            val payload = viewModel.buildAnnotationExport(format)
                            if (payload == null) {
                                viewModel.showMessage("还没有书签和笔记")
                            } else {
                                pendingExport = payload
                                when (format) {
                                    AnnotationFormat.MARKDOWN -> exportMarkdownLauncher.launch(payload.fileName)
                                    AnnotationFormat.PLAIN_TEXT -> exportTextLauncher.launch(payload.fileName)
                                }
                            }
                        },
                        onDismiss = { exportDialog = false },
                    )
                }
            }
        }
    }

    val chromeAlpha by animateFloatAsState(
        targetValue = if (state.barsVisible) 1f else 0f,
        animationSpec = tween(ReaderBehavior.TOOLBAR_ANIM_MS),
        label = "statusBarChrome",
    )
    if (chromeAlpha > 0.001f) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(palette.chrome.copy(alpha = chromeAlpha)),
        )
    }
    }
    }
}

private const val SEARCH_TYPING_DEBOUNCE_MS = 120L

private fun progressLabel(state: ReaderViewModel.UiState): String {
    val percent = (state.percent * 100).roundToInt()

    if (state.style.turnMode == PageTurnMode.SCROLL) return "全书 $percent%"
    return when (state.style.pageNumberStyle) {
        PageNumberStyle.CHAPTER_X_OF_Y -> "第 ${state.virtualPage}/${state.pageCount} 页"

        PageNumberStyle.BOOK_N_OF_M -> "全书 $percent%"
        PageNumberStyle.BOOK_PERCENT -> "全书 $percent%"
    }
}

@Composable
private fun MoreMenu(
    palette: ReaderPalette,

    autoReadOn: Boolean,

    autoReadLabel: String,
    onToggleAutoRead: () -> Unit,
    onRepaginate: () -> Unit,
    onJumpToStart: () -> Unit,
    onToggleFinished: () -> Unit,
    finished: Boolean,
    exportCount: Int,
    onExport: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            GlyphMore(contentDescription = "更多操作", tint = palette.chromeContent)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {

            DropdownMenuItem(

                text = {
                    Text(
                        if (autoReadOn) "关闭自动阅读（$autoReadLabel）" else "开启自动阅读 · $autoReadLabel",
                        style = IReadType.Body,
                    )
                },
                onClick = {
                    expanded = false
                    onToggleAutoRead()
                },
            )
            DropdownMenuItem(
                text = { Text("重新分页", style = IReadType.Body) },
                onClick = {
                    expanded = false
                    onRepaginate()
                },
            )
            DropdownMenuItem(
                text = { Text("回到本书开头", style = IReadType.Body) },
                onClick = {
                    expanded = false
                    onJumpToStart()
                },
            )

            DropdownMenuItem(
                text = { Text(if (finished) "取消「已读完」" else "标记为已读完", style = IReadType.Body) },
                onClick = {
                    expanded = false
                    onToggleFinished()
                },
            )

            DropdownMenuItem(
                text = { Text("导出书签与笔记", style = IReadType.Body) },
                enabled = exportCount > 0,
                onClick = {
                    expanded = false
                    onExport()
                },
            )
        }
    }
}

private const val READER_MESSAGE_MS = 2_000L

private const val UNDO_BAR_MS = 5_000L

private val BAR_RESERVED = IReadSize.topBar + IReadSize.readerBottomBar

private val UNDO_BAR_RESERVED = 44.dp

private const val PLACEHOLDER_WIDTH_PX = 1080f
private const val PLACEHOLDER_HEIGHT_PX = 1920f

private fun Context.findActivity(): Activity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return null
}

private fun searchQueryOf(text: String): String = text.replace('\n', ' ').trim().take(20)

private fun shareTextOf(text: String, bookTitle: String, chapterTitle: String): String =
    "「$text」\n——《$bookTitle》$chapterTitle"

private fun Context.shareToSystem(text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    val chooser = Intent.createChooser(send, "分享选中内容")
    if (this !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    startActivity(chooser)
}
