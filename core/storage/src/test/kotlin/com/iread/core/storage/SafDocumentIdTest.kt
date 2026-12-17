package com.iread.core.storage

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SafDocumentIdTest {

    @Test
    fun `纯 tree URI 取的是树根 id`() {

        val segments = listOf("tree", "primary:Novel")
        assertEquals("primary:Novel", documentIdIn(segments))
    }

    @Test
    fun `纯 tree URI 的树根就在主存储根`() {
        val segments = listOf("tree", "primary:")
        assertEquals("primary:", documentIdIn(segments))
    }

    @Test
    fun `document-in-tree 取的是文档 id 而不是树根 id`() {

        val segments = listOf("tree", "primary:Novel", "document", "primary:Novel/斗破苍穹.txt")
        assertEquals("primary:Novel/斗破苍穹.txt", documentIdIn(segments))
    }

    @Test
    fun `纯 document URI 取 document 段后的 id`() {

        val segments = listOf("document", "msf:1000000123")
        assertEquals("msf:1000000123", documentIdIn(segments))
    }

    @Test
    fun `目录名字刚好叫 document 也不会认错`() {

        val segments = listOf("tree", "primary:Novel", "document", "primary:Novel/document")
        assertEquals("primary:Novel/document", documentIdIn(segments))
    }

    @Test
    fun `不是 SAF 的 URI 返回 null`() {

        assertNull(documentIdIn(listOf("external", "file", "123")))
        assertNull(documentIdIn(emptyList()))

        assertNull(documentIdIn(listOf("tree")))
        assertNull(documentIdIn(listOf("document")))
    }

    @Test
    fun `内存假货拒绝把没有 tree 段的地址当目录列`() = runBlocking {
        val access = InMemoryDirectoryAccess()

        access.registerRoot("content://auth/document/root", "小说库")
        assertFalse(access.canList("content://auth/document/root"))
        val thrown = runCatching { access.list("content://auth/document/root") }.exceptionOrNull()
        assertTrue("应当按「打不开」拒绝，实际 $thrown", thrown is DirectoryAccessException)

        val good = "content://auth/tree/root/document/root"
        access.registerRoot(good, "小说库")
        assertTrue(access.canList(good))
        assertEquals(0, access.list(good).size)

        access.registerRoot("content://auth/tree/other", "另一棵")
        assertTrue(access.canList("content://auth/tree/other"))
    }
}
