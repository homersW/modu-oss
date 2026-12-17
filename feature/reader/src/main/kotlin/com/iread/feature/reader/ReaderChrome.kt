package com.iread.feature.reader

import com.iread.core.designsystem.component.GlyphBack
import com.iread.core.designsystem.component.GlyphBookmark
import com.iread.core.designsystem.component.GlyphMoon
import com.iread.core.designsystem.component.GlyphSearch
import com.iread.core.designsystem.component.GlyphSliders
import com.iread.core.designsystem.component.GlyphSun
import com.iread.core.designsystem.component.GlyphToc
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.Canvas
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadSize
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadType
import com.iread.core.designsystem.token.ReaderPalette
import com.iread.core.designsystem.token.ReaderProgressTrack
import com.iread.core.designsystem.token.IReadIconSize
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ReaderTopBar(
    chapterTitle: String,
    bookmarked: Boolean,
    palette: ReaderPalette,
    onBack: () -> Unit,
    onToggleBookmark: () -> Unit,
    modifier: Modifier = Modifier,

    singleHandMode: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(IReadSize.topBar)
            .background(palette.chrome)
            .padding(horizontal = IReadSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!singleHandMode) {
            IconButton(onClick = onBack) {
                GlyphBack(contentDescription = "返回", tint = palette.chromeContent)
            }
        }
        Text(
            text = chapterTitle,
            style = IReadType.PageTitle,
            color = palette.chromeContent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,

            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = IReadSpacing.sm),
        )
        if (!singleHandMode) {
            IconButton(onClick = onToggleBookmark) {

                GlyphBookmark(
                    filled = bookmarked,
                    contentDescription = if (bookmarked) "删除书签" else "添加书签",
                    tint = if (bookmarked) IReadColor.Brand else palette.chromeContent,
                )
            }
        }
        actions()
    }
}

@Composable
fun ReaderBottomBar(
    percent: Float,
    seeking: ReaderViewModel.SeekPreview?,
    palette: ReaderPalette,
    onPreviousChapter: () -> Unit,
    onNextChapter: () -> Unit,
    onPreviewSeek: (Float) -> Unit,
    onCommitSeek: (Float) -> Unit,
    onCancelSeek: () -> Unit,
    onOpenToc: () -> Unit,
    onToggleDayNight: () -> Unit,
    onOpenStyle: () -> Unit,
    modifier: Modifier = Modifier,

    canPreviousChapter: Boolean = true,
    canNextChapter: Boolean = true,

    singleHandMode: Boolean = false,
    leftHandMode: Boolean = false,
    bookmarked: Boolean = false,
    onBack: () -> Unit = {},
    onToggleBookmark: () -> Unit = {},
    onSearch: () -> Unit = {},
) {
    Column(modifier = modifier.fillMaxWidth().background(palette.chrome)) {

        if (seeking != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = IReadSpacing.xs, start = IReadSpacing.lg, end = IReadSpacing.lg),
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "${seeking.chapterTitle} · 全书 ${(seeking.percent * 100).roundToInt()}%",
                    style = IReadType.Caption,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(IReadColor.Brand)
                        .padding(horizontal = IReadSpacing.md, vertical = IReadSpacing.xs),
                )
            }
        }
        Row(

            modifier = Modifier
                .fillMaxWidth()
                .height(IReadSize.readerProgressRow)
                .padding(horizontal = IReadSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onPreviousChapter, enabled = canPreviousChapter) {
                Text(
                    text = "上一章",
                    style = IReadType.Caption,

                    color = if (canPreviousChapter) palette.chromeContent else palette.subtle.copy(alpha = 0.45f),
                )
            }
            ReaderProgressTrack(
                percent = percent,
                palette = palette,
                onPreview = onPreviewSeek,
                onCommit = onCommitSeek,
                onCancel = onCancelSeek,
                modifier = Modifier
                    .weight(1f)

                    .padding(horizontal = IReadSpacing.md),
            )
            TextButton(onClick = onNextChapter, enabled = canNextChapter) {
                Text(
                    text = "下一章",
                    style = IReadType.Caption,
                    color = if (canNextChapter) palette.chromeContent else palette.subtle.copy(alpha = 0.45f),
                )
            }
        }
        HorizontalDivider(color = palette.subtle.copy(alpha = 0.25f))

        val entries: List<BarEntry> = if (singleHandMode) {
            listOf(
                BarEntry(ReaderGlyph.BACK, "返回", onBack),
                BarEntry(ReaderGlyph.TOC, "目录", onOpenToc),
                BarEntry(ReaderGlyph.SEARCH, "搜索", onSearch),
                BarEntry(
                    glyph = if (palette.dark) ReaderGlyph.SUN else ReaderGlyph.MOON,
                    label = if (palette.dark) "日间" else "夜间",
                    onClick = onToggleDayNight,
                ),
                BarEntry(ReaderGlyph.STYLE, "排版", onOpenStyle),
                BarEntry(
                    glyph = if (bookmarked) ReaderGlyph.BOOKMARK_ON else ReaderGlyph.BOOKMARK,
                    label = "书签",
                    onClick = onToggleBookmark,
                ),
            )
        } else {

            val isNight = palette.dark
            listOf(
                BarEntry(ReaderGlyph.TOC, "目录", onOpenToc),
                BarEntry(
                    glyph = if (isNight) ReaderGlyph.SUN else ReaderGlyph.MOON,
                    label = if (isNight) "日间" else "夜间",
                    onClick = onToggleDayNight,
                ),

                BarEntry(ReaderGlyph.STYLE, "设置", onOpenStyle),
            )
        }

        val ordered = if (singleHandMode && leftHandMode) entries.reversed() else entries

        Row(modifier = Modifier.fillMaxWidth().height(IReadSize.readerBarEntryRow)) {
            ordered.forEach { entry ->
                ReaderBarEntry(
                    glyph = entry.glyph,
                    label = entry.label,
                    palette = palette,
                    onClick = entry.onClick,
                )
            }
        }

        Spacer(Modifier.height(IReadSize.readerGestureReserve))
    }
}

private const val PROGRESS_SMOOTH_MS = 250

private const val SEEK_PREVIEW_THROTTLE_MS = 33L

private enum class ReaderGlyph { BACK, TOC, SEARCH, SUN, MOON, STYLE, BOOKMARK, BOOKMARK_ON }

private class BarEntry(
    val glyph: ReaderGlyph,
    val label: String,
    val onClick: () -> Unit,
)

@Composable
private fun ReaderGlyphIcon(
    glyph: ReaderGlyph,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    when (glyph) {
        ReaderGlyph.BACK -> GlyphBack(tint = tint, modifier = modifier)
        ReaderGlyph.TOC -> GlyphToc(tint = tint, modifier = modifier)
        ReaderGlyph.SEARCH -> GlyphSearch(tint = tint, modifier = modifier)
        ReaderGlyph.SUN -> GlyphSun(tint = tint, modifier = modifier)
        ReaderGlyph.MOON -> GlyphMoon(tint = tint, modifier = modifier)

        ReaderGlyph.STYLE -> GlyphSliders(tint = tint, modifier = modifier)
        ReaderGlyph.BOOKMARK -> GlyphBookmark(tint = tint, modifier = modifier)
        ReaderGlyph.BOOKMARK_ON -> GlyphBookmark(tint = tint, modifier = modifier, filled = true)
    }
}

@Composable
private fun RowScope.ReaderBarEntry(
    glyph: ReaderGlyph,
    label: String,
    palette: ReaderPalette,
    onClick: () -> Unit,
) {
    TextButton(
        onClick = onClick,

        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.weight(1f).fillMaxHeight(),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            ReaderGlyphIcon(
                glyph = glyph,
                tint = palette.chromeContent,
                modifier = Modifier.size(IReadIconSize.lg),
            )
            Spacer(Modifier.height(3.dp))
            Text(label, style = IReadType.Caption, color = palette.chromeContent)
        }
    }
}

@Composable
fun ReaderProgressTrack(
    percent: Float,
    palette: ReaderPalette,
    onPreview: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var lastPercent by remember { mutableFloatStateOf(percent) }

    var dragging by remember { mutableStateOf(false) }

    val fill = remember { Animatable(percent) }

    LaunchedEffect(dragging) {
        if (!dragging) fill.snapTo(lastPercent)
    }

    LaunchedEffect(percent) {
        if (!dragging && percent != fill.targetValue) {
            fill.animateTo(percent.coerceIn(0f, 1f), animationSpec = tween(PROGRESS_SMOOTH_MS))
        }
    }

    var lastPreviewAt by remember { mutableLongStateOf(0L) }

    fun ratioOf(x: Float, width: Float): Float =
        if (width <= 0f) 0f else (x / width).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .height(ReaderProgressTrack.touchHeight)

            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val touchSlop = viewConfiguration.touchSlop

                    val anchorX = down.position.x
                    val anchorPercent = ratioOf(anchorX, width)
                    var moved = false
                    var committed = false
                    lastPercent = anchorPercent
                    down.consume()
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {

                            change.consume()
                            if (!moved) lastPercent = anchorPercent
                            dragging = false
                            onCommit(lastPercent)
                            committed = true
                            break
                        }
                        change.consume()
                        if (!moved) {
                            if (abs(change.position.x - anchorX) < touchSlop) continue
                            moved = true
                            dragging = true
                            lastPreviewAt = 0L
                        }
                        lastPercent = seekPercent(
                            anchorPercent = anchorPercent,
                            dxPx = change.position.x - anchorX,
                            widthPx = width,
                        )
                        val now = System.currentTimeMillis()
                        if (now - lastPreviewAt >= SEEK_PREVIEW_THROTTLE_MS) {
                            lastPreviewAt = now
                            onPreview(lastPercent)
                        }
                    }

                    if (!committed) {
                        dragging = false
                        onCancel()
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(ReaderProgressTrack.visualHeight)) {

            val radius = ReaderProgressTrack.corner.toPx()
            val capsule = Path().apply {
                addRoundRect(RoundRect(0f, 0f, size.width, size.height, radius, radius))
            }
            clipPath(capsule) {
                drawRect(color = palette.trackUnread)

                val shown = if (dragging) lastPercent else fill.value
                val filled = size.width * shown.coerceIn(0f, 1f)
                if (filled > 0f) {
                    drawRect(color = IReadColor.Brand, size = Size(filled, size.height))
                }
            }
        }
    }
}

internal fun seekPercent(anchorPercent: Float, dxPx: Float, widthPx: Float): Float {
    if (widthPx <= 0f) return anchorPercent.coerceIn(0f, 1f)
    val d = (dxPx / widthPx).coerceIn(-1f, 1f)
    val mapped = d * SEEK_FINE_GAIN + d * d * d * (1f - SEEK_FINE_GAIN)
    return (anchorPercent + mapped).coerceIn(0f, 1f)
}

private const val SEEK_FINE_GAIN = 0.5f

@Composable
fun ReaderInfoLine(
    chapterTitle: String,
    progressLabel: String,
    showChapterHint: Boolean,
    showPageNumber: Boolean,
    showClock: Boolean,
    showBattery: Boolean,
    palette: ReaderPalette,
    modifier: Modifier = Modifier,
) {

    val clock = if (showClock) rememberClockText() else null
    val battery = if (showBattery) rememberBatteryPercent() else null

    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = IReadSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(IReadSpacing.sm),
    ) {
        if (showChapterHint) {
            Text(
                text = chapterTitle,

                style = IReadType.ChapterHint,
                color = palette.subtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,

                modifier = Modifier.weight(1f),
            )
        } else {
            Spacer(Modifier.weight(1f))
        }
        if (clock != null) {
            Text(text = clock, style = IReadType.Caption, color = palette.subtle)
        }
        if (battery != null) {
            Text(text = "\uD83D\uDD0B$battery%", style = IReadType.Caption, color = palette.subtle)
        }
        if (showPageNumber) {
            Text(text = progressLabel, style = IReadType.Caption, color = palette.subtle)
        }
    }
}

@Composable
fun ReaderMessage(
    text: String,
    palette: ReaderPalette,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,

        style = IReadType.Caption.copy(color = if (palette.dark) Color(0xFF202124) else Color.White),
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(palette.chromeContent.copy(alpha = 0.9f))
            .padding(horizontal = IReadSpacing.lg, vertical = IReadSpacing.sm),
    )
}

@Composable
fun ReaderRelocationHint(
    palette: ReaderPalette,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = IReadSpacing.screenHorizontal)
            .clip(RoundedCornerShape(999.dp))
            .background(palette.chrome)
            .padding(start = IReadSpacing.lg, end = IReadSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "长按选中新的位置，再点浮栏的「校正到此」",
            style = IReadType.Caption,
            color = palette.chromeContent,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = onCancel,
            contentPadding = PaddingValues(horizontal = IReadSpacing.md, vertical = IReadSpacing.xs),
        ) {
            Text("取消", style = IReadType.Caption, color = IReadColor.Brand)
        }
    }
}

@Composable
fun ReaderErrorState(
    message: String,
    palette: ReaderPalette,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(IReadSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("这本书没能打开", style = MaterialTheme.typography.titleMedium, color = palette.text)
        Spacer(Modifier.height(IReadSpacing.sm))
        Text(
            text = message,
            style = IReadType.Body,
            color = palette.subtle,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        Spacer(Modifier.height(IReadSpacing.lg))
        Row(horizontalArrangement = Arrangement.spacedBy(IReadSpacing.md)) {
            TextButton(onClick = onRetry) { Text("重试", color = IReadColor.Brand) }
            TextButton(onClick = onBack) { Text("返回书架", color = palette.subtle) }
        }
    }
}

@Composable
fun ReaderLoadingState(
    palette: ReaderPalette,
    text: String = "正在打开…",
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.padding(IReadSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = text, style = IReadType.Body, color = palette.text)
        Spacer(Modifier.height(IReadSpacing.sm))
        Text(
            text = "大文件首次打开需要几秒，之后翻页不再重新排版",
            style = IReadType.Caption,
            color = palette.subtle,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

internal val READER_BOTTOM_BAR_HEIGHT = 152.dp

internal val READER_INFO_LINE_RESERVE = 32.dp
