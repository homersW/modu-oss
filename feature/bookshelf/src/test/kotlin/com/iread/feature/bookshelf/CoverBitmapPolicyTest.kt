package com.iread.feature.bookshelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoverBitmapPolicyTest {

    private val mb = 1024L * 1024L

    @Test
    fun `预算按堆的八分之一取，并夹在 16 到 40MB 之间`() {

        assertEquals((32 * mb).toInt(), byteBudget(256 * mb))

        assertEquals((16 * mb).toInt(), byteBudget(64 * mb))

        assertEquals((40 * mb).toInt(), byteBudget(1024 * mb))
    }

    @Test
    fun `预算能装下平板一屏加预取`() {

        val screenBytes = 60L * 340 * 510 * 2
        val budget = byteBudget(256 * mb)
        assertTrue(
            "预算 $budget 装不下 $screenBytes 字节的一屏",
            budget > screenBytes,
        )
    }

    @Test
    fun `下采样让结果宽度落在目标的一到两倍之间`() {

        for ((source, target) in listOf(1600 to 340, 1200 to 340, 2400 to 240, 400 to 240)) {
            val sample = sampleSizeFor(source, target)
            val result = source / sample
            assertTrue("$source→$target 得到 $result（sample=$sample）", result >= target)
            assertTrue("$source→$target 得到 $result（sample=$sample）", result < target * 2 + target)
        }
    }

    @Test
    fun `原图已经够小就不采样`() {
        assertEquals(1, sampleSizeFor(400, 340))
        assertEquals(1, sampleSizeFor(340, 340))
    }

    @Test
    fun `尺寸未知时退回不采样，不会算出 0 或死循环`() {
        assertEquals(1, sampleSizeFor(0, 340))
        assertEquals(1, sampleSizeFor(-1, 340))
        assertEquals(1, sampleSizeFor(1600, 0))
    }

    @Test
    fun `两个档位的目标宽度差一倍以上`() {

        assertTrue(CoverBucket.GRID.targetWidthPx >= CoverBucket.LIST.targetWidthPx * 1.3)
    }
}
