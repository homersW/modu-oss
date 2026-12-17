package com.iread.feature.reader

import com.iread.core.model.ReaderStyleCodec
import com.iread.core.model.ReaderStyle
import com.iread.core.model.PageTurnMode
import com.iread.core.model.ReaderFontWeight
import com.iread.core.model.ReaderLayoutMode
import com.iread.core.model.ReaderPaletteId
import com.iread.core.model.ReaderTextAlign
import com.iread.core.model.ReaderThemeMode
import com.iread.core.model.ReaderFont
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderStyleCodecTest {

    @Test
    fun `默认配置编码再解码后完全一致`() {
        val style = ReaderStyle.Default

        assertEquals(style, ReaderStyleCodec.decode(ReaderStyleCodec.encode(style)))
    }

    @Test
    fun `自定义配置逐字段往返`() {
        val style = ReaderStyle(
            fontSizeSp = 24f,
            lineHeightMultiplier = 2.2f,
            firstLineIndentEm = 0f,
            paddingLeftDp = 30f, paddingRightDp = 30f,
            paddingTopDp = 40f, paddingBottomDp = 40f,
            font = ReaderFont.SANS,
            fontWeight = ReaderFontWeight.BOLD,
            letterSpacingEm = 0.1f,
            paragraphSpacingEm = 0.4f,
            textAlign = ReaderTextAlign.JUSTIFY,
            layoutMode = ReaderLayoutMode.ORIGINAL,
            themeMode = ReaderThemeMode.NIGHT,
            dayPalette = ReaderPaletteId.GREEN,
            nightPalette = ReaderPaletteId.MIDNIGHT,
            turnMode = PageTurnMode.CURL,
            volumeKeyPaging = false,
        )

        assertEquals(style, ReaderStyleCodec.decode(ReaderStyleCodec.encode(style)))
    }

    @Test
    fun `v1 的旧数据能读，新字段各自回落默认`() {
        val v1 = "1;fs=22.0;lh=2.0;ind=1.0;ph=20.0;pv=16.0;font=SANS;theme=NIGHT;turn=CURL;vk=0"
        val decoded = ReaderStyleCodec.decode(v1)
        val default = ReaderStyle.Default

        assertEquals(22f, decoded.fontSizeSp, 0f)
        assertEquals(2.0f, decoded.lineHeightMultiplier, 0f)
        assertEquals(ReaderFont.SANS, decoded.font)
        assertEquals(ReaderThemeMode.NIGHT, decoded.themeMode)
        assertFalse(decoded.volumeKeyPaging)

        assertEquals(default.fontWeight, decoded.fontWeight)
        assertEquals(default.letterSpacingEm, decoded.letterSpacingEm, 0f)
        assertEquals(default.paragraphSpacingEm, decoded.paragraphSpacingEm, 0f)
        assertEquals(default.textAlign, decoded.textAlign)
        assertEquals(default.layoutMode, decoded.layoutMode)
        assertEquals(default.nightPalette, decoded.nightPalette)
    }

    @Test
    fun `v2 的键名能被识别`() {
        val raw = "2;wt=BOLD;ls=0.15;ps=0.6;align=JUSTIFY;layout=ORIGINAL;day=LINEN;night=MOSS"
        val decoded = ReaderStyleCodec.decode(raw)

        assertEquals(ReaderFontWeight.BOLD, decoded.fontWeight)
        assertEquals(0.15f, decoded.letterSpacingEm, 0f)
        assertEquals(0.6f, decoded.paragraphSpacingEm, 0f)
        assertEquals(ReaderTextAlign.JUSTIFY, decoded.textAlign)
        assertEquals(ReaderLayoutMode.ORIGINAL, decoded.layoutMode)
        assertEquals(ReaderPaletteId.LINEN, decoded.dayPalette)
        assertEquals(ReaderPaletteId.MOSS, decoded.nightPalette)
    }

    @Test
    fun `色板与明暗不匹配时被纠正`() {

        assertEquals(ReaderPaletteId.PAPER, ReaderStyleCodec.decode("2;day=BLACK").dayPalette)

        assertEquals(ReaderPaletteId.GRAPHITE, ReaderStyleCodec.decode("2;night=IVORY").nightPalette)
    }

    @Test
    fun `字距与段距越界被夹回合法区间`() {
        assertEquals(ReaderStyle.MAX_LETTER_SPACING_EM, ReaderStyleCodec.decode("2;ls=9").letterSpacingEm, 0f)
        assertEquals(ReaderStyle.MIN_LETTER_SPACING_EM, ReaderStyleCodec.decode("2;ls=-1").letterSpacingEm, 0f)
        assertEquals(ReaderStyle.MAX_PARAGRAPH_SPACING_EM, ReaderStyleCodec.decode("2;ps=9").paragraphSpacingEm, 0f)
        assertEquals(0f, ReaderStyleCodec.decode("2;ps=-1").paragraphSpacingEm, 0f)
    }

    @Test
    fun `未知枚举名只影响该字段`() {
        val decoded = ReaderStyleCodec.decode("2;wt=HEAVY;align=CENTER;fs=20")
        assertEquals(ReaderStyle.Default.fontWeight, decoded.fontWeight)
        assertEquals(ReaderStyle.Default.textAlign, decoded.textAlign)
        assertEquals(20f, decoded.fontSizeSp, 0f)
    }

    @Test
    fun `日夜色板按明暗分组`() {
        assertEquals(5, ReaderPaletteId.of(dark = false).size)
        assertEquals(5, ReaderPaletteId.of(dark = true).size)
        assertTrue(ReaderPaletteId.of(dark = false).none { it.dark })
        assertTrue(ReaderPaletteId.of(dark = true).all { it.dark })
    }

    @Test
    fun `当前明暗取对应的那套色板`() {
        val style = ReaderStyle(dayPalette = ReaderPaletteId.GREEN, nightPalette = ReaderPaletteId.MOSS)
        assertEquals(ReaderPaletteId.GREEN, style.paletteId(dark = false))
        assertEquals(ReaderPaletteId.MOSS, style.paletteId(dark = true))
    }

    @Test
    fun `空值与坏值一律回落默认`() {
        assertEquals(ReaderStyle.Default, ReaderStyleCodec.decode(null))
        assertEquals(ReaderStyle.Default, ReaderStyleCodec.decode(""))
        assertEquals(ReaderStyle.Default, ReaderStyleCodec.decode("这不是我存的格式"))

        assertEquals(ReaderStyle.Default, ReaderStyleCodec.decode("9;fs=30"))
    }

    @Test
    fun `单个字段坏掉只影响该字段`() {
        val decoded = ReaderStyleCodec.decode("1;fs=不是数字;theme=NIGHT")

        assertEquals(ReaderStyle.Default.fontSizeSp, decoded.fontSizeSp, 0f)
        assertEquals(ReaderThemeMode.NIGHT, decoded.themeMode)
    }

    @Test
    fun `越界字号被夹回合法区间`() {

        assertEquals(36f, ReaderStyleCodec.decode("1;fs=72").fontSizeSp, 0f)
        assertEquals(12f, ReaderStyleCodec.decode("1;fs=2").fontSizeSp, 0f)
    }

    @Test
    fun `日夜按 夜间到日间到跟随系统 循环`() {
        assertEquals(ReaderThemeMode.DAY, ReaderThemeMode.NIGHT.next())
        assertEquals(ReaderThemeMode.SYSTEM, ReaderThemeMode.DAY.next())
        assertEquals(ReaderThemeMode.NIGHT, ReaderThemeMode.SYSTEM.next())
    }

    @Test
    fun `只有连续滚动不是横向分页`() {
        assertTrue(PageTurnMode.SLIDE.isHorizontal)
        assertTrue(PageTurnMode.COVER.isHorizontal)
        assertTrue(PageTurnMode.CURL.isHorizontal)
        assertFalse(PageTurnMode.SCROLL.isHorizontal)
    }

    @Test
    fun `旧版本配置里从未调过的亮度会迁移为跟随系统`() {
        val legacy = "6;fs=18;br=0.72;bfs=0"

        assertTrue(ReaderStyleCodec.decode(legacy).brightnessFollowSystem)
    }

    @Test
    fun `旧版本配置里手动调过的亮度保持不动`() {
        val legacy = "6;fs=18;br=0.45;bfs=0"

        val style = ReaderStyleCodec.decode(legacy)
        assertFalse(style.brightnessFollowSystem)
        assertEquals(0.45f, style.brightness, 1e-6f)
    }

    @Test
    fun `新版本配置不再迁移`() {
        val current = ReaderStyleCodec.encode(ReaderStyle.Default.copy(brightnessFollowSystem = false, brightness = 0.72f))

        assertFalse(ReaderStyleCodec.decode(current).brightnessFollowSystem)
    }
}
