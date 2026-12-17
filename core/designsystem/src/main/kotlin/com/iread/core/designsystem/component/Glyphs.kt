package com.iread.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

object GlyphSpec {
    val Canvas = 24.dp
    val Stroke = 1.6.dp
    val Radius = 2.5.dp

    const val OpticalScale = 1.15f
}

@Composable
fun GlyphSearch(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val center = Offset(size.width * 0.42f, size.height * 0.42f)
        val radius = size.minDimension * 0.26f
        drawCircle(color = tint, radius = radius, center = center, style = Stroke(width = stroke))
        drawLine(
            color = tint,
            start = Offset(center.x + radius * 0.72f, center.y + radius * 0.72f),
            end = Offset(size.width * 0.84f, size.height * 0.84f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
fun GlyphMenu(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val left = size.width * 0.18f
        listOf(0.30f to 1f, 0.50f to 0.72f, 0.70f to 1f).forEach { (yRatio, lenRatio) ->
            drawLine(
                color = tint,
                start = Offset(left, size.height * yRatio),
                end = Offset(left + (size.width * 0.64f) * lenRatio, size.height * yRatio),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
fun GlyphClose(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()

        val start = size.minDimension * 0.23f
        val end = size.minDimension * 0.77f
        drawLine(tint, Offset(start, start), Offset(end, end), stroke, StrokeCap.Round)
        drawLine(tint, Offset(end, start), Offset(start, end), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphSort(
    ascending: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val weak = tint.copy(alpha = 0.35f)
        val top = size.height * 0.24f
        val bottom = size.height * 0.76f
        val leftX = size.width * 0.36f
        val rightX = size.width * 0.64f

        drawLine(if (ascending) tint else weak, Offset(leftX, bottom), Offset(leftX, top), stroke, StrokeCap.Round)
        drawLine(if (ascending) tint else weak, Offset(leftX - stroke, top + stroke * 1.6f), Offset(leftX, top), stroke, StrokeCap.Round)
        drawLine(if (ascending) tint else weak, Offset(leftX + stroke, top + stroke * 1.6f), Offset(leftX, top), stroke, StrokeCap.Round)

        drawLine(if (ascending) weak else tint, Offset(rightX, top), Offset(rightX, bottom), stroke, StrokeCap.Round)
        drawLine(if (ascending) weak else tint, Offset(rightX - stroke, bottom - stroke * 1.6f), Offset(rightX, bottom), stroke, StrokeCap.Round)
        drawLine(if (ascending) weak else tint, Offset(rightX + stroke, bottom - stroke * 1.6f), Offset(rightX, bottom), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphGridView(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val radius = CornerRadius(GlyphSpec.Radius.toPx())
        val inset = size.minDimension * 0.16f
        val gap = size.minDimension * 0.14f
        val cell = (size.minDimension - inset * 2f - gap) / 2f
        for (row in 0..1) {
            for (col in 0..1) {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(inset + col * (cell + gap), inset + row * (cell + gap)),
                    size = Size(cell, cell),
                    cornerRadius = radius,
                    style = Stroke(width = stroke),
                )
            }
        }
    }
}

@Composable
fun GlyphListView(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val radius = CornerRadius(GlyphSpec.Radius.toPx())
        val k = size.minDimension / 24f
        val inset = 3.84f * k
        val span = size.minDimension - inset * 2f
        val rowHeight = span / 3f
        val thumb = rowHeight * 0.78f
        repeat(3) { index ->
            val top = inset + index * rowHeight + (rowHeight - thumb) / 2f
            drawRoundRect(
                color = tint,
                topLeft = Offset(inset, top),
                size = Size(thumb, thumb),
                cornerRadius = radius,
                style = Stroke(width = stroke),
            )
            val lineX = inset + thumb + 1.6f * k
            val lineW = (size.minDimension - inset) - lineX
            val lineYTop = top + thumb * 0.28f
            val lineYBottom = top + thumb * 0.72f
            drawLine(tint, Offset(lineX, lineYTop), Offset(lineX + lineW, lineYTop), stroke, StrokeCap.Round)
            drawLine(tint, Offset(lineX, lineYBottom), Offset(lineX + lineW * 0.68f, lineYBottom), stroke, StrokeCap.Round)
        }
    }
}

@Composable
private fun GlyphCanvas(
    modifier: Modifier,
    contentDescription: String?,
    draw: DrawScope.() -> Unit,
) {
    val semantics = if (contentDescription == null) {
        modifier
    } else {
        modifier.semantics { this.contentDescription = contentDescription }
    }
    Canvas(semantics.size(GlyphSpec.Canvas)) {
        withTransform({
            scale(GlyphSpec.OpticalScale, GlyphSpec.OpticalScale, center)
        }) {
            draw()
        }
    }
}

@Composable
fun GlyphShelf(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val radius = CornerRadius(GlyphSpec.Radius.toPx() * 0.56f)

        data class Spine(val x: Float, val top: Float, val height: Float)

        val k = size.minDimension / 24f

        listOf(
            Spine(3.9f, 6.75f, 13.4f),
            Spine(9.95f, 4.15f, 16f),
            Spine(16f, 8.95f, 11.2f),
        ).forEach { spine ->
            drawRoundRect(
                color = tint,
                topLeft = Offset(spine.x * k, spine.top * k),
                size = Size(4.2f * k, spine.height * k),
                cornerRadius = radius,
                style = Stroke(width = stroke),
            )
        }
    }
}

@Composable
fun GlyphFolder(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(3.2f * k, 20.3f * k)
            lineTo(3.2f * k, 7.6f * k)
            quadraticTo(3.2f * k, 5.8f * k, 5.0f * k, 5.8f * k)
            lineTo(8.6f * k, 5.8f * k)
            quadraticTo(9.4f * k, 5.8f * k, 10.0f * k, 6.4f * k)
            lineTo(11.0f * k, 7.6f * k)
            lineTo(19.0f * k, 7.6f * k)
            quadraticTo(20.8f * k, 7.6f * k, 20.8f * k, 9.4f * k)
            lineTo(20.8f * k, 20.3f * k)
            lineTo(3.2f * k, 20.3f * k)
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(
                width = stroke,
                cap = StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round,
            ),
        )
    }
}

@Composable
fun GlyphSliders(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        val rows = listOf(7.2f to 15.4f, 12f to 8.6f, 16.8f to 16.2f)
        rows.forEach { (y, knobX) ->
            drawLine(
                color = tint,
                start = Offset(3.8f * k, y * k),
                end = Offset(20.2f * k, y * k),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
            drawCircle(
                color = tint,
                radius = 2f * k,
                center = Offset(knobX * k, y * k),
                style = Stroke(width = stroke),
            )
        }
    }
}

@Composable
fun GlyphBack(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        val midY = size.height / 2f
        drawLine(tint, Offset(20f * k, midY), Offset(4.6f * k, midY), stroke, StrokeCap.Round)
        drawLine(tint, Offset(10.6f * k, 6.2f * k), Offset(4.6f * k, midY), stroke, StrokeCap.Round)
        drawLine(tint, Offset(10.6f * k, 17.8f * k), Offset(4.6f * k, midY), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphNewFolder(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f

        val folder = androidx.compose.ui.graphics.Path().apply {
            moveTo(3.2f * k, 20.3f * k)
            lineTo(3.2f * k, 7.6f * k)
            quadraticTo(3.2f * k, 5.8f * k, 5.0f * k, 5.8f * k)
            lineTo(8.6f * k, 5.8f * k)
            quadraticTo(9.4f * k, 5.8f * k, 10.0f * k, 6.4f * k)
            lineTo(11.0f * k, 7.6f * k)
            lineTo(19.0f * k, 7.6f * k)
            quadraticTo(20.8f * k, 7.6f * k, 20.8f * k, 9.4f * k)
            lineTo(20.8f * k, 20.3f * k)
            close()
        }
        drawPath(
            path = folder,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round),
        )

        val plusX = 13.8f * k
        val plusY = 14.9f * k
        val arm = 2.5f * k
        drawLine(tint, Offset(plusX - arm, plusY), Offset(plusX + arm, plusY), stroke, StrokeCap.Round)
        drawLine(tint, Offset(plusX, plusY - arm), Offset(plusX, plusY + arm), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphToc(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        val radius = CornerRadius(GlyphSpec.Radius.toPx() * 0.5f)
        val ys = floatArrayOf(6.6f, 12f, 17.4f)
        ys.forEach { y ->
            drawRoundRect(
                color = tint,
                topLeft = Offset(3.9f * k, (y - 1.3f) * k),
                size = Size(2.6f * k, 2.6f * k),
                cornerRadius = radius,
                style = Stroke(width = stroke),
            )
            drawLine(
                color = tint,
                start = Offset(9.2f * k, y * k),
                end = Offset(20.1f * k, y * k),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
fun GlyphSun(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val center = center
        val bodyRadius = size.minDimension * 0.21f
        drawCircle(color = tint, radius = bodyRadius, center = center, style = Stroke(width = stroke))

        val inner = size.minDimension * 0.32f
        val outer = size.minDimension * 0.40f
        repeat(8) { i ->
            val angle = Math.toRadians(i * 45.0)
            val dx = kotlin.math.cos(angle).toFloat()
            val dy = kotlin.math.sin(angle).toFloat()
            drawLine(
                color = tint,
                start = Offset(center.x + dx * inner, center.y + dy * inner),
                end = Offset(center.x + dx * outer, center.y + dy * outer),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}

@Composable
fun GlyphMoon(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        val path = androidx.compose.ui.graphics.Path().apply {

            moveTo(17.4f * k, 4.6f * k)
            quadraticTo(6.4f * k, 7.2f * k, 9.6f * k, 17.2f * k)
            quadraticTo(13.6f * k, 21.4f * k, 19.4f * k, 18.6f * k)
            quadraticTo(15.2f * k, 13.4f * k, 17.4f * k, 4.6f * k)
            close()
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(
                width = stroke,
                cap = StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round,
            ),
        )
    }
}

@Composable
fun GlyphBookmark(
    tint: Color,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    contentDescription: String? = null,
) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(6.4f * k, 4.4f * k)
            lineTo(17.6f * k, 4.4f * k)
            lineTo(17.6f * k, 20.2f * k)
            lineTo(12f * k, 15.4f * k)
            lineTo(6.4f * k, 20.2f * k)
            close()
        }
        if (filled) {
            drawPath(path = path, color = tint)
        } else {
            drawPath(
                path = path,
                color = tint,
                style = Stroke(
                    width = stroke,
                    cap = StrokeCap.Round,
                    join = androidx.compose.ui.graphics.StrokeJoin.Round,
                ),
            )
        }
    }
}

@Composable
fun GlyphMore(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    GlyphCanvas(modifier, contentDescription) {
        val dot = size.minDimension * 0.085f
        listOf(6.6f, 12f, 17.4f).forEach { y ->
            drawCircle(
                color = tint,
                radius = dot,
                center = Offset(size.width / 2f, y * size.minDimension / 24f),
            )
        }
    }
}

@Composable
fun GlyphTarget(
    tint: Color,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        drawCircle(
            color = tint,
            radius = size.minDimension * 0.26f,
            center = center,
            style = Stroke(width = stroke),
        )
        drawCircle(color = tint, radius = size.minDimension * 0.07f, center = center)
        listOf(
            Offset(12f * k, 4.0f * k) to Offset(12f * k, 7.0f * k),
            Offset(12f * k, 17.0f * k) to Offset(12f * k, 20.0f * k),
            Offset(4.0f * k, 12f * k) to Offset(7.0f * k, 12f * k),
            Offset(17.0f * k, 12f * k) to Offset(20f * k, 12f * k),
        ).forEach { (start, end) ->
            drawLine(color = tint, start = start, end = end, strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }
}

@Composable
fun GlyphChevronRight(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        drawLine(tint, Offset(9.8f * k, 5.6f * k), Offset(15.6f * k, 12f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(15.6f * k, 12f * k), Offset(9.8f * k, 18.4f * k), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphChevronDown(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        drawLine(tint, Offset(5.6f * k, 9.8f * k), Offset(12f * k, 15.6f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(12f * k, 15.6f * k), Offset(18.4f * k, 9.8f * k), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphChevronUp(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        drawLine(tint, Offset(5.6f * k, 14.2f * k), Offset(12f * k, 8.4f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(12f * k, 8.4f * k), Offset(18.4f * k, 14.2f * k), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphAdd(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        drawLine(tint, Offset(12f * k, 5f * k), Offset(12f * k, 19f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(5f * k, 12f * k), Offset(19f * k, 12f * k), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphCheck(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        drawLine(tint, Offset(5.2f * k, 12.6f * k), Offset(9.8f * k, 17.2f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(9.8f * k, 17.2f * k), Offset(18.8f * k, 6.6f * k), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphChecklist(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        drawRoundRect(
            color = tint,
            topLeft = Offset(3.8f * k, 3.8f * k),
            size = Size(16.4f * k, 16.4f * k),
            cornerRadius = CornerRadius(GlyphSpec.Radius.toPx()),
            style = Stroke(width = stroke),
        )
        drawLine(tint, Offset(7.6f * k, 12.2f * k), Offset(10.6f * k, 15.2f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(10.6f * k, 15.2f * k), Offset(16.4f * k, 8.8f * k), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphStar(
    tint: Color,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    contentDescription: String? = null,
) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(12f * k, 3.4f * k)
            lineTo(14.23f * k, 9.13f * k)
            lineTo(20.37f * k, 9.48f * k)
            lineTo(15.61f * k, 13.37f * k)
            lineTo(17.17f * k, 19.32f * k)
            lineTo(12f * k, 16f * k)
            lineTo(6.83f * k, 19.32f * k)
            lineTo(8.39f * k, 13.37f * k)
            lineTo(3.63f * k, 9.48f * k)
            lineTo(9.77f * k, 9.13f * k)
            close()
        }
        if (filled) {
            drawPath(path = path, color = tint)
        } else {
            drawPath(
                path = path,
                color = tint,
                style = Stroke(
                    width = stroke,
                    cap = StrokeCap.Round,
                    join = androidx.compose.ui.graphics.StrokeJoin.Round,
                ),
            )
        }
    }
}

@Composable
fun GlyphEdit(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        val path = androidx.compose.ui.graphics.Path().apply {
            moveTo(4.8f * k, 19.2f * k)
            lineTo(6.4f * k, 14.4f * k)
            lineTo(15.4f * k, 5.4f * k)
            lineTo(18.6f * k, 8.6f * k)
            lineTo(9.6f * k, 17.6f * k)
            close()
        }
        drawPath(
            path = path,
            color = tint,
            style = Stroke(
                width = stroke,
                cap = StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round,
            ),
        )
    }
}

@Composable
fun GlyphDelete(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        drawLine(tint, Offset(4.4f * k, 7.2f * k), Offset(19.6f * k, 7.2f * k), stroke, StrokeCap.Round)
        val handle = androidx.compose.ui.graphics.Path().apply {
            moveTo(9.4f * k, 7.2f * k)
            lineTo(9.4f * k, 4.6f * k)
            lineTo(14.6f * k, 4.6f * k)
            lineTo(14.6f * k, 7.2f * k)
        }
        drawPath(handle, tint, style = Stroke(width = stroke, cap = StrokeCap.Round))
        val body = androidx.compose.ui.graphics.Path().apply {
            moveTo(6.4f * k, 7.2f * k)
            lineTo(7.6f * k, 19.6f * k)
            lineTo(16.4f * k, 19.6f * k)
            lineTo(17.6f * k, 7.2f * k)
        }
        drawPath(body, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawLine(tint, Offset(10.2f * k, 10.8f * k), Offset(10.6f * k, 16.4f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(13.8f * k, 10.8f * k), Offset(13.4f * k, 16.4f * k), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphShare(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        val box = androidx.compose.ui.graphics.Path().apply {
            moveTo(6.4f * k, 12.6f * k)
            lineTo(6.4f * k, 19.6f * k)
            lineTo(17.6f * k, 19.6f * k)
            lineTo(17.6f * k, 12.6f * k)
        }
        drawPath(box, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawLine(tint, Offset(12f * k, 15.4f * k), Offset(12f * k, 4.8f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(8.8f * k, 8f * k), Offset(12f * k, 4.8f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(12f * k, 4.8f * k), Offset(15.2f * k, 8f * k), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphInfo(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        drawCircle(color = tint, radius = 8f * k, center = center, style = Stroke(width = stroke))
        drawLine(tint, Offset(12f * k, 11.2f * k), Offset(12f * k, 16.6f * k), stroke, StrokeCap.Round)
        drawCircle(color = tint, radius = 0.95f * k, center = Offset(12f * k, 7.9f * k))
    }
}

@Composable
fun GlyphImage(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        drawRoundRect(
            color = tint,
            topLeft = Offset(3.8f * k, 5.6f * k),
            size = Size(16.4f * k, 12.8f * k),
            cornerRadius = CornerRadius(GlyphSpec.Radius.toPx()),
            style = Stroke(width = stroke),
        )
        drawCircle(color = tint, radius = 1.5f * k, center = Offset(8.8f * k, 10.4f * k), style = Stroke(width = stroke))
        val hill = androidx.compose.ui.graphics.Path().apply {
            moveTo(4.8f * k, 16.8f * k)
            lineTo(9.4f * k, 11.8f * k)
            lineTo(13.2f * k, 15.4f * k)
            lineTo(16.2f * k, 12.4f * k)
            lineTo(19.4f * k, 16.2f * k)
        }
        drawPath(hill, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

@Composable
fun GlyphMove(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        val folder = androidx.compose.ui.graphics.Path().apply {
            moveTo(2.8f * k, 18.6f * k)
            lineTo(2.8f * k, 8.2f * k)
            lineTo(6.2f * k, 8.2f * k)
            lineTo(7.8f * k, 6.2f * k)
            lineTo(11.4f * k, 6.2f * k)
            lineTo(11.4f * k, 18.6f * k)
            close()
        }
        drawPath(folder, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawLine(tint, Offset(13.6f * k, 12.4f * k), Offset(20.4f * k, 12.4f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(17.6f * k, 9.6f * k), Offset(20.4f * k, 12.4f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(20.4f * k, 12.4f * k), Offset(17.6f * k, 15.2f * k), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphDownload(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        drawLine(tint, Offset(12f * k, 4.6f * k), Offset(12f * k, 14.6f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(8.4f * k, 11f * k), Offset(12f * k, 14.6f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(12f * k, 14.6f * k), Offset(15.6f * k, 11f * k), stroke, StrokeCap.Round)
        val tray = androidx.compose.ui.graphics.Path().apply {
            moveTo(4.8f * k, 17f * k)
            lineTo(4.8f * k, 19.4f * k)
            lineTo(19.2f * k, 19.4f * k)
            lineTo(19.2f * k, 17f * k)
        }
        drawPath(tray, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

@Composable
fun GlyphReset(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        drawArc(
            color = tint,
            startAngle = -40f,
            sweepAngle = 300f,
            useCenter = false,
            topLeft = Offset(4.2f * k, 4.2f * k),
            size = Size(15.6f * k, 15.6f * k),
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )

        drawLine(tint, Offset(18.9f * k, 7.4f * k), Offset(21f * k, 4.6f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(21f * k, 4.6f * k), Offset(20.4f * k, 8.8f * k), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphType(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        drawLine(tint, Offset(7.2f * k, 18.4f * k), Offset(12f * k, 5.4f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(12f * k, 5.4f * k), Offset(16.8f * k, 18.4f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(9.2f * k, 14f * k), Offset(14.8f * k, 14f * k), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphLines(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        drawLine(tint, Offset(4.4f * k, 7.2f * k), Offset(19.6f * k, 7.2f * k), stroke * 1.6f, StrokeCap.Round)
        drawLine(tint, Offset(4.4f * k, 12.2f * k), Offset(19.6f * k, 12.2f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(4.4f * k, 17.2f * k), Offset(13.6f * k, 17.2f * k), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphPageSlide(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        drawRoundRect(
            color = tint,
            topLeft = Offset(3.4f * k, 4.8f * k),
            size = Size(10.4f * k, 14.4f * k),
            cornerRadius = CornerRadius(GlyphSpec.Radius.toPx()),
            style = Stroke(width = stroke),
        )
        drawLine(tint, Offset(15.6f * k, 12f * k), Offset(20.6f * k, 12f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(18f * k, 9.6f * k), Offset(20.6f * k, 12f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(20.6f * k, 12f * k), Offset(18f * k, 14.4f * k), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphPageCover(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f

        val back = androidx.compose.ui.graphics.Path().apply {
            moveTo(8.6f * k, 4.6f * k)
            lineTo(19.4f * k, 4.6f * k)
            lineTo(19.4f * k, 15f * k)
        }
        drawPath(back, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawRoundRect(
            color = tint,
            topLeft = Offset(4.6f * k, 8.4f * k),
            size = Size(10.4f * k, 11.4f * k),
            cornerRadius = CornerRadius(GlyphSpec.Radius.toPx()),
            style = Stroke(width = stroke),
        )
    }
}

@Composable
fun GlyphPageCurl(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        val page = androidx.compose.ui.graphics.Path().apply {
            moveTo(4.8f * k, 4.8f * k)
            lineTo(19.2f * k, 4.8f * k)
            lineTo(19.2f * k, 12.6f * k)
            quadraticTo(19.2f * k, 19.2f * k, 12.4f * k, 19.2f * k)
            lineTo(4.8f * k, 19.2f * k)
            close()
        }
        drawPath(page, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))

        val curl = androidx.compose.ui.graphics.Path().apply {
            moveTo(19.2f * k, 12.6f * k)
            quadraticTo(13.6f * k, 13.6f * k, 12.4f * k, 19.2f * k)
        }
        drawPath(curl, tint, style = Stroke(width = stroke, cap = StrokeCap.Round))
    }
}

@Composable
fun GlyphPageScroll(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        drawRoundRect(
            color = tint,
            topLeft = Offset(3.4f * k, 4.8f * k),
            size = Size(10.4f * k, 14.4f * k),
            cornerRadius = CornerRadius(GlyphSpec.Radius.toPx()),
            style = Stroke(width = stroke),
        )
        drawLine(tint, Offset(17.6f * k, 6.2f * k), Offset(17.6f * k, 17.8f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(15.4f * k, 8.4f * k), Offset(17.6f * k, 6.2f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(17.6f * k, 6.2f * k), Offset(19.8f * k, 8.4f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(15.4f * k, 15.6f * k), Offset(17.6f * k, 17.8f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(17.6f * k, 17.8f * k), Offset(19.8f * k, 15.6f * k), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphDoc(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        val page = androidx.compose.ui.graphics.Path().apply {
            moveTo(5.6f * k, 4.2f * k)
            lineTo(14.2f * k, 4.2f * k)
            lineTo(18.4f * k, 8.4f * k)
            lineTo(18.4f * k, 19.8f * k)
            lineTo(5.6f * k, 19.8f * k)
            close()
        }
        drawPath(page, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))

        drawLine(tint, Offset(14.2f * k, 4.2f * k), Offset(14.2f * k, 8.4f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(14.2f * k, 8.4f * k), Offset(18.4f * k, 8.4f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(8.4f * k, 12.4f * k), Offset(15.6f * k, 12.4f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(8.4f * k, 16f * k), Offset(13.4f * k, 16f * k), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphFile(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        val page = androidx.compose.ui.graphics.Path().apply {
            moveTo(5.6f * k, 4.2f * k)
            lineTo(14.2f * k, 4.2f * k)
            lineTo(18.4f * k, 8.4f * k)
            lineTo(18.4f * k, 19.8f * k)
            lineTo(5.6f * k, 19.8f * k)
            close()
        }
        drawPath(page, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
        drawLine(tint, Offset(14.2f * k, 4.2f * k), Offset(14.2f * k, 8.4f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(14.2f * k, 8.4f * k), Offset(18.4f * k, 8.4f * k), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphBook(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        drawRoundRect(
            color = tint,
            topLeft = Offset(5.4f * k, 4.4f * k),
            size = Size(13.2f * k, 15.2f * k),
            cornerRadius = CornerRadius(GlyphSpec.Radius.toPx()),
            style = Stroke(width = stroke),
        )

        drawLine(tint, Offset(9.2f * k, 4.4f * k), Offset(9.2f * k, 19.6f * k), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphArchive(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        drawRoundRect(
            color = tint,
            topLeft = Offset(4.2f * k, 6.2f * k),
            size = Size(15.6f * k, 13.4f * k),
            cornerRadius = CornerRadius(GlyphSpec.Radius.toPx()),
            style = Stroke(width = stroke),
        )

        drawLine(tint, Offset(4.2f * k, 10.4f * k), Offset(19.8f * k, 10.4f * k), stroke, StrokeCap.Round)

        drawLine(tint, Offset(12f * k, 6.2f * k), Offset(12f * k, 10.4f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(12f * k, 12.6f * k), Offset(12f * k, 15f * k), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphFolderOpen(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        val body = androidx.compose.ui.graphics.Path().apply {
            moveTo(3.4f * k, 19.4f * k)
            lineTo(3.4f * k, 7.4f * k)
            lineTo(8.2f * k, 7.4f * k)
            lineTo(10.2f * k, 9.8f * k)
            lineTo(17.4f * k, 9.8f * k)
            lineTo(17.4f * k, 19.4f * k)
            close()
        }
        drawPath(body, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))

        val lid = androidx.compose.ui.graphics.Path().apply {
            moveTo(3.4f * k, 7.4f * k)
            lineTo(6.2f * k, 4.6f * k)
            lineTo(20.6f * k, 4.6f * k)
            lineTo(17.4f * k, 9.8f * k)
        }
        drawPath(lid, tint, style = Stroke(width = stroke, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

@Composable
fun GlyphArrowUp(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        drawLine(tint, Offset(12f * k, 19f * k), Offset(12f * k, 5.4f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(7.4f * k, 10f * k), Offset(12f * k, 5.4f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(12f * k, 5.4f * k), Offset(16.6f * k, 10f * k), stroke, StrokeCap.Round)
    }
}

@Composable
fun GlyphArrowDown(tint: Color, modifier: Modifier = Modifier, contentDescription: String? = null) {
    GlyphCanvas(modifier, contentDescription) {
        val stroke = GlyphSpec.Stroke.toPx()
        val k = size.minDimension / 24f
        drawLine(tint, Offset(12f * k, 5f * k), Offset(12f * k, 18.6f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(7.4f * k, 14f * k), Offset(12f * k, 18.6f * k), stroke, StrokeCap.Round)
        drawLine(tint, Offset(12f * k, 18.6f * k), Offset(16.6f * k, 14f * k), stroke, StrokeCap.Round)
    }
}
