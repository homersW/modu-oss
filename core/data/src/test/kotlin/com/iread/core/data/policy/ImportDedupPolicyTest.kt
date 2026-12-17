package com.iread.core.data.policy

import com.iread.core.model.Book
import com.iread.core.model.BookFormat
import com.iread.core.model.SourceState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportDedupPolicyTest {

    private fun book(
        id: String,
        uri: String,
        size: Long,
        state: SourceState = SourceState.OK,
    ) = Book(
        id = id,
        title = "书",
        author = "作者",
        format = BookFormat.TXT,
        categoryId = ShelfPolicy.DEFAULT_CATEGORY_ID,
        sourceUri = uri,
        sourceState = state,
        fileSize = size,
        contentHash = "hash-$id",
    )

    @Test
    fun `相同 URI 命中时直接打开现有书`() {
        val existing = book("b1", "content://a/1", 100)
        val decision = ImportDedupPolicy.decide(
            sameUriBook = existing,
            hashMatchBook = null,
            incomingSize = 100,
            hashComputed = true,
        )
        assertTrue(decision is ImportDecision.OpenExisting)
        decision as ImportDecision.OpenExisting
        assertEquals("b1", decision.bookId)
        assertEquals(ImportDecision.OpenExisting.Reason.SAME_URI, decision.reason)
    }

    @Test
    fun `URI 相同但授权失效时仍然打开现有记录`() {
        val existing = book("b1", "content://a/1", 100, SourceState.PERMISSION_LOST)
        val decision = ImportDedupPolicy.decide(
            sameUriBook = existing,
            hashMatchBook = null,
            incomingSize = 100,
            hashComputed = true,
        ) as ImportDecision.OpenExisting

        assertEquals(ImportDecision.OpenExisting.Reason.SAME_URI_PERMISSION_LOST, decision.reason)
        assertEquals("b1", decision.bookId)
    }

    @Test
    fun `大小与完整哈希都相同才跳过`() {
        val same = book("b2", "content://a/2", 900)
        val decision = ImportDedupPolicy.decide(
            sameUriBook = null,
            hashMatchBook = same,
            incomingSize = 900,
            hashComputed = true,
        ) as ImportDecision.SkipDuplicate
        assertEquals("b2", decision.bookId)
    }

    @Test
    fun `哈希相同但大小不同视为不同内容`() {
        val existing = book("b2", "content://a/2", 900)
        val decision = ImportDedupPolicy.decide(
            sameUriBook = null,
            hashMatchBook = existing,
            incomingSize = 901,
            hashComputed = true,
        )
        assertEquals(ImportDecision.ImportNew, decision)
    }

    @Test
    fun `哈希未算出时不允许按内容判重`() {
        val existing = book("b3", "content://a/3", 900)
        val decision = ImportDedupPolicy.decide(
            sameUriBook = null,
            hashMatchBook = existing,
            incomingSize = 900,
            hashComputed = false,
        )
        assertEquals(ImportDecision.ImportNew, decision)
    }

    @Test
    fun `同名不同内容允许独立导入 - 文件名不参与判重`() {

        val decision = ImportDedupPolicy.decide(
            sameUriBook = null,
            hashMatchBook = null,
            incomingSize = 1024,
            hashComputed = true,
        )
        assertEquals(ImportDecision.ImportNew, decision)
    }

    @Test
    fun `URI 命中优先于内容哈希命中`() {
        val byUri = book("uri-hit", "content://a/1", 100)
        val byHash = book("hash-hit", "content://a/9", 100)
        val decision = ImportDedupPolicy.decide(
            sameUriBook = byUri,
            hashMatchBook = byHash,
            incomingSize = 100,
            hashComputed = true,
        ) as ImportDecision.OpenExisting
        assertEquals("uri-hit", decision.bookId)
    }
}
