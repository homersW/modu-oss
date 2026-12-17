package com.iread.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Test

class CacheStatsTest {

    @Test
    fun `零与负数都说 0 KB`() {
        assertEquals("0 KB", formatCacheBytes(0))
        assertEquals("0 KB", formatCacheBytes(-1))
    }

    @Test
    fun `不到 1KB 说小于 1KB，不显示小数`() {

        assertEquals("<1 KB", formatCacheBytes(1))
        assertEquals("<1 KB", formatCacheBytes(1023))
    }

    @Test
    fun `KB 与 MB 各自取合适精度`() {
        assertEquals("1 KB", formatCacheBytes(1024))
        assertEquals("100 KB", formatCacheBytes(1024L * 100))

        assertEquals("1.5 MB", formatCacheBytes((1024L * 1024 * 1.5).toLong()))
    }

    @Test
    fun `超过 1GB 用两位小数`() {
        assertEquals("2.00 GB", formatCacheBytes(1024L * 1024 * 1024 * 2))
    }

    @Test
    fun `合计等于两项之和`() {
        val stats = CacheStats(derivedBytes = 1024L * 1024, coverBytes = 512L * 1024)
        assertEquals(1024L * 1024 + 512L * 1024, stats.totalBytes)
        assertEquals(false, stats.isEmpty)
    }

    @Test
    fun `两项都是零时视为空`() {
        assertEquals(true, CacheStats().isEmpty)
    }
}
