package com.iread.feature.bookshelf

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

internal object CoverTexturePainter {

    private const val WIDTH_PX = 160
    private const val HEIGHT_PX = 220

    private const val ALPHA = 0.055f

    private val cache = HashMap<Int, ImageBitmap>(6)
    private val lock = Any()

    fun of(pattern: Int, darkInk: Boolean): ImageBitmap = synchronized(lock) {
        val key = pattern * 2 + if (darkInk) 1 else 0
        cache.getOrPut(key) { render(pattern, darkInk) }
    }

    private fun render(pattern: Int, darkInk: Boolean): ImageBitmap {
        val bitmap = Bitmap.createBitmap(WIDTH_PX, HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val ink = if (darkInk) 0x000000 else 0xFFFFFF
        val alpha = (ALPHA * 255).toInt()
        val stroke = (minOf(WIDTH_PX, HEIGHT_PX) * 0.004f).coerceAtLeast(1f)

        val points = CoverTextureGeometry.points(pattern, WIDTH_PX.toFloat(), HEIGHT_PX.toFloat())
        val flat = FloatArray(points.size * 2) { i ->
            val p = points[i / 2]
            if (i % 2 == 0) p.x else p.y
        }
        if (flat.isNotEmpty()) {
            val paint = Paint().apply {
                isAntiAlias = true
                color = android.graphics.Color.argb(alpha, (ink shr 16) and 0xFF, (ink shr 8) and 0xFF, ink and 0xFF)
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeWidth = if (pattern == 1) stroke * 2.4f else stroke
            }
            when (pattern) {

                1 -> canvas.drawPoints(flat, paint)

                else -> canvas.drawLines(flat, paint)
            }
        }
        return bitmap.asImageBitmap()
    }
}
