package com.iread.feature.bookshelf

import android.graphics.Bitmap
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb

internal object CoverSurfacePainter {

    private const val WIDTH_PX = 240
    private const val HEIGHT_PX = 330

    private const val CARD_WIDTH_DP = 124f
    private const val SPINE_HIGHLIGHT_DP = 4f
    private const val SPINE_SHADE_DP = 14f

    private val cache = HashMap<Int, ImageBitmap>(8)
    private val lock = Any()

    fun of(gradientIndex: Int): ImageBitmap = synchronized(lock) {

        val key = Math.floorMod(gradientIndex, COVER_GRADIENTS.size)
        cache.getOrPut(key) { render(key) }
    }

    private fun render(gradientIndex: Int): ImageBitmap {
        val (from, to) = COVER_GRADIENTS[gradientIndex]
        val bitmap = Bitmap.createBitmap(WIDTH_PX, HEIGHT_PX, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        paint.shader = LinearGradient(
            0f, 0f, 0f, HEIGHT_PX.toFloat(),
            from.toArgb(), to.toArgb(), Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, WIDTH_PX.toFloat(), HEIGHT_PX.toFloat(), paint)
        paint.shader = null

        val highlightPx = WIDTH_PX * (SPINE_HIGHLIGHT_DP / CARD_WIDTH_DP)
        paint.color = android.graphics.Color.argb(36, 255, 255, 255)
        canvas.drawRect(0f, 0f, highlightPx, HEIGHT_PX.toFloat(), paint)

        val shadePx = WIDTH_PX * (SPINE_SHADE_DP / CARD_WIDTH_DP)
        paint.shader = LinearGradient(
            0f, 0f, shadePx, 0f,
            android.graphics.Color.argb(56, 0, 0, 0), 0x00000000, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, shadePx, HEIGHT_PX.toFloat(), paint)

        paint.shader = LinearGradient(
            0f, 0f, 0f, HEIGHT_PX * 0.55f,
            android.graphics.Color.argb(107, 0, 0, 0), 0x00000000, Shader.TileMode.CLAMP,
        )
        canvas.drawRect(0f, 0f, WIDTH_PX.toFloat(), HEIGHT_PX * 0.55f, paint)

        return bitmap.asImageBitmap()
    }
}
