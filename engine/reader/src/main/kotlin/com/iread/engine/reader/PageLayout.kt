package com.iread.engine.reader

import kotlin.math.floor
import kotlin.math.max

/** 排版参数：字号、行距、边距与视口尺寸。 */
data class PageLayout(

    val widthPx: Float,

    val heightPx: Float,
    val fontSizePx: Float,
    val lineHeightPx: Float,

    val firstLineIndentPx: Float = 0f,

    val paragraphSpacingPx: Float = 0f,

    val absorbLeadingBlanks: Boolean = true,

    val styleChapterTitle: Boolean = true,
) {
    init {
        require(widthPx > 0f) { "页面宽度必须为正：$widthPx" }
        require(heightPx > 0f) { "页面高度必须为正：$heightPx" }
        require(fontSizePx > 0f) { "字号必须为正：$fontSizePx" }
        require(lineHeightPx > 0f) { "行高必须为正：$lineHeightPx" }
    }

    val linesPerPage: Int
        get() = max(1, floor(heightPx / effectiveLineHeight).toInt())

    val effectiveLineHeight: Float
        get() = lineHeightPx + paragraphSpacingPx.coerceAtLeast(0f)
}

interface TextMeasurer {

    fun fitChars(text: CharSequence, start: Int, end: Int, maxWidthPx: Float): Int
}

data class PageSlice(val startChar: Int, val endChar: Int) {

    val length: Int get() = endChar - startChar

    fun contains(charOffset: Int): Boolean = charOffset in startChar until maxOf(startChar, endChar)
}

data class ChapterSpan(
    val index: Int,
    val title: String,
    val startChar: Int,

    val endChar: Int,
    val isFallback: Boolean = false,
)
