package com.iread.feature.bookshelf

import com.iread.core.model.Book
import com.iread.core.model.BookFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfSortTest {

    @Test
    fun `没有记忆值时默认最近阅读`() {
        assertEquals(ShelfSort.LAST_READ, ShelfSort.fromPref(null))
        assertEquals(ShelfSort.LAST_READ, ShelfSort.DEFAULT)
    }

    @Test
    fun `记下的档位仍然生效`() {
        ShelfSort.entries.forEach { sort ->
            assertEquals("用户选过「${sort.label}」就该按它排", sort, ShelfSort.fromPref(sort.name))
        }
    }

    @Test
    fun `认不出来的值回落到默认而不是崩掉`() {

        assertEquals(ShelfSort.DEFAULT, ShelfSort.fromPref(""))
        assertEquals(ShelfSort.DEFAULT, ShelfSort.fromPref("CREATED_BY_ALIENS"))
    }

    @Test
    fun `三档都有中文标签`() {
        assertEquals(3, ShelfSort.entries.size)
        ShelfSort.entries.forEach { assertTrue(it.label.isNotBlank()) }
    }

    @Test
    fun `compose 不传排序时也按最近阅读排`() {

        val books = listOf(
            book(id = "a", title = "甲", createdAt = 100, updatedAt = 900),
            book(id = "b", title = "乙", createdAt = 800, updatedAt = 800),
            book(id = "c", title = "丙", createdAt = 200, updatedAt = 500),
        )

        val titles = ShelfComposer.compose(books = books).items
            .filterIsInstance<ShelfItem.BookCard>()
            .map { it.book.title }

        assertEquals(
            "最近读过的在最前，而不是最近导入的",
            listOf("甲", "乙", "丙"),
            titles,
        )
    }

    private fun book(id: String, title: String, createdAt: Long, updatedAt: Long) = Book(
        id = id,
        title = title,
        author = "",
        format = BookFormat.TXT,
        categoryId = "cat_default",
        sourceUri = "content://test/$id",
        createdAt = createdAt,
        updatedAt = updatedAt,
    )
}
