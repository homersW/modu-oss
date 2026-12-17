package com.iread.feature.reader

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import com.iread.core.model.ReaderStyle
import kotlin.random.Random

@Composable
fun ReaderOverlays(
    style: ReaderStyle,
    modifier: Modifier = Modifier,
) {

    val dim = if (style.brightnessFollowSystem) 0f else (1f - style.brightness).coerceIn(0f, 1f)
    val warm = (style.colorTemperature * MAX_WARM_ALPHA).coerceIn(0f, MAX_WARM_ALPHA)
    val texture = style.paperTexture

    if (dim <= 0f && warm <= 0f && !texture) return

    val grain = if (texture) rememberPaperGrain() else null

    Canvas(modifier = modifier.fillMaxSize()) {
        if (grain != null) {
            drawRect(
                brush = ShaderBrush(ImageShader(grain, TileMode.Repeated, TileMode.Repeated)),
                blendMode = BlendMode.Multiply,
            )
        }
        if (warm > 0f) {
            drawRect(color = WARM_COLOR, alpha = warm)
        }
        if (dim > 0f) {
            drawRect(color = Color.Black, alpha = dim)
        }
    }
}

private const val MAX_WARM_ALPHA = 0.22f

private val WARM_COLOR = Color(0xFFFFA94D)

private const val GRAIN_SIZE = 96

@Composable
private fun rememberPaperGrain(): ImageBitmap = remember {
    val pixels = IntArray(GRAIN_SIZE * GRAIN_SIZE)
    val random = Random(seed = 0x1EAD)
    for (index in pixels.indices) {

        val value = if (random.nextInt(6) == 0) random.nextInt(240, 251) else random.nextInt(251, 256)
        pixels[index] = (0xFF shl 24) or (value shl 16) or (value shl 8) or value
    }
    android.graphics.Bitmap.createBitmap(pixels, GRAIN_SIZE, GRAIN_SIZE, android.graphics.Bitmap.Config.ARGB_8888)
        .asImageBitmap()
}
