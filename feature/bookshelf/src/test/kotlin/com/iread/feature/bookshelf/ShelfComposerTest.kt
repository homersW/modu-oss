package com.iread.feature.bookshelf

import com.iread.core.model.Book
import com.iread.core.model.BookFormat
import com.iread.core.model.Group
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfComposerTest {

    private fun book(
        id: String,
        title: String = id,
        author: String = "作者",
        groupId: String? = null,
        pinned: Boolean = false,
        updatedAt: Long = 0L,
        percent: Int = 0,
    ) = Book(
        id = id,
        title = title,
        author = author,
        format = BookFormat.TXT,
        categoryId = "cat_default",
        groupId = groupId,
        sourceUri = "content://book/$id",
        pinned = pinned,
        updatedAt = updatedAt,
        progressPercent = percent,
    )

    private fun group(id: String, name: String = id, sortOrder: Int = 0, members: Int = 0) =
        Group(id = id, categoryId = "cat_default", name = name, sortOrder = sortOrder, memberCount = members)

    @Test
    fun `分组与书籍平级混排，最近读过的书可以排在分组之前`() {

        val readRecently = book("b2", updatedAt = 500)
        val inGroup = book("b1", groupId = "g1", updatedAt = 100)
        val content = ShelfComposer.compose(
            groups = listOf(group("g1", members = 1)),
            books = listOf(readRecently, inGroup),
        )

        assertEquals(2, content.items.size)

        assertEquals("b2", (content.items[0] as ShelfItem.BookCard).book.id)
        assertTrue(content.items[1] is ShelfItem.GroupCard)
    }

    @Test
    fun `分组内最近阅读时间早于散书时分组排在后面`() {
        val content = ShelfComposer.compose(
            groups = listOf(group("old", members = 1)),
            books = listOf(book("inOld", groupId = "old", updatedAt = 10), book("loose", updatedAt = 99)),
        )

        assertEquals("loose", (content.items.first() as ShelfItem.BookCard).book.id)
    }

    @Test
    fun `组内的书不会在普通书籍列表里重复出现`() {
        val content = ShelfComposer.compose(
            groups = listOf(group("g1", members = 2)),
            books = listOf(book("b1", groupId = "g1"), book("b2", groupId = "g1"), book("b3")),
        )

        val bookCards = content.items.filterIsInstance<ShelfItem.BookCard>().map { it.book.id }
        assertEquals(listOf("b3"), bookCards)
        val covers = content.items.filterIsInstance<ShelfItem.GroupCard>().single().covers.map { it.id }
        assertEquals(listOf("b1", "b2"), covers)
    }

    @Test
    fun `分组关系失效的书当普通书显示，不能让它从书架消失`() {

        val ghost = book("ghost", groupId = "已删除的分组")
        val content = ShelfComposer.compose(
            groups = listOf(group("g1", members = 0)),
            books = listOf(ghost, book("loose")),
        )

        val bookIds = content.items.filterIsInstance<ShelfItem.BookCard>().map { it.book.id }
        assertTrue("分组失效的书必须仍然显示", bookIds.contains("ghost"))
        assertTrue(bookIds.contains("loose"))
    }

    @Test
    fun `分组正常时书只在分组卡里，不重复出现在普通列表`() {
        val inside = book("inside", groupId = "g1")
        val content = ShelfComposer.compose(
            groups = listOf(group("g1", members = 1)),
            books = listOf(inside),
        )

        assertEquals(1, content.items.size)
        assertTrue(content.items.first() is ShelfItem.GroupCard)
    }

    @Test
    fun `空分组也要出现且成员数为零`() {
        val content = ShelfComposer.compose(
            groups = listOf(group("g1", name = "未分类", members = 0)),
            books = emptyList(),
        )

        val card = content.items.single() as ShelfItem.GroupCard
        assertEquals(0, card.group.memberCount)
        assertTrue(card.covers.isEmpty())
        assertFalse(content.isEmpty)
    }

    @Test
    fun `分组卡最多取四本封面且置顶优先`() {
        val books = (1..6).map { book("b$it", groupId = "g1", updatedAt = it.toLong()) } +
            book("pinned", groupId = "g1", pinned = true, updatedAt = 0)
        val content = ShelfComposer.compose(
            groups = listOf(group("g1", members = 7)),
            books = books,
        )

        val covers = content.items.filterIsInstance<ShelfItem.GroupCard>().single().covers
        assertEquals(ShelfComposer.MAX_GROUP_COVERS, covers.size)
        assertEquals("pinned", covers.first().id)
    }

    @Test
    fun `置顶书排在最前面且按更新时间倒序`() {
        val content = ShelfComposer.compose(
            books = listOf(
                book("old", updatedAt = 10),
                book("new", updatedAt = 20),
                book("pin", pinned = true, updatedAt = 1),
            ),
        )

        val order = content.items.filterIsInstance<ShelfItem.BookCard>().map { it.book.id }
        assertEquals(listOf("pin", "new", "old"), order)
    }

    @Test
    fun `更新时间相同时按书名升序 — 顺序不能随刷新抖动`() {

        val content = ShelfComposer.compose(
            books = listOf(
                book("c", title = "C 书"),
                book("a", title = "A 书"),
                book("b", title = "B 书"),
                book("d", title = "Z 书", pinned = true),
            ),
        )

        val order = content.items.filterIsInstance<ShelfItem.BookCard>().map { it.book.id }

        assertEquals(listOf("d", "a", "b", "c"), order)
    }

    @Test
    fun `搜索匹配书名与作者并忽略大小写`() {
        val books = listOf(
            book("b1", title = "黎明之剑"),
            book("b2", title = "Hollywood", author = "远瞳"),
            book("b3", title = "问道红尘", author = "晨星LL"),
        )

        assertEquals(listOf("b1"), idsOf(ShelfComposer.compose(books = books, query = "黎明")))
        assertEquals(listOf("b2"), idsOf(ShelfComposer.compose(books = books, query = "holly")))
        assertEquals(listOf("b3"), idsOf(ShelfComposer.compose(books = books, query = "晨星")))
    }

    @Test
    fun `搜索态不出现分组卡_组内的书也能被搜到`() {
        val content = ShelfComposer.compose(
            groups = listOf(group("g1", members = 1)),
            books = listOf(book("b1", title = "家丁后续", groupId = "g1"), book("b2", title = "狂神")),
            query = "家丁",
        )

        assertTrue(content.items.none { it is ShelfItem.GroupCard })
        assertEquals(listOf("b1"), idsOf(content))
        assertEquals(1, content.matchCount)
    }

    @Test
    fun `无匹配时标记为无结果`() {
        val content = ShelfComposer.compose(
            books = listOf(book("b1", title = "黎明之剑")),
            query = "不存在的书名",
        )

        assertTrue(content.hasNoMatch)
        assertTrue(content.items.isEmpty())
        assertEquals(0, content.matchCount)
    }

    @Test
    fun `空白搜索词等同于不搜索`() {
        val content = ShelfComposer.compose(
            groups = listOf(group("g1")),
            books = listOf(book("b1")),
            query = "   ",
        )

        assertFalse(content.hasNoMatch)
        assertEquals(2, content.items.size)
    }

    @Test
    fun `进入分组后只显示该组的书且不再出现分组卡`() {
        val content = ShelfComposer.compose(
            groups = listOf(group("g1", members = 1), group("g2", members = 1)),
            books = listOf(book("b1", groupId = "g1"), book("b2", groupId = "g2"), book("b3")),
            groupFilter = "g1",
        )

        assertEquals(listOf("b1"), idsOf(content))
        assertTrue(content.items.none { it is ShelfItem.GroupCard })
    }

    @Test
    fun `空分类标记为空`() {
        assertTrue(ShelfComposer.compose().isEmpty)
    }

    private fun idsOf(content: ShelfContent): List<String> =
        content.items.filterIsInstance<ShelfItem.BookCard>().map { it.book.id }
}
