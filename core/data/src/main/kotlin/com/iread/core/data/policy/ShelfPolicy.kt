package com.iread.core.data.policy

import com.iread.core.model.Category
import com.iread.core.model.Group

object ShelfPolicy {

    const val DEFAULT_CATEGORY_ID = "cat_default"
    const val DEFAULT_CATEGORY_NAME = "图书"

    fun categoryDeletionTarget(): String = DEFAULT_CATEGORY_ID

    fun canRenameCategory(category: Category): Boolean = !category.isDefault

    fun canDeleteCategory(category: Category): Boolean = !category.isDefault

    fun groupAssignmentAllowed(bookCategoryId: String, group: Group): Boolean =
        group.categoryId == bookCategoryId

    fun isGroupRelationStale(bookCategoryId: String, bookGroupId: String?, group: Group?): Boolean {
        if (bookGroupId == null) return false
        if (group == null) return true
        return group.categoryId != bookCategoryId
    }

    fun normalizeCategoryOrder(orderedIds: List<String>): List<String> {
        if (DEFAULT_CATEGORY_ID !in orderedIds) return orderedIds
        return buildList {
            add(DEFAULT_CATEGORY_ID)
            orderedIds.filterTo(this) { it != DEFAULT_CATEGORY_ID }
        }
    }
}
