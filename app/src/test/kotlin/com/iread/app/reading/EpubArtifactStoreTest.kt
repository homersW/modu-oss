package com.iread.app.reading

import com.iread.app.reading.artifactsUpToDate

import com.iread.core.storage.AccessState
import com.iread.core.storage.SourceAccess
import com.iread.core.storage.SourceStat
import com.iread.parser.epub.EpubImageAnchor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.InputStream

class EpubArtifactStoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun store(root: File) = EpubArtifactStore(root = root, access = NoSourceAccess, io = Dispatchers.Unconfined)

    private fun write(root: File, name: String, content: String = "正文"): File {
        root.mkdirs()
        return File(root, name).apply { writeText(content) }
    }

    @Test
    fun `没有对应书籍的产物被删掉`() = runBlocking {
        val root = tmp.newFolder("epub")
        val alive = write(root, "alive.txt", "还在读的书")
        val orphan = write(root, "gone.txt", "已经删掉的书")
        val orphanSize = orphan.length()

        val freed = store(root).purgeOrphans(setOf("alive"))

        assertTrue("活着的书必须留着", alive.isFile)
        assertFalse("删掉的书不该留下产物", orphan.exists())
        assertEquals(orphanSize, freed)
    }

    @Test
    fun `残留的临时文件无条件删掉`() = runBlocking {
        val root = tmp.newFolder("epub")
        val leftover = write(root, "alive.tmp", "写了一半")
        val good = write(root, "alive.txt", "完整产物")

        store(root).purgeOrphans(setOf("alive"))

        assertFalse("半截的临时文件必须删", leftover.exists())
        assertTrue(good.isFile)
    }

    @Test
    fun `名字不认识的陌生文件也删掉`() = runBlocking {
        val root = tmp.newFolder("epub")
        val stray = write(root, "backup.bak", "旧版本留下的")
        val noExt = write(root, "1234567890", "没有扩展名")

        store(root).purgeOrphans(setOf("1234567890"))

        assertFalse("这个目录是本应用独占的，陌生文件不会被读", stray.exists())
        assertFalse("没有 .txt 后缀的文件同样读不到", noExt.exists())
    }

    @Test
    fun `书籍全都还在时一个字节都不释放`() = runBlocking {
        val root = tmp.newFolder("epub")
        write(root, "a.txt")
        write(root, "b.txt")

        assertEquals(0L, store(root).purgeOrphans(setOf("a", "b")))
        assertEquals(2, root.listFiles()!!.size)
    }

    @Test
    fun `产物目录不存在时不抛异常`() = runBlocking {
        val missing = File(tmp.root, "never-created")
        assertEquals(0L, store(missing).purgeOrphans(emptySet()))
        assertFalse(missing.exists())
    }

    @Test
    fun `书架清空后所有产物都是孤儿`() = runBlocking {
        val root = tmp.newFolder("epub")
        write(root, "x.txt")
        write(root, "y.txt")

        store(root).purgeOrphans(emptySet())

        assertEquals(0, root.listFiles()!!.size)
    }

    @Test
    fun `逐本作废只删那本书的产物`() = runBlocking {
        val root = tmp.newFolder("epub")
        val mine = write(root, "book-1.txt")
        val other = write(root, "book-2.txt")
        val artifacts = store(root)

        artifacts.invalidate("book-1")

        assertFalse(mine.exists())
        assertTrue("别的书不能被连累", other.isFile)
    }

    @Test
    fun `逐本作废同时删掉目录产物`() = runBlocking {
        val root = tmp.newFolder("epub")
        val text = write(root, "book-1.txt")
        val toc = write(root, "book-1.toc", "0\t0\t第一章\n")

        store(root).invalidate("book-1")

        assertFalse(text.exists())
        assertFalse(toc.exists())
    }

    @Test
    fun `孤儿清扫保留现存书籍的目录产物`() = runBlocking {
        val root = tmp.newFolder("epub")
        val aliveToc = write(root, "alive.toc", "0\t0\t第一章\n")
        val orphanToc = write(root, "gone.toc", "0\t0\t第一章\n")

        store(root).purgeOrphans(setOf("alive"))

        assertTrue(aliveToc.isFile)
        assertFalse(orphanToc.exists())
    }

    @Test
    fun `作废不存在的产物不会抛`() {
        val root = tmp.newFolder("epub")
        store(root).invalidate("never-imported")
    }

    @Test
    fun `占用统计包含临时文件`() = runBlocking {
        val root = tmp.newFolder("epub")
        write(root, "a.txt", "12345")
        write(root, "a.tmp", "123")

        assertEquals(8L, store(root).usedBytes())
    }

    @Test
    fun `目录不存在时占用为零`() = runBlocking {
        assertEquals(0L, store(File(tmp.root, "nope")).usedBytes())
    }

    @Test
    fun `孤儿清扫删掉已删书的插图目录`() = runBlocking {
        val root = tmp.newFolder("epub")
        val alive = File(root, "images/alive").apply { mkdirs() }
        File(alive, "0001.png").writeBytes(ByteArray(10))
        val gone = File(root, "images/gone").apply { mkdirs() }
        File(gone, "0001.png").writeBytes(ByteArray(20))

        val freed = store(root).purgeOrphans(setOf("alive"))

        assertTrue("活着的书的插图必须留着", alive.isDirectory)
        assertFalse("删掉的书不该留下插图", gone.exists())
        assertEquals(20L, freed)
    }

    @Test
    fun `逐本作废同时删掉插图与索引`() {
        val root = tmp.newFolder("epub")
        val index = write(root, "book-1.img", "8\t0001.png\t100\t200\n")
        val images = File(root, "images/book-1").apply { mkdirs() }
        File(images, "0001.png").writeBytes(ByteArray(4))

        store(root).invalidate("book-1")

        assertFalse(index.exists())
        assertFalse(images.exists())
    }

    @Test
    fun `占用统计包含插图字节`() = runBlocking {
        val root = tmp.newFolder("epub")
        write(root, "a.txt", "12345")
        val images = File(root, "images/a").apply { mkdirs() }
        File(images, "0001.png").writeBytes(ByteArray(7))

        assertEquals(12L, store(root).usedBytes())
    }

    @Test
    fun `插图索引能原样读回`() {
        val store = store(tmp.newFolder("epub"))
        val items = listOf(
            EpubImageAnchor(charOffset = 8, resourcePath = "", key = "0001.png", width = 600, height = 800),
            EpubImageAnchor(charOffset = 42, resourcePath = "", key = "0002.jpg", width = 1200, height = 400),
        )

        val decoded = store.decodeImages(store.encodeImages(items))

        assertEquals(items, decoded)
    }

    @Test
    fun `索引里带路径穿越的 key 被丢弃`() {
        val store = store(tmp.newFolder("epub"))
        val decoded = store.decodeImages(
            "8\t../../databases/app.db\t100\t200\n" +
                "9\tok.png\t100\t200\n" +
                "10\t0003.png\t0\t200\n" +
                "坏行\n",
        )

        assertEquals(listOf("ok.png"), decoded.map { it.key })
    }

    @Test
    fun `插图索引不存在时返回空表`() = runBlocking {
        assertTrue(store(tmp.newFolder("epub")).imagesFor("never-imported").isEmpty())
    }

    @Test
    fun `取不存在或越界的插图字节返回 null`() = runBlocking {
        val root = tmp.newFolder("epub")
        val store = store(root)
        File(root, "images/book-1").mkdirs()

        assertEquals(null, store.imageBytes("book-1", "missing.png"))
        assertEquals(null, store.imageBytes("book-1", "../book-1/x.png"))
        assertEquals(null, store.imageBytes("book-1", ""))
    }

    private object NoSourceAccess : SourceAccess {
        override suspend fun checkAccess(uri: String): AccessState = AccessState.MISSING
        override suspend fun openStream(uri: String): InputStream? = error("清理用例不该读源文件")
        override suspend fun stat(uri: String): SourceStat? = null
    }

    @Test
    fun `产物版本一致且文件齐备时复用缓存`() {
        assertTrue(artifactsUpToDate("2", expected = 2, hasText = true, hasToc = true))
    }

    @Test
    fun `版本落后时必须重抽`() {
        assertFalse(artifactsUpToDate("1", expected = 2, hasText = true, hasToc = true))
        assertFalse(artifactsUpToDate(null, expected = 2, hasText = true, hasToc = true))
    }

    @Test
    fun `版本一致但文件缺失时也要重抽`() {
        assertFalse(artifactsUpToDate("2", expected = 2, hasText = false, hasToc = true))
        assertFalse(artifactsUpToDate("2", expected = 2, hasText = true, hasToc = false))
    }
}
