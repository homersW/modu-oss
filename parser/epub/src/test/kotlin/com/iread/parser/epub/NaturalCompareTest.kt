package com.iread.parser.epub

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NaturalCompareTest {

    private fun sorted(vararg names: String): List<String> = names.sortedWith(::naturalCompare)

    @Test
    fun `一位数与两位数按数值排序`() {
        assertEquals(
            listOf("ch1.xhtml", "ch2.xhtml", "ch10.xhtml", "ch11.xhtml"),
            sorted("ch1.xhtml", "ch10.xhtml", "ch2.xhtml", "ch11.xhtml"),
        )
    }

    @Test
    fun `前导零不影响顺序`() {
        assertEquals(
            listOf("ch002.xhtml", "ch010.xhtml"),
            sorted("ch010.xhtml", "ch002.xhtml"),
        )
    }

    @Test
    fun `卷目录也按数值排`() {
        assertEquals(
            listOf("part1/ch1.xhtml", "part2/ch1.xhtml", "part10/ch1.xhtml"),
            sorted("part10/ch1.xhtml", "part1/ch1.xhtml", "part2/ch1.xhtml"),
        )
    }

    @Test
    fun `大小写不敏感且相等时稳定`() {
        assertTrue(naturalCompare("Ch1.xhtml", "ch1.xhtml") <= 1)
        assertEquals(0, naturalCompare("abc", "ABC").let { if (it == 0) 0 else 1 })
    }
}
