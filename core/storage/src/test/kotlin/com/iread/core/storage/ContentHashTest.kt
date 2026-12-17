package com.iread.core.storage

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.security.MessageDigest

class ContentHashTest {

    @Test
    fun `空内容的哈希等于标准向量`() = runBlocking {
        val hash = ByteArrayInputStream(ByteArray(0)).use { ContentHash.of(it) }
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", hash)
    }

    @Test
    fun `abc 的哈希等于标准向量`() = runBlocking {
        val hash = ByteArrayInputStream("abc".toByteArray()).use { ContentHash.of(it) }
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", hash)
    }

    @Test
    fun `跨块的大文件与一次性计算一致`() = runBlocking {

        val size = 64 * 1024 * 3 + 12_345
        val data = ByteArray(size) { (it * 31 % 251).toByte() }
        val expected = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") {
            "%02x".format(it)
        }
        val actual = ByteArrayInputStream(data).use { ContentHash.of(it) }
        assertEquals(expected, actual)
    }

    @Test
    fun `内容不同则哈希不同`() = runBlocking {
        val a = ByteArrayInputStream("第一章".toByteArray()).use { ContentHash.of(it) }
        val b = ByteArrayInputStream("第一章 ".toByteArray()).use { ContentHash.of(it) }
        assertNotEquals(a, b)
    }

    @Test
    fun `文件入口与流入口结果一致`() = runBlocking {
        val temp = File.createTempFile("iread-hash", ".txt")
        try {
            temp.writeText("纯离线阅读器", Charsets.UTF_8)
            val viaFile = ContentHash.ofFile(temp)
            val viaStream = temp.inputStream().use { ContentHash.of(it) }
            assertEquals(viaStream, viaFile)
        } finally {
            temp.delete()
        }
    }

    @Test
    fun `哈希过程可被取消`() = runBlocking {

        val endless = object : java.io.InputStream() {
            override fun read(): Int = 0
            override fun read(b: ByteArray, off: Int, len: Int): Int {
                java.util.Arrays.fill(b, off, off + len, 32)
                return len
            }
        }
        var cancelled = false
        val job = launch(Dispatchers.Default) {
            try {
                ContentHash.of(endless)
            } catch (_: CancellationException) {
                cancelled = true
            }
        }
        yield()
        job.cancel()
        job.join()
        assertTrue("取消后必须抛出 CancellationException 而不是继续算完", cancelled)
    }
}
