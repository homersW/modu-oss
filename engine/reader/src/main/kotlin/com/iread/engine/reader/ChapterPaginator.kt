package com.iread.engine.reader

import com.iread.core.model.IMAGE_PLACEHOLDER

/** 将章节文本按排版参数分页。 */
class ChapterPaginator(
    private val measurer: TextMeasurer,

    private val titleMeasurer: TextMeasurer? = null,
) {

    fun paginate(
        text: CharSequence,
        baseOffset: Int,
        layout: PageLayout,
        onProgress: ((Float) -> Unit)? = null,
        imageRows: ImageRowCounter? = null,
    ): List<PageSlice> {

        if (text.isEmpty()) return listOf(PageSlice(baseOffset, baseOffset))

        val pages = mutableListOf<PageSlice>()
        val linesPerPage = layout.linesPerPage
        var reported = 0f

        var cursor = 0
        while (cursor < text.length) {
            val pageStart = cursor
            var lineInPage = 0
            while (cursor < text.length && lineInPage < linesPerPage) {
                val line = nextLine(text, cursor, layout, imageRows)
                val rows = 1 + line.extraRows

                if (lineInPage > 0 && lineInPage + rows > linesPerPage) break
                cursor = line.nextCursor
                lineInPage += rows
            }

            pages += PageSlice(baseOffset + pageStart, baseOffset + cursor)

            if (onProgress != null) {
                val fraction = cursor.toFloat() / text.length
                if (fraction - reported >= PROGRESS_STEP) {
                    reported = fraction
                    onProgress(fraction)
                }
            }
        }
        return pages
    }

    fun linesOf(
        text: CharSequence,
        from: Int,
        to: Int,
        layout: PageLayout,
        imageRows: ImageRowCounter? = null,
    ): List<ReaderLine> {
        val start = from.coerceIn(0, text.length)
        val stop = to.coerceIn(start, text.length)
        if (start >= stop) return emptyList()

        val lines = mutableListOf<ReaderLine>()
        var cursor = start
        while (cursor < stop) {
            val line = nextLine(text, cursor, layout, imageRows)
            val stopAt = minOf(line.nextCursor, stop)

            val shownStart = line.displayStart.coerceIn(cursor, stopAt)
            val shownEnd = displayEnd(text, shownStart, stopAt)

            lines += if (line.isImage) {
                ReaderLine(shownStart, shownEnd, 0f, isImage = true)
            } else if (shownEnd > shownStart) {
                ReaderLine(shownStart, shownEnd, line.indentPx, line.isTitle)
            } else {
                ReaderLine(shownStart, shownStart, 0f)
            }

            repeat(line.extraRows) {
                lines += ReaderLine(shownStart, shownStart, 0f)
            }

            cursor = if (line.nextCursor > cursor) line.nextCursor else cursor + 1
        }
        return lines
    }

    private fun lineCharWindow(maxWidthPx: Float, fontSizePx: Float): Int {
        val byNarrowest = (maxWidthPx / (fontSizePx.coerceAtLeast(1f) * MIN_CHAR_WIDTH_EM)).toInt()
        return byNarrowest.coerceIn(MIN_WINDOW, MAX_WINDOW) + LINE_WINDOW_SLACK
    }

    private fun indentAt(text: CharSequence, index: Int, layout: PageLayout): Float =
        if (isParagraphStart(text, index)) indentOf(layout) else 0f

    private fun isParagraphStart(text: CharSequence, index: Int): Boolean =
        index == 0 || text[index - 1] == '\n'

    private fun indentOf(layout: PageLayout): Float =
        minOf(layout.firstLineIndentPx.coerceAtLeast(0f), layout.widthPx / 2f)

    private fun paragraphStart(text: CharSequence, start: Int, layout: PageLayout): Int {
        if (!layout.absorbLeadingBlanks) return start
        if (!isParagraphStart(text, start)) return start
        var i = start
        val limit = minOf(text.length, start + MAX_ABSORB_BLANKS)
        while (i < limit && isIndentBlank(text[i])) i++

        return if (i >= text.length) start else i
    }

    private fun isIndentBlank(c: Char): Boolean = c == ' ' || c == '\u3000' || c == '\t'

    private fun isImageLine(text: CharSequence, start: Int): Boolean =
        text[start] == IMAGE_PLACEHOLDER &&
            (start == 0 || text[start - 1] == '\n') &&
            (start + 1 >= text.length || text[start + 1] == '\n')

    private fun displayEnd(text: CharSequence, start: Int, end: Int): Int {
        var e = end
        while (e > start && (text[e - 1] == '\n' || text[e - 1] == '\r')) e--
        return e
    }

    private data class LineEnd(
        val nextCursor: Int,
        val endedWithNewline: Boolean,

        val displayStart: Int,

        val displayEnd: Int,

        val indentPx: Float,

        val isTitle: Boolean = false,

        val isImage: Boolean = false,

        val extraRows: Int = 0,
    )

    private fun nextLine(
        text: CharSequence,
        start: Int,
        layout: PageLayout,
        imageRows: ImageRowCounter? = null,
    ): LineEnd {
        if (text[start] == '\n') {

            return LineEnd(start + 1, endedWithNewline = true, displayStart = start + 1, displayEnd = start + 1, indentPx = 0f)
        }

        if (isImageLine(text, start)) {
            val rows = imageRows?.rowsAt(start)?.takeIf { it > 0 }
            return LineEnd(
                nextCursor = if (start + 1 < text.length && text[start + 1] == '\n') start + 2 else start + 1,
                endedWithNewline = true,
                displayStart = start,
                displayEnd = start + 1,
                indentPx = 0f,
                isImage = true,
                extraRows = (rows ?: 1) - 1,
            )
        }

        val plain = measureLine(text, start, layout, measurer)

        val bold = titleMeasurer ?: return plain

        if (!layout.styleChapterTitle) return plain
        if (!ChapterTitle.isTitleLine(text, plain.displayStart, plain.displayEnd)) return plain

        return measureLine(text, start, layout, bold, isTitle = true)
    }

    private fun measureLine(
        text: CharSequence,
        start: Int,
        layout: PageLayout,
        which: TextMeasurer,
        isTitle: Boolean = false,
    ): LineEnd {
        val displayStart = paragraphStart(text, start, layout)
        val indent = indentAt(text, start, layout)

        val maxWidthPx = (layout.widthPx - indent).coerceAtLeast(layout.fontSizePx)

        val windowEnd = minOf(text.length, displayStart + lineCharWindow(maxWidthPx, layout.fontSizePx))
        var end = displayStart + which.fitChars(text, displayStart, windowEnd, maxWidthPx)
        if (end <= displayStart) end = displayStart + 1

        val newline = indexOfNewline(text, displayStart, end)
        if (newline >= 0) {

            return LineEnd(newline + 1, endedWithNewline = true, displayStart, displayEnd(text, displayStart, newline), indent, isTitle)
        }

        end = avoidForbiddenLineStart(text, displayStart, end)
        end = avoidForbiddenLineEnd(text, displayStart, end)

        val endedWithNewline = end < text.length && text[end] == '\n'
        return LineEnd(
            nextCursor = if (endedWithNewline) end + 1 else end,
            endedWithNewline = endedWithNewline,
            displayStart = displayStart,
            displayEnd = displayEnd(text, displayStart, end),
            indentPx = indent,
            isTitle = isTitle,
        )
    }

    private fun indexOfNewline(text: CharSequence, from: Int, to: Int): Int {
        for (i in from until minOf(to, text.length)) {
            if (text[i] == '\n') return i
        }
        return -1
    }

    private fun avoidForbiddenLineStart(text: CharSequence, start: Int, end: Int): Int {
        var e = end
        var guard = 0
        while (e > start + 1 && e < text.length && text[e] in LINE_START_FORBIDDEN && guard < MAX_SHIFT) {
            e--
            guard++
        }
        return e
    }

    private fun avoidForbiddenLineEnd(text: CharSequence, start: Int, end: Int): Int {
        var e = end
        var guard = 0
        while (e > start + 1 && e <= text.length && text[e - 1] in LINE_END_FORBIDDEN && guard < MAX_SHIFT) {
            e--
            guard++
        }
        return e
    }

    private companion object {

        const val MAX_SHIFT = 3

        const val MAX_ABSORB_BLANKS = 4

        const val PROGRESS_STEP = 0.02f

        const val MIN_CHAR_WIDTH_EM = 0.12f

        const val LINE_WINDOW_SLACK = 32

        const val MIN_WINDOW = 16

        const val MAX_WINDOW = 4096

        const val LINE_START_FORBIDDEN = "。，、；：？！）】》」』”’%,.;:?!)]}…—"

        const val LINE_END_FORBIDDEN = "（【《「『“‘([{"
    }
}
