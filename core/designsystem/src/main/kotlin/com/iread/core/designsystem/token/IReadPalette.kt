package com.iread.core.designsystem.token

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class IReadPalette(

    val appBackground: Color,

    val contentCard: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val divider: Color,

    val brandSoft: Color,

    val cardGradientTop: Color,
    val cardGradientMid: Color,
    val cardGradientBottom: Color,

    val cardBorder: Color,

    val danger: Color,

    val pageGradientTop: Color,
    val pageGradientMid: Color,
    val pageGradientBottom: Color,

    val pillSurface: Color,

    val segmentedSurface: Color,
    val segmentedBorder: Color,
    val segmentedContent: Color,

    val numericAccent: Color,

    val tabSelected: Color,

    val dark: Boolean,
)

val LightIReadPalette = IReadPalette(
    appBackground = Color(0xFFF3F3F5),
    contentCard = Color(0xFFFFFFFF),
    textPrimary = Color(0xFF262629),

    textSecondary = Color(0xFF6B6B71),
    divider = Color(0xFFE5E5EA),
    brandSoft = Color(0xFFFFF0E5),
    cardGradientTop = Color(0xFFFFFEFC),
    cardGradientMid = Color(0xFFFBFAF7),
    cardGradientBottom = Color(0xFFF7F6F3),
    cardBorder = Color(0xFFE4E0D9),
    danger = Color(0xFFB5493C),
    pageGradientTop = Color(0xFFF7F6F3),
    pageGradientMid = Color(0xFFF5F4F4),
    pageGradientBottom = Color(0xFFF3F3F5),
    pillSurface = Color(0xFFF8F8FA),
    segmentedSurface = Color(0xFFFFF0E5),
    segmentedBorder = Color(0xFFE6A675),
    segmentedContent = Color(0xFFA65320),
    numericAccent = Color(0xFFB8794F),
    tabSelected = Color(0xFFC56B36),
    dark = false,
)

val DarkIReadPalette = IReadPalette(
    appBackground = Color(0xFF1A1B1E),
    contentCard = Color(0xFF2C2D31),
    textPrimary = Color(0xFFE8E6E3),
    textSecondary = Color(0xFFA8A6A0),
    divider = Color(0xFF3A3B40),
    brandSoft = Color(0xFF3A2A1D),
    cardGradientTop = Color(0xFF303135),
    cardGradientMid = Color(0xFF2A2B2F),
    cardGradientBottom = Color(0xFF252629),
    cardBorder = Color(0xFF3B3C40),
    danger = Color(0xFFE39A8B),
    pageGradientTop = Color(0xFF292824),
    pageGradientMid = Color(0xFF242528),
    pageGradientBottom = Color(0xFF1D1E21),

    pillSurface = Color(0xFF25262A),
    segmentedSurface = Color(0xFF633E2C),
    segmentedBorder = Color(0xFFB9764D),
    segmentedContent = Color(0xFFFFD4B8),
    numericAccent = Color(0xFFD9A277),
    tabSelected = Color(0xFFD08A5C),

    dark = true,
)

val LocalIReadPalette = staticCompositionLocalOf { LightIReadPalette }

internal object IReadRawColor {
    val Brand = Color(0xFFE8833A)

    val ReaderPaperDay = Color(0xFFFFFEFA)
    val ReaderNightBase = Color(0xFF202124)
    val ReaderTextNight = Color(0xFFC9C7C3)
    val ReaderChromeNight = Color(0xFF2C2D31)
    val ReaderTrackNight = Color(0xFF3A3B40)
    val ReaderSubtleNight = Color(0xFF8A8880)

    val TextPrimary = Color(0xFF262629)
    val TextSecondary = Color(0xFF7C7C82)
    val Divider = Color(0xFFE5E5EA)
    val AppBackground = Color(0xFFF3F3F5)
    val ContentCard = Color(0xFFFFFFFF)
    val BrandSoft = Color(0xFFFFF0E5)

    val Danger = Color(0xFFB5493C)
    val DangerNight = Color(0xFFE39A8B)
}
