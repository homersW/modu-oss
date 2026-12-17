package com.iread.feature.bookshelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CoverTexturePainterTest {

    @Test
    fun `同一种组合只渲染一次`() {
        val first = CoverTexturePainter.of(pattern = 0, darkInk = true)
        val again = CoverTexturePainter.of(pattern = 0, darkInk = true)
        assertSame("同样的参数必须复用同一张位图", first, again)
    }

    @Test
    fun `不同组合各自独立`() {

        val all = mutableListOf<Any>()
        for (pattern in 0..2) for (dark in listOf(true, false)) {
            all += CoverTexturePainter.of(pattern, dark)
        }
        assertEquals(6, all.distinct().size)
        assertNotSame(CoverTexturePainter.of(1, true), CoverTexturePainter.of(1, false))
    }

    @Test
    fun `位图比例与卡片一致，拉伸不变形`() {
        val bitmap = CoverTexturePainter.of(1, true)
        val cardRatio = 2f / 2.75f
        val ratio = bitmap.width.toFloat() / bitmap.height
        assertTrue("位图 $ratio 与卡片 $cardRatio 差太多，FillBounds 会变形", kotlin.math.abs(ratio - cardRatio) < 0.02f)
    }

    @Test
    fun `每个样式在渲染尺寸下都有足够多的点`() {

        for (pattern in 0 until CoverTextureGeometry.PATTERNS) {
            val points = CoverTextureGeometry.points(pattern, 160f, 220f)
            assertTrue("pattern=$pattern 点集为空，渲染出来会是一张空白图", points.size >= 8)
            assertTrue("pattern=$pattern 只有 ${points.size} 个点，纹理会太稀", points.size <= 400)
        }
    }
}
