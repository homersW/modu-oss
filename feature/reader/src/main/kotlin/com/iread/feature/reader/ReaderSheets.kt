package com.iread.feature.reader

import com.iread.core.designsystem.component.GlyphPageScroll
import com.iread.core.designsystem.component.GlyphPageCurl
import com.iread.core.designsystem.component.GlyphPageCover
import com.iread.core.designsystem.component.GlyphPageSlide
import com.iread.core.designsystem.component.GlyphBack
import com.iread.core.designsystem.component.StyleIconOptionRow
import com.iread.core.model.ReaderPresetId
import com.iread.core.model.ReaderStyle
import com.iread.core.model.PageTurnMode
import com.iread.core.model.ReaderFont
import com.iread.core.model.ReaderFontWeight
import com.iread.core.model.ReaderLayoutMode
import com.iread.core.model.ReaderPaletteId
import com.iread.core.model.ReaderTextAlign
import com.iread.core.model.ReaderThemeMode
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import com.iread.core.designsystem.component.StyleControlColors
import com.iread.core.designsystem.component.StyleOptionRow
import com.iread.core.designsystem.component.StylePresetRow
import com.iread.core.designsystem.component.StyleSliderRow
import com.iread.core.designsystem.component.StyleSteps
import com.iread.core.designsystem.component.StyleStepperRow
import com.iread.core.designsystem.component.StyleSwatchRow
import com.iread.core.designsystem.component.StyleSwitchRow
import com.iread.core.designsystem.component.formatEm
import com.iread.core.designsystem.component.formatIndent
import com.iread.core.designsystem.component.formatTenth
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadIconSize
import com.iread.core.designsystem.token.IReadRadius
import com.iread.core.designsystem.token.IReadSize
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadType
import com.iread.core.designsystem.token.ReaderPalette
import com.iread.engine.reader.TextSearchHit
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderStyleSheet(
    style: ReaderStyle,
    palette: ReaderPalette,
    onStyleChange: (ReaderStyle) -> Unit,
    onDismiss: () -> Unit,

    presets: Map<ReaderPresetId, ReaderStyle> = emptyMap(),
    onApplyPreset: (ReaderPresetId) -> Unit = {},
    onSavePreset: (ReaderPresetId) -> Unit = {},
    onResetPreset: (ReaderPresetId) -> Unit = {},

    perBookStyle: Boolean = false,
    onPerBookStyleChange: (Boolean) -> Unit = {},

    autoReadOn: Boolean = false,
    onToggleAutoRead: () -> Unit = {},

    spreadHint: String? = null,
) {
    val colors = StyleControlColors(
        content = palette.chromeContent,
        subtle = palette.subtle,
        accent = IReadColor.Brand,
    )

    ReaderOverlayPanel(onDismiss = onDismiss, panelColor = palette.chrome) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(IReadSize.quickStylePanelHeightRatio)

                .verticalScroll(rememberScrollState())

                .padding(vertical = IReadSpacing.sm),
        ) {

            var showAdvanced by remember { mutableStateOf(false) }

            Row(
                modifier = Modifier
                    .fillMaxWidth()

                    .padding(start = IReadSpacing.xs, end = IReadSpacing.lg)
                    .heightIn(min = if (showAdvanced) IReadSize.topBar else 0.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (showAdvanced) {
                    IconButton(
                        onClick = { showAdvanced = false },
                        modifier = Modifier.size(IReadSize.minTouchTarget),
                    ) {
                        GlyphBack(contentDescription = "返回排版", tint = palette.chromeContent, modifier = Modifier.size(IReadIconSize.md))
                    }
                }
                Text(
                    text = if (showAdvanced) "更多设置" else "排版",
                    style = IReadType.PageTitle,
                    color = palette.chromeContent,
                    modifier = Modifier.weight(1f),
                )

                Text(
                    text = if (palette.dark) "夜间" else "日间",
                    style = IReadType.Caption,
                    color = palette.subtle,
                )
            }

            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = IReadSpacing.lg)) {
            if (!showAdvanced) {

                StyleStepperRow(
                    label = "字号",
                    value = "${style.fontSizeSp.roundToInt()}",
                    colors = colors,
                    onDecrease = { onStyleChange(style.copy(fontSizeSp = style.fontSizeSp - StyleSteps.FONT_SP)) },
                    onIncrease = { onStyleChange(style.copy(fontSizeSp = style.fontSizeSp + StyleSteps.FONT_SP)) },
                )

                StyleStepperRow(
                    label = "行距",
                    value = formatTenth(style.lineHeightMultiplier),
                    colors = colors,
                    onDecrease = {
                        onStyleChange(style.copy(lineHeightMultiplier = style.lineHeightMultiplier - StyleSteps.LINE_HEIGHT))
                    },
                    onIncrease = {
                        onStyleChange(style.copy(lineHeightMultiplier = style.lineHeightMultiplier + StyleSteps.LINE_HEIGHT))
                    },
                )

                if (style.brightnessFollowSystem) {
                    Text(
                        text = "跟随系统 · 手动 ${(style.brightness * 100).roundToInt()}%",
                        style = IReadType.Caption,
                        color = palette.subtle,
                        modifier = Modifier.padding(vertical = IReadSpacing.sm),
                    )
                } else {
                    StyleSliderRow(
                        label = "亮度",
                        value = style.brightness,
                        range = ReaderStyle.MIN_BRIGHTNESS..1f,
                        valueText = "${(style.brightness * 100).roundToInt()}%",
                        colors = colors,
                        onValueChange = { onStyleChange(style.copy(brightness = it)) },
                    )
                }

                Spacer(Modifier.height(IReadSpacing.sm))

                StyleOptionRow(
                    label = "背景",
                    options = ReaderThemeMode.entries.toList(),
                    selected = style.themeMode,
                    labelOf = { it.label },
                    colors = colors,
                    onSelect = { onStyleChange(style.copy(themeMode = it)) },
                )
                StyleSwatchRow(
                    label = if (palette.dark) "夜间色板" else "日间色板",
                    options = ReaderPaletteId.of(dark = palette.dark),
                    selected = if (palette.dark) style.nightPalette else style.dayPalette,
                    swatchOf = { id -> ReaderPalette.of(id).let { it.background to it.text } },
                    labelOf = { it.label },
                    colors = colors,
                    onSelect = {
                        if (palette.dark) {
                            onStyleChange(style.copy(nightPalette = it))
                        } else {
                            onStyleChange(style.copy(dayPalette = it))
                        }
                    },
                )

                Spacer(Modifier.height(IReadSpacing.sm))

                StyleIconOptionRow(
                    label = "翻页",
                    options = PageTurnMode.entries.toList(),
                    selected = style.turnMode,
                    labelOf = { it.label },
                    icon = { mode ->
                        val tint = if (mode == style.turnMode) colors.accent else colors.subtle
                        val size = Modifier.size(IReadIconSize.md)
                        when (mode) {
                            PageTurnMode.SLIDE -> GlyphPageSlide(tint = tint, modifier = size)
                            PageTurnMode.COVER -> GlyphPageCover(tint = tint, modifier = size)
                            PageTurnMode.CURL -> GlyphPageCurl(tint = tint, modifier = size)
                            PageTurnMode.SCROLL -> GlyphPageScroll(tint = tint, modifier = size)
                        }
                    },
                    colors = colors,
                    onSelect = { onStyleChange(style.copy(turnMode = it)) },
                )

                Spacer(Modifier.height(IReadSpacing.sm))

                StyleOptionRow(
                    label = "字体",
                    options = ReaderFont.selectable,
                    selected = style.font,
                    labelOf = { it.label },
                    colors = colors,
                    onSelect = { onStyleChange(style.copy(font = it)) },
                )

                Spacer(Modifier.height(IReadSpacing.md))

                Row(horizontalArrangement = Arrangement.spacedBy(IReadSpacing.sm)) {
                    QuickChip(
                        text = "纸张纹理",
                        active = style.paperTexture,
                        colors = colors,
                        onClick = { onStyleChange(style.copy(paperTexture = !style.paperTexture)) },
                        modifier = Modifier.weight(1f),
                    )

                    QuickChip(
                        text = if (autoReadOn) {
                            "自动阅读 ${ReaderStyle.AUTO_READ_LABELS[style.autoReadLevel.coerceIn(1, ReaderStyle.AUTO_READ_LABELS.size) - 1]}"
                        } else {
                            "自动阅读"
                        },
                        active = autoReadOn,
                        colors = colors,
                        onClick = { onToggleAutoRead() },
                        modifier = Modifier.weight(1f),
                    )
                    QuickChip(
                        text = "更多设置",
                        active = false,
                        colors = colors,
                        onClick = { showAdvanced = true },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(IReadSpacing.sm))
            } else {

                StyleSwitchRow(
                    label = "仅本书生效",
                    hint = if (perBookStyle) {
                        "改动只写进这本书，其它书继续跟随全局"
                    } else {
                        "现在是全局排版，改动会影响所有书"
                    },
                    checked = perBookStyle,
                    colors = colors,
                    onCheckedChange = onPerBookStyleChange,
                )

                if (presets.isNotEmpty()) {
                    Spacer(Modifier.height(IReadSpacing.xs))
                    PresetChips(
                        presets = presets,
                        colors = colors,
                        onApply = onApplyPreset,
                        onSaveCurrent = onSavePreset,
                        onResetFactory = onResetPreset,
                    )
                }

                Spacer(Modifier.height(IReadSpacing.md))

                StyleStepperRow(
                    label = "字号",
                    value = "${style.fontSizeSp.roundToInt()}",
                    colors = colors,
                    onDecrease = { onStyleChange(style.copy(fontSizeSp = style.fontSizeSp - StyleSteps.FONT_SP)) },
                    onIncrease = { onStyleChange(style.copy(fontSizeSp = style.fontSizeSp + StyleSteps.FONT_SP)) },
                )
                StyleStepperRow(
                    label = "行距",
                    value = formatTenth(style.lineHeightMultiplier),
                    colors = colors,
                    onDecrease = {
                        onStyleChange(style.copy(lineHeightMultiplier = style.lineHeightMultiplier - StyleSteps.LINE_HEIGHT))
                    },
                    onIncrease = {
                        onStyleChange(style.copy(lineHeightMultiplier = style.lineHeightMultiplier + StyleSteps.LINE_HEIGHT))
                    },
                )

                StyleStepperRow(
                    label = "首行缩进",
                    value = formatIndent(style.firstLineIndentEm),
                    colors = colors,
                    onDecrease = {
                        onStyleChange(style.copy(firstLineIndentEm = style.firstLineIndentEm - StyleSteps.INDENT))
                    },
                    onIncrease = {
                        onStyleChange(style.copy(firstLineIndentEm = style.firstLineIndentEm + StyleSteps.INDENT))
                    },
                )

                StyleStepperRow(
                    label = "字距",
                    value = formatEm(style.letterSpacingEm),
                    colors = colors,
                    onDecrease = {
                        onStyleChange(style.copy(letterSpacingEm = style.letterSpacingEm - StyleSteps.LETTER_SPACING))
                    },
                    onIncrease = {
                        onStyleChange(style.copy(letterSpacingEm = style.letterSpacingEm + StyleSteps.LETTER_SPACING))
                    },
                )

                StyleStepperRow(
                    label = "左右边距",
                    value = "${style.horizontalPaddingDp.roundToInt()} dp",
                    colors = colors,
                    onDecrease = {
                        onStyleChange(
                            style.copy(
                                paddingLeftDp = (style.paddingLeftDp - StyleSteps.PADDING)
                                    .coerceAtLeast(ReaderStyle.MIN_PADDING_DP),
                                paddingRightDp = (style.paddingRightDp - StyleSteps.PADDING)
                                    .coerceAtLeast(ReaderStyle.MIN_PADDING_DP),
                            ),
                        )
                    },
                    onIncrease = {
                        onStyleChange(
                            style.copy(
                                paddingLeftDp = (style.paddingLeftDp + StyleSteps.PADDING)
                                    .coerceAtMost(ReaderStyle.MAX_HORIZONTAL_PADDING_DP),
                                paddingRightDp = (style.paddingRightDp + StyleSteps.PADDING)
                                    .coerceAtMost(ReaderStyle.MAX_HORIZONTAL_PADDING_DP),
                            ),
                        )
                    },
                )

                Spacer(Modifier.height(IReadSpacing.sm))
                StyleOptionRow(
                    label = "背景",
                    options = ReaderThemeMode.entries.toList(),
                    selected = style.themeMode,
                    labelOf = { it.label },
                    colors = colors,
                    onSelect = { onStyleChange(style.copy(themeMode = it)) },
                )

                Spacer(Modifier.height(IReadSpacing.sm))

                StyleSwatchRow(
                    label = "日间色板",
                    options = ReaderPaletteId.of(dark = false),
                    selected = style.dayPalette,
                    swatchOf = { id -> ReaderPalette.of(id).let { it.background to it.text } },
                    labelOf = { it.label },
                    colors = colors,
                    onSelect = { onStyleChange(style.copy(dayPalette = it)) },
                )
                Spacer(Modifier.height(IReadSpacing.xs))
                StyleSwatchRow(
                    label = "夜间色板",
                    options = ReaderPaletteId.of(dark = true),
                    selected = style.nightPalette,
                    swatchOf = { id -> ReaderPalette.of(id).let { it.background to it.text } },
                    labelOf = { it.label },
                    colors = colors,
                    onSelect = { onStyleChange(style.copy(nightPalette = it)) },
                )

                Spacer(Modifier.height(IReadSpacing.sm))
                StyleOptionRow(
                    label = "翻页",
                    options = PageTurnMode.entries.toList(),
                    selected = style.turnMode,
                    labelOf = { it.label },
                    colors = colors,
                    onSelect = { onStyleChange(style.copy(turnMode = it)) },
                )

                Spacer(Modifier.height(IReadSpacing.sm))
                StyleOptionRow(
                    label = "字重",
                    options = ReaderFontWeight.entries.toList(),
                    selected = style.fontWeight,
                    labelOf = { it.label },
                    colors = colors,
                    onSelect = { onStyleChange(style.copy(fontWeight = it)) },
                )

                Spacer(Modifier.height(IReadSpacing.sm))
                StyleOptionRow(
                    label = "对齐",
                    options = ReaderTextAlign.entries.toList(),
                    selected = style.textAlign,
                    labelOf = { it.label },
                    colors = colors,
                    onSelect = { onStyleChange(style.copy(textAlign = it)) },
                )

                Spacer(Modifier.height(IReadSpacing.sm))

                StyleOptionRow(
                    label = "排版模式",
                    options = ReaderLayoutMode.entries.toList(),
                    selected = style.layoutMode,
                    labelOf = { it.label },
                    colors = colors,
                    onSelect = { onStyleChange(style.copy(layoutMode = it)) },
                )

                Spacer(Modifier.height(IReadSpacing.sm))

                StyleSliderRow(
                    label = "亮度",
                    value = style.brightness,
                    range = ReaderStyle.MIN_BRIGHTNESS..1f,
                    valueText = "${(style.brightness * 100).roundToInt()}%",
                    colors = colors,
                    onValueChange = { onStyleChange(style.copy(brightness = it)) },
                )
                StyleSliderRow(
                    label = "色温",
                    value = style.colorTemperature,
                    range = 0f..1f,
                    valueText = if (style.colorTemperature <= 0.01f) "关闭" else "${(style.colorTemperature * 100).roundToInt()}%",
                    colors = colors,
                    onValueChange = { onStyleChange(style.copy(colorTemperature = it)) },
                )

                StyleSwitchRow(
                    label = "自动阅读",
                    checked = autoReadOn,
                    colors = colors,
                    onCheckedChange = { onToggleAutoRead() },
                )
                StyleOptionRow(
                    label = "速度",
                    options = ReaderStyle.AUTO_READ_LEVELS,
                    selected = style.autoReadLevel.coerceIn(1, ReaderStyle.AUTO_READ_LABELS.size),
                    labelOf = { ReaderStyle.AUTO_READ_LABELS[it - 1] },
                    colors = colors,
                    onSelect = { onStyleChange(style.copy(autoReadLevel = it)) },
                )
                Text(

                    text = "点一下正文即暂停",
                    style = IReadType.Caption,
                    color = colors.subtle,
                    modifier = Modifier.padding(bottom = IReadSpacing.sm),
                )

                StyleSwitchRow(
                    label = "音量键翻页",
                    checked = style.volumeKeyPaging,
                    colors = colors,
                    onCheckedChange = { onStyleChange(style.copy(volumeKeyPaging = it)) },
                )

                StyleSwitchRow(
                    label = "横屏双页",
                    hint = spreadHint ?: if (style.turnMode == PageTurnMode.SCROLL) {
                        "上下滚动模式没有「页」，这一项不生效"
                    } else {
                        "平板横屏时并排两页；手机与竖屏不受影响"
                    },
                    checked = style.landscapeDoublePage,
                    colors = colors,
                    onCheckedChange = { onStyleChange(style.copy(landscapeDoublePage = it)) },
                )
                StyleSwitchRow(
                    label = "屏幕常亮",
                    checked = style.keepScreenOn,
                    colors = colors,
                    onCheckedChange = { onStyleChange(style.copy(keepScreenOn = it)) },
                )
                StyleSwitchRow(
                    label = "纸张纹理",
                    checked = style.paperTexture,
                    colors = colors,
                    onCheckedChange = { onStyleChange(style.copy(paperTexture = it)) },
                )

                Spacer(Modifier.height(IReadSpacing.md))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = IReadSize.minTouchTarget)
                        .clip(RoundedCornerShape(IReadRadius.md))
                        .border(
                            width = 1.dp,
                            color = colors.accent.copy(alpha = 0.55f),
                            shape = RoundedCornerShape(IReadRadius.md),
                        )
                        .clickable(role = Role.Button, onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "完成", style = IReadType.Body, color = colors.accent)
                }
            }
            }

            Spacer(Modifier.height(IReadSpacing.lg + IReadSize.readerGestureReserve))
        }
    }
}

@Composable
private fun PresetChips(
    presets: Map<ReaderPresetId, ReaderStyle>,
    colors: StyleControlColors,
    onApply: (ReaderPresetId) -> Unit,
    onSaveCurrent: (ReaderPresetId) -> Unit,
    onResetFactory: (ReaderPresetId) -> Unit,
) {
    var editing by remember { mutableStateOf<ReaderPresetId?>(null) }

    StylePresetRow(
        presets = ReaderPresetId.entries.filter { it in presets },
        labelOf = { it.label },
        colors = colors,
        onApply = onApply,
        onLongPress = { editing = it },
        hint = "长按可编辑",
    )

    val target = editing
    if (target != null) {
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("「${target.label}」预设") },
            text = { Text("用当前排版覆盖它，会替换掉这套预设现有的样子；恢复出厂则回到内置的那一套。") },
            confirmButton = {
                TextButton(onClick = {
                    editing = null
                    onSaveCurrent(target)
                }) { Text("用当前排版覆盖") }
            },
            dismissButton = {
                TextButton(onClick = {
                    editing = null
                    onResetFactory(target)
                }) { Text("恢复出厂") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSearchSheet(
    state: ReaderViewModel.SearchState,
    toc: List<TocEntry>,
    palette: ReaderPalette,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onOpenHit: (TextSearchHit) -> Unit,
    onReturnToOrigin: () -> Unit,
    onDismiss: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(state.query) {
        if (state.query.isBlank()) return@LaunchedEffect
        delay(SEARCH_DEBOUNCE_MS)
        onSubmit()
    }

    ReaderOverlayPanel(onDismiss = onDismiss, panelColor = palette.chrome) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(IReadSize.readerPanelHeightRatio),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = IReadSpacing.lg),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("搜索", style = IReadType.PageTitle, color = palette.chromeContent, modifier = Modifier.weight(1f))
                if (state.hasOrigin) {

                    TextButton(onClick = onReturnToOrigin) {
                        Text("返回原位置", style = IReadType.Caption, color = IReadColor.Brand)
                    }
                }
            }
            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                placeholder = { Text("搜索本书正文", style = IReadType.Body) },
                singleLine = true,
                textStyle = IReadType.Body,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = IReadSpacing.lg, vertical = IReadSpacing.xs)
                    .focusRequester(focusRequester),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        onSubmit()
                        keyboard?.hide()
                    },
                ),
            )
            Text(
                text = searchStatusText(state),
                style = IReadType.Caption,
                color = if (state.truncated) IReadColor.Brand else palette.subtle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().padding(horizontal = IReadSpacing.xl, vertical = IReadSpacing.xs),
            )
            Spacer(Modifier.height(IReadSpacing.xs))
            LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {
                items(state.hits, key = { "${it.chapterIndex}-${it.charOffset}" }) { hit ->
                    SearchHitRow(
                        hit = hit,
                        chapterTitle = toc.firstOrNull { it.chapterIndex == hit.chapterIndex }?.title.orEmpty(),
                        palette = palette,
                        onClick = { onOpenHit(hit) },
                    )
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }
}

@Composable
private fun SearchHitRow(
    hit: TextSearchHit,
    chapterTitle: String,
    palette: ReaderPalette,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IReadSize.minTouchTarget)
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = IReadSpacing.xl, vertical = IReadSpacing.sm),
    ) {
        Text(
            text = chapterTitle,
            style = IReadType.Caption,
            color = palette.subtle,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = highlightSnippet(hit),
            style = IReadType.Body,
            color = palette.chromeContent,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun highlightSnippet(hit: TextSearchHit): AnnotatedString {

    val start = hit.snippetHitStart.coerceIn(0, hit.snippet.length)
    val end = hit.snippetHitEnd.coerceIn(start, hit.snippet.length)
    return buildAnnotatedString {
        append(hit.snippet.substring(0, start))
        withStyle(SpanStyle(color = IReadColor.Brand, fontWeight = FontWeight.Bold)) {
            append(hit.snippet.substring(start, end))
        }
        append(hit.snippet.substring(end))
    }
}

private fun searchStatusText(state: ReaderViewModel.SearchState): String = when {

    state.unsupported -> "这本书暂不支持搜索"
    state.running -> "正在搜索… ${(state.progress * 100).roundToInt()}%"
    state.query.isBlank() -> "输入关键词，搜索本书正文"
    state.completed && state.hits.isEmpty() -> "没有找到「${state.query}」"
    state.hits.isNotEmpty() -> buildString {
        append("找到 ${state.hits.size} 处")
        if (state.truncated) append("，仅显示前 ${state.hits.size} 条")
    }
    else -> ""
}

private const val SEARCH_DEBOUNCE_MS = 300L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EncodingPickerSheet(
    options: List<TextEncodingOption>,
    currentId: String?,
    palette: ReaderPalette,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
) {

    ReaderOverlayPanel(onDismiss = onDismiss, panelColor = palette.chrome) { _ ->
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = IReadSpacing.lg)) {
            Text(
                text = "文本编码",
                style = IReadType.PageTitle,
                color = palette.chromeContent,
                modifier = Modifier.padding(horizontal = IReadSpacing.xl),
            )
            Text(

                text = "选错会更乱。看到乱码就换一个再试 —— 书还在，进度和笔记也不会丢。",
                style = IReadType.Caption,
                color = palette.subtle,
                modifier = Modifier.padding(horizontal = IReadSpacing.xl, vertical = IReadSpacing.sm),
            )
            EncodingRow(
                label = "自动检测",
                selected = currentId == null,
                palette = palette,
                onClick = { onPick(null) },
            )
            options.forEach { option ->
                EncodingRow(
                    label = option.label,
                    selected = option.id == currentId,
                    palette = palette,
                    onClick = { onPick(option.id) },
                )
            }
        }
    }
}

@Composable
private fun EncodingRow(
    label: String,
    selected: Boolean,
    palette: ReaderPalette,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IReadSize.minTouchTarget)
            .clickable(onClick = onClick)
            .padding(horizontal = IReadSpacing.xl, vertical = IReadSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = IReadType.Body,
                color = if (selected) IReadColor.Brand else palette.chromeContent,
            )
        }

        if (selected) {
            Text(text = "✓", style = IReadType.Body, color = IReadColor.Brand)
        }
    }
}

@Composable
internal fun ChapterRenameDialog(
    entry: TocEntry,
    palette: ReaderPalette,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {

    var text by remember(entry) { mutableStateOf(entry.title) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("修改章节标题", style = IReadType.PageTitle, color = palette.chromeContent) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text("标题") },
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) {
                Text("保存", color = IReadColor.Brand)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
private fun QuickChip(
    text: String,
    active: Boolean,
    colors: StyleControlColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {

    val chipShape = RoundedCornerShape(IReadRadius.md)
    Box(
        modifier = modifier
            .heightIn(min = IReadSize.minTouchTarget)
            .clip(chipShape)
            .background(if (active) colors.accent.copy(alpha = 0.18f) else Color.Transparent)
            .border(
                width = 1.dp,
                color = if (active) colors.accent else colors.subtle.copy(alpha = 0.4f),
                shape = chipShape,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = IReadType.Caption,
            color = if (active) colors.accent else colors.subtle,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = IReadSpacing.sm),
        )
    }
}
