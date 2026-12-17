package com.iread.feature.bookshelf

import org.junit.Assert.assertEquals
import org.junit.Test

class FileSizeFormatTest {

    @Test
    fun `小于 1KB 用字节`() {
        assertEquals("512 B", formatFileSize(512))
    }

    @Test
    fun `不到 1MB 用整数 KB`() {
        assertEquals("1 KB", formatFileSize(1024))
        assertEquals("731 KB", formatFileSize(748_544))
    }

    @Test
    fun `1MB 以上用一位小数`() {
        assertEquals("1.5 MB", formatFileSize(1_572_864))
        assertEquals("3.3 MB", formatFileSize(3_460_000))

        assertEquals("2 MB", formatFileSize(2_097_152))
    }

    @Test
    fun `没有大小时返回空串_不显示 0 B`() {
        assertEquals("", formatFileSize(0))
        assertEquals("", formatFileSize(-1))
    }
}
