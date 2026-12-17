package com.iread.feature.bookshelf

import com.iread.core.model.Book
import com.iread.core.model.BookFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class ShelfPhaseTest {

    private fun book(id: String) = Book(
        id = id,
        title = id,
        author = "作者",
        format = BookFormat.TXT,
        categoryId = "cat_default",
        sourceUri = "content://book/$id",
    )

    @Test
    fun `分类已到但书还没到，必须显示加载中而不是空书架`() {

        assertEquals(
            ShelfPhase.LOADING,
            shelfPhaseOf(content = ShelfContent.Empty, searchVisible = false, booksLoaded = false),
        )
    }

    @Test
    fun `书查回来了且确实没有书，才是空书架`() {
        assertEquals(
            ShelfPhase.EMPTY,
            shelfPhaseOf(content = ShelfContent.Empty, searchVisible = false, booksLoaded = true),
        )
    }

    @Test
    fun `有内容时进入正常渲染`() {
        val content = ShelfComposer.compose(books = listOf(book("b1")))
        assertEquals(
            ShelfPhase.CONTENT,
            shelfPhaseOf(content = content, searchVisible = false, booksLoaded = true),
        )
    }

    @Test
    fun `搜索无结果优先于加载中`() {

        val noMatch = ShelfComposer.compose(books = emptyList(), query = "剑来")
        assertEquals(
            ShelfPhase.NO_MATCH,
            shelfPhaseOf(content = noMatch, searchVisible = true, booksLoaded = true),
        )

        assertEquals(
            ShelfPhase.NO_MATCH,
            shelfPhaseOf(content = noMatch, searchVisible = true, booksLoaded = false),
        )
    }

    @Test
    fun `搜索框打开但还没输入时不会卡在加载中`() {

        assertEquals(
            ShelfPhase.CONTENT,
            shelfPhaseOf(content = ShelfContent.Empty, searchVisible = true, booksLoaded = false),
        )
    }
}
