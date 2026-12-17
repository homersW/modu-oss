package com.iread.feature.reader

import androidx.compose.runtime.Immutable
import android.graphics.Paint
import com.iread.core.model.ReaderTextAlign
import com.iread.core.model.ReaderStyle
import com.iread.engine.reader.imageDrawScale
import com.iread.engine.reader.imageRowsOf
import kotlin.math.max
import kotlin.math.min

@Immutable
data class ReaderSelection(
    val chapterIndex: Int,
    val start: Int,
    val end: Int,
) {
    val length: Int get() = (end - start).coerceAtLeast(0)

    val isEmpty: Boolean get() = end <= start

    fun normalized(): ReaderSelection =
        if (end < start) copy(start = end, end = start) else this
}

enum class SelectionHandle { START, END }

internal fun sentenceRangeAt(text: CharSequence, offset: Int): IntRange {
    if (text.isEmpty()) return 0 until 0
    val index = offset.coerceIn(0, text.lastIndex)

    var start = index
    while (start > 0 && !isSentenceBoundary(text[start - 1])) start--

    var end = index
    while (end < text.length && !isSentenceBoundary(text[end])) end++

    if (end < text.length && text[end] != '\n') end++

    if (end <= start) {
        start = index
        end = min(index + 1, text.length)
    }

    if (end - start > MAX_SENTENCE_CHARS) {
        val half = MAX_SENTENCE_CHARS / 2
        start = max(start, index - half)
        end = min(start + MAX_SENTENCE_CHARS, end)
        if (end <= start) end = min(start + 1, text.length)
    }
    return start until end
}

private fun isSentenceBoundary(c: Char): Boolean =
    c == '\n' || c == '。' || c == '！' || c == '？' || c == '!' || c == '?' ||
        c == '；' || c == ';' || c == '…' || c == '”' || c == '」'

internal fun ReaderFrame.offsetAt(
    paint: Paint,
    metrics: ReaderMetrics,

    style: ReaderStyle,
    x: Float,
    y: Float,
    topInsetPx: Float = metrics.padTop,
    leftInsetPx: Float = metrics.padLeft,
): Int {
    if (lines.isEmpty()) return startChar

    val lineIndex = ((y - topInsetPx) / metrics.effectiveLineHeightPx).toInt().coerceIn(0, lines.lastIndex)
    val line = lines[lineIndex]
    if (line.isBlank) return line.start

    val justify = style.textAlign == ReaderTextAlign.JUSTIFY
    val scratch = if (justify) Paint(paint) else paint
    val ink = lineInkPaint(paint, text, line, style, metrics, justify, scratch)

    val advance = (x - leftInsetPx - line.indentPx).coerceAtLeast(0f)
    val offset = ink.getOffsetForAdvance(
        text,
        line.start,
        line.end,
        line.start,
        line.end,
        false,
        advance,
    )
    return offset.coerceIn(line.start, line.end)
}

internal fun ReaderFrame.imageKeyAt(
    metrics: ReaderMetrics,
    x: Float,
    y: Float,
    topInsetPx: Float = metrics.padTop,
    leftInsetPx: Float = metrics.padLeft,
): String? {
    if (lines.isEmpty() || images.isEmpty()) return null
    val lineStep = metrics.effectiveLineHeightPx
    val relativeY = y - topInsetPx

    if (relativeY < 0f || relativeY >= lines.size * lineStep) return null
    val lineIndex = (relativeY / lineStep).toInt().coerceIn(0, lines.lastIndex)
    val line = lines[lineIndex]
    if (!line.isImage) return null
    val ref = images[line.start] ?: return null

    val layout = metrics.toPageLayout()
    val boxWidth = layout.widthPx
    val boxHeight = imageRowsOf(ref.aspect, layout) * lineStep

    val scale = imageDrawScale(ref.width, ref.height, boxWidth, boxHeight)
    val drawnWidth = ref.width * scale
    val left = leftInsetPx + (boxWidth - drawnWidth) / 2f
    return if (x >= left && x <= left + drawnWidth) ref.key else null
}

internal data class SelectionBox(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,

    val first: Boolean,
    val last: Boolean,
)

internal fun ReaderFrame.selectionBoxes(
    paint: Paint,
    metrics: ReaderMetrics,
    selection: ReaderSelection,

    style: ReaderStyle,
    topInsetPx: Float = metrics.padTop,
    leftInsetPx: Float = metrics.padLeft,
): List<SelectionBox> {
    if (selection.chapterIndex != chapterIndex || selection.isEmpty) return emptyList()

    val justify = style.textAlign == ReaderTextAlign.JUSTIFY

    val scratch = if (justify) Paint(paint) else paint
    val boxes = mutableListOf<SelectionBox>()
    lines.forEachIndexed { index, line ->
        if (line.isBlank) return@forEachIndexed
        val from = max(selection.start, line.start)
        val to = min(selection.end, line.end)
        if (from >= to) return@forEachIndexed

        val ink = lineInkPaint(paint, text, line, style, metrics, justify, scratch)
        val baseline = topInsetPx + index * metrics.effectiveLineHeightPx
        val glyphTop = baseline + (metrics.effectiveLineHeightPx - (paint.descent() - paint.ascent())) / 2f

        val left = leftInsetPx + line.indentPx + ink.measureText(text, line.start, from) - INK_SLOP_PX
        val right = leftInsetPx + line.indentPx + ink.measureText(text, line.start, to) + INK_SLOP_PX
        boxes += SelectionBox(
            left = left,
            top = glyphTop,
            right = right,
            bottom = glyphTop + (paint.descent() - paint.ascent()),
            first = from == selection.start,
            last = to == selection.end,
        )
    }
    return boxes
}

private const val INK_SLOP_PX = 1f

private const val MAX_SENTENCE_CHARS = 80
