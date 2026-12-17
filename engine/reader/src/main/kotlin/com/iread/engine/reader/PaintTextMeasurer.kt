package com.iread.engine.reader

import android.graphics.Paint
import android.os.Build
import kotlin.math.min

class PaintTextMeasurer(private val paint: Paint) : TextMeasurer {

    override fun fitChars(text: CharSequence, start: Int, end: Int, maxWidthPx: Float): Int {
        if (start >= end || maxWidthPx <= 0f) return 0

        val measured = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {

            paint.breakText(text, start, end, true, maxWidthPx, null)
        } else {

            val charWindow = (maxWidthPx / (paint.textSize * MIN_CHAR_WIDTH_EM)).toInt() + WINDOW_SLACK
            val windowEnd = min(end, start + charWindow.coerceAtLeast(WINDOW_SLACK))
            paint.breakText(text.subSequence(start, windowEnd).toString(), true, maxWidthPx, null)
        }

        var count = measured.coerceIn(0, end - start)
        if (count == 0) return 1

        if (count < end - start && Character.isHighSurrogate(text[start + count - 1])) {
            count--
        }
        return if (count <= 0) 1 else count
    }

    private companion object {

        const val MIN_CHAR_WIDTH_EM = 0.12f

        const val WINDOW_SLACK = 16
    }
}
