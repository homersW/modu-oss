package com.iread.core.designsystem.token

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object IReadColor {

    val Brand = IReadRawColor.Brand

    val BrandSoft: Color @Composable @ReadOnlyComposable get() = LocalIReadPalette.current.brandSoft

    val TextPrimary: Color @Composable @ReadOnlyComposable get() = LocalIReadPalette.current.textPrimary
    val TextSecondary: Color @Composable @ReadOnlyComposable get() = LocalIReadPalette.current.textSecondary

    val Divider: Color @Composable @ReadOnlyComposable get() = LocalIReadPalette.current.divider

    val SegmentedSurface: Color @Composable @ReadOnlyComposable get() = LocalIReadPalette.current.segmentedSurface
    val SegmentedBorder: Color @Composable @ReadOnlyComposable get() = LocalIReadPalette.current.segmentedBorder
    val SegmentedContent: Color @Composable @ReadOnlyComposable get() = LocalIReadPalette.current.segmentedContent
    val NumericAccent: Color @Composable @ReadOnlyComposable get() = LocalIReadPalette.current.numericAccent
    val TabSelected: Color @Composable @ReadOnlyComposable get() = LocalIReadPalette.current.tabSelected
    val AppBackground: Color @Composable @ReadOnlyComposable get() = LocalIReadPalette.current.appBackground
    val ContentCard: Color @Composable @ReadOnlyComposable get() = LocalIReadPalette.current.contentCard

    val PillSurface: Color @Composable @ReadOnlyComposable get() = LocalIReadPalette.current.pillSurface

    val ReaderPaperDay = IReadRawColor.ReaderPaperDay
    val ReaderNightBase = IReadRawColor.ReaderNightBase

    val ReaderTextNight = IReadRawColor.ReaderTextNight
    val ReaderChromeNight = IReadRawColor.ReaderChromeNight
    val ReaderTrackNight = IReadRawColor.ReaderTrackNight
    val ReaderSubtleNight = IReadRawColor.ReaderSubtleNight

    val CardGradientTop: Color @Composable @ReadOnlyComposable get() = LocalIReadPalette.current.cardGradientTop
    val CardGradientMid: Color @Composable @ReadOnlyComposable get() = LocalIReadPalette.current.cardGradientMid
    val CardGradientBottom: Color @Composable @ReadOnlyComposable get() = LocalIReadPalette.current.cardGradientBottom

    val CardBorder: Color @Composable @ReadOnlyComposable get() = LocalIReadPalette.current.cardBorder

    val Danger: Color @Composable @ReadOnlyComposable get() = LocalIReadPalette.current.danger

    val PageGradientTop: Color @Composable @ReadOnlyComposable get() = LocalIReadPalette.current.pageGradientTop
    val PageGradientMid: Color @Composable @ReadOnlyComposable get() = LocalIReadPalette.current.pageGradientMid
    val PageGradientBottom: Color @Composable @ReadOnlyComposable get() = LocalIReadPalette.current.pageGradientBottom
}

object IReadSpacing {
    val xxs = 2.dp
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 20.dp
    val xxl = 24.dp

    val screenHorizontal = 14.dp
}

object IReadIconSize {
    val sm = 16.dp
    val md = 20.dp
    val lg = 24.dp
    val xl = 32.dp
}

object IReadSize {

    val topBar = 64.dp

    val minTouchTarget = 48.dp

    val listThumbWidth = 84.dp
    val listThumbHeight = 116.dp

    val readerBarEntryRow = 64.dp

    val readerProgressRow = 64.dp

    val readerGestureReserve = 24.dp

    val readerBottomBar = 153.dp

    val fileSearchHeight = 44.dp

    const val readerPanelHeightRatio = 0.85f

    const val quickStylePanelHeightRatio = 0.60f
}

object IReadRadius {

    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val sheet = 20.dp
    val chip = 999.dp
}

object ReaderProgressTrack {
    val visualHeight = 45.dp
    val corner = 16.dp
    val touchHeight = 48.dp
}

object ReaderTextSize {
    val min = 12.sp
    val max = 36.sp
    val default = 18.sp
}

object ReaderBehavior {
    const val TOOLBAR_AUTO_HIDE_MS = 5_000L

    const val TOOLBAR_ANIM_MS = 280
    const val PAGE_ANIMATION_MS = 250

    const val SWIPE_MIN_DISTANCE_DP = 40
    const val SWIPE_HORIZONTAL_RATIO = 1.15f

    const val SWIPE_FLING_VELOCITY_DP_PER_SEC = 450f
    const val SEARCH_HIGHLIGHT_MS = 3_000L
    const val TAP_ZONE_BUFFER_DP = 20

    const val PULL_DOWN_ZONE_DP = 96
    const val PULL_DOWN_TRIGGER_DP = 72
}
