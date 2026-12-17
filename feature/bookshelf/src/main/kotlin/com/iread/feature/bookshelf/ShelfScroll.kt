package com.iread.feature.bookshelf

import com.iread.core.designsystem.component.GlyphChevronUp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadSpacing

@Composable
internal fun ShelfBackToTop(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(IReadColor.ContentCard)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        GlyphChevronUp(contentDescription = "回到顶部", tint = IReadColor.TextPrimary)
    }
}

@Composable
internal fun BoxScope.ShelfScrollAffordances(
    isGrid: Boolean,
    selectionMode: Boolean,
    gridState: LazyGridState,
    listState: LazyListState,
    onBackToTop: () -> Unit,
) {
    val scrolled by remember(isGrid, gridState, listState) {
        derivedStateOf {
            if (isGrid) {
                gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0
            } else {
                listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
            }
        }
    }
    val itemCount by remember(isGrid, gridState, listState) {
        derivedStateOf {
            if (isGrid) gridState.layoutInfo.totalItemsCount else listState.layoutInfo.totalItemsCount
        }
    }

    if (!selectionMode && itemCount > 0) {
        ShelfFastScroll(
            isGrid = isGrid,
            gridState = gridState,
            listState = listState,
            totalItems = itemCount,
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
    if (!selectionMode && scrolled) {
        ShelfBackToTop(
            onClick = onBackToTop,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = IReadSpacing.lg, bottom = IReadSpacing.lg),
        )
    }
}

@Composable
internal fun ShelfFastScroll(
    isGrid: Boolean,
    gridState: LazyGridState,
    listState: LazyListState,
    totalItems: Int,
    modifier: Modifier = Modifier,
) {
    if (totalItems <= 0) return
    val scope = rememberCoroutineScope()
    Box(
        modifier = modifier
            .width(FAST_SCROLL_WIDTH_DP)
            .fillMaxHeight()
            .pointerInput(totalItems, isGrid) {
                fun jumpTo(fraction: Float) {
                    val index = (fraction * totalItems).toInt().coerceIn(0, totalItems - 1)
                    scope.launch {
                        if (isGrid) gridState.scrollToItem(index) else listState.scrollToItem(index)
                    }
                }
                detectVerticalDragGestures(
                    onDragStart = { offset -> jumpTo(offset.y / size.height) },
                    onVerticalDrag = { change, _ -> jumpTo(change.position.y / size.height) },
                )
            },
    )
}
