package com.iread.app.reading

import com.iread.core.data.usecase.ParsedCover
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class FileCoverStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun store(root: File) = FileCoverStore(root = root, io = Dispatchers.Unconfined)

    private fun cover(mimeType: String, content: String = "图") = ParsedCover(mimeType, content.toByteArray())

    @Test
    fun `保存后返回绝对路径且文件内容是原字节`() = runBlocking {
        val root = File(tmp.root, "covers")
        val path = store(root).save("book-1", cover("image/jpeg", "封面字节"))

        assertEquals(File(root, "book-1.jpg").absolutePath, path)
        assertEquals("封面字节", File(path!!).readText())
    }

    @Test
    fun `目录不存在时自动创建`() = runBlocking {
        val root = File(tmp.root, "nested/covers")
        store(root).save("book-1", cover("image/png"))

        assertTrue("首次导入时目录还不存在", File(root, "book-1.png").isFile)
    }

    @Test
    fun `同一本书同一格式覆盖写只留一个文件`() = runBlocking {
        val root = tmp.newFolder("covers")
        val store = store(root)

        store.save("book-1", cover("image/jpeg", "第一版"))
        store.save("book-1", cover("image/jpeg", "第二版"))

        assertEquals(1, root.listFiles()!!.size)
        assertEquals("第二版", File(root, "book-1.jpg").readText())
    }

    @Test
    fun `换格式时旧后缀被删掉且内容更新`() = runBlocking {
        val root = tmp.newFolder("covers")
        val store = store(root)

        store.save("book-1", cover("image/jpeg", "旧封面"))
        store.save("book-1", cover("image/png", "新封面"))

        assertEquals("目录里不该同时留两张", 1, root.listFiles()!!.size)
        assertFalse(File(root, "book-1.jpg").exists())
        assertEquals("新封面", File(root, "book-1.png").readText())
    }

    @Test
    fun `认不出的媒体类型不落盘并返回空`() = runBlocking {
        val root = File(tmp.root, "covers")
        assertNull(store(root).save("book-1", cover("image/svg+xml")))
        assertNull(store(root).save("book-1", cover("application/octet-stream")))
        assertFalse("不该创建任何文件", File(root, "book-1.tmp").exists())
    }

    @Test
    fun `空的封面字节不落盘`() = runBlocking {
        val root = File(tmp.root, "covers")
        assertNull(store(root).save("book-1", ParsedCover("image/jpeg", ByteArray(0))))
    }

    @Test
    fun `写完不留临时文件`() = runBlocking {
        val root = tmp.newFolder("covers")
        store(root).save("book-1", cover("image/jpeg"))

        assertTrue(root.listFiles()!!.none { it.name.endsWith(".tmp") })
    }

    @Test
    fun `落盘失败时返回空而不是抛异常`() = runBlocking {
        val blocked = File(tmp.root, "not-a-dir").apply { writeText("占位") }
        assertNull(store(blocked).save("book-1", cover("image/jpeg")))
    }

    @Test
    fun `逐本作废只删那本书的封面`() = runBlocking {
        val root = tmp.newFolder("covers")
        val store = store(root)
        store.save("book-1", cover("image/jpeg"))
        store.save("book-2", cover("image/jpeg"))

        store.invalidate("book-1")

        assertFalse(File(root, "book-1.jpg").exists())
        assertTrue("别的书不能被连累", File(root, "book-2.jpg").isFile)
    }

    @Test
    fun `作废不按前缀误伤`() = runBlocking {
        val root = tmp.newFolder("covers")
        val store = store(root)
        store.save("alive", cover("image/jpeg"))
        store.save("alive2", cover("image/jpeg"))

        store.invalidate("alive")

        assertFalse(File(root, "alive.jpg").exists())
        assertTrue(File(root, "alive2.jpg").isFile)
    }

    @Test
    fun `作废不存在的封面不会抛`() {
        val root = tmp.newFolder("covers")
        store(root).invalidate("never-imported")
    }

    @Test
    fun `没有对应书籍的封面被删掉并返回释放字节数`() = runBlocking {
        val root = tmp.newFolder("covers")
        val store = store(root)
        store.save("alive", cover("image/jpeg", "还在的书"))
        store.save("gone", cover("image/jpeg", "已经删掉的书"))
        val orphanSize = File(root, "gone.jpg").length()

        val freed = store.purgeOrphans(setOf("alive"))

        assertTrue(File(root, "alive.jpg").isFile)
        assertFalse(File(root, "gone.jpg").exists())
        assertEquals(orphanSize, freed)
    }

    @Test
    fun `残留的临时文件无条件删掉`() = runBlocking {
        val root = tmp.newFolder("covers")
        val store = store(root)
        store.save("alive", cover("image/jpeg"))
        File(root, "alive.tmp").writeText("写了一半")

        store.purgeOrphans(setOf("alive"))

        assertFalse(File(root, "alive.tmp").exists())
        assertTrue(File(root, "alive.jpg").isFile)
    }

    @Test
    fun `书籍全都还在时一个字节都不释放`() = runBlocking {
        val root = tmp.newFolder("covers")
        val store = store(root)
        store.save("a", cover("image/jpeg"))
        store.save("b", cover("image/png"))

        assertEquals(0L, store.purgeOrphans(setOf("a", "b")))
        assertEquals(2, root.listFiles()!!.size)
    }

    @Test
    fun `目录不存在时清扫直接返回零`() = runBlocking {
        val missing = File(tmp.root, "never-created")
        assertEquals(0L, store(missing).purgeOrphans(emptySet()))
        assertFalse(missing.exists())
    }

    @Test
    fun `书架清空后所有封面都是孤儿`() = runBlocking {
        val root = tmp.newFolder("covers")
        val store = store(root)
        store.save("x", cover("image/jpeg"))
        store.save("y", cover("image/jpeg"))

        store.purgeOrphans(emptySet())

        assertEquals(0, root.listFiles()!!.size)
    }

    @Test
    fun `rootDir 暴露注入的目录`() {
        val root = File(tmp.root, "covers")
        assertEquals(root, store(root).rootDir())
    }
}
