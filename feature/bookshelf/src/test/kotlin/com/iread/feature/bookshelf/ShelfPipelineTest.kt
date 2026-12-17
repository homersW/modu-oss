package com.iread.feature.bookshelf

import com.iread.core.model.Book
import com.iread.core.model.BookFormat
import com.iread.core.model.Group
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ShelfPipelineTest {

    private fun book(
        id: String,
        title: String = id,
        groupId: String? = null,
        updatedAt: Long = 0L,
    ) = Book(
        id = id,
        title = title,
        author = "作者",
        format = BookFormat.TXT,
        categoryId = "cat_default",
        groupId = groupId,
        sourceUri = "content://book/$id",
        updatedAt = updatedAt,
    )

    private fun group(id: String, name: String = id, members: Int = 0) =
        Group(id = id, categoryId = "cat_default", name = name, sortOrder = 0, memberCount = members)

    @Test
    fun `四个来源齐备后才产出第一份输入`() = runTest {

        val groupId = MutableStateFlow<String?>(null)
        val sort = MutableStateFlow(ShelfSort.DEFAULT)
        val query = MutableStateFlow("")
        val data = MutableStateFlow(ShelfPipeline.Data())

        val seen = mutableListOf<ShelfPipeline.Inputs>()
        val job = backgroundScope.launch {
            ShelfPipeline.inputs(groupId, sort, query, data).collect { seen += it }
        }
        runCurrent()

        assertEquals(1, seen.size)
        assertEquals(null, seen.single().groupFilter)
        job.cancel()
    }

    @Test
    fun `数据没变时重复发射不会触发重算`() = runTest {

        val data = MutableStateFlow(ShelfPipeline.Data(books = listOf(book("b1"))))
        val groupId = MutableStateFlow<String?>(null)
        val sort = MutableStateFlow(ShelfSort.DEFAULT)
        val query = MutableStateFlow("")

        var emissions = 0
        val job = backgroundScope.launch {
            ShelfPipeline.inputs(groupId, sort, query, data).collect { emissions++ }
        }
        runCurrent()
        val afterFirst = emissions

        data.value = ShelfPipeline.Data(books = listOf(book("b1")))
        runCurrent()

        assertEquals(afterFirst, emissions)
        job.cancel()
    }

    @Test
    fun `排序档位变化会触发重算`() = runTest {
        val sort = MutableStateFlow(ShelfSort.DEFAULT)
        var emissions = 0
        val job = backgroundScope.launch {
            ShelfPipeline.inputs(
                MutableStateFlow<String?>(null),
                sort,
                MutableStateFlow(""),
                MutableStateFlow(ShelfPipeline.Data(books = listOf(book("b1")))),
            ).collect { emissions++ }
        }
        runCurrent()
        val afterFirst = emissions

        sort.value = ShelfSort.TITLE
        runCurrent()

        assertEquals(afterFirst + 1, emissions)
        job.cancel()
    }

    @Test
    fun `分组过滤变化会触发重算`() = runTest {
        val groupId = MutableStateFlow<String?>(null)
        var emissions = 0
        val job = backgroundScope.launch {
            ShelfPipeline.inputs(
                groupId,
                MutableStateFlow(ShelfSort.DEFAULT),
                MutableStateFlow(""),
                MutableStateFlow(ShelfPipeline.Data()),
            ).collect { emissions++ }
        }
        runCurrent()
        val afterFirst = emissions

        groupId.value = "g1"
        runCurrent()

        assertEquals(afterFirst + 1, emissions)
        job.cancel()
    }

    @Test
    fun `纯函数这一段与 ShelfComposer 的结论完全一致`() {

        val groups = listOf(group("g1", members = 1), group("empty"))
        val books = listOf(
            book("read", updatedAt = 900),
            book("inGroup", groupId = "g1", updatedAt = 100),
            book("loose", updatedAt = 500),
        )
        val inputs = ShelfPipeline.Inputs(
            data = ShelfPipeline.Data(groups = groups, books = books),
            groupFilter = null,
            sort = ShelfSort.DEFAULT,
            query = "",
        )

        val expected = ShelfComposer.compose(groups = groups, books = books)
        val actual = ShelfPipeline.view(inputs)

        assertEquals(expected, actual.content)
        assertEquals(groups, actual.groups)
        assertEquals("", actual.applyingQuery)
    }

    @Test
    fun `搜索词原样带进渲染结果`() {

        val inputs = ShelfPipeline.Inputs(
            data = ShelfPipeline.Data(books = listOf(book("b1", title = "剑来"))),
            groupFilter = null,
            sort = ShelfSort.DEFAULT,
            query = "剑",
        )

        val view = ShelfPipeline.view(inputs)

        assertEquals("剑", view.applyingQuery)
        assertEquals(1, view.content.matchCount)
        assertTrue(view.content.items.single() is ShelfItem.BookCard)
    }
}
