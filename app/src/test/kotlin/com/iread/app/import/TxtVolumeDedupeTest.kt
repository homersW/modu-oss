package com.iread.app.import

import com.iread.parser.txt.TxtVolume
import org.junit.Assert.assertEquals
import org.junit.Test

class TxtVolumeDedupeTest {

    private fun volume(title: String, at: Long) = TxtVolume(title = title, startChar = at)

    @Test
    fun `同名卷只保留第一次出现`() {
        val volumes = listOf(
            volume("第一卷 少年游", 0),
            volume("第一章 起", 100).copy(title = "第一卷 少年游"),
            volume("第二卷 风雨路", 500),
        )

        val kept = distinctVolumes(volumes)

        assertEquals(listOf("第一卷 少年游", "第二卷 风雨路"), kept.map { it.title })
        assertEquals(listOf(0L, 500L), kept.map { it.startChar })
    }

    @Test
    fun `超长的卷名不算卷`() {
        val long = "第一卷 " + "很长的句子".repeat(10)

        assertEquals(emptyList<String>(), distinctVolumes(listOf(volume(long, 0))).map { it.title })
    }

    @Test
    fun `正常的多卷不会被误删`() {
        val volumes = listOf(
            volume("第一卷 少年游", 0),
            volume("第二卷 风雨路", 300),
            volume("第三卷 归途", 600),
        )

        assertEquals(3, distinctVolumes(volumes).size)
    }

    @Test
    fun `空白标题被丢弃`() {
        assertEquals(emptyList<String>(), distinctVolumes(listOf(volume("   ", 0))).map { it.title })
    }
}
