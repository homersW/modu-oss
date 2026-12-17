package com.iread.core.data.policy

import org.junit.Assert.assertEquals
import org.junit.Test

class BookMetaGuesserTest {

    @Test
    fun `书名号内是书名 作者紧跟其后`() {
        val meta = BookMetaGuesser.guess("《好莱坞之王（完美修改版 lf）》 作者：威武威武  .txt")
        assertEquals("好莱坞之王（完美修改版 lf）", meta.title)
        assertEquals("威武威武", meta.author)
    }

    @Test
    fun `书名号后夹带宣传语也能取到书名`() {
        val meta = BookMetaGuesser.guess("《黎明之剑》「精校全本」白金作者@远瞳[].txt")
        assertEquals("黎明之剑", meta.title)

        assertEquals("", meta.author)
    }

    @Test
    fun `没有书名号时整段当书名`() {
        val meta = BookMetaGuesser.guess("狂神.txt")
        assertEquals("狂神", meta.title)
        assertEquals("", meta.author)
    }

    @Test
    fun `中文冒号与全角空格都能识别`() {
        val meta = BookMetaGuesser.guess("《我在末世有套房》修改版 作者： 晨星LL.txt")
        assertEquals("我在末世有套房", meta.title)
        assertEquals("晨星LL", meta.author)
    }

    @Test
    fun `没有扩展名也能处理`() {
        val meta = BookMetaGuesser.guess("家丁后续（亦琳文笔）")
        assertEquals("家丁后续（亦琳文笔）", meta.title)
    }
}
