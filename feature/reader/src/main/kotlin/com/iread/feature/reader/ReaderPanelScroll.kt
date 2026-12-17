package com.iread.feature.reader

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadType
import com.iread.core.designsystem.token.ReaderPalette
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
internal fun PanelFastScroll(
    itemCount: Int,
    listState: LazyListState,
    palette: ReaderPalette,
    label: (Int) -> String?,
    modifier: Modifier = Modifier,
    endGutter: Dp = PANEL_EDGE_GUTTER,
) {
    if (itemCount <= FAST_SCROLL_MIN_ITEMS) return

    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    var landing by remember { mutableIntStateOf(0) }
    var shown by remember { mutableStateOf(false) }

    LaunchedEffect(dragging) {
        if (dragging) {
            shown = true
        } else if (shown) {
            delay(FAST_SCROLL_FADE_MS)
            shown = false
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = endGutter)
                .width(FAST_SCROLL_GUTTER)
                .fillMaxHeight(),
        ) {
            val density = LocalDensity.current
            val railHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

            val visibleCount by remember(listState) {
                derivedStateOf { listState.layoutInfo.visibleItemsInfo.size }
            }
            val fraction by remember(listState, itemCount) {
                derivedStateOf { scrollFractionOf(listState.firstVisibleItemIndex, itemCount) }
            }
            val thumbPx = with(density) {
                thumbHeightPx(
                    railHeightPx = railHeightPx,
                    visibleCount = visibleCount,
                    itemCount = itemCount,
                    minThumbPx = FAST_SCROLL_THUMB_MIN_HEIGHT.toPx(),
                )
            }
            val thumbTopPx = thumbTopPx(fraction, railHeightPx, thumbPx)

            val idleVisible = railVisibleFor(itemCount, visibleCount)

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .pointerInput(itemCount) {

                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)

                            if (!railVisibleFor(itemCount, listState.layoutInfo.visibleItemsInfo.size)) {
                                waitForUpOrCancellation()
                                return@awaitEachGesture
                            }
                            val railHeight = size.height.toFloat().coerceAtLeast(1f)
                            val thumb = thumbHeightPx(
                                railHeightPx = railHeight,
                                visibleCount = listState.layoutInfo.visibleItemsInfo.size,
                                itemCount = itemCount,
                                minThumbPx = FAST_SCROLL_THUMB_MIN_HEIGHT.toPx(),
                            )
                            val current = scrollFractionOf(listState.firstVisibleItemIndex, itemCount)
                            val top = thumbTopPx(current, railHeight, thumb)

                            if (!thumbHitDown(down.position.y, top, thumb, FAST_SCROLL_HIT_SLOP.toPx())) {
                                waitForUpOrCancellation()
                                return@awaitEachGesture
                            }

                            down.consume()
                            dragging = true

                            val grab = down.position.y / railHeight - current

                            fun landAt(y: Float) {
                                val target = indexAtFraction(y / railHeight - grab, itemCount)
                                landing = target

                                scope.launch { listState.scrollToItem(target) }
                            }

                            landAt(down.position.y)
                            drag(down.id) { change ->
                                change.consume()
                                landAt(change.position.y)
                            }
                            dragging = false
                        }
                    },
            ) {

                if (shown) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .width(FAST_SCROLL_TRACK_WIDTH)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(palette.subtle.copy(alpha = 0.28f)),
                    )
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .offset(y = with(density) { thumbTopPx.toDp() })
                        .width(if (shown) FAST_SCROLL_THUMB_WIDTH else FAST_SCROLL_THUMB_IDLE_WIDTH)
                        .height(with(density) { thumbPx.toDp() })
                        .clip(CircleShape)
                        .background(
                            if (shown) IReadColor.Brand else palette.subtle.copy(alpha = 0.38f),
                        ),
                )
            }
        }

        if (shown) {
            val text = label(landing)
            if (text != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = IReadSpacing.xs, start = IReadSpacing.xl, end = IReadSpacing.xl)
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.chrome)
                        .padding(horizontal = IReadSpacing.md, vertical = IReadSpacing.xs),
                ) {
                    Text(
                        text = text,
                        style = IReadType.Caption,
                        color = palette.chromeContent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

private const val FAST_SCROLL_MIN_ITEMS = 12

private val FAST_SCROLL_GUTTER = 24.dp

internal val PANEL_EDGE_GUTTER = 12.dp

private val FAST_SCROLL_HIT_SLOP = 10.dp

private val FAST_SCROLL_TRACK_WIDTH = 3.dp
private val FAST_SCROLL_THUMB_WIDTH = 6.dp
private val FAST_SCROLL_THUMB_IDLE_WIDTH = 3.dp

private val FAST_SCROLL_THUMB_MIN_HEIGHT = 28.dp

private const val FAST_SCROLL_FADE_MS = 700L

internal fun railVisibleFor(itemCount: Int, visibleCount: Int): Boolean =
    visibleCount > 0 && itemCount >= visibleCount * 2

internal fun scrollFractionOf(firstVisibleIndex: Int, itemCount: Int): Float {
    if (itemCount <= 1) return 0f
    return (firstVisibleIndex.toFloat() / (itemCount - 1)).coerceIn(0f, 1f)
}

internal fun thumbHeightPx(
    railHeightPx: Float,
    visibleCount: Int,
    itemCount: Int,
    minThumbPx: Float,
): Float {
    if (railHeightPx <= 0f || itemCount <= 0) return railHeightPx.coerceAtLeast(0f)
    val ratio = if (visibleCount <= 0) 1f / itemCount else visibleCount.toFloat() / itemCount
    val floor = minThumbPx.coerceIn(0f, railHeightPx)
    return (railHeightPx * ratio.coerceIn(0f, 1f)).coerceIn(floor, railHeightPx)
}

internal fun thumbTopPx(fraction: Float, railHeightPx: Float, thumbHeightPx: Float): Float {

    if (fraction.isNaN()) return 0f
    return fraction.coerceIn(0f, 1f) * (railHeightPx - thumbHeightPx).coerceAtLeast(0f)
}

internal fun thumbHitDown(pointerY: Float, thumbTopPx: Float, thumbHeightPx: Float, slopPx: Float): Boolean =
    pointerY >= thumbTopPx - slopPx && pointerY <= thumbTopPx + thumbHeightPx + slopPx

internal fun indexAtFraction(fraction: Float, itemCount: Int): Int {
    if (itemCount <= 0) return 0

    if (fraction.isNaN()) return 0
    return (fraction.coerceIn(0f, 1f) * (itemCount - 1)).roundToInt().coerceIn(0, itemCount - 1)
}
