package com.iread.core.data.policy

import com.iread.core.model.Category
import com.iread.core.model.Group
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelfPolicyTest {

    private val defaultCategory = Category(
        id = ShelfPolicy.DEFAULT_CATEGORY_ID,
        name = ShelfPolicy.DEFAULT_CATEGORY_NAME,
        isDefault = true,
    )
    private val customCategory = Category(id = "cat_scifi", name = "科幻", isDefault = false)

    private fun group(id: String = "g1", categoryId: String = "cat_scifi") =
        Group(id = id, categoryId = categoryId, name = "阿西莫夫", memberCount = 3)

    @Test
    fun `默认分类不可改名也不可删除`() {
        assertFalse(ShelfPolicy.canRenameCategory(defaultCategory))
        assertFalse(ShelfPolicy.canDeleteCategory(defaultCategory))
    }

    @Test
    fun `自定义分类可以改名和删除`() {
        assertTrue(ShelfPolicy.canRenameCategory(customCategory))
        assertTrue(ShelfPolicy.canDeleteCategory(customCategory))
    }

    @Test
    fun `删除自定义分类时书籍迁回图书`() {
        assertEquals(ShelfPolicy.DEFAULT_CATEGORY_ID, ShelfPolicy.categoryDeletionTarget())
    }

    @Test
    fun `分组必须与书所在分类一致`() {
        assertTrue(ShelfPolicy.groupAssignmentAllowed("cat_scifi", group()))
        assertFalse(ShelfPolicy.groupAssignmentAllowed("cat_history", group()))
    }

    @Test
    fun `分组被删后书的分类关系视为失效`() {
        assertTrue(ShelfPolicy.isGroupRelationStale("cat_scifi", "g1", group = null))
    }

    @Test
    fun `未设置分组不算失效`() {
        assertFalse(ShelfPolicy.isGroupRelationStale("cat_scifi", null, group = null))
    }

    @Test
    fun `跨分类残留的分组关系视为失效`() {
        val stale = ShelfPolicy.isGroupRelationStale(
            bookCategoryId = "cat_history",
            bookGroupId = "g1",
            group = group(categoryId = "cat_scifi"),
        )
        assertTrue(stale)
    }

    @Test
    fun `「图书」被挤到中间时，规范化会把它提回第一位`() {
        val ordered = listOf("cat_scifi", ShelfPolicy.DEFAULT_CATEGORY_ID, "cat_history")
        assertEquals(
            listOf(ShelfPolicy.DEFAULT_CATEGORY_ID, "cat_scifi", "cat_history"),
            ShelfPolicy.normalizeCategoryOrder(ordered),
        )
    }

    @Test
    fun `规范化只动「图书」，其余分类的相对顺序不变`() {
        val ordered = listOf("c1", ShelfPolicy.DEFAULT_CATEGORY_ID, "c2", "c3")
        val normalized = ShelfPolicy.normalizeCategoryOrder(ordered)
        assertEquals(listOf("c2", "c3"), normalized.drop(2))
    }

    @Test
    fun `已经是第一位时规范化不改变顺序`() {
        val ordered = listOf(ShelfPolicy.DEFAULT_CATEGORY_ID, "c1", "c2")
        assertEquals(ordered, ShelfPolicy.normalizeCategoryOrder(ordered))
    }

    @Test
    fun `不含「图书」时原样返回，不凭空插入分类`() {
        val ordered = listOf("c1", "c2")
        assertEquals(ordered, ShelfPolicy.normalizeCategoryOrder(ordered))
        assertEquals(emptyList<String>(), ShelfPolicy.normalizeCategoryOrder(emptyList()))
    }
}
