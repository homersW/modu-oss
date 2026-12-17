package com.iread.feature.reader

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderPageTurnGestureTest {

    private val threshold = 120f

    private fun commit(
        horizontalPx: Float,
        verticalPx: Float = 0f,
        progressRatio: Float = 0f,
    ): Boolean = isPageTurnCommit(
        horizontalPx = horizontalPx,
        verticalPx = verticalPx,
        distanceThresholdPx = threshold,
        progressRatio = progressRatio,
    )

    @Test
    fun `位移不足且未到比例阈值时不翻页`() {
        assertFalse(commit(horizontalPx = 100f))
    }

    @Test
    fun `位移达到 40dp 且是横向时翻页`() {
        assertTrue(commit(horizontalPx = 150f))
    }

    @Test
    fun `纵向位移过大时不算翻页`() {
        assertFalse(commit(horizontalPx = 150f, verticalPx = 200f))
    }

    @Test
    fun `恰好 1_15 倍横纵比的边界`() {
        assertTrue("1.161 倍，达到阈值", commit(horizontalPx = 144f, verticalPx = 124f))
        assertFalse("1.143 倍，不够横", commit(horizontalPx = 144f, verticalPx = 126f))
    }

    @Test
    fun `超过页宽比例阈值时也翻页`() {
        assertTrue(commit(horizontalPx = 300f, verticalPx = 0f, progressRatio = 0.3f))
    }

    @Test
    fun `比例够了但斜划仍然不翻页`() {
        assertFalse(commit(horizontalPx = 300f, verticalPx = 400f, progressRatio = 0.3f))
    }

    @Test
    fun `反向划动按绝对值判断`() {
        assertTrue(commit(horizontalPx = -150f))
        assertFalse(commit(horizontalPx = -100f))
    }

    private fun fling(
        horizontalPx: Float,
        velocityPxPerSec: Float,
        verticalPx: Float = 0f,
    ): Boolean = isPageTurnCommit(
        horizontalPx = horizontalPx,
        verticalPx = verticalPx,
        distanceThresholdPx = threshold,
        progressRatio = 0f,
        velocityPxPerSec = velocityPxPerSec,
        flingVelocityThresholdPx = 2000f,
    )

    @Test
    fun `短距离快扫也算翻页`() {
        assertTrue(fling(horizontalPx = 80f, velocityPxPerSec = 2500f))
    }

    @Test
    fun `短距离慢滑不翻页`() {
        assertFalse(fling(horizontalPx = 80f, velocityPxPerSec = 300f))
    }

    @Test
    fun `位移过短的快扫不算翻页`() {
        assertFalse(fling(horizontalPx = 40f, velocityPxPerSec = 5000f))
    }

    @Test
    fun `速度与位移反向不算翻页`() {
        assertFalse(fling(horizontalPx = 80f, velocityPxPerSec = -2500f))
    }

    @Test
    fun `未启用速度判据时保持旧行为`() {
        assertFalse(
            isPageTurnCommit(
                horizontalPx = 80f,
                verticalPx = 0f,
                distanceThresholdPx = threshold,
                progressRatio = 0f,
                velocityPxPerSec = 9999f,
            ),
        )
    }
}
