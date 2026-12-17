package com.iread.core.model

enum class PageTurnMode(val label: String) {
    SLIDE("平移"),
    COVER("覆盖"),
    CURL("仿真"),
    SCROLL("上下滚动"),
    ;

    val isHorizontal: Boolean get() = this != SCROLL

    companion object {
        fun fromName(name: String?): PageTurnMode? = entries.firstOrNull { it.name == name }
    }
}

enum class ReaderThemeMode(val label: String) {
    NIGHT("夜间"),
    DAY("日间"),
    SYSTEM("跟随系统"),
    ;

    fun next(): ReaderThemeMode = when (this) {
        NIGHT -> DAY
        DAY -> SYSTEM
        SYSTEM -> NIGHT
    }

    fun isDark(systemDark: Boolean): Boolean = when (this) {
        NIGHT -> true
        DAY -> false
        SYSTEM -> systemDark
    }

    companion object {
        fun fromName(name: String?): ReaderThemeMode? = entries.firstOrNull { it.name == name }
    }
}

enum class ReaderFont(val label: String) {

    SYSTEM("系统"),

    SERIF("衬线"),

    MONOSPACE("等宽"),

    SANS("无衬线"),
    ;

    companion object {

        val selectable: List<ReaderFont> get() = entries.filter { it != SANS }

        fun fromName(name: String?): ReaderFont? = entries.firstOrNull { it.name == name }
    }
}

enum class PageNumberStyle(val label: String) {

    CHAPTER_X_OF_Y("章内 X/Y"),

    BOOK_N_OF_M("全书 N/M"),

    BOOK_PERCENT("全书 XX%"),
}

enum class ReaderFontWeight(val label: String, val weightValue: Int) {

    NORMAL("1.0", 400),

    MEDIUM("1.2", 500),

    BOLD("1.5", 700),
    ;

    val isBold: Boolean get() = weightValue >= 600

    companion object {
        fun fromName(name: String?): ReaderFontWeight? = entries.firstOrNull { it.name == name }
    }
}

enum class ReaderTextAlign(val label: String) {
    LEFT("左对齐"),
    JUSTIFY("两端对齐"),
    ;

    companion object {
        fun fromName(name: String?): ReaderTextAlign? = entries.firstOrNull { it.name == name }
    }
}

enum class ReaderLayoutMode(val label: String) {
    STANDARD("阅读器排版"),
    ORIGINAL("保留原书"),
    ;

    val isStandard: Boolean get() = this == STANDARD

    companion object {
        fun fromName(name: String?): ReaderLayoutMode? = entries.firstOrNull { it.name == name }
    }
}

enum class ReaderPaletteId(val label: String, val dark: Boolean) {

    PAPER("纸白", false),
    IVORY("象牙", false),
    LINEN("亚麻", false),
    GREEN("护眼绿", false),
    MIST("雾蓝", false),

    GRAPHITE("石墨", true),
    BLACK("纯黑", true),
    MIDNIGHT("午夜蓝", true),
    MOSS("墨绿", true),
    AMBER("暖褐", true),
    ;

    companion object {
        fun fromName(name: String?): ReaderPaletteId? = entries.firstOrNull { it.name == name }

        fun of(dark: Boolean): List<ReaderPaletteId> = entries.filter { it.dark == dark }
    }
}

data class ReaderStyle(
    val fontSizeSp: Float = 18f,
    val lineHeightMultiplier: Float = 1.9f,

    val firstLineIndentEm: Float = 2f,

    val paddingLeftDp: Float = 22f,
    val paddingRightDp: Float = 22f,
    val paddingTopDp: Float = 18f,
    val paddingBottomDp: Float = 18f,
    val font: ReaderFont = ReaderFont.SERIF,

    val fontWeight: ReaderFontWeight = ReaderFontWeight.NORMAL,

    val letterSpacingEm: Float = 0f,

    val paragraphSpacingEm: Float = 0f,
    val textAlign: ReaderTextAlign = ReaderTextAlign.JUSTIFY,

    val layoutMode: ReaderLayoutMode = ReaderLayoutMode.STANDARD,
    val themeMode: ReaderThemeMode = ReaderThemeMode.SYSTEM,

    val dayPalette: ReaderPaletteId = ReaderPaletteId.PAPER,
    val nightPalette: ReaderPaletteId = ReaderPaletteId.GRAPHITE,
    val turnMode: PageTurnMode = PageTurnMode.COVER,

    val volumeKeyPaging: Boolean = true,

    val pullDownBookmark: Boolean = true,

    val singleHandMode: Boolean = false,

    val leftHandMode: Boolean = false,

    val autoReadLevel: Int = 2,

    val showImmersiveInfo: Boolean = true,
    val showChapterHint: Boolean = true,
    val showPageNumber: Boolean = true,

    val pageNumberStyle: PageNumberStyle = PageNumberStyle.CHAPTER_X_OF_Y,
    val showClock: Boolean = false,
    val showBattery: Boolean = false,

    val brightness: Float = 0.72f,

    val colorTemperature: Float = 0.435f,

    val keepScreenOn: Boolean = true,

    val brightnessFollowSystem: Boolean = true,

    val statusBarAlwaysVisible: Boolean = true,

    val landscapeDoublePage: Boolean = true,

    val paperTexture: Boolean = false,

    val fontId: String = "",
) {

    val usesLocalFont: Boolean get() = fontId.isNotEmpty()

    val horizontalPaddingDp: Float get() = (paddingLeftDp + paddingRightDp) / 2f

    val verticalPaddingDp: Float get() = (paddingTopDp + paddingBottomDp) / 2f

    fun paletteId(dark: Boolean): ReaderPaletteId =
        if (dark) nightPalette else dayPalette

    fun normalized(): ReaderStyle = copy(
        fontSizeSp = fontSizeSp.coerceIn(MIN_FONT_SIZE_SP, MAX_FONT_SIZE_SP),
        lineHeightMultiplier = lineHeightMultiplier.coerceIn(MIN_LINE_HEIGHT, MAX_LINE_HEIGHT),
        firstLineIndentEm = firstLineIndentEm.coerceIn(0f, 4f),
        paddingLeftDp = paddingLeftDp.coerceIn(MIN_PADDING_DP, MAX_HORIZONTAL_PADDING_DP),
        paddingRightDp = paddingRightDp.coerceIn(MIN_PADDING_DP, MAX_HORIZONTAL_PADDING_DP),
        paddingTopDp = paddingTopDp.coerceIn(MIN_PADDING_DP, MAX_VERTICAL_PADDING_DP),
        paddingBottomDp = paddingBottomDp.coerceIn(MIN_PADDING_DP, MAX_VERTICAL_PADDING_DP),
        letterSpacingEm = letterSpacingEm.coerceIn(MIN_LETTER_SPACING_EM, MAX_LETTER_SPACING_EM),
        paragraphSpacingEm = paragraphSpacingEm.coerceIn(0f, MAX_PARAGRAPH_SPACING_EM),

        dayPalette = dayPalette.takeUnless { it.dark } ?: ReaderPaletteId.PAPER,
        nightPalette = nightPalette.takeIf { it.dark } ?: ReaderPaletteId.GRAPHITE,
        brightness = if (brightness.isNaN()) DEFAULT_BRIGHTNESS else brightness.coerceIn(MIN_BRIGHTNESS, 1f),
        colorTemperature = if (colorTemperature.isNaN()) 0f else colorTemperature.coerceIn(0f, 1f),

        autoReadLevel = autoReadLevel.coerceIn(1, AUTO_READ_PAGE_MS.size),

        fontId = fontId.filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(MAX_FONT_ID_LENGTH),
    )

    companion object {

        const val MIN_FONT_SIZE_SP = 12f
        const val MAX_FONT_SIZE_SP = 36f

        const val MIN_LINE_HEIGHT = 1.2f
        const val MAX_LINE_HEIGHT = 3.0f

        const val MIN_LETTER_SPACING_EM = 0f
        const val MAX_LETTER_SPACING_EM = 0.3f

        const val MAX_PARAGRAPH_SPACING_EM = 2f

        const val MIN_PADDING_DP = 0f
        const val MAX_HORIZONTAL_PADDING_DP = 64f
        const val MAX_VERTICAL_PADDING_DP = 96f

        const val MIN_BRIGHTNESS = 0.02f

        const val DEFAULT_BRIGHTNESS = 0.72f

        const val MAX_FONT_ID_LENGTH = 64

        val Default = ReaderStyle()

        val AUTO_READ_PAGE_MS = longArrayOf(20_000L, 12_000L, 5_000L)
        val AUTO_READ_SCROLL_DP_PER_SEC = floatArrayOf(25f, 50f, 100f)
        val AUTO_READ_LABELS = arrayOf("慢", "适中", "快")

        val AUTO_READ_LEVELS: List<Int> = AUTO_READ_LABELS.indices.map { it + 1 }
    }
}

object ReaderStyleCodec {

    private const val VERSION = "8"
    private const val SEP = ';'
    private const val KV = '='

    private val READABLE_VERSIONS = setOf("1", "2", "3", "4", "5", "6", "7", "8")

    fun encode(style: ReaderStyle): String = buildString {
        append(VERSION)
        append(SEP).append("fs").append(KV).append(style.fontSizeSp)
        append(SEP).append("lh").append(KV).append(style.lineHeightMultiplier)
        append(SEP).append("ind").append(KV).append(style.firstLineIndentEm)
        append(SEP).append("pl").append(KV).append(style.paddingLeftDp)
        append(SEP).append("pr").append(KV).append(style.paddingRightDp)
        append(SEP).append("pt").append(KV).append(style.paddingTopDp)
        append(SEP).append("pb").append(KV).append(style.paddingBottomDp)

        append(SEP).append("bfs").append(KV).append(if (style.brightnessFollowSystem) "1" else "0")
        append(SEP).append("sbv").append(KV).append(if (style.statusBarAlwaysVisible) "1" else "0")
        append(SEP).append("dp").append(KV).append(if (style.landscapeDoublePage) "1" else "0")
        append(SEP).append("pns").append(KV).append(style.pageNumberStyle.name)
        append(SEP).append("font").append(KV).append(style.font.name)
        append(SEP).append("wt").append(KV).append(style.fontWeight.name)
        append(SEP).append("ls").append(KV).append(style.letterSpacingEm)
        append(SEP).append("ps").append(KV).append(style.paragraphSpacingEm)
        append(SEP).append("align").append(KV).append(style.textAlign.name)
        append(SEP).append("layout").append(KV).append(style.layoutMode.name)
        append(SEP).append("theme").append(KV).append(style.themeMode.name)
        append(SEP).append("day").append(KV).append(style.dayPalette.name)
        append(SEP).append("night").append(KV).append(style.nightPalette.name)
        append(SEP).append("turn").append(KV).append(style.turnMode.name)
        append(SEP).append("vk").append(KV).append(if (style.volumeKeyPaging) "1" else "0")
        append(SEP).append("br").append(KV).append(style.brightness)
        append(SEP).append("ct").append(KV).append(style.colorTemperature)
        append(SEP).append("keep").append(KV).append(if (style.keepScreenOn) "1" else "0")
        append(SEP).append("paper").append(KV).append(if (style.paperTexture) "1" else "0")
        append(SEP).append("fid").append(KV).append(style.fontId)
        append(SEP).append("pull").append(KV).append(if (style.pullDownBookmark) "1" else "0")
        append(SEP).append("ihil").append(KV).append(if (style.showImmersiveInfo) "1" else "0")
        append(SEP).append("ihc").append(KV).append(if (style.showChapterHint) "1" else "0")
        append(SEP).append("ihp").append(KV).append(if (style.showPageNumber) "1" else "0")
        append(SEP).append("ihk").append(KV).append(if (style.showClock) "1" else "0")
        append(SEP).append("ihb").append(KV).append(if (style.showBattery) "1" else "0")
        append(SEP).append("one").append(KV).append(if (style.singleHandMode) "1" else "0")
        append(SEP).append("lef").append(KV).append(if (style.leftHandMode) "1" else "0")
        append(SEP).append("ar").append(KV).append(style.autoReadLevel)
    }

    fun decode(raw: String?): ReaderStyle {
        if (raw.isNullOrBlank()) return ReaderStyle.Default

        val parts = raw.split(SEP)
        val version = parts.firstOrNull() ?: return ReaderStyle.Default
        if (version !in READABLE_VERSIONS) return ReaderStyle.Default

        val map = parts.drop(1).mapNotNull { part ->
            val index = part.indexOf(KV)
            if (index <= 0) null else part.substring(0, index) to part.substring(index + 1)
        }.toMap()

        val default = ReaderStyle.Default
        val decoded = default.copy(
            fontSizeSp = map["fs"]?.toFloatOrNull() ?: default.fontSizeSp,
            lineHeightMultiplier = map["lh"]?.toFloatOrNull() ?: default.lineHeightMultiplier,
            firstLineIndentEm = map["ind"]?.toFloatOrNull() ?: default.firstLineIndentEm,

            paddingLeftDp = map["pl"]?.toFloatOrNull()
                ?: map["ph"]?.toFloatOrNull() ?: default.paddingLeftDp,
            paddingRightDp = map["pr"]?.toFloatOrNull()
                ?: map["ph"]?.toFloatOrNull() ?: default.paddingRightDp,
            paddingTopDp = map["pt"]?.toFloatOrNull()
                ?: map["pv"]?.toFloatOrNull() ?: default.paddingTopDp,
            paddingBottomDp = map["pb"]?.toFloatOrNull()
                ?: map["pv"]?.toFloatOrNull() ?: default.paddingBottomDp,
            brightnessFollowSystem = map["bfs"].toBoolOrNull() ?: default.brightnessFollowSystem,
            statusBarAlwaysVisible = map["sbv"].toBoolOrNull() ?: default.statusBarAlwaysVisible,
            landscapeDoublePage = map["dp"].toBoolOrNull() ?: default.landscapeDoublePage,
            pageNumberStyle = runCatching {
                PageNumberStyle.valueOf(map["pns"] ?: default.pageNumberStyle.name)
            }.getOrDefault(default.pageNumberStyle),
            font = ReaderFont.fromName(map["font"]) ?: default.font,
            fontWeight = ReaderFontWeight.fromName(map["wt"]) ?: default.fontWeight,
            letterSpacingEm = map["ls"]?.toFloatOrNull() ?: default.letterSpacingEm,
            paragraphSpacingEm = map["ps"]?.toFloatOrNull() ?: default.paragraphSpacingEm,
            textAlign = ReaderTextAlign.fromName(map["align"]) ?: default.textAlign,
            layoutMode = ReaderLayoutMode.fromName(map["layout"]) ?: default.layoutMode,
            themeMode = ReaderThemeMode.fromName(map["theme"]) ?: default.themeMode,
            dayPalette = ReaderPaletteId.fromName(map["day"]) ?: default.dayPalette,
            nightPalette = ReaderPaletteId.fromName(map["night"]) ?: default.nightPalette,
            turnMode = PageTurnMode.fromName(map["turn"]) ?: default.turnMode,
            volumeKeyPaging = when (map["vk"]) {
                "0" -> false
                "1" -> true
                else -> default.volumeKeyPaging
            },
            brightness = map["br"]?.toFloatOrNull() ?: default.brightness,
            colorTemperature = map["ct"]?.toFloatOrNull() ?: default.colorTemperature,
            keepScreenOn = when (map["keep"]) {
                "0" -> false
                "1" -> true
                else -> default.keepScreenOn
            },
            paperTexture = when (map["paper"]) {
                "0" -> false
                "1" -> true
                else -> default.paperTexture
            },
            fontId = map["fid"] ?: default.fontId,
            pullDownBookmark = map["pull"].toBoolOrNull() ?: default.pullDownBookmark,
            showImmersiveInfo = map["ihil"].toBoolOrNull() ?: default.showImmersiveInfo,
            showChapterHint = map["ihc"].toBoolOrNull() ?: default.showChapterHint,
            showPageNumber = map["ihp"].toBoolOrNull() ?: default.showPageNumber,
            showClock = map["ihk"].toBoolOrNull() ?: default.showClock,
            showBattery = map["ihb"].toBoolOrNull() ?: default.showBattery,
            singleHandMode = map["one"].toBoolOrNull() ?: default.singleHandMode,
            leftHandMode = map["lef"].toBoolOrNull() ?: default.leftHandMode,

            autoReadLevel = (map["ar"]?.toIntOrNull() ?: default.autoReadLevel)
                .coerceIn(1, ReaderStyle.AUTO_READ_PAGE_MS.size),
        ).normalized()
        var migrated = decoded

        if (version in VERSIONS_BEFORE_BRIGHTNESS_DEFAULT && migrated.brightness == LEGACY_DEFAULT_BRIGHTNESS) {
            migrated = migrated.copy(brightnessFollowSystem = true)
        }

        if (version.toIntOrNull()?.let { it < 8 } == true) {
            val old = map["ar"]?.toIntOrNull()
            if (old != null) {
                migrated = migrated.copy(
                    autoReadLevel = when (old) {
                        in 1..2 -> 1
                        3 -> 2
                        in 4..5 -> 3
                        else -> migrated.autoReadLevel
                    },
                )
            }
        }
        return migrated
    }

    private val VERSIONS_BEFORE_BRIGHTNESS_DEFAULT = setOf("1", "2", "3", "4", "5", "6")

    private const val LEGACY_DEFAULT_BRIGHTNESS = 0.72f

    private fun String?.toBoolOrNull(): Boolean? = when (this) {
        "1" -> true
        "0" -> false
        else -> null
    }
}

object ReaderStyleFields {

    class Field(
        val key: String,
        val read: (ReaderStyle) -> String,
        val write: (ReaderStyle, String) -> ReaderStyle,
    )

    private fun float(
        key: String,
        get: (ReaderStyle) -> Float,
        set: (ReaderStyle, Float) -> ReaderStyle,
    ) = Field(key, { get(it).toString() }, { s, v -> v.toFloatOrNull()?.let { set(s, it) } ?: s })

    private fun bool(
        key: String,
        get: (ReaderStyle) -> Boolean,
        set: (ReaderStyle, Boolean) -> ReaderStyle,
    ) = Field(key, { if (get(it)) "1" else "0" }, { s, v ->
        when (v) {
            "1" -> set(s, true)
            "0" -> set(s, false)
            else -> s
        }
    })

    private fun <E : Enum<E>> enum(
        key: String,
        values: List<E>,
        get: (ReaderStyle) -> E,
        set: (ReaderStyle, E) -> ReaderStyle,
    ) = Field(key, { get(it).name }, { s, v -> values.firstOrNull { it.name == v }?.let { set(s, it) } ?: s })

    val all: List<Field> = listOf(
        float("fs", { it.fontSizeSp }, { s, v -> s.copy(fontSizeSp = v) }),
        float("lh", { it.lineHeightMultiplier }, { s, v -> s.copy(lineHeightMultiplier = v) }),
        float("ind", { it.firstLineIndentEm }, { s, v -> s.copy(firstLineIndentEm = v) }),
        float("pl", { it.paddingLeftDp }, { s, v -> s.copy(paddingLeftDp = v) }),
        float("pr", { it.paddingRightDp }, { s, v -> s.copy(paddingRightDp = v) }),
        float("pt", { it.paddingTopDp }, { s, v -> s.copy(paddingTopDp = v) }),
        float("pb", { it.paddingBottomDp }, { s, v -> s.copy(paddingBottomDp = v) }),
        bool("bfs", { it.brightnessFollowSystem }, { s, v -> s.copy(brightnessFollowSystem = v) }),
        bool("sbv", { it.statusBarAlwaysVisible }, { s, v -> s.copy(statusBarAlwaysVisible = v) }),
        bool("dp", { it.landscapeDoublePage }, { s, v -> s.copy(landscapeDoublePage = v) }),
        enum("font", ReaderFont.entries, { it.font }, { s, v -> s.copy(font = v) }),
        enum("wt", ReaderFontWeight.entries, { it.fontWeight }, { s, v -> s.copy(fontWeight = v) }),
        float("ls", { it.letterSpacingEm }, { s, v -> s.copy(letterSpacingEm = v) }),
        float("ps", { it.paragraphSpacingEm }, { s, v -> s.copy(paragraphSpacingEm = v) }),
        enum("align", ReaderTextAlign.entries, { it.textAlign }, { s, v -> s.copy(textAlign = v) }),
        enum("layout", ReaderLayoutMode.entries, { it.layoutMode }, { s, v -> s.copy(layoutMode = v) }),
        enum("theme", ReaderThemeMode.entries, { it.themeMode }, { s, v -> s.copy(themeMode = v) }),
        enum("day", ReaderPaletteId.entries, { it.dayPalette }, { s, v -> s.copy(dayPalette = v) }),
        enum("night", ReaderPaletteId.entries, { it.nightPalette }, { s, v -> s.copy(nightPalette = v) }),
        enum("turn", PageTurnMode.entries, { it.turnMode }, { s, v -> s.copy(turnMode = v) }),
        bool("vk", { it.volumeKeyPaging }, { s, v -> s.copy(volumeKeyPaging = v) }),
        bool("pull", { it.pullDownBookmark }, { s, v -> s.copy(pullDownBookmark = v) }),
        bool("ihil", { it.showImmersiveInfo }, { s, v -> s.copy(showImmersiveInfo = v) }),
        bool("ihc", { it.showChapterHint }, { s, v -> s.copy(showChapterHint = v) }),
        bool("ihp", { it.showPageNumber }, { s, v -> s.copy(showPageNumber = v) }),
        enum("pns", PageNumberStyle.entries, { it.pageNumberStyle }, { s, v -> s.copy(pageNumberStyle = v) }),
        bool("ihk", { it.showClock }, { s, v -> s.copy(showClock = v) }),
        bool("ihb", { it.showBattery }, { s, v -> s.copy(showBattery = v) }),
        bool("one", { it.singleHandMode }, { s, v -> s.copy(singleHandMode = v) }),
        bool("lef", { it.leftHandMode }, { s, v -> s.copy(leftHandMode = v) }),
        Field(
            "ar",
            { it.autoReadLevel.toString() },
            { s, v -> v.toIntOrNull()?.let { s.copy(autoReadLevel = it.coerceIn(1, ReaderStyle.AUTO_READ_PAGE_MS.size)) } ?: s },
        ),
        float("br", { it.brightness }, { s, v -> s.copy(brightness = v) }),
        float("ct", { it.colorTemperature }, { s, v -> s.copy(colorTemperature = v) }),
        bool("keep", { it.keepScreenOn }, { s, v -> s.copy(keepScreenOn = v) }),
        bool("paper", { it.paperTexture }, { s, v -> s.copy(paperTexture = v) }),
        Field("fid", { it.fontId }, { s, v -> s.copy(fontId = v) }),
    )

    private val byKey: Map<String, Field> = all.associateBy { it.key }

    fun of(key: String): Field? = byKey[key]

    fun diff(base: ReaderStyle, target: ReaderStyle): Map<String, String> = buildMap {
        all.forEach { field ->
            val value = field.read(target)
            if (value != field.read(base)) put(field.key, value)
        }
    }

    fun apply(base: ReaderStyle, overrides: Map<String, String>): ReaderStyle {
        var result = base
        overrides.forEach { (key, value) ->
            byKey[key]?.let { result = it.write(result, value) }
        }
        return result.normalized()
    }
}

enum class ReaderPresetId(val label: String) {
    PAPER("纸张"),
    NIGHT("夜间"),
    EYE_CARE("护眼"),
    LARGE_TEXT("大字"),
    ;

    val style: ReaderStyle
        get() = when (this) {
            PAPER -> ReaderStyle.Default.copy(
                themeMode = ReaderThemeMode.DAY,
                dayPalette = ReaderPaletteId.PAPER,
                colorTemperature = 0f,
                paperTexture = true,
            )
            NIGHT -> ReaderStyle.Default.copy(
                themeMode = ReaderThemeMode.NIGHT,
                nightPalette = ReaderPaletteId.GRAPHITE,
                brightness = 0.75f,
                colorTemperature = 0.15f,
                paperTexture = false,
            )
            EYE_CARE -> ReaderStyle.Default.copy(
                themeMode = ReaderThemeMode.DAY,
                dayPalette = ReaderPaletteId.GREEN,
                brightness = 0.9f,
                colorTemperature = 0.35f,
                paperTexture = false,
            )
            LARGE_TEXT -> ReaderStyle.Default.copy(
                fontSizeSp = 24f,
                lineHeightMultiplier = 2.0f,
                paddingLeftDp = 18f,
                paddingRightDp = 18f,
                fontWeight = ReaderFontWeight.NORMAL,
                paperTexture = true,
            )
        }

    companion object {
        fun fromName(name: String?): ReaderPresetId? = entries.firstOrNull { it.name == name }
    }
}
