package com.iread.feature.reader

import androidx.compose.runtime.Immutable
import com.iread.core.model.ReaderStyle
import com.iread.core.model.ReaderFont
import com.iread.core.model.ReaderFontWeight
import com.iread.core.model.ReaderTextAlign
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.model.Note
import com.iread.core.model.LocateState
import com.iread.engine.reader.PageLayout
import com.iread.engine.reader.PaintTextMeasurer
import com.iread.engine.reader.ReaderLine
import com.iread.engine.reader.TextMeasurer
import com.iread.engine.reader.imageDrawScale
import com.iread.engine.reader.imageRowsOf

object ReaderPaint {

    fun typeface(
        font: ReaderFont,
        weight: ReaderFontWeight = ReaderFontWeight.NORMAL,
        fontId: String = "",
    ): Typeface {
        val base = ReaderFonts.local(fontId)
        if (base != null) return withWeight(base, weight)

        val family = when (font) {
            ReaderFont.SERIF -> "serif"
            ReaderFont.MONOSPACE -> "monospace"
            ReaderFont.SYSTEM, ReaderFont.SANS -> "sans-serif"
        }
        return withWeight(Typeface.create(family, Typeface.NORMAL), weight)
    }

    private fun withWeight(base: Typeface, weight: ReaderFontWeight): Typeface =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Typeface.create(base, weight.weightValue, false)
        } else {
            Typeface.create(base, if (weight.isBold) Typeface.BOLD else Typeface.NORMAL)
        }

    fun create(
        style: ReaderStyle,
        density: Float,
        fontScale: Float,
        colorArgb: Int,
    ): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = typeface(style.font, style.fontWeight, style.fontId)
        textSize = (style.fontSizeSp * density * fontScale).coerceAtLeast(1f)
        this.color = colorArgb

        letterSpacing = style.letterSpacingEm
        isSubpixelText = true
    }

    fun measurer(style: ReaderStyle, density: Float, fontScale: Float, bold: Boolean = false): TextMeasurer {
        val paint = create(style, density, fontScale, 0xFF000000.toInt())
        if (bold) paint.typeface = Typeface.create(paint.typeface, Typeface.BOLD)
        return PaintTextMeasurer(paint)
    }
}

private fun applyJustify(
    paint: Paint,
    text: CharSequence,
    line: ReaderLine,
    baseLetterSpacing: Float,
    availableWidthPx: Float,
): Paint {
    paint.letterSpacing = baseLetterSpacing
    if (line.end <= line.start) return paint

    if (line.end >= text.length || text[line.end] == '\n') return paint

    val natural = paint.measureText(text, line.start, line.end)
    val extra = availableWidthPx - natural
    val count = line.end - line.start
    if (extra <= MIN_JUSTIFY_GAP_PX || count < 2) return paint

    val fontSize = paint.textSize.coerceAtLeast(1f)
    paint.letterSpacing = baseLetterSpacing + extra / (count * fontSize)
    return paint
}

internal fun lineInkPaint(
    paint: Paint,
    text: CharSequence,
    line: ReaderLine,
    style: ReaderStyle,
    metrics: ReaderMetrics,
    justify: Boolean,
    scratch: Paint,
): Paint {
    if (!justify || line.isTitle) return paint
    return applyJustify(
        scratch,
        text,
        line,
        style.letterSpacingEm,
        metrics.contentWidthPx - line.indentPx,
    )
}

@Immutable
data class ReaderHighlight(val start: Int, val end: Int)

@Immutable
data class ReaderNoteMark(val start: Int, val end: Int)

internal fun List<Note>.marksFor(frame: ReaderFrame): List<ReaderNoteMark> =
    filter { it.position.chapterIndex == frame.chapterIndex && it.locateState == LocateState.RESOLVED }
        .map { note ->
            val start = note.position.charOffset - frame.chapterStart
            ReaderNoteMark(start, start + note.quote.length)
        }
        .filter { it.end > it.start }

internal fun ReaderViewModel.SearchHighlight?.rangesFor(frame: ReaderFrame): List<ReaderHighlight> =
    if (this == null || chapterIndex != frame.chapterIndex) {
        emptyList()
    } else {
        listOf(ReaderHighlight(charStart, charEnd))
    }

@Composable
fun ReaderPageCanvas(
    frame: ReaderFrame,
    style: ReaderStyle,
    metrics: ReaderMetrics,
    textColor: Color,
    modifier: Modifier = Modifier,
    topInsetPx: Float = metrics.padTop,
    leftInsetPx: Float = metrics.padLeft,
    backgroundColor: Color = Color.Transparent,

    centerChapterTitle: Boolean = true,

    highlights: List<ReaderHighlight> = emptyList(),

    highlightColor: Color = IReadColor.Brand.copy(alpha = 0.22f),

    noteMarks: List<ReaderNoteMark> = emptyList(),
) {
    val density = androidx.compose.ui.platform.LocalDensity.current

    val imageProvider = LocalReaderImages.current

    val pageLayout = remember(metrics) { metrics.toPageLayout() }

    val paint = remember(style, metrics.fontSizePx, textColor, density.density, density.fontScale) {
        ReaderPaint.create(style, density.density, density.fontScale, textColor.toArgb())
    }

    val titlePaint = remember(paint) {
        Paint(paint).apply { typeface = Typeface.create(paint.typeface, Typeface.BOLD) }
    }

    val justify = style.textAlign == ReaderTextAlign.JUSTIFY
    val bodyPaint = remember(paint, justify) { if (justify) Paint(paint) else paint }

    val centerTitle = centerChapterTitle && style.layoutMode.isStandard

    val glyphHeight = paint.descent() - paint.ascent()
    val baselineOffset = (metrics.effectiveLineHeightPx - glyphHeight) / 2f - paint.ascent()

    val highlightPadPx = HIGHLIGHT_PAD_DP * density.density
    val highlightPaint = remember(highlightColor) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {

            this.style = Paint.Style.FILL
            color = highlightColor.toArgb()
        }
    }

    val notePaint = remember(density.density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.STROKE
            strokeWidth = NOTE_STROKE_DP * density.density
            color = IReadColor.Brand.toArgb()
            pathEffect = DashPathEffect(
                floatArrayOf(NOTE_DASH_ON_DP * density.density, NOTE_DASH_OFF_DP * density.density),
                0f,
            )
        }
    }

    val bubblePaint = remember(density.density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.style = Paint.Style.FILL
            color = IReadColor.Brand.toArgb()
        }
    }
    val countPaint = remember(density.density, density.fontScale) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = BUBBLE_TEXT_DP * density.density * density.fontScale
            textAlign = Paint.Align.LEFT
            isFakeBoldText = true
        }
    }
    val noteGapPx = NOTE_GAP_DP * density.density
    val bubbleRadiusPx = BUBBLE_RADIUS_DP * density.density

    val bitmapPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG) }

    val bubbles = remember(frame.key, noteMarks, style, metrics, topInsetPx, leftInsetPx) {
        noteBubbleLayout(
            frame = frame,
            style = style,
            metrics = metrics,
            marks = noteMarks,
            density = density.density,
            fontScale = density.fontScale,
            topInsetPx = topInsetPx,
            leftInsetPx = leftInsetPx,
        )
    }
    val bubblesByLine = remember(bubbles) { bubbles.associateBy { it.lineIndex } }

    Canvas(modifier = modifier) {
        if (backgroundColor != Color.Transparent) drawRect(backgroundColor)
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val save = native.save()
            native.clipRect(0f, 0f, size.width, size.height)
            val lineStep = metrics.effectiveLineHeightPx
            frame.lines.forEachIndexed { index, line ->
                if (line.isBlank) return@forEachIndexed

                val y = topInsetPx + index * lineStep + baselineOffset
                if (y - lineStep > size.height) return@forEachIndexed

                if (line.isImage) {
                    drawImageLine(
                        native = native,
                        frame = frame,
                        line = line,
                        index = index,
                        topInsetPx = topInsetPx,
                        leftInsetPx = leftInsetPx,
                        lineStep = lineStep,
                        layout = pageLayout,
                        provider = imageProvider,
                        paint = bitmapPaint,
                    )
                    return@forEachIndexed
                }

                val ink = lineInkPaint(
                    paint = paint,
                    text = frame.text,
                    line = line,
                    style = style,
                    metrics = metrics,
                    justify = justify,
                    scratch = bodyPaint,
                )

                if (highlights.isNotEmpty()) {
                    val left = leftInsetPx + line.indentPx
                    highlights.forEach { highlight ->
                        val from = maxOf(highlight.start, line.start)
                        val to = minOf(highlight.end, line.end)
                        if (from < to) {
                            val x0 = left + ink.measureText(frame.text, line.start, from)
                            val x1 = left + ink.measureText(frame.text, line.start, to)
                            native.drawRect(
                                x0,
                                y + paint.ascent() - highlightPadPx,
                                x1,
                                y + paint.descent() + highlightPadPx,
                                highlightPaint,
                            )
                        }
                    }
                }

                if (line.isTitle) {
                    titlePaint.textAlign = if (centerTitle) Paint.Align.CENTER else Paint.Align.LEFT
                    native.drawText(
                        frame.text,
                        line.start,
                        line.end,
                        if (centerTitle) size.width / 2f else leftInsetPx + line.indentPx,
                        y,
                        titlePaint,
                    )
                } else {
                    native.drawText(
                        frame.text,
                        line.start,
                        line.end,
                        leftInsetPx + line.indentPx,
                        y,
                        ink,
                    )
                }

                if (noteMarks.isNotEmpty()) {
                    val left = leftInsetPx + line.indentPx
                    val underlineY = y + paint.descent() + noteGapPx
                    noteMarks.forEach { mark ->
                        val from = maxOf(mark.start, line.start)
                        val to = minOf(mark.end, line.end)
                        if (from < to) {
                            val x0 = left + ink.measureText(frame.text, line.start, from)
                            val x1 = left + ink.measureText(frame.text, line.start, to)
                            native.drawLine(x0, underlineY, x1, underlineY, notePaint)
                        }
                    }
                }

                val bubble = bubblesByLine[index]
                if (bubble != null) {
                    native.drawRoundRect(
                        RectF(bubble.left, bubble.top, bubble.right, bubble.bottom),
                        bubbleRadiusPx,
                        bubbleRadiusPx,
                        bubblePaint,
                    )
                    native.drawText(bubble.label, bubble.textX, bubble.textBaseline, countPaint)
                }
            }
            native.restoreToCount(save)
        }
    }
}

private const val BUBBLE_TEXT_DP = 9f

private const val BUBBLE_PAD_DP = 3.5f

private const val HIGHLIGHT_PAD_DP = 2f

private fun drawImageLine(
    native: android.graphics.Canvas,
    frame: ReaderFrame,
    line: ReaderLine,
    index: Int,
    topInsetPx: Float,
    leftInsetPx: Float,
    lineStep: Float,
    layout: PageLayout,
    provider: ReaderImageProvider,
    paint: Paint,
) {
    val ref = frame.images[line.start] ?: return
    val bitmap = provider.bitmap(ref.key) ?: return
    if (bitmap.width <= 0 || bitmap.height <= 0) return

    val rows = imageRowsOf(ref.aspect, layout)
    val boxTop = topInsetPx + index * lineStep
    val boxHeight = rows * lineStep
    val boxWidth = layout.widthPx

    val scale = imageDrawScale(bitmap.width, bitmap.height, boxWidth, boxHeight)
    val drawnWidth = bitmap.width * scale
    val drawnHeight = bitmap.height * scale
    val left = leftInsetPx + (boxWidth - drawnWidth) / 2f
    val top = boxTop + (boxHeight - drawnHeight) / 2f
    native.drawBitmap(
        bitmap.asAndroidBitmap(),
        null,
        RectF(left, top, left + drawnWidth, top + drawnHeight),
        paint,
    )
}

private fun paragraphEndLineOf(frame: ReaderFrame, mark: ReaderNoteMark): Int? {
    val lines = frame.lines
    if (lines.isEmpty()) return null
    var anchor = lines.indexOfFirst { mark.end > it.start && mark.end <= it.end }
    if (anchor < 0) anchor = lines.indexOfFirst { mark.start >= it.start && mark.start < it.end }
    if (anchor < 0) return null
    for (i in anchor until lines.size) {
        val line = lines[i]
        if (line.end >= frame.text.length || frame.text[line.end] == '\n') return i
    }
    return lines.lastIndex
}

internal data class NoteBubble(
    val lineIndex: Int,

    val count: Int,

    val range: IntRange,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,

    val textX: Float,
    val textBaseline: Float,
    val label: String,
)

internal fun noteBubbleLayout(
    frame: ReaderFrame,
    style: ReaderStyle,
    metrics: ReaderMetrics,
    marks: List<ReaderNoteMark>,
    density: Float,
    fontScale: Float,
    topInsetPx: Float = metrics.padTop,
    leftInsetPx: Float = metrics.padLeft,
): List<NoteBubble> {
    if (marks.isEmpty() || frame.lines.isEmpty()) return emptyList()

    val paint = ReaderPaint.create(style, density, fontScale, 0xFF000000.toInt())
    val countPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = BUBBLE_TEXT_DP * density * fontScale
        isFakeBoldText = true
    }
    val lineStep = metrics.effectiveLineHeightPx
    val glyphHeight = paint.descent() - paint.ascent()
    val baselineOffset = (lineStep - glyphHeight) / 2f - paint.ascent()
    val radius = BUBBLE_RADIUS_DP * density
    val pad = BUBBLE_PAD_DP * density
    val gap = NOTE_GAP_DP * density
    val justify = style.textAlign == ReaderTextAlign.JUSTIFY

    return marks
        .groupBy { paragraphEndLineOf(frame, it) }
        .mapNotNull { (lineIndex, group) ->
            val index = lineIndex ?: return@mapNotNull null
            val line = frame.lines.getOrNull(index) ?: return@mapNotNull null
            if (line.isBlank) return@mapNotNull null
            val start = group.minOf { it.start }
            val end = group.maxOf { it.end }
            val count = group.size
            val label = if (count > 99) "99+" else count.toString()

            val ink = if (justify && !line.isTitle) {
                applyJustify(
                    Paint(paint),
                    frame.text,
                    line,
                    style.letterSpacingEm,
                    metrics.contentWidthPx - line.indentPx,
                )
            } else {
                paint
            }
            val labelWidth = countPaint.measureText(label)
            val pillWidth = (labelWidth + pad * 2).coerceAtLeast(radius * 2)
            val textRight = leftInsetPx + line.indentPx +
                ink.measureText(frame.text, line.start, line.end)

            val rightEdge = leftInsetPx + metrics.contentWidthPx
            val left = (textRight + gap).coerceAtMost(rightEdge - pillWidth - gap)
            val y = topInsetPx + index * lineStep + baselineOffset
            val cy = y + (paint.ascent() + paint.descent()) / 2f
            NoteBubble(
                lineIndex = index,
                count = count,
                range = (start + frame.chapterStart) until (end + frame.chapterStart),
                left = left,
                top = cy - radius,
                right = left + pillWidth,
                bottom = cy + radius,
                textX = left + (pillWidth - labelWidth) / 2f,
                textBaseline = cy - (countPaint.ascent() + countPaint.descent()) / 2f,
                label = label,
            )
        }
        .sortedBy { it.lineIndex }
}

internal fun List<NoteBubble>.rangeAt(x: Float, y: Float, density: Float): IntRange? {
    val slack = BUBBLE_PAD_DP * density * 1.5f
    return firstOrNull {
        x >= it.left && x <= it.right && y >= it.top - slack && y <= it.bottom + slack
    }?.range
}

private const val NOTE_STROKE_DP = 1.4f

private const val NOTE_DASH_ON_DP = 3.2f
private const val NOTE_DASH_OFF_DP = 2.4f

private const val NOTE_GAP_DP = 2.5f

private const val BUBBLE_RADIUS_DP = 3.5f

private const val MIN_JUSTIFY_GAP_PX = 1f
