package com.iread.feature.reader

import org.junit.Assert.assertEquals
import org.junit.Test

class TocOrderedIndexTest {

    @Test
    fun `正序时位置等于原始下标`() {
        assertEquals(3, orderedIndexOf(index = 3, size = 10, reversed = false))
    }

    @Test
    fun `倒序时位置镜像`() {
        assertEquals(6, orderedIndexOf(index = 3, size = 10, reversed = true))
        assertEquals(9, orderedIndexOf(index = 0, size = 10, reversed = true))
        assertEquals(0, orderedIndexOf(index = 9, size = 10, reversed = true))
    }

    @Test
    fun `越界下标被夹住_不崩`() {
        assertEquals(9, orderedIndexOf(index = 99, size = 10, reversed = false))
        assertEquals(0, orderedIndexOf(index = -5, size = 10, reversed = false))
    }

    @Test
    fun `空列表返回 0`() {
        assertEquals(0, orderedIndexOf(index = 3, size = 0, reversed = true))
    }
}
