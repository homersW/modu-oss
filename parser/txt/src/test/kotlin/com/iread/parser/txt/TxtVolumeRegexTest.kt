package com.iread.parser.txt

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TxtVolumeRegexTest {

    private fun isVolume(line: String): Boolean = TXT_VOLUME_REGEX.find(line.trim()) != null

    @Test
    fun `第X卷与第X部都算卷`() {
        assertTrue(isVolume("第一卷 少年游"))
        assertTrue(isVolume("第二部 风起"))
        assertTrue(isVolume("第 3 部 归途"))
    }

    @Test
    fun `册与季也算卷`() {
        assertTrue(isVolume("第十一册 精 iron".replace("iron", "铁血")))
        assertTrue(isVolume("第六册第六十章死亡再现"))
        assertTrue(isVolume("第三季 风起"))
    }

    @Test
    fun `卷N与上下部也算卷`() {
        assertTrue(isVolume("卷1 开端"))
        assertTrue(isVolume("上部"))
        assertTrue(isVolume("  中部 淬炼"))
    }

    @Test
    fun `章标题不能被当成卷`() {
        assertFalse(isVolume("第一章 起"))
        assertFalse(isVolume("第3回 试探"))

        assertFalse(isVolume("第一篇 少年"))
    }

    @Test
    fun `普通正文行不算卷`() {
        assertFalse(isVolume("他翻开了第二卷，看到"))
        assertFalse(isVolume("这一部写得不错"))
    }
}
