package com.iread.feature.bookshelf

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.iread.core.data.policy.ShelfPolicy
import com.iread.core.data.repo.BookRepository
import com.iread.core.data.repo.ShelfRepository
import com.iread.core.data.repo.ShelfResult
import com.iread.core.model.Category
import com.iread.core.model.Group
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ShelfManageViewModel(
    private val shelf: ShelfRepository,
    books: BookRepository,
) : ViewModel() {

    data class UiState(
        val categories: List<Category> = emptyList(),

        val bookCountByCategory: Map<String, Int> = emptyMap(),

        val selectedCategoryId: String = ShelfPolicy.DEFAULT_CATEGORY_ID,
        val groups: List<Group> = emptyList(),

        val message: String? = null,
    ) {
        val selectedCategoryName: String
            get() = categories.firstOrNull { it.id == selectedCategoryId }?.name ?: "图书"
    }

    private val selectedCategoryId = MutableStateFlow(ShelfPolicy.DEFAULT_CATEGORY_ID)
    private val message = MutableStateFlow<String?>(null)

    private val groupsFlow = selectedCategoryId.flatMapLatest { shelf.observeGroups(it) }

    val state: StateFlow<UiState> = combine(
        shelf.observeCategories(),
        books.observeAll(),
        selectedCategoryId,
        groupsFlow,
        message,
    ) { categories, allBooks, selectedId, groups, msg ->
        UiState(
            categories = categories,
            bookCountByCategory = allBooks.groupingBy { it.categoryId }.eachCount(),
            selectedCategoryId = selectedId,
            groups = groups,
            message = msg,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    fun selectCategory(id: String) {
        selectedCategoryId.value = id
    }

    fun consumeMessage() {
        message.value = null
    }

    fun createCategory(name: String) {
        viewModelScope.launch {
            report(shelf.createCategory(name)) { "已创建分类「${name.trim()}」" }
        }
    }

    fun renameCategory(id: String, name: String) {
        viewModelScope.launch {
            report(shelf.renameCategory(id, name)) { "已重命名分类" }
        }
    }

    fun createGroup(name: String) {
        viewModelScope.launch {
            report(shelf.createGroup(selectedCategoryId.value, name)) { "已创建分组「${name.trim()}」" }
        }
    }

    fun renameGroup(id: String, name: String) {
        viewModelScope.launch {
            report(shelf.renameGroup(id, name)) { "已重命名分组" }
        }
    }

    fun deleteCategory(id: String) {
        viewModelScope.launch {
            report(shelf.deleteCategory(id)) { "分类已删除，书已移回「图书」" }
        }
    }

    fun deleteGroup(id: String) {
        viewModelScope.launch {
            report(shelf.deleteGroup(id)) { "分组已删除，书仍留在原分类" }
        }
    }

    fun moveCategory(id: String, offset: Int) {
        val current = state.value.categories
        val from = current.indexOfFirst { it.id == id }
        val to = from + offset
        if (from < 1 || to < 1 || to >= current.size) return
        val ordered = current.map { it.id }.toMutableList()
        val tmp = ordered[from]
        ordered[from] = ordered[to]
        ordered[to] = tmp
        viewModelScope.launch { shelf.reorderCategories(ordered) }
    }

    fun moveGroup(id: String, offset: Int) {
        val current = state.value.groups
        val from = current.indexOfFirst { it.id == id }
        val to = from + offset
        if (from < 0 || to < 0 || to >= current.size) return
        val ordered = current.map { it.id }.toMutableList()
        val tmp = ordered[from]
        ordered[from] = ordered[to]
        ordered[to] = tmp
        viewModelScope.launch { shelf.reorderGroups(ordered) }
    }

    private fun report(result: ShelfResult, success: () -> String) {
        message.value = when (result) {
            is ShelfResult.Success -> success()
            is ShelfResult.Rejected -> when (result.reason) {
                ShelfResult.Reason.NOT_FOUND -> "这一项已经不存在了，请返回后重新进入"
                ShelfResult.Reason.EMPTY_NAME -> "名称不能为空"
                ShelfResult.Reason.DUPLICATE_NAME -> "已经有同名的分类了"
                ShelfResult.Reason.DEFAULT_CATEGORY_PROTECTED -> "「图书」是默认分类，不能改名或删除"
                ShelfResult.Reason.GROUP_CATEGORY_MISMATCH -> "分组与书籍分类不一致，无法完成"
            }
        }
    }

    companion object {
        fun factory(shelf: ShelfRepository, books: BookRepository) = viewModelFactory {
            initializer { ShelfManageViewModel(shelf, books) }
        }
    }
}
