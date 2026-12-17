package com.iread.core.data.benchmark

import com.iread.core.model.OpenTrace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OpenTraceLogTest {

    private fun trace(title: String, layoutMs: Long = 100) = OpenTrace(
        at = 0L,
        bookTitle = title,
        format = "TXT",
        sizeBytes = 1024L * 1024,
        chapters = 10,
        metaMs = 5,
        textMs = 20,
        layoutMs = layoutMs,
    )

    @Test
    fun `新的在前`() {
        OpenTraceLog.clear()
        OpenTraceLog.record(trace("第一本"))
        OpenTraceLog.record(trace("第二本"))

        assertEquals(listOf("第二本", "第一本"), OpenTraceLog.traces.value.map { it.bookTitle })
    }

    @Test
    fun `超过上限时丢最旧的`() {
        OpenTraceLog.clear()
        repeat(OpenTraceLog.MAX + 5) { OpenTraceLog.record(trace("第 ${it + 1} 本")) }

        val titles = OpenTraceLog.traces.value.map { it.bookTitle }
        assertEquals("最多留 MAX 条", OpenTraceLog.MAX, titles.size)
        assertEquals("最新的那条在最前", "第 ${OpenTraceLog.MAX + 5} 本", titles.first())
        assertTrue("最旧的必须被丢掉", titles.none { it == "第 1 本" })
    }

    @Test
    fun `清空之后没有残留`() {
        OpenTraceLog.clear()
        OpenTraceLog.record(trace("某本书"))
        OpenTraceLog.clear()

        assertTrue(OpenTraceLog.traces.value.isEmpty())
    }

    @Test
    fun `总耗时是三段之和`() {
        val t = trace("某本书", layoutMs = 300)
        assertEquals(5 + 20 + 300, t.totalMs)
    }
}
