package com.iread.feature.reader

import kotlin.math.cos
import kotlin.math.sin

internal enum class PaperSlot { START, END }

internal data class FlipPose(

    val thetaDeg: Float,

    val showingFront: Boolean,

    val rotationYDeg: Float,

    val spineOnLeft: Boolean,

    val slot: PaperSlot,

    val shade: Float,

    val projected: Float,

    val lift: Float,

    val cameraDistancePx: Float,
)

internal object FlipPoseMath {

    const val CAMERA_SCALE = 6f

    const val SHADE_ALPHA = 0.45f

    const val SHADOW_ALPHA = 0.28f

    fun paperWidth(containerWidthPx: Float): Float = containerWidthPx / 2f

    fun cameraDistance(pageWidthPx: Float): Float = pageWidthPx * CAMERA_SCALE

    fun of(progress: Float, forward: Boolean, pageWidthPx: Float): FlipPose {
        val theta = progress.coerceIn(0f, 1f) * 180f
        val showingFront = theta < 90f

        val spineOnLeft = showingFront == forward

        val slot = if (spineOnLeft) PaperSlot.END else PaperSlot.START

        val rotation = if (forward) {
            if (showingFront) -theta else 180f - theta
        } else {
            if (showingFront) theta else theta - 180f
        }

        val effective = if (showingFront) theta else 180f - theta
        val shade = (1f - cos(Math.toRadians(effective.toDouble())).toFloat()) * SHADE_ALPHA
        val projected = sin(Math.toRadians(theta.toDouble())).toFloat() * SHADOW_ALPHA
        val lift = sin(Math.toRadians((theta % 180f).toDouble())).toFloat()

        return FlipPose(
            thetaDeg = theta,
            showingFront = showingFront,
            rotationYDeg = rotation,
            spineOnLeft = spineOnLeft,
            slot = slot,
            shade = shade,
            projected = projected,
            lift = lift,
            cameraDistancePx = cameraDistance(pageWidthPx),
        )
    }
}
