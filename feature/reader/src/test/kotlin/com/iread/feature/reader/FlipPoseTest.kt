package com.iread.feature.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FlipPoseTest {

    @Test
    fun `起点时纸还没动`() {
        val pose = FlipPoseMath.of(progress = 0f, forward = true, pageWidthPx = 576f)

        assertEquals(0f, pose.rotationYDeg, 0.001f)
        assertEquals(0f, pose.shade, 0.001f)
        assertTrue(pose.showingFront)

        assertTrue(pose.spineOnLeft)
        assertEquals(PaperSlot.END, pose.slot)
    }

    @Test
    fun `终点时纸已完全摊平`() {

        val pose = FlipPoseMath.of(progress = 1f, forward = true, pageWidthPx = 576f)

        assertEquals(0f, pose.rotationYDeg, 0.001f)
        assertFalse(pose.showingFront)
        assertEquals(0f, pose.shade, 0.001f)
    }

    @Test
    fun `往前往后是镜像，不会画成同一个方向`() {

        for (p in listOf(0.1f, 0.3f, 0.45f)) {
            val forward = FlipPoseMath.of(p, forward = true, pageWidthPx = 576f)
            val backward = FlipPoseMath.of(p, forward = false, pageWidthPx = 576f)

            assertEquals(
                "progress=$p 时两个方向的支点应相反",
                !forward.spineOnLeft,
                backward.spineOnLeft,
            )
            assertEquals("progress=$p 时落位应相反", forward.slot != backward.slot, true)
            assertTrue(
                "progress=$p 时旋转方向应相反，实际 ${forward.rotationYDeg} / ${backward.rotationYDeg}",
                forward.rotationYDeg * backward.rotationYDeg < 0f,
            )
        }
    }

    @Test
    fun `侧对观众时压暗最深，中间不发白`() {

        listOf(85, 88, 90, 92, 95).forEach { theta ->
            val pose = FlipPoseMath.of(theta / 180f, forward = true, pageWidthPx = 576f)
            assertTrue("theta=$theta 时压暗只有 ${pose.shade}", pose.shade > 0.4f)
        }

        val rising = (1..89).map { FlipPoseMath.of(it / 180f, true, 576f).shade }
        assertEquals(rising.sorted(), rising)
        val falling = (91..179).map { FlipPoseMath.of(it / 180f, true, 576f).shade }
        assertEquals(falling.sortedDescending(), falling)
    }

    @Test
    fun `相机距离与页宽成定比，不是写死的像素`() {

        val wide = FlipPoseMath.of(0.5f, forward = true, pageWidthPx = 576f)
        val narrow = FlipPoseMath.of(0.5f, forward = true, pageWidthPx = 288f)

        assertEquals(2f, wide.cameraDistancePx / narrow.cameraDistancePx, 0.001f)
        assertEquals(6f, wide.cameraDistancePx / 576f, 0.001f)
    }

    @Test
    fun `纸宽是容器的一半，与边距无关`() {

        assertEquals(576f, FlipPoseMath.paperWidth(1152f), 0.001f)

        assertEquals(400f, FlipPoseMath.paperWidth(800f), 0.001f)
    }

    @Test
    fun `纸永远落在支点的另一侧`() {
        for (p in listOf(0f, 0.2f, 0.5f, 0.8f, 1f)) {
            for (forward in listOf(true, false)) {
                val pose = FlipPoseMath.of(p, forward, pageWidthPx = 576f)
                val expected = if (pose.spineOnLeft) PaperSlot.END else PaperSlot.START
                assertEquals("progress=$p forward=$forward", expected, pose.slot)
            }
        }
    }

    @Test
    fun `超界的进度会被夹住`() {

        val over = FlipPoseMath.of(1.2f, forward = true, pageWidthPx = 576f)
        val under = FlipPoseMath.of(-0.3f, forward = true, pageWidthPx = 576f)
        assertEquals(180f, over.thetaDeg, 0.001f)
        assertEquals(0f, under.thetaDeg, 0.001f)
    }
}
