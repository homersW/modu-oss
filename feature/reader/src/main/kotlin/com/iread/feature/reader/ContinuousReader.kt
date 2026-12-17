package com.iread.feature.reader

import com.iread.core.model.ReaderStyle
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.iread.core.designsystem.token.ReaderPalette
import com.iread.core.model.Note
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun ContinuousReader(
    window: ReaderViewModel.ScrollWindow,
    style: ReaderStyle,
    metrics: ReaderMetrics,
    palette: ReaderPalette,
    onVisibleFrame: (ReaderFrame) -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,

    autoScrollDpPerSec: Float = 0f,

    onAutoScrollFinished: () -> Unit = {},

    highlight: ReaderViewModel.SearchHighlight? = null,

    notes: List<Note> = emptyList(),

    selection: ReaderSelection? = null,

    onLongPressAt: (ReaderFrame, Int) -> Unit = { _, _ -> },
    onDragHandle: (SelectionHandle, Int) -> Unit = { _, _ -> },
    onClearSelection: () -> Unit = {},
    onCopy: () -> Unit = {},
    onSearch: () -> Unit = {},
    onNote: () -> Unit = {},
    onShare: () -> Unit = {},

    noteLabel: String = "笔记",

    onImageTap: (String) -> Unit = {},
) {
    val density = LocalDensity.current
    val listState = rememberLazyListState()

    val autoScrollDensity = LocalDensity.current
    LaunchedEffect(autoScrollDpPerSec) {
        if (autoScrollDpPerSec <= 0f) return@LaunchedEffect
        val pxPerSecond = with(autoScrollDensity) { autoScrollDpPerSec.dp.toPx() }
        var lastFrame = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val seconds = (now - lastFrame) / 1_000_000_000f
            lastFrame = now
            val consumed = listState.scrollBy(pxPerSecond * seconds)
            if (consumed == 0f) {
                onAutoScrollFinished()
                break
            }
        }
    }
    val selectionActive = selection != null

    val hitPaint = remember(style.font, metrics.fontSizePx, density.density, density.fontScale) {
        ReaderPaint.create(style, density.density, density.fontScale, 0xFF000000.toInt())
    }

    LaunchedEffect(window.generation) {
        if (window.initialIndex >= 0) listState.scrollToItem(window.initialIndex)
    }

    LaunchedEffect(listState, window.generation) {
        snapshotFlow { listState.firstVisibleItemIndex }
            .distinctUntilChanged()
            .collect { index -> window.frames.getOrNull(index)?.let(onVisibleFrame) }
    }

    LazyColumn(
        state = listState,

        contentPadding = PaddingValues(top = with(density) { metrics.padTop.toDp() }),
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = bottomInset)

            .pointerInput(window.generation, selectionActive) {
                detectTapGestures { if (selectionActive) onClearSelection() else onTap() }
            },
    ) {
        items(window.frames, key = { it.key }) { frame ->

            Box(
                modifier = Modifier
                    .fillMaxWidth()

                    .height(with(density) { (frame.lines.size * metrics.effectiveLineHeightPx).toDp() })
                    .pointerInput(frame.key, selectionActive) {
                        detectTapGestures(
                            onTap = { position ->
                                if (selectionActive) {
                                    onClearSelection()
                                } else {

                                    val key = frame.imageKeyAt(metrics, position.x, position.y, topInsetPx = 0f)
                                    if (key != null) onImageTap(key) else onTap()
                                }
                            },
                            onLongPress = { position ->
                                onLongPressAt(
                                    frame,
                                    frame.offsetAt(hitPaint, metrics, style, position.x, position.y, topInsetPx = 0f),
                                )
                            },
                        )
                    },
            ) {

                val pageHighlights = remember(frame, highlight) { highlight.rangesFor(frame) }
                val pageNoteMarks = remember(frame, notes) { notes.marksFor(frame) }
                ReaderPageCanvas(
                    frame = frame,
                    style = style,
                    metrics = metrics,
                    textColor = palette.text,
                    backgroundColor = palette.background,

                    topInsetPx = 0f,
                    highlights = pageHighlights,
                    noteMarks = pageNoteMarks,
                    modifier = Modifier.fillMaxSize(),
                )

                if (selection != null && selection.chapterIndex == frame.chapterIndex &&
                    frame.contains(frame.chapterStart + selection.start)
                ) {
                    ReaderSelectionLayer(
                        frame = frame,
                        selection = selection,
                        style = style,
                        metrics = metrics,
                        palette = palette,
                        onDragHandle = onDragHandle,
                        onCopy = onCopy,
                        onSearch = onSearch,
                        onNote = onNote,
                        noteLabel = noteLabel,
                        onShare = onShare,
                        topInsetPx = 0f,
                    )
                }
            }
        }
    }
}
