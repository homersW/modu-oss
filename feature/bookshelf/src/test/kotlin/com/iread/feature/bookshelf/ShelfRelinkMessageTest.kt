package com.iread.feature.bookshelf

import com.iread.core.data.usecase.RelinkOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfRelinkMessageTest {

    @Test
    fun `成功时说清章节数`() {
        assertEquals(
            "已重新关联，共 12 章",
            relinkMessage(RelinkOutcome.Relinked(bookId = "b1", chapterCount = 12)),
        )
    }

    @Test
    fun `格式变化要单独提示`() {
        val message = relinkMessage(RelinkOutcome.Relinked("b1", chapterCount = 3, formatChanged = true))
        assertTrue(message.startsWith("已重新关联，共 3 章"))
        assertTrue(message.contains("格式已变化"))
    }

    @Test
    fun `格式没变化时不画蛇添足`() {
        val message = relinkMessage(RelinkOutcome.Relinked("b1", chapterCount = 3))
        assertFalse(message.contains("格式"))
    }

    @Test
    fun `选到另一本书时说清是哪一本`() {
        val message = relinkMessage(RelinkOutcome.Failed(RelinkOutcome.Failure.AlreadyInShelf("三体")))
        assertTrue(message.contains("三体"))
        assertTrue(message.contains("已经是"))
    }

    @Test
    fun `选到同一份内容的副本时不说成重复导入`() {
        val message = relinkMessage(RelinkOutcome.Failed(RelinkOutcome.Failure.SameContent("三体")))
        assertTrue(message.contains("三体"))
        assertTrue(message.contains("同一份内容"))
    }

    @Test
    fun `解析失败必须声明没做任何改动`() {

        assertTrue(relinkMessage(RelinkOutcome.Failed(RelinkOutcome.Failure.PARSE_ERROR)).contains("未做任何改动"))
        assertTrue(relinkMessage(RelinkOutcome.Failed(RelinkOutcome.Failure.EMPTY_CONTENT)).contains("未做任何改动"))
    }

    @Test
    fun `DRM 与文件损坏分开说`() {
        val drm = relinkMessage(RelinkOutcome.Failed(RelinkOutcome.Failure.DRM_PROTECTED))
        assertTrue(drm.contains("DRM"))

        assertFalse(drm.contains("损坏"))
    }

    @Test
    fun `记录已不存在时给一句能据以行动的话`() {
        val message = relinkMessage(RelinkOutcome.Failed(RelinkOutcome.Failure.BOOK_GONE))
        assertTrue(message.contains("刷新"))
    }

    @Test
    fun `源文件打不开时提示是被移走而不是文件坏了`() {
        val message = relinkMessage(RelinkOutcome.Failed(RelinkOutcome.Failure.SOURCE_UNAVAILABLE))
        assertTrue(message.contains("移动") || message.contains("失效"))
    }
}
