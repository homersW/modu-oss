package com.iread.parser.txt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TxtTitleShapeTest {

    private fun isChapter(line: String) = TXT_CHAPTER_REGEX.find(stripVolumePrefix(line.trim())) != null
    private fun isVolume(line: String) = TXT_VOLUME_REGEX.find(line.trim()) != null

    @Test
    fun `卷号加章号的行应当按章处理`() {
        val line = "第1卷 第3章 风起"

        assertTrue("含章号，必须算章", isChapter(line))
        assertTrue("卷号仍会被正则命中，所以顺序很重要", isVolume(line))
        assertEquals("第3章 风起", stripVolumePrefix(line))
    }

    @Test
    fun `中文卷号也能剥掉`() {
        assertEquals("第三章 转折", stripVolumePrefix("第一卷 第三章 转折"))
        assertEquals("第3章", stripVolumePrefix("卷一 第3章"))
    }

    @Test
    fun `册号前缀也会被剥掉_并判为章`() {
        val line = "第十一册第八十二章海洋之心"

        assertTrue("剥完应是章标题", isChapter(line))
        assertEquals("第八十二章海洋之心", stripVolumePrefix(line))
    }

    @Test
    fun `纯卷行不是章`() {
        assertFalse(isChapter("第一卷 少年游"))
        assertTrue(isVolume("第一卷 少年游"))

        assertEquals("少年游", stripVolumePrefix("第一卷 少年游"))
    }

    @Test
    fun `普通章标题不受影响`() {
        assertEquals("第一章 起", stripVolumePrefix("第一章 起"))
        assertEquals("第0180章 永眠者的力量。", stripVolumePrefix("第0180章 永眠者的力量。"))
    }

    @Test
    fun `剥完为空时退回原行`() {
        assertEquals("第一卷", stripVolumePrefix("第一卷"))
    }
}
