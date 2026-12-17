package com.iread.core.data.repo

import androidx.room.withTransaction
import com.iread.core.data.policy.ShelfPolicy
import com.iread.core.database.IReadDatabase
import com.iread.core.database.entity.CategoryEntity
import com.iread.core.database.entity.GroupEntity
import com.iread.core.database.toDomain
import com.iread.core.model.Category
import com.iread.core.model.Group
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class ShelfRepository(
    private val db: IReadDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
    private val idFactory: () -> String = { UUID.randomUUID().toString() },
) {

    private val dao = db.shelfDao()

    fun observeCategories(): Flow<List<Category>> =
        dao.observeCategories().map { list -> list.map { it.toDomain() } }

    fun observeGroups(categoryId: String): Flow<List<Group>> =
        dao.observeGroupsWithCount(categoryId).map { list -> list.map { it.toDomain() } }

    suspend fun category(categoryId: String): Category? = dao.findCategory(categoryId)?.toDomain()

    suspend fun group(groupId: String): Group? = dao.findGroup(groupId)?.let { it.toDomain() }

    suspend fun createCategory(name: String): ShelfResult {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return ShelfResult.Rejected(ShelfResult.Reason.EMPTY_NAME)
        if (dao.findCategoryByName(trimmed) != null) {
            return ShelfResult.Rejected(ShelfResult.Reason.DUPLICATE_NAME)
        }
        val id = idFactory()

        dao.insertCategory(
            CategoryEntity(
                id = id,
                name = trimmed,
                sortOrder = nextCategorySort(),
                isDefault = false,
            ),
        )
        return ShelfResult.Success(id)
    }

    suspend fun renameCategory(categoryId: String, name: String): ShelfResult {
        val category = dao.findCategory(categoryId)?.toDomain()
            ?: return ShelfResult.Rejected(ShelfResult.Reason.NOT_FOUND)
        if (!ShelfPolicy.canRenameCategory(category)) {
            return ShelfResult.Rejected(ShelfResult.Reason.DEFAULT_CATEGORY_PROTECTED)
        }
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return ShelfResult.Rejected(ShelfResult.Reason.EMPTY_NAME)
        val sameName = dao.findCategoryByName(trimmed)
        if (sameName != null && sameName.id != categoryId) {
            return ShelfResult.Rejected(ShelfResult.Reason.DUPLICATE_NAME)
        }
        dao.renameCategory(categoryId, trimmed)
        return ShelfResult.Success()
    }

    suspend fun deleteCategory(categoryId: String): ShelfResult {
        val category = dao.findCategory(categoryId)?.toDomain()
            ?: return ShelfResult.Rejected(ShelfResult.Reason.NOT_FOUND)
        if (!ShelfPolicy.canDeleteCategory(category)) {
            return ShelfResult.Rejected(ShelfResult.Reason.DEFAULT_CATEGORY_PROTECTED)
        }
        db.withTransaction {
            dao.migrateCategoryBooks(
                fromCategoryId = categoryId,
                targetCategoryId = ShelfPolicy.categoryDeletionTarget(),
            )
            dao.deleteGroupsOfCategory(categoryId)
            dao.deleteCategory(categoryId)
        }
        return ShelfResult.Success()
    }

    suspend fun createGroup(categoryId: String, name: String): ShelfResult {
        if (dao.findCategory(categoryId) == null) {
            return ShelfResult.Rejected(ShelfResult.Reason.NOT_FOUND)
        }
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return ShelfResult.Rejected(ShelfResult.Reason.EMPTY_NAME)
        val id = idFactory()
        dao.insertGroup(
            GroupEntity(
                id = id,
                categoryId = categoryId,
                name = trimmed,
                sortOrder = nextGroupSort(categoryId),
            ),
        )
        return ShelfResult.Success(id)
    }

    suspend fun renameGroup(groupId: String, name: String): ShelfResult {
        if (dao.findGroup(groupId) == null) return ShelfResult.Rejected(ShelfResult.Reason.NOT_FOUND)
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return ShelfResult.Rejected(ShelfResult.Reason.EMPTY_NAME)
        dao.renameGroup(groupId, trimmed)
        return ShelfResult.Success()
    }

    suspend fun deleteGroup(groupId: String): ShelfResult {
        if (dao.findGroup(groupId) == null) return ShelfResult.Rejected(ShelfResult.Reason.NOT_FOUND)
        db.withTransaction {
            dao.clearGroupRelation(groupId)
            dao.deleteGroup(groupId)
        }
        return ShelfResult.Success()
    }

    suspend fun moveBooksToCategory(bookIds: List<String>, categoryId: String): ShelfResult {
        if (bookIds.isEmpty()) return ShelfResult.Success()
        if (dao.findCategory(categoryId) == null) {
            return ShelfResult.Rejected(ShelfResult.Reason.NOT_FOUND)
        }
        db.withTransaction { db.bookDao().moveToCategory(bookIds, categoryId) }
        return ShelfResult.Success()
    }

    suspend fun moveBooksToGroup(bookIds: List<String>, groupId: String?): ShelfResult {
        if (bookIds.isEmpty()) return ShelfResult.Success()
        if (groupId == null) {
            db.withTransaction { db.bookDao().moveToGroup(bookIds, null) }
            return ShelfResult.Success()
        }
        val group = dao.findGroup(groupId)?.toDomain()
            ?: return ShelfResult.Rejected(ShelfResult.Reason.NOT_FOUND)
        val books = db.bookDao()

        val mismatch = bookIds.any { id ->
            val book = books.findById(id) ?: return@any false
            !ShelfPolicy.groupAssignmentAllowed(book.categoryId, group)
        }
        if (mismatch) return ShelfResult.Rejected(ShelfResult.Reason.GROUP_CATEGORY_MISMATCH)
        db.withTransaction { books.moveToGroup(bookIds, groupId) }
        return ShelfResult.Success()
    }

    suspend fun reorderCategories(orderedIds: List<String>) {

        val normalized = ShelfPolicy.normalizeCategoryOrder(orderedIds)
        db.withTransaction {
            normalized.forEachIndexed { index, id -> dao.updateCategorySort(id, index) }
        }
    }

    suspend fun reorderGroups(orderedIds: List<String>) {
        db.withTransaction {
            orderedIds.forEachIndexed { index, id -> dao.updateGroupSort(id, index) }
        }
    }

    private suspend fun nextCategorySort(): Int = dao.nextCategorySort()

    private suspend fun nextGroupSort(categoryId: String): Int = dao.nextGroupSort(categoryId)
}

sealed interface ShelfResult {
    data class Success(val id: String? = null) : ShelfResult
    data class Rejected(val reason: Reason) : ShelfResult
    enum class Reason {
        NOT_FOUND,
        EMPTY_NAME,
        DUPLICATE_NAME,
        DEFAULT_CATEGORY_PROTECTED,
        GROUP_CATEGORY_MISMATCH,
    }
}
