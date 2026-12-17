package com.iread.engine.reader

import kotlin.math.ceil

fun interface ImageRowCounter {

    fun rowsAt(index: Int): Int
}

fun imageRowsOf(aspect: Float, layout: PageLayout): Int {
    if (aspect <= 0f || !aspect.isFinite()) return 1

    val heightPx = layout.widthPx / aspect
    val rows = ceil(heightPx / layout.effectiveLineHeight).toInt()
    return rows.coerceIn(1, layout.linesPerPage)
}

fun imageDrawScale(
    sourceWidth: Int,
    sourceHeight: Int,
    boxWidth: Float,
    boxHeight: Float,
): Float {
    if (sourceWidth <= 0 || sourceHeight <= 0 || boxWidth <= 0f || boxHeight <= 0f) return 1f
    val fit = minOf(boxWidth / sourceWidth, boxHeight / sourceHeight)
    return fit.coerceIn(0f, MAX_IMAGE_UPSCALE)
}

const val MAX_IMAGE_UPSCALE = 2.5f

fun interface ChapterImages {

    fun aspectAt(chapterIndex: Int, offsetInChapter: Int): Float?
}
