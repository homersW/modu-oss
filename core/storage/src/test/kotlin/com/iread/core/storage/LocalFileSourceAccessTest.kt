package com.iread.core.storage

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class LocalFileSourceAccessTest {

    private val access = LocalFileSourceAccess()

    @Test
    fun `存在的可读文件是 GRANTED`() = runBlocking {
        val temp = File.createTempFile("iread-access", ".txt")
        try {
            temp.writeText("正文")
            assertEquals(AccessState.GRANTED, access.checkAccess(temp.toURI().toString()))
        } finally {
            temp.delete()
        }
    }

    @Test
    fun `文件被删除后是 MISSING`() = runBlocking {
        val temp = File.createTempFile("iread-access", ".txt")
        val uri = temp.toURI().toString()
        temp.delete()
        assertEquals(AccessState.MISSING, access.checkAccess(uri))
    }

    @Test
    fun `目录不是可读文件`() = runBlocking {
        val dir = File.createTempFile("iread-dir", "").let { it.delete(); it.mkdirs(); it }
        try {
            assertEquals(AccessState.PERMISSION_LOST, access.checkAccess(dir.toURI().toString()))
        } finally {
            dir.delete()
        }
    }

    @Test
    fun `stat 给出名称与大小`() = runBlocking {
        val temp = File.createTempFile("iread-stat", ".epub")
        try {
            temp.writeBytes(ByteArray(2048))
            val stat = access.stat(temp.toURI().toString())
            assertNotNull(stat)
            stat!!
            assertEquals(temp.name, stat.displayName)
            assertEquals(2048L, stat.sizeBytes)
            assertTrue(stat.lastModified > 0)
        } finally {
            temp.delete()
        }
    }

    @Test
    fun `stat 对不存在的文件返回 null`() = runBlocking {
        val temp = File.createTempFile("iread-gone", ".txt")
        val uri = temp.toURI().toString()
        temp.delete()
        assertNull(access.stat(uri))
    }

    @Test
    fun `限定根目录时不允许越界读取`() = runBlocking {
        val root = File.createTempFile("iread-root", "").let { it.delete(); it.mkdirs(); it }
        val outside = File.createTempFile("iread-outside", ".txt")
        try {
            outside.writeText("越界")
            val jailed = LocalFileSourceAccess(root)

            assertNull(jailed.openStream(outside.toURI().toString()))
            assertEquals(AccessState.PERMISSION_LOST, jailed.checkAccess(outside.toURI().toString()))
        } finally {
            outside.delete()
            root.delete()
        }
    }

    @Test
    fun `非 file 协议不被本地实现接管`() = runBlocking {
        assertEquals(AccessState.PERMISSION_LOST, access.checkAccess("content://provider/book/1"))
        assertNull(access.openStream("content://provider/book/1"))
    }

    @Test
    fun `中文与空格文件名按 URI 解码后可读`() = runBlocking {
        val dir = File.createTempFile("iread-cn", "").let { it.delete(); it.mkdirs(); it }
        val file = File(dir, "《测试 之书》 作者：张三.txt")
        try {
            file.writeText("第一章 起\n正文\n", Charsets.UTF_8)
            val uri = file.toURI().toString()
            assertTrue("URI 应为百分号编码：$uri", uri.contains("%"))
            assertEquals(AccessState.GRANTED, access.checkAccess(uri))
            assertNotNull(access.openStream(uri))
            assertEquals(file.length(), access.stat(uri)?.sizeBytes)
        } finally {
            file.delete()
            dir.delete()
        }
    }
}
