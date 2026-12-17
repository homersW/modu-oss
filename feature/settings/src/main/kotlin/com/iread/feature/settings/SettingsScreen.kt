package com.iread.feature.settings

import com.iread.core.designsystem.token.IReadRadius
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import com.iread.core.designsystem.component.GlyphChevronRight
import com.iread.core.designsystem.component.GlyphReset
import com.iread.core.designsystem.component.GlyphDownload
import com.iread.core.designsystem.component.GlyphChecklist
import com.iread.core.designsystem.component.GlyphLines
import com.iread.core.designsystem.component.GlyphType
import com.iread.core.designsystem.component.GlyphPageScroll
import com.iread.core.designsystem.component.GlyphPageCurl
import com.iread.core.designsystem.component.GlyphPageCover
import com.iread.core.designsystem.component.GlyphPageSlide
import com.iread.core.designsystem.component.GlyphSun
import com.iread.core.designsystem.component.GlyphSliders
import com.iread.core.designsystem.component.GlyphBack
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.iread.core.data.repo.ReaderPresetStore
import com.iread.core.data.repo.ReaderStyleStore
import com.iread.core.designsystem.component.IReadGroupCard
import com.iread.core.designsystem.component.StyleControlColors
import com.iread.core.designsystem.component.StyleIconOptionRow
import com.iread.core.designsystem.component.StyleOptionRow
import com.iread.core.designsystem.component.StyleSliderRow
import com.iread.core.designsystem.component.StylePresetRow
import com.iread.core.designsystem.component.StyleRow
import com.iread.core.designsystem.component.StyleSteps
import com.iread.core.designsystem.component.StyleStepperRow
import com.iread.core.designsystem.component.StyleSwatchRow
import com.iread.core.designsystem.component.StyleSwitchRow
import com.iread.core.designsystem.component.formatEm
import com.iread.core.designsystem.component.formatIndent
import com.iread.core.designsystem.component.formatTenth
import com.iread.core.designsystem.component.pageBackgroundBrush
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadIconSize
import com.iread.core.designsystem.token.IReadSize
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadType
import com.iread.core.designsystem.theme.IReadSettingsFeedback
import com.iread.core.designsystem.token.ReaderPalette
import com.iread.core.model.PageTurnMode
import com.iread.core.model.ReaderFont
import com.iread.core.model.ReaderFontWeight
import com.iread.core.model.ReaderLayoutMode
import com.iread.core.model.ReaderPaletteId
import com.iread.core.model.ReaderPresetId
import com.iread.core.model.PageNumberStyle
import com.iread.core.model.ReaderStyle
import com.iread.core.model.ReaderTextAlign
import com.iread.core.model.ReaderThemeMode
import kotlin.math.roundToInt

private enum class SettingsPage(val title: String) {
    HOME("设置"),
    READING("阅读设置"),
    BEHAVIOR("翻页与操作"),
    DATA("数据与备份"),
}

/** 设置页面。 */
@Composable
fun SettingsScreen(
    styleStore: ReaderStyleStore,
    modifier: Modifier = Modifier,
    onOpenBackup: () -> Unit = {},

    onExportBackup: () -> Unit = {},

    stats: com.iread.core.data.repo.StatsRepository? = null,

    presetStore: ReaderPresetStore? = null,

    localFontLabel: String? = null,

    localFontCount: Int = 0,

    onOpenFonts: (() -> Unit)? = null,

    onOpenAbout: () -> Unit = {},

    cache: CacheStatsSource? = null,

    maintenance: DataMaintenancePort? = null,
) {

    var page by rememberSaveable { mutableStateOf(SettingsPage.HOME) }
    androidx.activity.compose.BackHandler(enabled = page != SettingsPage.HOME) {
        page = SettingsPage.HOME
    }

    val viewModel: SettingsViewModel = viewModel { SettingsViewModel(styleStore, presetStore) }
    val style by viewModel.style.collectAsState()
    val presets by viewModel.presetStyles.collectAsState()

    val colors = StyleControlColors(
        content = IReadColor.TextPrimary,
        subtle = IReadColor.TextSecondary,
        accent = IReadColor.Brand,
    )
    val onChange: (ReaderStyle) -> Unit = { viewModel.update(it) }

    var cacheStats by remember(cache) { mutableStateOf(CacheStats()) }
    var clearing by remember(cache) { mutableStateOf(false) }
    var confirmClearCache by remember { mutableStateOf(false) }

    var confirmReset by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val appVersion = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()
    }
    var cacheMessage by remember { mutableStateOf<String?>(null) }
    val cacheScope = rememberCoroutineScope()
    LaunchedEffect(cache) {
        cacheStats = cache?.stats() ?: CacheStats()
    }

    var dangerAction by remember { mutableStateOf<DangerAction?>(null) }
    var dangerCount by remember { mutableStateOf<Int?>(null) }
    var dangerBusy by remember { mutableStateOf(false) }
    val dangerMessages = remember { androidx.compose.runtime.mutableStateMapOf<DangerAction, String>() }
    val dangerScope = rememberCoroutineScope()

    IReadSettingsFeedback {
        Column(
            modifier = modifier
                .fillMaxSize()

                .background(pageBackgroundBrush())
                .verticalScroll(rememberScrollState()),
        ) {
            if (confirmReset) {
                AlertDialog(
                    onDismissRequest = { confirmReset = false },
                    title = { Text("恢复所有设置？", style = IReadType.PageTitle) },
                    text = {
                        Text(
                            text = "将恢复全部设置到默认值，不影响书架书籍、分类、分组、源文件、" +
                                "阅读进度、书签和笔记。已导入的自定义字体文件不会删除，" +
                                "但当前字体选择将恢复默认。",
                            style = IReadType.Body,
                            color = IReadColor.TextSecondary,
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmReset = false
                            viewModel.resetToDefault()
                        }) { Text("恢复默认", color = IReadColor.Brand) }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmReset = false }) { Text("取消") }
                    },
                )
            }

            if (confirmClearCache && cache != null) {
                AlertDialog(
                    onDismissRequest = { confirmClearCache = false },
                    title = { Text("清理解析产物？", style = IReadType.PageTitle) },
                    text = {
                        Text(
                            text = "会释放 ${formatCacheBytes(cacheStats.derivedBytes)}。\n" +
                                "书不会消失、阅读位置也不变，只是下次打开 EPUB 时要重新解析一次（几秒）。\n" +
                                "封面不受影响。",
                            style = IReadType.Body,
                            color = IReadColor.TextSecondary,
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = {
                            confirmClearCache = false
                            clearing = true
                            cacheScope.launch {
                                val freed = runCatching { cache.clearDerived() }.getOrDefault(0L)
                                cacheStats = cache.stats()
                                clearing = false
                                cacheMessage = if (freed > 0) "已释放 ${formatCacheBytes(freed)}" else "没有可清理的内容"
                            }
                        }) {
                            Text("清理", color = IReadColor.Brand)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmClearCache = false }) { Text("取消") }
                    },
                )
            }

            dangerAction?.let { action ->
                AlertDialog(
                    onDismissRequest = { if (!dangerBusy) dangerAction = null },
                    title = { Text("${action.title}？", style = IReadType.PageTitle) },
                    text = {
                        val count = dangerCount
                        Text(
                            text = when {
                                count == null -> "正在统计…"
                                count == 0 -> "现在没有可删除的内容。"
                                else -> "将删除 $count 条，此操作无法撤销。\n" +
                                    when (action) {
                                        DangerAction.ANNOTATIONS ->
                                            "阅读进度、「已读完」、书籍与源文件都不受影响。"
                                        DangerAction.SESSIONS ->
                                            "书籍、阅读进度、书签笔记与「已读完」都不受影响。"
                                    }
                            },
                            style = IReadType.Body,
                            color = IReadColor.TextSecondary,
                        )
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !dangerBusy && (dangerCount ?: 0) > 0,
                            onClick = {
                                val port = maintenance ?: return@TextButton
                                dangerBusy = true
                                dangerScope.launch {
                                    val deleted = runCatching { port.clear(action) }.getOrDefault(0)
                                    dangerMessages[action] = dangerResultMessage(action, deleted)
                                    dangerBusy = false
                                    dangerAction = null
                                    dangerCount = null
                                }
                            },
                        ) {
                            Text(if (dangerBusy) "正在删除…" else "删除", color = IReadColor.Brand)
                        }
                    },
                    dismissButton = {
                        TextButton(
                            enabled = !dangerBusy,
                            onClick = { dangerAction = null },
                        ) { Text("取消") }
                    },
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IReadSize.topBar)
                    .padding(horizontal = IReadSpacing.screenHorizontal),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (page != SettingsPage.HOME) {
                    IconButton(
                        onClick = { page = SettingsPage.HOME },
                        modifier = Modifier.size(IReadSize.minTouchTarget),
                    ) {
                        GlyphBack(contentDescription = "返回", tint = IReadColor.TextPrimary)
                    }
                }
                Text(
                    text = page.title,

                    style = IReadType.PageTitle,
                    color = IReadColor.TextPrimary,
                )
            }

            if (page == SettingsPage.HOME) {

                SettingsStatsCard(
                    stats = stats,
                    modifier = Modifier.padding(horizontal = IReadSpacing.screenHorizontal),
                )

                Spacer(Modifier.height(IReadSpacing.lg))
                SettingsGroup(title = "常用", icon = { GlyphSliders(tint = IReadColor.NumericAccent, modifier = Modifier.size(IReadIconSize.sm)) }) {
                    StyleStepperRow(

                        modifier = Modifier.padding(horizontal = CARD_PADDING),
                        label = "字号",

                        value = "${style.fontSizeSp.roundToInt()}",
                        colors = colors,
                        onDecrease = { onChange(style.copy(fontSizeSp = style.fontSizeSp - StyleSteps.FONT_SP)) },
                        onIncrease = { onChange(style.copy(fontSizeSp = style.fontSizeSp + StyleSteps.FONT_SP)) },
                    )
                    SettingsDivider()
                    StyleStepperRow(

                        modifier = Modifier.padding(horizontal = CARD_PADDING),
                        label = "行距",
                        value = formatTenth(style.lineHeightMultiplier),
                        colors = colors,
                        onDecrease = {
                            onChange(style.copy(lineHeightMultiplier = style.lineHeightMultiplier - StyleSteps.LINE_HEIGHT))
                        },
                        onIncrease = {
                            onChange(style.copy(lineHeightMultiplier = style.lineHeightMultiplier + StyleSteps.LINE_HEIGHT))
                        },
                    )
                    SettingsDivider()
                    StyleOptionRow(

                        modifier = Modifier.padding(horizontal = CARD_PADDING),
                        label = "背景",
                        options = ReaderThemeMode.entries.toList(),
                        selected = style.themeMode,
                        labelOf = { it.label },
                        colors = colors,
                        onSelect = { onChange(style.copy(themeMode = it)) },
                    )
                }

                Spacer(Modifier.height(IReadSpacing.lg))
                SettingsGroup(title = "设置项") {
                    SettingsRow(
                        title = "阅读设置",
                        onClick = { page = SettingsPage.READING },
                    )
                    SettingsDivider()
                    SettingsRow(
                        title = "翻页与操作",
                        onClick = { page = SettingsPage.BEHAVIOR },
                    )
                    SettingsDivider()
                    SettingsRow(
                        title = "数据与备份",
                        onClick = { page = SettingsPage.DATA },
                    )
                    SettingsDivider()
                    SettingsRow(
                        title = "关于",
                        onClick = onOpenAbout,
                        value = appVersion,
                    )
                }
            }

            if (page == SettingsPage.READING) {
            Spacer(Modifier.height(IReadSpacing.lg))
            SettingsGroup(
                title = "阅读偏好",
                icon = { GlyphSun(tint = IReadColor.NumericAccent, modifier = Modifier.size(IReadIconSize.sm)) }) {

                StyleSwatchRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "日间色板",
                    options = ReaderPaletteId.of(dark = false),
                    selected = style.dayPalette,
                    swatchOf = { id -> ReaderPalette.of(id).let { it.background to it.text } },
                    labelOf = { it.label },
                    colors = colors,
                    onSelect = { onChange(style.copy(dayPalette = it)) },
                )
                SettingsDivider()
                StyleSwatchRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "夜间色板",
                    options = ReaderPaletteId.of(dark = true),
                    selected = style.nightPalette,
                    swatchOf = { id -> ReaderPalette.of(id).let { it.background to it.text } },
                    labelOf = { it.label },
                    colors = colors,
                    onSelect = { onChange(style.copy(nightPalette = it)) },
                )
                SettingsDivider()
                StyleSwitchRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "亮度跟随系统",
                    checked = style.brightnessFollowSystem,
                    colors = colors,
                    onCheckedChange = { onChange(style.copy(brightnessFollowSystem = it)) },
                )
                SettingsDivider()

                if (style.brightnessFollowSystem) {
                    SettingsInfoRow(

                        modifier = Modifier.padding(horizontal = CARD_PADDING),
                        title = "手动亮度",
                        value = "${(style.brightness * 100).roundToInt()}%",
                    )
                } else StyleSliderRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "亮度",
                    value = style.brightness,
                    range = ReaderStyle.MIN_BRIGHTNESS..1f,
                    valueText = "${(style.brightness * 100).roundToInt()}%",
                    colors = colors,
                    onValueChange = { onChange(style.copy(brightness = it)) },
                )
                SettingsDivider()
                StyleSliderRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "色温",
                    value = style.colorTemperature,
                    range = 0f..1f,

                    valueText = "${colorTempKelvin(style.colorTemperature)} K",
                    colors = colors,
                    onValueChange = { onChange(style.copy(colorTemperature = it)) },
                )
            }
            }
            if (page == SettingsPage.BEHAVIOR) {
            Spacer(Modifier.height(IReadSpacing.lg))
            SettingsGroup(
                title = "翻页",
                icon = { GlyphPageSlide(tint = IReadColor.NumericAccent, modifier = Modifier.size(IReadIconSize.sm)) }) {

                StyleIconOptionRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "翻页方式",
                    options = PageTurnMode.entries.toList(),
                    selected = style.turnMode,
                    labelOf = { it.label },
                    icon = { mode ->
                        when (mode) {
                            PageTurnMode.SLIDE -> GlyphPageSlide(tint = colors.accent, modifier = Modifier.size(IReadIconSize.md))
                            PageTurnMode.COVER -> GlyphPageCover(tint = colors.accent, modifier = Modifier.size(IReadIconSize.md))
                            PageTurnMode.CURL -> GlyphPageCurl(tint = colors.accent, modifier = Modifier.size(IReadIconSize.md))
                            PageTurnMode.SCROLL -> GlyphPageScroll(tint = colors.accent, modifier = Modifier.size(IReadIconSize.md))
                        }
                    },
                    colors = colors,
                    onSelect = { onChange(style.copy(turnMode = it)) },
                )
                SettingsDivider()
                StyleSwitchRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "音量键翻页",
                    checked = style.volumeKeyPaging,
                    colors = colors,
                    onCheckedChange = { onChange(style.copy(volumeKeyPaging = it)) },
                )
                SettingsDivider()
                StyleSwitchRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "单手模式",
                    checked = style.singleHandMode,
                    colors = colors,
                    onCheckedChange = { onChange(style.copy(singleHandMode = it)) },
                )
                SettingsDivider()
                StyleSwitchRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "左手持机",

                    checked = style.leftHandMode,
                    colors = colors,

                    enabled = style.singleHandMode,
                    onCheckedChange = { onChange(style.copy(leftHandMode = it)) },
                )
            }
            }
            if (page == SettingsPage.READING) {
            Spacer(Modifier.height(IReadSpacing.lg))
            SettingsGroup(
                title = "排版",
                icon = { GlyphType(tint = IReadColor.NumericAccent, modifier = Modifier.size(IReadIconSize.sm)) }) {

                if (presets.isNotEmpty()) {
                    PresetRow(

                        modifier = Modifier.padding(horizontal = CARD_PADDING),
                        presets = presets,
                        colors = colors,
                        onApply = viewModel::applyPreset,
                        onSaveCurrent = viewModel::savePreset,
                        onResetFactory = viewModel::resetPreset,
                    )
                    SettingsDivider()
                }
                StyleStepperRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "首行缩进",
                    value = formatIndent(style.firstLineIndentEm),
                    colors = colors,
                    onDecrease = { onChange(style.copy(firstLineIndentEm = style.firstLineIndentEm - StyleSteps.INDENT)) },
                    onIncrease = { onChange(style.copy(firstLineIndentEm = style.firstLineIndentEm + StyleSteps.INDENT)) },
                )
                SettingsDivider()

                StyleStepperRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "字距",
                    value = formatEm(style.letterSpacingEm),
                    colors = colors,
                    onDecrease = {
                        onChange(style.copy(letterSpacingEm = style.letterSpacingEm - StyleSteps.LETTER_SPACING))
                    },
                    onIncrease = {
                        onChange(style.copy(letterSpacingEm = style.letterSpacingEm + StyleSteps.LETTER_SPACING))
                    },
                )
                SettingsDivider()

                StyleStepperRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "左边距",
                    value = "${style.paddingLeftDp.roundToInt()} dp",
                    colors = colors,
                    onDecrease = {
                        onChange(style.copy(paddingLeftDp = (style.paddingLeftDp - StyleSteps.PADDING)
                            .coerceIn(ReaderStyle.MIN_PADDING_DP, ReaderStyle.MAX_HORIZONTAL_PADDING_DP)))
                    },
                    onIncrease = {
                        onChange(style.copy(paddingLeftDp = (style.paddingLeftDp + StyleSteps.PADDING)
                            .coerceIn(ReaderStyle.MIN_PADDING_DP, ReaderStyle.MAX_HORIZONTAL_PADDING_DP)))
                    },
                )
                SettingsDivider()
                StyleStepperRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "右边距",
                    value = "${style.paddingRightDp.roundToInt()} dp",
                    colors = colors,
                    onDecrease = {
                        onChange(style.copy(paddingRightDp = (style.paddingRightDp - StyleSteps.PADDING)
                            .coerceIn(ReaderStyle.MIN_PADDING_DP, ReaderStyle.MAX_HORIZONTAL_PADDING_DP)))
                    },
                    onIncrease = {
                        onChange(style.copy(paddingRightDp = (style.paddingRightDp + StyleSteps.PADDING)
                            .coerceIn(ReaderStyle.MIN_PADDING_DP, ReaderStyle.MAX_HORIZONTAL_PADDING_DP)))
                    },
                )
                SettingsDivider()
                StyleStepperRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "上边距",
                    value = "${style.paddingTopDp.roundToInt()} dp",
                    colors = colors,
                    onDecrease = {
                        onChange(style.copy(paddingTopDp = (style.paddingTopDp - StyleSteps.PADDING)
                            .coerceIn(ReaderStyle.MIN_PADDING_DP, ReaderStyle.MAX_VERTICAL_PADDING_DP)))
                    },
                    onIncrease = {
                        onChange(style.copy(paddingTopDp = (style.paddingTopDp + StyleSteps.PADDING)
                            .coerceIn(ReaderStyle.MIN_PADDING_DP, ReaderStyle.MAX_VERTICAL_PADDING_DP)))
                    },
                )
                SettingsDivider()
                StyleStepperRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "下边距",
                    value = "${style.paddingBottomDp.roundToInt()} dp",
                    colors = colors,
                    onDecrease = {
                        onChange(style.copy(paddingBottomDp = (style.paddingBottomDp - StyleSteps.PADDING)
                            .coerceIn(ReaderStyle.MIN_PADDING_DP, ReaderStyle.MAX_VERTICAL_PADDING_DP)))
                    },
                    onIncrease = {
                        onChange(style.copy(paddingBottomDp = (style.paddingBottomDp + StyleSteps.PADDING)
                            .coerceIn(ReaderStyle.MIN_PADDING_DP, ReaderStyle.MAX_VERTICAL_PADDING_DP)))
                    },
                )
            }
            }
            if (page == SettingsPage.READING) {
            Spacer(Modifier.height(IReadSpacing.lg))
            SettingsGroup(
                title = "字体与版式",
                icon = { GlyphLines(tint = IReadColor.NumericAccent, modifier = Modifier.size(IReadIconSize.sm)) }) {
                StyleOptionRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "正文字体",

                    options = ReaderFont.selectable,
                    selected = style.font,
                    labelOf = { it.label },
                    colors = colors,
                    onSelect = { onChange(style.copy(font = it)) },
                )
                SettingsDivider()

                if (onOpenFonts != null) {
                    SettingsRow(
                        title = "本地字体",

                        subtitle = buildString {
                            append("已导入 $localFontCount / 20，点击管理")
                            if (localFontLabel != null) append("（当前：$localFontLabel）")
                        },
                        onClick = onOpenFonts,
                    )
                    SettingsDivider()
                }
                StyleOptionRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "字重",
                    options = ReaderFontWeight.entries.toList(),
                    selected = style.fontWeight,
                    labelOf = { it.label },
                    colors = colors,
                    onSelect = { onChange(style.copy(fontWeight = it)) },
                )
                SettingsDivider()
                StyleOptionRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "对齐",
                    options = ReaderTextAlign.entries.toList(),
                    selected = style.textAlign,
                    labelOf = { it.label },
                    colors = colors,
                    onSelect = { onChange(style.copy(textAlign = it)) },
                )
                SettingsDivider()

                StyleOptionRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "排版模式",
                    options = ReaderLayoutMode.entries.toList(),
                    selected = style.layoutMode,
                    labelOf = { it.label },
                    colors = colors,
                    onSelect = { onChange(style.copy(layoutMode = it)) },
                )
            }
            }

            if (page == SettingsPage.BEHAVIOR) {
            Spacer(Modifier.height(IReadSpacing.lg))
            SettingsGroup(
                title = "阅读器功能",
                icon = { GlyphChecklist(tint = IReadColor.NumericAccent, modifier = Modifier.size(IReadIconSize.sm)) }) {

                StyleSwitchRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "沉浸态显示信息",
                    checked = style.showImmersiveInfo,
                    colors = colors,
                    onCheckedChange = { onChange(style.copy(showImmersiveInfo = it)) },
                )
                SettingsDivider()
                StyleSwitchRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "下拉快捷书签",

                    checked = style.pullDownBookmark,
                    colors = colors,
                    onCheckedChange = { onChange(style.copy(pullDownBookmark = it)) },
                )
                SettingsDivider()
                StyleSwitchRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "章节提示",
                    checked = style.showChapterHint,
                    colors = colors,
                    onCheckedChange = { onChange(style.copy(showChapterHint = it)) },
                )
                SettingsDivider()
                StyleSwitchRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "页码 / 百分比",
                    checked = style.showPageNumber,
                    colors = colors,
                    onCheckedChange = { onChange(style.copy(showPageNumber = it)) },
                )
                SettingsDivider()

                StyleOptionRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "页码样式",
                    options = PageNumberStyle.entries.toList(),
                    selected = style.pageNumberStyle,
                    labelOf = { it.label },
                    colors = colors,
                    onSelect = { onChange(style.copy(pageNumberStyle = it)) },
                )
                SettingsDivider()

                StyleSwitchRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "状态栏常驻",
                    checked = style.statusBarAlwaysVisible,
                    colors = colors,
                    onCheckedChange = { onChange(style.copy(statusBarAlwaysVisible = it)) },
                )
                SettingsDivider()
                StyleSwitchRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "时间",
                    checked = style.showClock,
                    colors = colors,
                    onCheckedChange = { onChange(style.copy(showClock = it)) },
                )
                SettingsDivider()
                StyleSwitchRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "电量",
                    checked = style.showBattery,
                    colors = colors,
                    onCheckedChange = { onChange(style.copy(showBattery = it)) },
                )
                SettingsDivider()

                StyleSwitchRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "屏幕常亮",
                    checked = style.keepScreenOn,
                    colors = colors,
                    onCheckedChange = { onChange(style.copy(keepScreenOn = it)) },
                )
                SettingsDivider()
                StyleSwitchRow(

                    modifier = Modifier.padding(horizontal = CARD_PADDING),
                    label = "纸张纹理",
                    checked = style.paperTexture,
                    colors = colors,
                    onCheckedChange = { onChange(style.copy(paperTexture = it)) },
                )
            }
            }
            if (page == SettingsPage.DATA) {
            Spacer(Modifier.height(IReadSpacing.lg))
            SettingsGroup(
                title = "备份与导出",
                icon = { GlyphDownload(tint = IReadColor.NumericAccent, modifier = Modifier.size(IReadIconSize.sm)) },

                onTitleClick = onOpenBackup,
            ) {

                Button(
                    onClick = onExportBackup,
                    colors = ButtonDefaults.buttonColors(containerColor = IReadColor.Brand),
                    shape = RoundedCornerShape(IReadRadius.lg),

                    modifier = Modifier
                        .padding(horizontal = CARD_PADDING)
                        .fillMaxWidth()
                        .heightIn(min = IReadSize.minTouchTarget),
                ) {
                    Text("导出备份", style = IReadType.Body)
                }
                Spacer(Modifier.height(IReadSpacing.sm))
                SettingsDivider()
                SettingsRow(
                    title = "本地备份与恢复",
                    subtitle = "导出、导出书签笔记、从备份恢复",
                    onClick = onOpenBackup,
                )

                if (cache != null) {
                    SettingsDivider()
                    SettingsInfoRow(

                        modifier = Modifier.padding(horizontal = CARD_PADDING),
                        title = "EPUB 解析产物",
                        value = formatCacheBytes(cacheStats.derivedBytes),
                    )
                    SettingsDivider()
                    SettingsInfoRow(

                        modifier = Modifier.padding(horizontal = CARD_PADDING),
                        title = "封面",
                        value = formatCacheBytes(cacheStats.coverBytes),
                    )
                    SettingsDivider()
                    SettingsRow(
                        title = when {
                            clearing -> "正在清理…"
                            cacheStats.derivedBytes == 0L -> "清理解析产物"
                            else -> "清理解析产物（释放 ${formatCacheBytes(cacheStats.derivedBytes)}）"
                        },
                        subtitle = when {

                            cacheMessage != null -> cacheMessage!!
                            cacheStats.derivedBytes == 0L -> "没有可清理的产物"
                            else -> ""
                        },
                        onClick = {
                            if (!clearing && cacheStats.derivedBytes > 0L) confirmClearCache = true
                        },
                    )
                }
            }
            }

            if (page == SettingsPage.DATA) {
            Spacer(Modifier.height(IReadSpacing.lg))
            SettingsGroup(

                title = "重置",
                icon = { GlyphReset(tint = IReadColor.NumericAccent, modifier = Modifier.size(IReadIconSize.sm)) }) {

                SettingsRow(
                    title = "恢复所有设置默认值",
                    subtitle = "不影响书籍与标注",
                    onClick = { confirmReset = true },
                )

            }
            }

            val port = maintenance
            if (page == SettingsPage.DATA && port != null) {
            Spacer(Modifier.height(IReadSpacing.lg))
            SettingsGroup(
                title = "危险操作",
                icon = { GlyphChecklist(tint = IReadColor.TextSecondary, modifier = Modifier.size(IReadIconSize.sm)) },
            ) {
                DangerAction.entries.forEachIndexed { index, action ->
                    if (index > 0) SettingsDivider()
                    SettingsRow(
                        title = action.title,
                        subtitle = dangerMessages[action] ?: action.subtitle,
                        onClick = {
                            if (!dangerBusy) {
                                dangerCount = null
                                dangerAction = action
                                dangerScope.launch {
                                    dangerCount = runCatching { port.countOf(action) }.getOrNull()
                                }
                            }
                        },
                    )
                }
            }
            }

            Spacer(Modifier.height(IReadSpacing.xl))
            if (page == SettingsPage.HOME) Text(
                text = "iread · 完全离线的个人数字书房",

                style = IReadType.Caption.copy(fontSize = 11.sp),
                color = IReadColor.TextSecondary.copy(alpha = 0.8f),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(bottom = IReadSpacing.xxl),
            )
        }
    }
}

private fun colorTempKelvin(normalized: Float): Int {
    val t = normalized.coerceIn(0f, 1f)

    val kelvin = 1500 + t * (10_000 - 1500)
    return (kelvin / 100).roundToInt() * 100
}

internal val CARD_PADDING = 13.dp

private val CARD_HEADER_GAP = 10.dp

@Composable
private fun SettingsGroup(
    title: String,

    icon: (@Composable () -> Unit)? = null,

    onTitleClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = IReadSpacing.screenHorizontal)) {

        IReadGroupCard(

            contentPadding = PaddingValues(vertical = CARD_PADDING),
            content = {

                Row(
                    modifier = Modifier

                        .fillMaxWidth()
                        .then(
                            if (onTitleClick != null) {
                                Modifier.clickable(onClick = onTitleClick)
                            } else {
                                Modifier
                            },
                        )
                        .padding(horizontal = CARD_PADDING),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,

                            style = IReadType.SettingLabel.copy(fontWeight = FontWeight.Medium),
                            color = IReadColor.TextPrimary,
                        )
                    }
                    if (icon != null) {
                        icon()
                    }
                }

                Spacer(Modifier.height(CARD_HEADER_GAP))
                SettingsDivider()
                Spacer(Modifier.height(IReadSpacing.xxs))
                content()
            },
        )
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        color = IReadColor.Divider,
        thickness = 0.5.dp,

        modifier = Modifier.padding(horizontal = CARD_PADDING),
    )
}

@Composable
private fun SettingsInfoRow(
    title: String,
    subtitle: String = "",
    value: String,

    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()

            .heightIn(min = StyleRow.height)
            .padding(vertical = IReadSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = IReadSpacing.sm)) {
            Text(title, style = IReadType.SettingLabel, color = IReadColor.TextPrimary)

            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(IReadSpacing.xs))
                Text(
                    subtitle,
                    style = IReadType.Caption.copy(lineHeight = 20.sp),
                    color = IReadColor.TextSecondary,
                )
            }
        }
        Text(
            value,
            style = IReadType.SettingLabel,
            color = IReadColor.Brand,

            modifier = Modifier.padding(start = IReadSpacing.md),
        )
    }
}

@Composable
internal fun SettingsRow(
    title: String,

    subtitle: String = "",
    onClick: () -> Unit,
    value: String? = null,
) {
    Row(
        modifier = Modifier

            .fillMaxWidth()
            .heightIn(min = StyleRow.height)
            .clickable(onClick = onClick)
            .padding(horizontal = CARD_PADDING, vertical = IReadSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = IReadSpacing.sm)) {
            Text(text = title, style = IReadType.SettingLabel, color = IReadColor.TextPrimary)
            if (subtitle.isNotBlank()) {
                Spacer(Modifier.height(IReadSpacing.xs))
                Text(
                    text = subtitle,
                    style = IReadType.Caption.copy(lineHeight = 20.sp),
                    color = IReadColor.TextSecondary,
                )
            }
        }
        if (!value.isNullOrBlank()) {
            Text(
                text = value,
                style = IReadType.SettingLabel,
                color = IReadColor.TextSecondary,
                modifier = Modifier.padding(start = IReadSpacing.md),
            )
        }

        GlyphChevronRight(tint = IReadColor.TextSecondary, modifier = Modifier.size(IReadIconSize.md))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PresetRow(
    presets: Map<ReaderPresetId, ReaderStyle>,
    colors: StyleControlColors,
    onApply: (ReaderPresetId) -> Unit,
    onSaveCurrent: (ReaderPresetId) -> Unit,
    onResetFactory: (ReaderPresetId) -> Unit,

    modifier: Modifier = Modifier,
) {
    var editing by remember { mutableStateOf<ReaderPresetId?>(null) }

    Column(modifier = modifier.fillMaxWidth().heightIn(min = StyleRow.groupHeight).padding(vertical = IReadSpacing.sm)) {

        StylePresetRow(

            presets = ReaderPresetId.entries.filter { it in presets },
            labelOf = { it.label },
            colors = colors,
            onApply = onApply,
            onLongPress = { editing = it },
        )
    }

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
