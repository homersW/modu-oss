package com.iread.core.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportPlannerTest {

    @Test
    fun `同一本书原样导回来_全部算重复`() {
        val local = snapshot(books = listOf(book("b1", "书一", "h1")))
        val plan = ImportPlanner.plan(local, local)

        assertEquals(1, plan.duplicateBooks.size)
        assertEquals(0, plan.newBooks.size)
        assertEquals(0, plan.conflictBooks.size)
        assertFalse("全都重复时不该让用户点「开始恢复」", plan.hasAnythingToApply)
    }

    @Test
    fun `同一本书内容变了_算冲突而不是覆盖`() {
        val local = snapshot(books = listOf(book("b1", "书一", "h1")))
        val incoming = snapshot(books = listOf(book("b1", "书一（修订）", "h9")))

        val plan = ImportPlanner.plan(local, incoming)

        assertEquals(1, plan.conflictBooks.size)
        assertEquals(0, plan.newBooks.size)
        assertEquals("书名不同", plan.conflictBooks.single().reason)
        assertEquals("冲突默认保留本机", "书一", plan.conflictBooks.single().local.title)
    }

    @Test
    fun `不同 ID 但内容相同_各留一条并提示`() {
        val local = snapshot(books = listOf(book("b1", "书一", "same-hash")))
        val incoming = snapshot(books = listOf(book("b2", "书一", "same-hash")))

        val plan = ImportPlanner.plan(local, incoming)

        assertEquals("按规则不自动合并，照样插入", 1, plan.newBooks.size)
        assertEquals("但要提示用户另有同内容的一本", 1, plan.lookalikeBooks.size)
    }

    @Test
    fun `进度按时间戳取较新的那一份`() {
        val local = snapshot(
            books = listOf(book("b1", "书一", "h1")),
            progress = listOf(progress("b1", chapter = 5, offset = 500, updatedAt = 200)),
        )
        val incoming = snapshot(
            books = listOf(book("b1", "书一", "h1")),
            progress = listOf(progress("b1", chapter = 8, offset = 800, updatedAt = 100)),
        )

        val plan = ImportPlanner.plan(local, incoming)
        assertEquals("备份更旧，不该覆盖本机", 0, plan.progressToApply.size)
        assertEquals(1, plan.progressKeptLocal.size)

        val newer = ImportPlanner.plan(local, snapshot(
            books = listOf(book("b1", "书一", "h1")),
            progress = listOf(progress("b1", chapter = 9, offset = 900, updatedAt = 300)),
        ))
        assertEquals(1, newer.progressToApply.size)
        assertEquals(9, newer.progressToApply.single().chapterIndex)
    }

    @Test
    fun `本机没有的书_进度直接写入`() {
        val local = snapshot()
        val incoming = snapshot(
            books = listOf(book("b1", "书一", "h1")),
            progress = listOf(progress("b1", chapter = 2, offset = 200, updatedAt = 100)),
        )

        val plan = ImportPlanner.plan(local, incoming)
        assertEquals(1, plan.newBooks.size)
        assertEquals(1, plan.progressToApply.size)
    }

    @Test
    fun `书签同 ID 不同位置_两份都留`() {
        val local = snapshot(
            books = listOf(book("b1", "书一", "h1")),
            bookmarks = listOf(bookmark("m1", "b1", chapter = 3, offset = 300)),
        )
        val incoming = snapshot(
            books = listOf(book("b1", "书一", "h1")),
            bookmarks = listOf(bookmark("m1", "b1", chapter = 7, offset = 700)),
        )

        val plan = ImportPlanner.plan(local, incoming)
        val planned = plan.bookmarksToAdd.single()
        assertNotEquals("ID 冲突时必须换新 ID，否则会覆盖掉本机那条", "m1", planned.id)
        assertEquals("但位置要保留备份里的", 700, planned.source.charOffset)
    }

    @Test
    fun `书签完全一样时不重复插入`() {
        val local = snapshot(
            books = listOf(book("b1", "书一", "h1")),
            bookmarks = listOf(bookmark("m1", "b1", chapter = 3, offset = 300)),
        )
        val plan = ImportPlanner.plan(local, local)
        assertTrue("重复恢复不该让书签翻倍", plan.bookmarksToAdd.isEmpty())
    }

    @Test
    fun `笔记同 ID 内容不同_换新 ID 两份都留`() {
        val local = snapshot(
            books = listOf(book("b1", "书一", "h1")),
            notes = listOf(note("n1", "b1", quote = "同一句", content = "我的想法")),
        )
        val incoming = snapshot(
            books = listOf(book("b1", "书一", "h1")),
            notes = listOf(note("n1", "b1", quote = "同一句", content = "别人的想法")),
        )

        val plan = ImportPlanner.plan(local, incoming)
        val planned = plan.notesToAdd.single()
        assertNotEquals("n1", planned.id)
        assertEquals("两份都留，内容不合并也不覆盖", "别人的想法", planned.source.content)
    }

    @Test
    fun `笔记完全一样时跳过`() {
        val local = snapshot(
            books = listOf(book("b1", "书一", "h1")),
            notes = listOf(note("n1", "b1", quote = "同一句", content = "我的想法")),
        )
        assertTrue(ImportPlanner.plan(local, local).notesToAdd.isEmpty())
    }

    @Test
    fun `同名分类不新建`() {
        val local = snapshot(categories = listOf(BackupCategory("图书", 0, true), BackupCategory("网文", 1, false)))
        val incoming = snapshot(
            categories = listOf(BackupCategory("图书", 0, true), BackupCategory("新分类", 2, false)),
            books = listOf(book("b1", "书一", "h1", category = "新分类")),
        )

        val plan = ImportPlanner.plan(local, incoming)
        assertEquals("只该新建「新分类」", listOf("新分类"), plan.categoriesToCreate.map { it.name })
    }

    @Test
    fun `同名分组不新建_按分类加分组名认`() {
        val local = snapshot(groups = listOf(BackupGroup("网文", "玄幻", 0)))
        val incoming = snapshot(
            groups = listOf(BackupGroup("网文", "玄幻", 0), BackupGroup("网文", "都市", 1)),
        )

        val plan = ImportPlanner.plan(local, incoming)
        assertEquals(listOf("都市"), plan.groupsToCreate.map { it.name })
    }

    @Test
    fun `找不到书的进度与笔记被跳过并计数`() {
        val local = snapshot()
        val incoming = snapshot(
            books = emptyList(),
            progress = listOf(progress("ghost", chapter = 1, offset = 10, updatedAt = 1)),
            bookmarks = listOf(bookmark("m9", "ghost", chapter = 1, offset = 10)),
            notes = listOf(note("n9", "ghost", quote = "q", content = "c")),
        )

        val plan = ImportPlanner.plan(local, incoming)
        assertEquals(1, plan.orphanProgress)
        assertEquals(1, plan.orphanBookmarks)
        assertEquals(1, plan.orphanNotes)
        assertFalse("孤儿数据一条都不该写", plan.hasAnythingToApply)
    }

    @Test
    fun `预览标题的数字和明细对得上`() {
        val local = snapshot()
        val incoming = snapshot(
            books = listOf(book("b1", "书一", "h1"), book("b2", "书二", "h2")),
            bookmarks = listOf(bookmark("m1", "b1", chapter = 1, offset = 1)),
            notes = listOf(note("n1", "b1", quote = "q", content = "c")),
        )

        val plan = ImportPlanner.plan(local, incoming)
        val headline = plan.headline()
        assertTrue(headline, headline.contains("新增 2 本"))
        assertTrue(headline, headline.contains("书签 1 条"))
        assertTrue(headline, headline.contains("笔记 1 条"))
    }

    private fun snapshot(
        categories: List<BackupCategory> = listOf(BackupCategory("图书", 0, true)),
        groups: List<BackupGroup> = emptyList(),
        books: List<BackupBook> = emptyList(),
        progress: List<BackupProgress> = emptyList(),
        bookmarks: List<BackupBookmark> = emptyList(),
        notes: List<BackupNote> = emptyList(),
    ) = BackupSnapshot(
        createdAt = 1_700_000_000_000,
        appVersion = "0.1.9",
        categories = categories,
        groups = groups,
        books = books,
        progress = progress,
        bookmarks = bookmarks,
        notes = notes,
    )

    private fun book(
        id: String,
        title: String,
        hash: String,
        category: String = "图书",
        group: String? = null,
    ) = BackupBook(
        id = id,
        title = title,
        author = "",
        format = "TXT",
        categoryName = category,
        groupName = group,
        sourceUri = "content://test/$id",
        sourceState = "OK",
        coverPath = null,
        fileSize = 1024L,
        contentHash = hash,
        encoding = null,
        pinned = false,
        readState = "UNREAD",
        progressPercent = 0,
        createdAt = 1_600_000_000_000,
        updatedAt = 1_600_000_000_000,
    )

    private fun progress(bookId: String, chapter: Int, offset: Int, updatedAt: Long) =
        BackupProgress(bookId, chapter, offset, virtualPage = 1, progressPercent = 10, updatedAt = updatedAt)

    private fun bookmark(id: String, bookId: String, chapter: Int, offset: Int) =
        BackupBookmark(id, bookId, chapter, offset, "第${chapter + 1}章", 1_600_000_000_000)

    private fun note(id: String, bookId: String, quote: String, content: String) =
        BackupNote(id, bookId, 1, 10, quote, "", "", content, "RESOLVED", 1_600_000_000_000)
}
