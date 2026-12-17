package com.iread.feature.bookshelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverTextureGeometryTest {

    private val phone = 300f to 412f
    private val tablet = 900f to 1238f

    @Test
    fun `三种纹理的点数都与卡片尺寸无关`() {
        for (pattern in 0 until CoverTextureGeometry.PATTERNS) {
            val small = CoverTextureGeometry.points(pattern, phone.first, phone.second)
            val large = CoverTextureGeometry.points(pattern, tablet.first, tablet.second)

            assertTrue(
                "pattern=$pattern 小卡 ${small.size} 点、大卡 ${large.size} 点，绘制量仍在随尺寸增长",
                kotlin.math.abs(small.size - large.size) <= 4,
            )
        }
    }

    @Test
    fun `单张卡片的点数有上界`() {

        for (pattern in 0 until CoverTextureGeometry.PATTERNS) {
            val points = CoverTextureGeometry.points(pattern, tablet.first, tablet.second)
            assertTrue("pattern=$pattern 有 ${points.size} 点", points.size < 1000)
        }
    }

    @Test
    fun `间距按短边取比例`() {
        assertEquals(300f / CoverTextureGeometry.SPAN, CoverTextureGeometry.step(300f, 900f), 0.001f)

        assertTrue(CoverTextureGeometry.step(0f, 0f) >= 1f)
    }

    @Test
    fun `尺寸为零时返回空集，不会死循环`() {
        assertTrue(CoverTextureGeometry.points(0, 0f, 0f).isEmpty())
        assertTrue(CoverTextureGeometry.points(1, 0f, 100f).isEmpty())
    }

    @Test
    fun `斜线是成对的点，点数必须为偶数`() {

        for (pattern in listOf(0, 2)) {
            val points = CoverTextureGeometry.points(pattern, phone.first, phone.second)
            assertEquals("pattern=$pattern", 0, points.size % 2)
        }
    }

    @Test
    fun `横线只落在底部文字带以下`() {
        val height = phone.second
        val points = CoverTextureGeometry.points(2, phone.first, height)
        assertTrue(points.all { it.y >= height * 0.85f })
    }

    @Test
    fun `纹样档位始终落在三种之一`() {

        listOf(0, -1, -7, Int.MIN_VALUE, Int.MAX_VALUE, "剑来".hashCode()).forEach { seed ->
            val pattern = CoverTextureGeometry.patternOf(seed)
            assertTrue("seed=$seed 得到 $pattern", pattern in 0 until CoverTextureGeometry.PATTERNS)
        }
    }
}
