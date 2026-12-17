package com.iread.feature.reader

import com.iread.core.model.ReaderFont
import com.iread.core.model.ReaderFontWeight
import com.iread.core.model.ReaderLayoutMode
import com.iread.core.model.ReaderPaletteId
import com.iread.core.model.ReaderStyle
import com.iread.core.model.ReaderStyleFields
import com.iread.core.model.ReaderTextAlign
import com.iread.core.model.ReaderThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderRelayoutTest {

    private val base = ReaderStyle.Default

    private val noneKeys = setOf(

        "theme", "day", "night", "align", "turn", "vk",

        "pull", "ihil", "ihc", "ihp", "ihk", "ihb",

        "one", "lef",

        "ar",

        "br", "ct", "keep", "paper",

        "bfs",

        "sbv",

        "pns",
    )

    private val geometryKeys = setOf(
        "fs", "lh", "ind", "ps", "layout",

        "dp",

        "pl", "pr", "pt", "pb",
    )

    private val glyphKeys = setOf(

        "font", "wt", "ls", "fid",
    )

    @Test
    fun `每一个排版字段都被明确分类过`() {
        val classified = noneKeys + geometryKeys + glyphKeys
        val actual = ReaderStyleFields.all.map { it.key }.toSet()

        assertEquals(
            "ReaderStyle 新增了字段却没在 ReaderRelayoutTest 里表态。\n" +
                "漏表态的字段会悄悄落进「不重排」——那正是页尾挤字这类偶发缺陷的来源。\n" +
                "请把它加进 noneKeys / geometryKeys / glyphKeys 之一，并同步 ReaderRelayout。",
            actual,
            classified,
        )
    }

    @Test
    fun `三类字段互不重叠`() {
        assertTrue("同一个 key 不能既算几何又算字形", (geometryKeys intersect glyphKeys).isEmpty())
        assertTrue("不重排的字段不该出现在几何里", (noneKeys intersect geometryKeys).isEmpty())
        assertTrue("不重排的字段不该出现在字形里", (noneKeys intersect glyphKeys).isEmpty())
    }

    @Test
    fun `亮度色温纸纹常亮都不重排`() {
        assertEquals(Repaginate.NONE, ReaderRelayout.of(base, base.copy(brightness = 0.35f)))
        assertEquals(Repaginate.NONE, ReaderRelayout.of(base, base.copy(colorTemperature = 0.8f)))
        assertEquals(Repaginate.NONE, ReaderRelayout.of(base, base.copy(paperTexture = true)))
        assertEquals(Repaginate.NONE, ReaderRelayout.of(base, base.copy(keepScreenOn = true)))

        val appearance = base.copy(
            brightness = 0.2f,
            colorTemperature = 1f,
            paperTexture = true,
            keepScreenOn = true,
        )
        assertEquals(Repaginate.NONE, ReaderRelayout.of(base, appearance))
    }

    @Test
    fun `配色对齐翻页方式与音量键都不重排`() {
        assertEquals(
            "背景日夜切换只换颜色",
            Repaginate.NONE,
            ReaderRelayout.of(base, base.copy(themeMode = other(base.themeMode, ReaderThemeMode.entries))),
        )
        assertEquals(
            Repaginate.NONE,
            ReaderRelayout.of(base, base.copy(dayPalette = other(base.dayPalette, ReaderPaletteId.entries))),
        )
        assertEquals(
            Repaginate.NONE,
            ReaderRelayout.of(base, base.copy(nightPalette = other(base.nightPalette, ReaderPaletteId.entries))),
        )
        assertEquals(
            "两端对齐只改行内字距，不改断行",
            Repaginate.NONE,
            ReaderRelayout.of(base, base.copy(textAlign = other(base.textAlign, ReaderTextAlign.entries))),
        )
        assertEquals(Repaginate.NONE, ReaderRelayout.of(base, base.copy(volumeKeyPaging = !base.volumeKeyPaging)))
    }

    @Test
    fun `字号行距缩进边距与排版模式只改几何`() {
        val cases = mapOf(
            "字号" to base.copy(fontSizeSp = base.fontSizeSp + 2f),
            "行距" to base.copy(lineHeightMultiplier = base.lineHeightMultiplier + 0.2f),

            "首行缩进" to base.copy(firstLineIndentEm = base.firstLineIndentEm + 1f),
            "左边距" to base.copy(paddingLeftDp = base.paddingLeftDp + 4f),
            "右边距" to base.copy(paddingRightDp = base.paddingRightDp + 4f),
            "上边距" to base.copy(paddingTopDp = base.paddingTopDp + 4f),
            "下边距" to base.copy(paddingBottomDp = base.paddingBottomDp + 4f),
            "左右边距" to base.copy(
                paddingLeftDp = base.paddingLeftDp + 4f,
                paddingRightDp = base.paddingRightDp + 4f,
            ),
            "上下边距" to base.copy(
                paddingTopDp = base.paddingTopDp + 4f,
                paddingBottomDp = base.paddingBottomDp + 4f,
            ),

            "左边距加右边距减（均值不变）" to base.copy(
                paddingLeftDp = base.paddingLeftDp + 4f,
                paddingRightDp = base.paddingRightDp - 4f,
            ),
            "排版模式" to base.copy(layoutMode = other(base.layoutMode, ReaderLayoutMode.entries)),
        )
        for ((label, changed) in cases) {
            assertEquals("$label 改的是 PageLayout 本身，不需要强制重排", Repaginate.GEOMETRY, ReaderRelayout.of(base, changed))
        }
    }

    @Test
    fun `字体族字重字距与本地字体都必须强制重排`() {
        assertEquals(
            "衬线 ↔ 无衬线的字宽不同；这条从 0.5.0 起就是漏判，0.7.0 补上",
            Repaginate.GLYPH,
            ReaderRelayout.of(base, base.copy(font = other(base.font, ReaderFont.entries))),
        )
        assertEquals(
            Repaginate.GLYPH,
            ReaderRelayout.of(base, base.copy(fontWeight = other(base.fontWeight, ReaderFontWeight.entries))),
        )
        assertEquals(
            Repaginate.GLYPH,
            ReaderRelayout.of(base, base.copy(letterSpacingEm = base.letterSpacingEm + 0.05f)),
        )
        assertEquals(
            "换本地字体：PageLayout 的几何一个都没变，但每行能放的字数全变了",
            Repaginate.GLYPH,
            ReaderRelayout.of(base, base.copy(fontId = "f_123456_7890")),
        )
        assertEquals(
            "从本地字体退回内置字体同样要重排",
            Repaginate.GLYPH,
            ReaderRelayout.of(base.copy(fontId = "f_123456_7890"), base),
        )
    }

    @Test
    fun `几何与字形同时变化时按强制重排处理`() {
        val changed = base.copy(fontSizeSp = base.fontSizeSp + 4f, fontId = "f_1_2")
        assertEquals(Repaginate.GLYPH, ReaderRelayout.of(base, changed))
    }

    @Test
    fun `没有任何变化时不重排`() {
        assertEquals(Repaginate.NONE, ReaderRelayout.of(base, base.copy()))
    }

    private fun <T> other(current: T, all: List<T>): T =
        all.first { it != current }
}
