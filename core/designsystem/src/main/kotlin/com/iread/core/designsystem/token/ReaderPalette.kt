package com.iread.core.designsystem.token

import androidx.compose.ui.graphics.Color
import com.iread.core.model.ReaderPaletteId

data class ReaderPalette(

    val background: Color,

    val text: Color,

    val chrome: Color,

    val chromeContent: Color,

    val trackUnread: Color,

    val subtle: Color,

    val dark: Boolean,
) {
    companion object {

        val Paper = ReaderPalette(
            background = IReadRawColor.ReaderPaperDay,
            text = IReadRawColor.TextPrimary,
            chrome = IReadRawColor.ReaderPaperDay,
            chromeContent = IReadRawColor.TextPrimary,
            trackUnread = IReadRawColor.Divider,
            subtle = IReadRawColor.TextSecondary,
            dark = false,
        )

        val Ivory = ReaderPalette(
            background = Color(0xFFFAF3E3),
            text = Color(0xFF3A342B),
            chrome = Color(0xFFFAF3E3),
            chromeContent = Color(0xFF3A342B),
            trackUnread = Color(0xFFE6DCC6),
            subtle = Color(0xFF857B6B),
            dark = false,
        )

        val Linen = ReaderPalette(
            background = Color(0xFFEFEAE1),
            text = Color(0xFF33302B),
            chrome = Color(0xFFEFEAE1),
            chromeContent = Color(0xFF33302B),
            trackUnread = Color(0xFFDCD5C8),
            subtle = Color(0xFF7D776C),
            dark = false,
        )

        val Green = ReaderPalette(
            background = Color(0xFFDCEBDC),
            text = Color(0xFF2C3A2E),
            chrome = Color(0xFFDCEBDC),
            chromeContent = Color(0xFF2C3A2E),
            trackUnread = Color(0xFFC4D9C5),
            subtle = Color(0xFF63756A),
            dark = false,
        )

        val Mist = ReaderPalette(
            background = Color(0xFFE4EAF0),
            text = Color(0xFF2A323A),
            chrome = Color(0xFFE4EAF0),
            chromeContent = Color(0xFF2A323A),
            trackUnread = Color(0xFFC9D4DE),
            subtle = Color(0xFF66727E),
            dark = false,
        )

        val Graphite = ReaderPalette(
            background = IReadRawColor.ReaderNightBase,
            text = IReadRawColor.ReaderTextNight,
            chrome = IReadRawColor.ReaderChromeNight,
            chromeContent = IReadRawColor.ReaderTextNight,
            trackUnread = IReadRawColor.ReaderTrackNight,
            subtle = IReadRawColor.ReaderSubtleNight,
            dark = true,
        )

        val Black = ReaderPalette(
            background = Color(0xFF000000),
            text = Color(0xFFBDBDBD),
            chrome = Color(0xFF0A0A0A),
            chromeContent = Color(0xFFBDBDBD),
            trackUnread = Color(0xFF262626),
            subtle = Color(0xFF6E6E6E),
            dark = true,
        )

        val Midnight = ReaderPalette(
            background = Color(0xFF14181F),
            text = Color(0xFFAFB8C6),
            chrome = Color(0xFF1B212B),
            chromeContent = Color(0xFFAFB8C6),
            trackUnread = Color(0xFF28313D),
            subtle = Color(0xFF6B7686),
            dark = true,
        )

        val Moss = ReaderPalette(
            background = Color(0xFF101A16),
            text = Color(0xFFA9BFB2),
            chrome = Color(0xFF16211C),
            chromeContent = Color(0xFFA9BFB2),
            trackUnread = Color(0xFF22302A),
            subtle = Color(0xFF6C837A),
            dark = true,
        )

        val Amber = ReaderPalette(
            background = Color(0xFF1B1512),
            text = Color(0xFFC9B49E),
            chrome = Color(0xFF241C17),
            chromeContent = Color(0xFFC9B49E),
            trackUnread = Color(0xFF33281F),
            subtle = Color(0xFF8A7563),
            dark = true,
        )

        fun of(id: ReaderPaletteId): ReaderPalette = when (id) {
            ReaderPaletteId.PAPER -> Paper
            ReaderPaletteId.IVORY -> Ivory
            ReaderPaletteId.LINEN -> Linen
            ReaderPaletteId.GREEN -> Green
            ReaderPaletteId.MIST -> Mist
            ReaderPaletteId.GRAPHITE -> Graphite
            ReaderPaletteId.BLACK -> Black
            ReaderPaletteId.MIDNIGHT -> Midnight
            ReaderPaletteId.MOSS -> Moss
            ReaderPaletteId.AMBER -> Amber
        }
    }
}
