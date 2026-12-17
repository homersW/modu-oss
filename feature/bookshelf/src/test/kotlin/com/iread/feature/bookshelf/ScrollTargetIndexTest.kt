package com.iread.feature.bookshelf

import com.iread.core.model.Book
import com.iread.core.model.BookFormat
import com.iread.core.model.Group
import org.junit.Assert.assertEquals
import org.junit.Test

class ScrollTargetIndexTest {

    private fun book(id: String) = Book(
        id = id,
        title = id,
        author = "作者",
        format = BookFormat.TXT,
        categoryId = "cat_default",
        sourceUri = "content://book/$id",
    )

    @Test
    fun `按 id 找到书籍卡片`() {
        val items = listOf(
            ShelfItem.BookCard(book("a")),
            ShelfItem.BookCard(book("b")),
            ShelfItem.BookCard(book("c")),
        )

        assertEquals(1, scrollTargetIndex(items, "b"))
    }

    @Test
    fun `分组卡占位时下标仍然正确`() {
        val items = listOf(
            ShelfItem.GroupCard(Group(id = "g1", name = "分组", categoryId = "cat_default"), emptyList()),
            ShelfItem.BookCard(book("a")),
            ShelfItem.BookCard(book("b")),
        )

        assertEquals("b 在 items 里是第 3 个（下标 2），不是第 2 个", 2, scrollTargetIndex(items, "b"))
    }

    @Test
    fun `不在当前视图时返回 -1`() {
        val items = listOf(ShelfItem.BookCard(book("a")))

        assertEquals(-1, scrollTargetIndex(items, "missing"))
        assertEquals(-1, scrollTargetIndex(emptyList(), "a"))
    }

    @Test
    fun `分组封面里的书不算书籍卡片`() {
        val items = listOf(
            ShelfItem.GroupCard(
                Group(id = "g1", name = "分组", categoryId = "cat_default"),
                listOf(book("a")),
            ),
        )

        assertEquals(-1, scrollTargetIndex(items, "a"))
    }
}
