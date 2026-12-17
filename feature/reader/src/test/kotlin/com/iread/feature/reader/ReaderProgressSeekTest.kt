package com.iread.feature.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderProgressSeekTest {

    private val width = 720f

    private fun seek(anchor: Float, dx: Float): Float = seekPercent(anchor, dx, width)

    @Test
    fun `没有位移时目标不变`() {
        assertEquals(0.5f, seek(anchor = 0.5f, dx = 0f), 1e-6f)
    }

    @Test
    fun `小幅位移只走一半进度`() {

        assertEquals(0.5505f, seek(anchor = 0.5f, dx = width * 0.1f), 1e-3f)

        assertEquals(0.4495f, seek(anchor = 0.5f, dx = -width * 0.1f), 1e-3f)
    }

    @Test
    fun `小位移的精度比绝对映射更细`() {
        val dx = width * 0.05f
        val old = 0.5f + dx / width
        val now = seek(anchor = 0.5f, dx = dx)
        assertTrue("新映射应更贴近起点：$now vs $old", now < old)
    }

    @Test
    fun `划到轨道两端能到全书首尾`() {
        assertEquals(1f, seek(anchor = 0.5f, dx = width), 1e-6f)
        assertEquals(0f, seek(anchor = 0.5f, dx = -width), 1e-6f)
    }

    @Test
    fun `拖出轨道范围时夹在两端`() {
        assertEquals(1f, seek(anchor = 0.2f, dx = width * 5f), 1e-6f)
        assertEquals(0f, seek(anchor = 0.8f, dx = -width * 5f), 1e-6f)
    }

    @Test
    fun `位移与目标单调同向`() {
        var previous = -1f
        var dx = -width
        while (dx <= width) {
            val value = seek(anchor = 0.5f, dx = dx)
            assertTrue("dx=$dx 时目标回退了：$value < $previous", value >= previous - 1e-6f)
            previous = value
            dx += width / 50f
        }
    }

    @Test
    fun `宽度为零时保持锚点`() {
        assertEquals(0.3f, seekPercent(0.3f, 100f, 0f), 1e-6f)
    }
}
