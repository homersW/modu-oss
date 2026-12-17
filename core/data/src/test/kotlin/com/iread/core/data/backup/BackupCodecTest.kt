package com.iread.core.data.backup

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupCodecTest {

    private val sample = BackupSnapshot(
        createdAt = 1_700_000_000_000,
        appVersion = "0.1.9",
        categories = listOf(BackupCategory("图书", 0, true), BackupCategory("网文", 1, false)),
        groups = listOf(BackupGroup("网文", "玄幻", 0)),
        books = listOf(
            book(id = "b1", title = "好莱坞之王", hash = "h1", category = "图书"),
            book(id = "b2", title = "问道红尘", hash = "h2", category = "网文", group = "玄幻"),
        ),
        progress = listOf(BackupProgress("b1", 12, 3456, 3, 42, 1_700_000_100_000)),
        bookmarks = listOf(BackupBookmark("m1", "b1", 12, 3400, "第13章 片场", 1_700_000_200_000)),
        notes = listOf(
            BackupNote("n1", "b1", 12, 3500, "摘录一句", "", "", "我的批注", "RESOLVED", 1_700_000_300_000),
        ),
    )

    @Test
    fun `导出再读回来_数据一字不差`() {
        val text = BackupCodec.encode(sample)
        val result = BackupCodec.decode(text)

        assertTrue("应该是读成功，实际：$result", result is BackupReadResult.Ok)
        val restored = (result as BackupReadResult.Ok).snapshot

        assertEquals(sample.books.map { it.id }, restored.books.map { it.id })
        assertEquals("好莱坞之王", restored.books.first().title)
        assertEquals("玄幻", restored.books[1].groupName)
        assertEquals("网文", restored.books[1].categoryName)
        assertEquals(3456, restored.progress.single().charOffset)
        assertEquals("第13章 片场", restored.bookmarks.single().chapterTitle)
        assertEquals("我的批注", restored.notes.single().content)
        assertEquals("文件头的备份时间要能读出来（预览页要显示它）", sample.createdAt, restored.createdAt)
        assertEquals("0.1.9", restored.appVersion)
    }

    @Test
    fun `文件被格式化过仍然校验通过`() {
        val text = BackupCodec.encode(sample)

        val reformatted = text.replace("\n", "\n  ").replace("  ", " ")

        val result = BackupCodec.decode(reformatted)
        assertTrue("缩进变化不该影响校验，实际：$result", result is BackupReadResult.Ok)
    }

    @Test
    fun `内容被改过_校验失败并明确拒绝`() {
        val text = BackupCodec.encode(sample)

        val tampered = text.replace("好莱坞之王", "好莱坞之土")

        val result = BackupCodec.decode(tampered)
        assertEquals(
            BackupReadResult.Reason.CHECKSUM_MISMATCH,
            (result as BackupReadResult.Failed).reason,
        )
    }

    @Test
    fun `更高版本写的文件要明说读不了_而不是猜着读`() {
        val text = BackupCodec.encode(sample)
            .replace("\"version\": ${BackupFormat.VERSION}", "\"version\": ${BackupFormat.VERSION + 1}")

        val result = BackupCodec.decode(text)
        assertEquals(BackupReadResult.Reason.VERSION_TOO_NEW, (result as BackupReadResult.Failed).reason)
    }

    @Test
    fun `不是备份的 JSON 被识别出来`() {
        val result = BackupCodec.decode("""{"hello":"world"}""")
        assertEquals(BackupReadResult.Reason.NOT_BACKUP, (result as BackupReadResult.Failed).reason)
    }

    @Test
    fun `不是 JSON 被识别出来`() {
        val result = BackupCodec.decode("这不是 json")
        assertEquals(BackupReadResult.Reason.NOT_JSON, (result as BackupReadResult.Failed).reason)
    }

    @Test
    fun `空备份要单独说清楚`() {
        val empty = BackupSnapshot.Empty
        val result = BackupCodec.decode(BackupCodec.encode(empty))
        assertEquals(BackupReadResult.Reason.EMPTY, (result as BackupReadResult.Failed).reason)
    }

    @Test
    fun `旧文件缺字段时用默认值_不炸`() {
        val text = BackupCodec.encode(sample)

        val older = text
            .replace(Regex("\"pinned\": (true|false),\\s*"), "")
            .replace(Regex("\"locateState\": \"[A-Z]+\",\\s*"), "")

        val result = BackupCodec.decode(older)
        assertTrue("缺可选字段不该让整份备份失效，实际：$result", result is BackupReadResult.Ok)
        val restored = (result as BackupReadResult.Ok).snapshot
        assertEquals("默认不当置顶", false, restored.books.first().pinned)
        assertEquals("定位状态默认已定位", "RESOLVED", restored.notes.single().locateState)
    }

    @Test
    fun `书签的摘录与定位状态能往返回去`() {
        val withQuote = sample.copy(
            bookmarks = listOf(
                BackupBookmark(
                    id = "m1",
                    bookId = "b1",
                    chapterIndex = 12,
                    charOffset = 3400,
                    chapterTitle = "第13章 片场",
                    createdAt = 1_700_000_200_000,
                    quote = "他说这话的时候",
                    contextBefore = "前文一段",
                    contextAfter = "后文一段",
                    locateState = "UNRESOLVED",
                ),
            ),
        )

        val restored = (BackupCodec.decode(BackupCodec.encode(withQuote)) as BackupReadResult.Ok).snapshot
        val mark = restored.bookmarks.single()
        assertEquals("摘录丢了，恢复出来的书签就再也找不回原位置", "他说这话的时候", mark.quote)
        assertEquals("前文一段", mark.contextBefore)
        assertEquals("后文一段", mark.contextAfter)
        assertEquals("位置可信度必须一起备份，否则恢复后全变成「已定位」", "UNRESOLVED", mark.locateState)
    }

    @Test
    fun `旧备份里的书签没有摘录时回落到空串`() {

        val text = BackupCodec.encode(sample)
            .replace(Regex("\"(quote|contextBefore|contextAfter)\": \"\",\\s*"), "")

        val result = BackupCodec.decode(text)
        assertTrue("缺字段不该让整份备份失效，实际：$result", result is BackupReadResult.Ok)
        val mark = (result as BackupReadResult.Ok).snapshot.bookmarks.single()
        assertEquals("", mark.quote)
        assertEquals("没有摘录的老书签保持已定位，不判死刑", "RESOLVED", mark.locateState)
        assertEquals("其余字段一个都不能少", "第13章 片场", mark.chapterTitle)
    }

    @Test
    fun `校验和带算法前缀_便于将来换算法`() {
        val checksum = BackupCodec.sha256("abc")
        assertTrue(checksum.startsWith("sha256:"))
        assertEquals("同一个输入必须算出同一个值", checksum, BackupCodec.sha256("abc"))
        assertNotEquals(checksum, BackupCodec.sha256("abd"))
    }

    private fun book(
        id: String,
        title: String,
        hash: String,
        category: String,
        group: String? = null,
    ) = BackupBook(
        id = id,
        title = title,
        author = "某作者",
        format = "TXT",
        categoryName = category,
        groupName = group,
        sourceUri = "content://test/$id",
        sourceState = "OK",
        coverPath = null,
        fileSize = 1024L,
        contentHash = hash,
        encoding = "GB18030",
        pinned = false,
        readState = "UNREAD",
        progressPercent = 42,
        createdAt = 1_600_000_000_000,
        updatedAt = 1_600_000_000_000,
    )
}
