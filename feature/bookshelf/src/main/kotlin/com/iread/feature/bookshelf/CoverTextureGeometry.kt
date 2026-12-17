package com.iread.feature.bookshelf

import androidx.compose.ui.geometry.Offset

internal object CoverTextureGeometry {

    const val SPAN = 14f

    const val PATTERNS = 3

    fun patternOf(seed: Int): Int = Math.floorMod(seed, PATTERNS)

    fun step(width: Float, height: Float): Float =
        (minOf(width, height) / SPAN).coerceAtLeast(1f)

    fun points(pattern: Int, width: Float, height: Float): List<Offset> {
        if (width <= 0f || height <= 0f) return emptyList()
        val step = step(width, height)
        return when (pattern) {
            0 -> buildList {

                var x = -height
                while (x < width) {
                    add(Offset(x, height))
                    add(Offset(x + height, 0f))
                    x += step
                }
            }
            1 -> buildList {
                var y = step / 2f
                while (y < height) {
                    var px = step / 2f
                    while (px < width) {
                        add(Offset(px, y))
                        px += step
                    }
                    y += step
                }
            }
            else -> buildList {
                val lines = 8
                repeat(lines) { i ->
                    val y = height * (0.85f + 0.15f * i / lines)
                    add(Offset(0f, y))
                    add(Offset(width, y))
                }
            }
        }
    }
}
