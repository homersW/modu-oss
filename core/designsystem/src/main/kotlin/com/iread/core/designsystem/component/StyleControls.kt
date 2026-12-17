package com.iread.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadIconSize
import com.iread.core.designsystem.token.IReadRadius
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadType
import java.util.Locale
import kotlin.math.roundToInt

data class StyleControlColors(
    val content: Color,
    val subtle: Color,
    val accent: Color,
)

object StyleSteps {
    const val FONT_SP = 1f
    const val LINE_HEIGHT = 0.1f

    const val INDENT = 0.5f

    const val PADDING = 2f

    const val LETTER_SPACING = 0.05f

    const val PARAGRAPH_SPACING = 0.1f
}

object StyleRow {

    val height = 56.dp

    val stepTarget = 40.dp

    val valueWidth = 64.dp

    val iconSize = IReadIconSize.md

    val groupHeight = 84.dp

    val optionAreaHeight = 56.dp

    val optionButton = 40.dp

    val sliderTouch = 48.dp
}

fun formatTenth(value: Float): String = String.format(Locale.US, "%.1f", value)

fun formatIndent(em: Float): String = if (em <= 0.001f) "无" else "${formatTenth(em)} 字"

fun formatEm(em: Float): String = if (em <= 0.001f) "无" else "${String.format(Locale.US, "%.2f", em)} 字"

@Composable
fun StyleStepperRow(
    label: String,
    value: String,
    colors: StyleControlColors,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().height(StyleRow.height),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = IReadType.SettingLabel,
            color = colors.content,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        StepButton(glyph = "－", colors = colors, onClick = onDecrease)
        Text(
            text = value,

            style = IReadType.SettingLabel.copy(fontFeatureSettings = "tnum"),
            color = IReadColor.NumericAccent,
            maxLines = 1,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(StyleRow.valueWidth),
        )
        StepButton(glyph = "＋", colors = colors, onClick = onIncrease)
    }
}

@Composable
private fun StepButton(
    glyph: String,
    colors: StyleControlColors,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(StyleRow.stepTarget)
            .clip(CircleShape)
            .background(colors.subtle.copy(alpha = 0.10f))
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = glyph, style = IReadType.SettingLabel, color = colors.content)
    }
}

@Composable
fun <T> StyleIconOptionRow(
    label: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,

    icon: @Composable (T) -> Unit,
    colors: StyleControlColors,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = StyleRow.groupHeight)
            .padding(vertical = IReadSpacing.sm),
    ) {
        Text(label, style = IReadType.SettingLabel, color = colors.content)
        Spacer(Modifier.height(IReadSpacing.xs))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StyleRow.optionAreaHeight),
            horizontalArrangement = Arrangement.spacedBy(IReadSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                Column(
                    modifier = Modifier
                        .weight(1f)

                        .height(StyleRow.optionAreaHeight)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isSelected) IReadColor.SegmentedSurface else Color.Transparent)
                        .clickable(role = Role.Button) { onSelect(option) }
                        .padding(vertical = IReadSpacing.xs),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        modifier = Modifier.semantics { contentDescription = labelOf(option) },
                    ) {
                        icon(option)
                    }
                    Spacer(Modifier.height(IReadSpacing.xxs))
                    Text(
                        text = labelOf(option),

                        style = IReadType.SettingLabel,
                        color = if (isSelected) colors.accent else colors.subtle,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
fun <T> StyleOptionRow(
    label: String,
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    colors: StyleControlColors,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = StyleRow.groupHeight)
            .padding(vertical = IReadSpacing.sm),
    ) {
        Text(label, style = IReadType.SettingLabel, color = colors.content)
        Spacer(Modifier.height(IReadSpacing.xs))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StyleRow.optionAreaHeight),
            horizontalArrangement = Arrangement.spacedBy(IReadSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                val shape = RoundedCornerShape(IReadRadius.sm)
                Box(
                    modifier = Modifier

                        .weight(1f)

                        .height(StyleRow.optionButton)
                        .clip(shape)

                        .background(if (isSelected) IReadColor.SegmentedSurface else Color.Transparent)
                        .border(
                            width = 1.dp,
                            color = if (isSelected) IReadColor.SegmentedBorder
                            else colors.subtle.copy(alpha = 0.22f),
                            shape = shape,
                        )
                        .clickable(role = Role.RadioButton) { onSelect(option) }
                        .padding(horizontal = IReadSpacing.xxs),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = labelOf(option),
                        style = IReadType.SettingLabel,
                        color = if (isSelected) IReadColor.SegmentedContent else colors.subtle,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun <T> StylePresetRow(
    presets: List<T>,
    labelOf: (T) -> String,
    colors: StyleControlColors,
    onApply: (T) -> Unit,
    onLongPress: (T) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(IReadSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            presets.forEach { preset ->
                val shape = RoundedCornerShape(IReadRadius.sm)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(StyleRow.optionButton)
                        .clip(shape)
                        .border(1.dp, colors.subtle.copy(alpha = 0.4f), shape)
                        .combinedClickable(
                            onClick = { onApply(preset) },
                            onLongClick = { onLongPress(preset) },
                        )
                        .padding(horizontal = IReadSpacing.xxs),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = labelOf(preset),
                        style = IReadType.SettingLabel,
                        color = colors.content,
                        maxLines = 1,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        if (hint != null) {
            Text(
                text = hint,
                style = IReadType.Caption,
                color = colors.subtle,
                modifier = Modifier.padding(top = IReadSpacing.xs),
            )
        }
    }
}

@Composable
fun StyleSliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    colors: StyleControlColors,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    onValueChangeFinished: () -> Unit = {},

    steps: Int = 0,
) {
    val span = (range.endInclusive - range.start).takeIf { it > 0f } ?: 1f
    val fraction = ((value - range.start) / span).coerceIn(0f, 1f)

    val width = remember { mutableFloatStateOf(0f) }

    val density = LocalDensity.current
    fun valueAt(x: Float): Float {
        val radius = with(density) { SLIDER_THUMB_SIZE.toPx() } / 2f
        val usable = (width.floatValue - radius * 2f).coerceAtLeast(1f)
        val f = ((x - radius) / usable).coerceIn(0f, 1f)
        val raw = range.start + f * span
        if (steps <= 0) return raw
        val segments = steps + 1
        val snapped = ((raw - range.start) / span * segments).roundToInt()
        return range.start + span * (snapped.toFloat() / segments)
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = IReadType.SettingLabel, color = colors.content, modifier = Modifier.weight(1f))

            Text(
                valueText,
                style = IReadType.SettingLabel.copy(fontFeatureSettings = "tnum"),
                color = IReadColor.NumericAccent,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(StyleRow.sliderTouch)
                .onSizeChanged { width.floatValue = it.width.toFloat() }

                .pointerInput(range, steps) {
                    detectTapGestures { offset ->
                        onValueChange(valueAt(offset.x))
                        onValueChangeFinished()
                    }
                }

                .pointerInput(range, steps) {
                    detectHorizontalDragGestures(
                        onDragEnd = { onValueChangeFinished() },
                        onDragCancel = { onValueChangeFinished() },
                    ) { change, _ ->
                        change.consume()
                        onValueChange(valueAt(change.position.x))
                    }
                }
                .semantics {
                    progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(range.start, range.endInclusive), range, steps)
                    setProgress { target ->
                        onValueChange(target)
                        onValueChangeFinished()
                        true
                    }
                },
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cy = size.height / 2f
                val trackH = SLIDER_TRACK_HEIGHT.toPx()
                val radius = SLIDER_THUMB_SIZE.toPx() / 2f
                val usable = (size.width - radius * 2f).coerceAtLeast(1f)
                val thumbX = radius + usable * fraction
                val corner = CornerRadius(trackH / 2f)

                drawRoundRect(
                    color = colors.subtle.copy(alpha = 0.28f),
                    topLeft = Offset(thumbX, cy - trackH / 2f),
                    size = Size((size.width - thumbX).coerceAtLeast(0f), trackH),
                    cornerRadius = corner,
                )
                drawRoundRect(
                    color = colors.accent,
                    topLeft = Offset(0f, cy - trackH / 2f),
                    size = Size(thumbX, trackH),
                    cornerRadius = corner,
                )
                drawCircle(color = colors.accent, radius = radius, center = Offset(thumbX, cy))
            }
        }
    }
}

private val SLIDER_TRACK_HEIGHT = 4.dp

private val SLIDER_THUMB_SIZE = 18.dp

@Composable
fun StyleSwitchRow(
    label: String,
    checked: Boolean,
    colors: StyleControlColors,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,

    enabled: Boolean = true,
) {
    Row(

        modifier = modifier.fillMaxWidth().heightIn(min = StyleRow.height),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = IReadType.SettingLabel,
                color = if (enabled) colors.content else colors.subtle,
            )
            if (hint != null) {

                Spacer(Modifier.height(IReadSpacing.xxs))
                Text(
                    text = hint,
                    style = IReadType.Caption,
                    color = colors.subtle,
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,

            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = IReadColor.NumericAccent,
                checkedBorderColor = IReadColor.NumericAccent,
            ),
        )
    }
}

@Composable
fun <T> StyleSwatchRow(
    label: String,
    options: List<T>,
    selected: T,
    swatchOf: (T) -> Pair<Color, Color>,
    labelOf: (T) -> String,
    colors: StyleControlColors,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = StyleRow.groupHeight)
            .padding(vertical = IReadSpacing.sm),
    ) {
        Text(label, style = IReadType.SettingLabel, color = colors.content)
        Spacer(Modifier.height(IReadSpacing.xs))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = StyleRow.optionAreaHeight),
            horizontalArrangement = Arrangement.spacedBy(IReadSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                val (background, _) = swatchOf(option)
                Column(
                    modifier = Modifier

                        .weight(1f)

                        .clickable { onSelect(option) }
                        .padding(vertical = IReadSpacing.xxs),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(SWATCH_SIZE)
                            .clip(SWATCH_SHAPE)
                            .background(background)
                            .border(
                                width = if (isSelected) SWATCH_SELECTED_BORDER else SWATCH_BORDER,
                                color = if (isSelected) colors.accent else colors.subtle.copy(alpha = 0.35f),
                                shape = SWATCH_SHAPE,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isSelected) {

                            Box(
                                modifier = Modifier
                                    .size(SWATCH_DOT_SIZE)
                                    .clip(CircleShape)
                                    .background(colors.accent),
                            )
                        }
                    }
                    Text(
                        text = labelOf(option),
                        style = IReadType.SettingLabel,
                        color = if (isSelected) colors.accent else colors.subtle,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private val SWATCH_SHAPE = RoundedCornerShape(10.dp)

private val SWATCH_DOT_SIZE = 10.dp

private val SWATCH_SIZE = 40.dp

private val SWATCH_BORDER = 1.dp
private val SWATCH_SELECTED_BORDER = 2.dp
