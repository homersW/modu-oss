package com.iread.parser.txt

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TxtSpecialChapterTest {

    @Test
    fun `常见的特殊篇名都认得出`() {
        assertTrue(isSpecialChapterTitle("序章 缘起"))
        assertTrue(isSpecialChapterTitle("序章"))
        assertTrue(isSpecialChapterTitle("楔子"))
        assertTrue(isSpecialChapterTitle("引子 那一夜"))
        assertTrue(isSpecialChapterTitle("终章国王陛下"))
        assertTrue(isSpecialChapterTitle("大结局（完）"))
        assertTrue(isSpecialChapterTitle("尾声"))
        assertTrue(isSpecialChapterTitle("番外一 山雨"))
        assertTrue(isSpecialChapterTitle("后记"))
    }

    @Test
    fun `以这些字开头的正文句子不算标题`() {

        assertFalse(isSpecialChapterTitle("序章里写到的事，后来就这样结束了。"))
        assertFalse(isSpecialChapterTitle("后记得当我说过一句话，那已经是很多年前的事了！"))

        assertFalse(isSpecialChapterTitle("番外" + "很长的一句话".repeat(10)))
    }

    @Test
    fun `普通章标题与普通正文不误判`() {
        assertFalse(isSpecialChapterTitle("第一章 起"))
        assertFalse(isSpecialChapterTitle("他翻开了序章，看到"))
        assertFalse(isSpecialChapterTitle(""))
    }
}
