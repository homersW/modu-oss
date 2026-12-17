package com.iread.feature.bookshelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CoverSurfacePainterTest {

    @Test
    fun `同一种配色只渲染一次`() {
        assertSame(CoverSurfacePainter.of(0), CoverSurfacePainter.of(0))
    }

    @Test
    fun `每种配色各有一张，互不覆盖`() {
        val all = (0 until COVER_GRADIENTS.size).map { CoverSurfacePainter.of(it) }
        assertEquals(COVER_GRADIENTS.size, all.distinct().size)
    }

    @Test
    fun `位图比例与卡片一致，拉伸不变形`() {
        val bitmap = CoverSurfacePainter.of(0)
        val cardRatio = 2f / 2.75f
        val ratio = bitmap.width.toFloat() / bitmap.height
        assertTrue("位图比例 $ratio 与卡片 $cardRatio 差太多", kotlin.math.abs(ratio - cardRatio) < 0.02f)
    }

    @Test
    fun `索引越界会折叠回合法配色，不会崩`() {

        assertSame(CoverSurfacePainter.of(0), CoverSurfacePainter.of(COVER_GRADIENTS.size))
    }
}
