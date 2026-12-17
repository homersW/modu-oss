package com.iread.feature.reader

import com.iread.core.model.PageTurnMode
import com.iread.core.model.ReaderFont
import com.iread.core.model.ReaderFontWeight
import com.iread.core.model.ReaderLayoutMode
import com.iread.core.model.ReaderPaletteId
import com.iread.core.model.ReaderPresetId
import com.iread.core.model.ReaderStyle
import com.iread.core.model.ReaderStyleCodec
import com.iread.core.model.ReaderStyleFields
import com.iread.core.model.ReaderTextAlign
import com.iread.core.model.ReaderThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderStyleFieldsTest {

    private val sample = ReaderStyle(
        fontSizeSp = 26f,
        lineHeightMultiplier = 2.4f,
        firstLineIndentEm = 0f,
        paddingLeftDp = 30f, paddingRightDp = 30f,
        paddingTopDp = 44f, paddingBottomDp = 44f,
        font = ReaderFont.SANS,
        fontWeight = ReaderFontWeight.BOLD,
        letterSpacingEm = 0.15f,
        paragraphSpacingEm = 0.6f,
        textAlign = ReaderTextAlign.JUSTIFY,
        layoutMode = ReaderLayoutMode.ORIGINAL,
        themeMode = ReaderThemeMode.NIGHT,
        dayPalette = ReaderPaletteId.GREEN,
        nightPalette = ReaderPaletteId.AMBER,
        turnMode = PageTurnMode.SCROLL,
        volumeKeyPaging = false,
        brightness = 0.42f,
        colorTemperature = 0.66f,
        keepScreenOn = true,
        paperTexture = true,
        fontId = "f_abc123",
    )

    @Test
    fun `字段表覆盖了 codec 的每一列，一个都没漏`() {
        val encoded = ReaderStyleCodec.encode(sample)
        val keys = encoded.split(';').drop(1).map { it.substringBefore('=') }.filter { it.isNotEmpty() }

        assertEquals(
            "codec 里有、字段表里没有的键：这些字段将无法写进单书覆盖（退出再进就被全局值盖回去）",
            keys.sorted(),
            ReaderStyleFields.all.map { it.key }.sorted(),
        )
    }

    @Test
    fun `逐字段抖出来再盖回去，等于原对象`() {
        val restored = ReaderStyleFields.apply(ReaderStyle.Default, ReaderStyleFields.all.associate { it.key to it.read(sample) })

        assertEquals(sample, restored)
    }

    @Test
    fun `diff 只返回真正变了的字段`() {
        val base = ReaderStyle.Default
        val target = base.copy(fontSizeSp = 22f, brightness = 0.5f)

        assertEquals(setOf("fs", "br"), ReaderStyleFields.diff(base, target).keys)
    }

    @Test
    fun `与全局完全相同的书不产生任何覆盖项`() {
        assertTrue(ReaderStyleFields.diff(ReaderStyle.Default, ReaderStyle.Default).isEmpty())
    }

    @Test
    fun `不认识的键被忽略，坏值原样保留`() {
        val base = ReaderStyle.Default
        val patched = ReaderStyleFields.apply(
            base,
            mapOf("已经删掉的旧键" to "x", "fs" to "不是数字", "lh" to "2.4"),
        )

        assertEquals("坏值不该改动该字段", base.fontSizeSp, patched.fontSizeSp)
        assertEquals("好值照常生效", 2.4f, patched.lineHeightMultiplier, 0.0001f)
    }

    @Test
    fun `只覆盖字号的书写回全局后仍能继承后来的行距改动`() {

        val override = ReaderStyleFields.diff(ReaderStyle.Default, ReaderStyle.Default.copy(fontSizeSp = 24f))
        val globalChangedLater = ReaderStyle.Default.copy(lineHeightMultiplier = 2.6f)

        val resolved = ReaderStyleFields.apply(globalChangedLater, override)

        assertEquals("本书显式改过的字号要保住", 24f, resolved.fontSizeSp, 0.0001f)
        assertEquals("没改过的行距要跟着全局走", 2.6f, resolved.lineHeightMultiplier, 0.0001f)
    }

    @Test
    fun `亮度与色温被夹到合法区间`() {
        val fixed = ReaderStyle(brightness = 0f, colorTemperature = 5f).normalized()

        assertTrue(fixed.brightness >= ReaderStyle.MIN_BRIGHTNESS)
        assertEquals(1f, fixed.colorTemperature, 0.0001f)
    }

    @Test
    fun `字体 id 里的分隔符被清洗掉，不会写坏配置`() {
        val dirty = ReaderStyle(fontId = "f_a;b=c d/../x").normalized()
        val roundTrip = ReaderStyleCodec.decode(ReaderStyleCodec.encode(dirty))

        assertEquals("f_abcdx", dirty.fontId)
        assertEquals(dirty, roundTrip)
    }

    @Test
    fun `v2 的老数据读进来时新字段是默认值`() {
        val v2 = "2;fs=20.0;lh=2.0;ind=2.0;ph=22.0;pv=18.0;font=SERIF;wt=NORMAL;ls=0.0;ps=0.0" +
            ";align=LEFT;layout=STANDARD;theme=DAY;day=PAPER;night=GRAPHITE;turn=SLIDE;vk=1"

        val style = ReaderStyleCodec.decode(v2)

        val defaults = ReaderStyle()
        assertEquals(20f, style.fontSizeSp, 0.0001f)
        assertEquals(ReaderStyle.DEFAULT_BRIGHTNESS, style.brightness, 0.0001f)
        assertEquals(defaults.colorTemperature, style.colorTemperature, 0.0001f)
        assertEquals(defaults.keepScreenOn, style.keepScreenOn)
        assertEquals(defaults.paperTexture, style.paperTexture)
        assertFalse(style.usesLocalFont)
    }

    @Test
    fun `四套预设的出厂定义彼此不同，且都落在合法区间`() {
        val styles = ReaderPresetId.entries.map { it.style.normalized() }

        assertEquals("预设数量变了就该同步检查文案", 4, styles.size)
        assertEquals("预设之间必须真的不一样，否则用户分不出区别", styles.size, styles.toSet().size)
        styles.forEach { style ->
            assertEquals("预设也必须过 normalized 这一关", style, style.normalized())
        }
    }

    @Test
    fun `大字预设真的更大，夜间预设真的是夜间`() {
        val large = ReaderPresetId.LARGE_TEXT.style
        val night = ReaderPresetId.NIGHT.style

        assertTrue(large.fontSizeSp > ReaderStyle.Default.fontSizeSp)
        assertEquals(ReaderThemeMode.NIGHT, night.themeMode)
        assertNotEquals(ReaderStyle.Default, night)
    }
}
