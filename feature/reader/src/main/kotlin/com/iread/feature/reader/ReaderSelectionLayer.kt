package com.iread.feature.reader

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.iread.core.model.ReaderStyle
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadRadius
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadType
import com.iread.core.designsystem.token.ReaderPalette
import kotlin.math.roundToInt

@Composable
fun ReaderSelectionLayer(
    frame: ReaderFrame,
    selection: ReaderSelection,
    style: ReaderStyle,
    metrics: ReaderMetrics,
    palette: ReaderPalette,
    onDragHandle: (SelectionHandle, Int) -> Unit,
    onCopy: () -> Unit,
    onSearch: () -> Unit,
    onNote: () -> Unit,
    onShare: () -> Unit,

    noteLabel: String = "笔记",

    leftOffsetPx: Float = 0f,

    showStartHandle: Boolean = true,
    showEndHandle: Boolean = true,
    showBar: Boolean = true,

    mapHandleOffset: ((x: Float, y: Float) -> Int)? = null,

    topInsetPx: Float = metrics.padTop,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val paint = remember(style.font, metrics.fontSizePx, density.density, density.fontScale) {
        ReaderPaint.create(style, density.density, density.fontScale, 0xFF000000.toInt())
    }
    val boxes = remember(frame.key, selection, metrics, style.font, style.fontSizeSp, topInsetPx, leftOffsetPx) {
        val raw = frame.selectionBoxes(paint, metrics, selection, style, topInsetPx = topInsetPx)
        if (leftOffsetPx == 0f) {
            raw
        } else {
            raw.map { it.copy(left = it.left + leftOffsetPx, right = it.right + leftOffsetPx) }
        }
    }
    if (boxes.isEmpty()) return

    val handleRadiusPx = with(density) { HANDLE_RADIUS.toPx() }
    val touchRadiusPx = with(density) { HANDLE_TOUCH_RADIUS.toPx() }
    val gapPx = with(density) { IReadSpacing.sm.toPx() }
    val barHeightPx = with(density) { BAR_HEIGHT.toPx() }
    var barWidth by remember { mutableIntStateOf(0) }

    val first = boxes.first()
    val last = boxes.last()
    val centerX = (first.left + last.right) / 2f

    val aboveY = first.top - gapPx - barHeightPx
    val barY = if (aboveY >= 0f) aboveY else last.bottom + gapPx

    BoxWithConstraints(modifier.fillMaxSize()) {
        val containerWidthPx = constraints.maxWidth.toFloat()
        val barX = (centerX - barWidth / 2f)
            .coerceIn(gapPx, (containerWidthPx - barWidth - gapPx).coerceAtLeast(gapPx))

        Canvas(Modifier.fillMaxSize()) {
            boxes.forEach { box ->
                drawRect(
                    color = SelectionTint,
                    topLeft = Offset(box.left, box.top),
                    size = Size(box.right - box.left, box.bottom - box.top),
                )
            }
        }

        if (showStartHandle) SelectionHandleDot(
            anchorX = first.left,
            anchorY = first.bottom,
            radiusPx = handleRadiusPx,
            touchRadiusPx = touchRadiusPx,
            onDragTo = { x, y ->
                val offset = mapHandleOffset?.invoke(x, y)
                    ?: frame.offsetAt(paint, metrics, style, x, y, topInsetPx = topInsetPx)
                onDragHandle(SelectionHandle.START, offset)
            },
        )
        if (showEndHandle) SelectionHandleDot(
            anchorX = last.right,
            anchorY = last.bottom,
            radiusPx = handleRadiusPx,
            touchRadiusPx = touchRadiusPx,
            onDragTo = { x, y ->
                val offset = mapHandleOffset?.invoke(x, y)
                    ?: frame.offsetAt(paint, metrics, style, x, y, topInsetPx = topInsetPx)
                onDragHandle(SelectionHandle.END, offset)
            },
        )

        if (showBar) Row(
            modifier = Modifier
                .offset { IntOffset(barX.roundToInt(), barY.roundToInt()) }
                .onSizeChanged { barWidth = it.width }

                .shadow(
                    elevation = 4.dp,
                    shape = RoundedCornerShape(IReadRadius.md),
                    ambientColor = Color.Black.copy(alpha = 0.08f),
                    spotColor = Color.Black.copy(alpha = 0.10f),
                )
                .clip(RoundedCornerShape(IReadRadius.md))
                .background(palette.chrome)
                .height(BAR_HEIGHT)
                .padding(horizontal = IReadSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SelectionAction("复制", palette, onCopy)
            SelectionAction("搜索", palette, onSearch)
            SelectionAction(noteLabel, palette, onNote)
            SelectionAction("分享", palette, onShare)
        }
    }
}

@Composable
private fun SelectionAction(label: String, palette: ReaderPalette, onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.height(BAR_HEIGHT)) {
        Text(label, style = IReadType.Caption, color = palette.chromeContent)
    }
}

@Composable
private fun SelectionHandleDot(
    anchorX: Float,
    anchorY: Float,
    radiusPx: Float,
    touchRadiusPx: Float,

    onDragTo: (x: Float, y: Float) -> Unit,
) {
    val density = LocalDensity.current

    val currentAnchor by rememberUpdatedState(Offset(anchorX, anchorY))
    val currentOnDrag by rememberUpdatedState(onDragTo)
    val currentTouchRadius by rememberUpdatedState(touchRadiusPx)

    var frozenAnchor by remember { mutableStateOf<Offset?>(null) }
    val boxAnchor = frozenAnchor ?: currentAnchor

    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    (boxAnchor.x - touchRadiusPx).roundToInt(),
                    (boxAnchor.y - touchRadiusPx).roundToInt(),
                )
            }
            .size(with(density) { (touchRadiusPx * 2f).toDp() })
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { local ->
                        val anchor = currentAnchor
                        frozenAnchor = anchor
                        val r = currentTouchRadius
                        currentOnDrag(anchor.x - r + local.x, anchor.y - r + local.y)
                    },
                    onDragEnd = { frozenAnchor = null },
                    onDragCancel = { frozenAnchor = null },
                ) { change, _ ->
                    change.consume()
                    val anchor = frozenAnchor ?: currentAnchor
                    val r = currentTouchRadius
                    currentOnDrag(
                        anchor.x - r + change.position.x,
                        anchor.y - r + change.position.y,
                    )
                }
            },
        contentAlignment = Alignment.TopStart,
    ) {

        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (touchRadiusPx - radiusPx + (currentAnchor.x - boxAnchor.x)).roundToInt(),
                        (touchRadiusPx - radiusPx + (currentAnchor.y - boxAnchor.y)).roundToInt(),
                    )
                }
                .size(with(density) { (radiusPx * 2f).toDp() })
                .clip(CircleShape)
                .background(IReadColor.Brand),
        )
    }
}

private val SelectionTint = Color(0x47E8833A)

private val BAR_HEIGHT = 44.dp
private val HANDLE_RADIUS = 6.dp
private val HANDLE_TOUCH_RADIUS = 22.dp
