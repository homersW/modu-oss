package com.iread.feature.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FastScrollScrubTest {

    @Test
    fun `按在滑块之外不能接管手势`() {

        val top = 400f
        val height = 28f
        val slop = 16f
        assertFalse("滑块上方远处", thumbHitDown(100f, top, height, slop))
        assertFalse("滑块下方远处", thumbHitDown(900f, top, height, slop))
    }

    @Test
    fun `按在滑块及其余量内要接管`() {
        val top = 400f
        val height = 28f
        val slop = 16f
        assertTrue("正中", thumbHitDown(420f, top, height, slop))
        assertTrue("上沿余量", thumbHitDown(390f, top, height, slop))
        assertTrue("下沿余量", thumbHitDown(440f, top, height, slop))
    }

    @Test
    fun `滑块贴顶时按下点仍然命中`() {

        assertTrue(thumbHitDown(5f, 0f, 28f, 16f))
    }

    @Test
    fun `拖到轨道两端就是第一章与最后一章`() {
        assertEquals(0, indexAtFraction(0f, 300))
        assertEquals(299, indexAtFraction(1f, 300))
        assertEquals(299, indexAtFraction(2f, 300))
        assertEquals(0, indexAtFraction(-1f, 300))

        assertEquals(150, indexAtFraction(0.5f, 300))
    }

    @Test
    fun `滑块高度按可视比例，且不小于最小高度`() {

        assertEquals(40f, thumbHeightPx(1000f, 12, 300, 28f), 0.01f)

        assertEquals(28f, thumbHeightPx(1000f, 10, 5000, 28f), 0.01f)

        assertEquals(1000f, thumbHeightPx(1000f, 50, 30, 28f), 0.01f)
    }

    @Test
    fun `滑块位置随滚动比例线性移动，并且不会越出轨道`() {
        val rail = 1000f
        val thumb = 40f
        assertEquals(0f, thumbTopPx(0f, rail, thumb), 0.01f)
        assertEquals(960f, thumbTopPx(1f, rail, thumb), 0.01f)
        assertEquals(480f, thumbTopPx(0.5f, rail, thumb), 0.01f)

        assertEquals(960f, thumbTopPx(3f, rail, thumb), 0.01f)
    }

    @Test
    fun `滚动比例取首项索引，端点稳定`() {
        assertEquals(0f, scrollFractionOf(0, 300), 0.0001f)
        assertEquals(1f, scrollFractionOf(299, 300), 0.0001f)
        assertEquals(0.5f, scrollFractionOf(149, 299), 0.0001f)

        assertEquals(0f, scrollFractionOf(0, 1), 0.0001f)
        assertEquals(0f, scrollFractionOf(3, 0), 0.0001f)
    }

    @Test
    fun `不到两屏的目录既不画滑块也不吃手势`() {

        assertFalse("20 章、屏上 12 章：不该有滑块", railVisibleFor(itemCount = 20, visibleCount = 12))
        assertFalse("恰好一屏：不该有滑块", railVisibleFor(itemCount = 12, visibleCount = 12))
        assertFalse("还没测量出可视项数：先别摆", railVisibleFor(itemCount = 300, visibleCount = 0))
        assertTrue("24 章、屏上 12 章：该有滑块", railVisibleFor(itemCount = 24, visibleCount = 12))
    }

    @Test
    fun `异常输入不会算出负数下标`() {
        assertEquals(0, indexAtFraction(0.5f, 0))
        assertEquals(0, indexAtFraction(Float.NaN, 100))
        assertEquals(0, indexAtFraction(0f, 100))
    }
}
