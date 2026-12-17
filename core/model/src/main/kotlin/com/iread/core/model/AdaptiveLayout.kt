package com.iread.core.model

import kotlin.math.roundToInt

object AdaptiveLayout {

    const val BREAKPOINT_MEDIUM_DP = 600f

    const val TABLET_SHORT_SIDE_DP = 520f

    const val SPREAD_MIN_WIDTH_DP = 860f

    const val BREAKPOINT_EXPANDED_DP = 840f

    const val PHONE = 0
    const val MEDIUM = 1
    const val EXPANDED = 2

    private const val MIN_COLUMNS = 3
    private const val MAX_COLUMNS = 8

    private const val COLUMN_TARGET_DP = 130f

    const val SHELF_MAX_WIDTH_DP = 1100f

    const val READER_LINE_CHARS = 34f

    const val SPREAD_GUTTER_DP = 0f

    fun sizeClass(widthDp: Float): Int = when {
        widthDp < BREAKPOINT_MEDIUM_DP -> PHONE
        widthDp < BREAKPOINT_EXPANDED_DP -> MEDIUM
        else -> EXPANDED
    }

    fun shelfColumns(widthDp: Float): Int {
        if (widthDp < BREAKPOINT_MEDIUM_DP) return MIN_COLUMNS
        val usable = widthDp - 2 * 14f

        return (usable / COLUMN_TARGET_DP).roundToInt().coerceIn(MIN_COLUMNS, MAX_COLUMNS)
    }

    fun shelfContentMaxWidthDp(widthDp: Float): Float =
        if (widthDp < BREAKPOINT_MEDIUM_DP) 0f else minOf(widthDp, SHELF_MAX_WIDTH_DP)

    fun readerContentWidthPx(viewportWidthPx: Float, density: Float): Float =
        readerColumns(
            viewportWidthPx = viewportWidthPx,
            density = density,
            fontSizeSp = 18f,
            doublePageEnabled = false,
        ).columnWidthPx

    data class ReaderColumns(val columnWidthPx: Float, val spread: Boolean)

    fun readerColumns(
        viewportWidthPx: Float,
        density: Float,
        fontSizeSp: Float,
        doublePageEnabled: Boolean = true,
        viewportHeightPx: Float = viewportWidthPx,
    ): ReaderColumns {
        if (density <= 0f || viewportWidthPx <= 0f) return ReaderColumns(viewportWidthPx, false)
        val widthDp = viewportWidthPx / density
        val heightDp = viewportHeightPx / density
        val shortSideDp = minOf(widthDp, heightDp)
        val comfortableLineDp = (READER_LINE_CHARS * fontSizeSp.coerceAtLeast(1f)).coerceAtLeast(240f)

        if (shortSideDp < TABLET_SHORT_SIDE_DP) {
            return ReaderColumns(minOf(widthDp, comfortableLineDp) * density, false)
        }

        val landscape = widthDp > heightDp
        val spread = doublePageEnabled && landscape && widthDp >= SPREAD_MIN_WIDTH_DP
        return if (spread) {
            ReaderColumns((widthDp - SPREAD_GUTTER_DP) / 2f * density, true)
        } else {

            ReaderColumns(widthDp * density, false)
        }
    }
}
