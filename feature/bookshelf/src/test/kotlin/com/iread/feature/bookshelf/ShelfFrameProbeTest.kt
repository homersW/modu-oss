package com.iread.feature.bookshelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfFrameProbeTest {

    private fun frames(count: Int, ms: Long) = List(count) { ms }

    @Test
    fun `帧数太少不记录`() {

        assertNull(summarizeFrames("GRID", frames(50, 40L), 10L, "t"))
    }

    @Test
    fun `不卡的会话不写文件`() {

        val smooth = frames(300, 16L) + listOf(30L)
        assertNull(summarizeFrames("GRID", smooth, 900L, "t"))
    }

    @Test
    fun `卡顿会话要写出可判读的一行`() {

        val janky = frames(210, 16L) + frames(90, 40L)
        val line = summarizeFrames("GRID", janky, 12000L, "12-11 12:00:00")
        assertTrue(line != null)
        line!!
        assertTrue("要能看出是哪种视图模式：$line", line.contains("mode=GRID"))
        assertTrue("帧数应写入：$line", line.contains("frames=300"))
        assertTrue("掉帧数应写入：$line", line.contains("janky=90(30%)"))
        assertTrue("p95 应接近 40：$line", line.contains("p95=40ms"))
        assertTrue("最大值应写入：$line", line.contains("max=40ms"))
        assertTrue("时间戳应写入：$line", line.startsWith("12-11 12:00:00"))
    }

    @Test
    fun `解码耗时与次数要能读出来`() {

        val janky = frames(210, 16L) + frames(90, 130L)
        val line = summarizeFrames(
            mode = "GRID",
            intervals = janky,
            compositions = 41,
            stamp = "t",
            decodes = 48,
            decodeMillis = 1440,
        )!!
        assertTrue("解码次数要写入：$line", line.contains("decodes=48"))
        assertTrue("平均解码耗时要写入：$line", line.contains("decodeAvg=30ms"))
        assertTrue("解码总耗时要写入：$line", line.contains("decodeTotal=1440ms"))
    }

    @Test
    fun `没有解码时不显示平均耗时`() {
        val line = summarizeFrames("LIST", frames(300, 40L), 10L, "t")!!
        assertTrue("没有解码就别编一个 0ms 出来：$line", line.contains("decodeAvg=-"))
    }

    @Test
    fun `每帧组合数能看出是不是整屏重组`() {

        val line = summarizeFrames("GRID", frames(300, 40L), 12000L, "t")!!
        assertTrue("病态信号必须能读出来：$line", line.contains("perFrame=40.0"))

        val healthy = summarizeFrames("GRID", frames(300, 40L), 600L, "t")!!
        assertTrue("正常信号必须能读出来：$healthy", healthy.contains("perFrame=2.0"))
    }

    @Test
    fun `单帧极差即使占比低也要记录`() {

        val oneHuge = frames(299, 16L) + listOf(240L)
        val line = summarizeFrames("LIST", oneHuge, 300L, "t")
        assertEquals(true, line != null)
        assertTrue(line!!.contains("max=240ms"))
    }
}
