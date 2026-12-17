package com.iread.app.import

import com.iread.core.storage.InMemoryDirectoryAccess
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderImportScannerTest {

    private val root = "tree://root"

    private fun tree(): InMemoryDirectoryAccess = InMemoryDirectoryAccess().apply {
        registerRoot(root, "根目录")
    }

    @Test
    fun `只收 txt 与 epub，其余忽略`() = runBlocking {
        val dir = tree()
        dir.addFile(root, "三体.txt")
        dir.addFile(root, "凡人修仙传.EPUB")
        dir.addFile(root, "安装包.apk")
        dir.addFile(root, "封面.jpg")
        dir.addFile(root, "备份.zip")
        dir.addFile(root, "没有扩展名")

        val result = FolderImportScanner(dir).scan(root)

        assertEquals(setOf("三体.txt", "凡人修仙传.EPUB"), result.files.map { it.name }.toSet())
        assertFalse(result.truncated)
    }

    @Test
    fun `递归能进子目录，第 8 层以内的书都扫得到、第 9 层进不去`() = runBlocking {
        val dir = tree()

        var parent = root
        var lastFile = ""
        for (level in 1..9) {
            val file = dir.addFile(parent, "l$level.txt")
            if (level <= 8) lastFile = file
            if (level < 9) parent = dir.addDirectory(parent, "d$level")
        }

        val result = FolderImportScanner(dir).scan(root)
        val names = result.files.map { it.name }

        assertEquals((1..8).map { "l$it.txt" }, names)
        assertFalse(names.contains("l9.txt"))

        assertTrue(result.files.any { file -> file.uri == lastFile })
    }

    @Test
    fun `撞到文件数上限就停下来，并标记 truncated`() = runBlocking {
        val dir = tree()
        repeat(10) { dir.addFile(root, "book$it.txt") }

        val result = FolderImportScanner(dir, maxFiles = 3).scan(root)

        assertEquals(3, result.files.size)
        assertTrue(result.truncated)
    }

    @Test
    fun `单独一个目录读不到不影响其余目录`() = runBlocking {
        val dir = tree()
        dir.addFile(root, "好的.txt")
        val locked = dir.addDirectory(root, "进不去")
        dir.addFile(locked, "里面的.txt")
        dir.deny(locked)
        val other = dir.addDirectory(root, "另一个")
        dir.addFile(other, "也能扫到.txt")

        val result = FolderImportScanner(dir).scan(root)

        assertEquals(setOf("好的.txt", "也能扫到.txt"), result.files.map { it.name }.toSet())
        assertEquals(1, result.unreadableDirs)
    }

    @Test
    fun `根目录就打不开时是空结果，不是异常`() = runBlocking {
        val dir = tree()
        dir.deny(root)

        val result = FolderImportScanner(dir).scan(root)

        assertTrue(result.isEmpty)
        assertEquals(1, result.unreadableDirs)
    }

    @Test
    fun `单个目录条目太多时只取前 N 项并计数`() = runBlocking {
        val dir = tree()
        repeat(5) { dir.addFile(root, "book$it.txt") }

        val result = FolderImportScanner(dir, maxEntriesPerDir = 3).scan(root)

        assertEquals(3, result.files.size)
        assertEquals(1, result.oversizedDirs)

        assertFalse(result.truncated)
    }

    @Test
    fun `目录条目正好等于上限时不算太大`() = runBlocking {
        val dir = tree()
        repeat(3) { dir.addFile(root, "book$it.txt") }

        val result = FolderImportScanner(dir, maxEntriesPerDir = 3).scan(root)

        assertEquals(3, result.files.size)

        assertEquals(0, result.oversizedDirs)
    }

    @Test
    fun `扩展名判断不区分大小写，也不认中间带点的怪名字`() {
        assertTrue(FolderImportScanner.isBookFile("A.TXT"))
        assertTrue(FolderImportScanner.isBookFile("b.Epub"))
        assertTrue(FolderImportScanner.isBookFile("第三部.第2卷.txt"))
        assertFalse(FolderImportScanner.isBookFile("书.txt.bak"))
        assertFalse(FolderImportScanner.isBookFile("txt"))
        assertFalse(FolderImportScanner.isBookFile(""))
    }
}
