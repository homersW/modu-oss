package com.iread.feature.bookshelf

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.iread.core.data.policy.ShelfPolicy
import com.iread.core.data.repo.BookRepository
import com.iread.core.data.repo.PrefsRepository
import com.iread.core.data.repo.ShelfRepository
import com.iread.core.data.repo.ShelfResult
import com.iread.core.model.Book
import com.iread.core.model.Category
import com.iread.core.model.Group
import com.iread.core.model.SearchHistoryItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ShelfUiState(
    val categories: List<Category> = emptyList(),
    val selectedCategoryId: String = ShelfPolicy.DEFAULT_CATEGORY_ID,

    val groupFilter: String? = null,
    val groupTitle: String? = null,
    val groupsInCategory: List<Group> = emptyList(),
    val content: ShelfContent = ShelfContent.Empty,
    val viewMode: ShelfViewMode = ShelfViewMode.GRID,

    val sort: ShelfSort = ShelfSort.DEFAULT,
    val searchVisible: Boolean = false,

    val query: String = "",

    val applyingQuery: String = "",

    val searchHistory: List<SearchHistoryItem> = emptyList(),
    val selectionMode: Boolean = false,
    val selectedBookIds: Set<String> = emptySet(),

    val relinkingBookId: String? = null,

    val message: String? = null,

    val scrollTargetBookId: String? = null,

    val booksLoaded: Boolean = false,
) {
    val isDefaultCategorySelected: Boolean
        get() = selectedCategoryId == ShelfPolicy.DEFAULT_CATEGORY_ID

    val relinking: Boolean get() = relinkingBookId != null

    fun bookById(bookId: String): Book? = content.items.firstNotNullOfOrNull { item ->
        (item as? ShelfItem.BookCard)?.book?.takeIf { it.id == bookId }
    }
}

@OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
/** 书架页 ViewModel。 */
class ShelfViewModel(
    private val books: BookRepository,
    private val shelf: ShelfRepository,
    private val prefs: PrefsRepository,

    private val relink: ShelfRelinkPort? = null,

    private val files: ShelfFilePort? = null,
) : ViewModel() {

    private data class Controls(
        val categoryId: String = ShelfPolicy.DEFAULT_CATEGORY_ID,
        val groupId: String? = null,
        val viewMode: ShelfViewMode = ShelfViewMode.GRID,

        val sort: ShelfSort = ShelfSort.DEFAULT,
        val searchVisible: Boolean = false,
        val rawQuery: String = "",
        val selectionMode: Boolean = false,
        val selection: Set<String> = emptySet(),
            val relinkingBookId: String? = null,
        val message: String? = null,

        val scrollTargetBookId: String? = null,
    )

    private val controls = MutableStateFlow(Controls())

    private val debouncedQuery: Flow<String> = controls
        .map { it.rawQuery }
        .debounce(SEARCH_DEBOUNCE_MS)
        .distinctUntilChanged()

    private val booksLoaded = MutableStateFlow(false)

    private val shelfData: Flow<ShelfPipeline.Data> = controls
        .map { it.categoryId }
        .distinctUntilChanged()
        .flatMapLatest { categoryId ->
            combine(
                shelf.observeGroups(categoryId),
                books.observeByCategory(categoryId),
            ) { groups, list -> ShelfPipeline.Data(groups, list) }
                .onStart { booksLoaded.value = false }
                .onEach { booksLoaded.value = true }

                .catch { booksLoaded.value = true }
        }

    private val shelfView: Flow<ShelfPipeline.View> = ShelfPipeline.inputs(
        groupId = controls.map { it.groupId },
        sort = controls.map { it.sort },
        query = debouncedQuery,
        data = shelfData,
    )
        .map(ShelfPipeline::view)
        .flowOn(Dispatchers.Default)

    val state: StateFlow<ShelfUiState> = combine(
        controls,
        shelfView,
        shelf.observeCategories(),

        prefs.observeSearchHistory(SEARCH_SCOPE),
        booksLoaded,
    ) { current, view, categories, history, loaded ->
        ShelfUiState(
            categories = categories,
            selectedCategoryId = current.categoryId,
            groupFilter = current.groupId,
            groupTitle = view.groups.firstOrNull { it.id == current.groupId }?.name,
            groupsInCategory = view.groups,
            content = view.content,
            viewMode = current.viewMode,
            sort = current.sort,
            searchVisible = current.searchVisible,
            query = current.rawQuery,
            applyingQuery = view.applyingQuery,
            searchHistory = history,
            selectionMode = current.selectionMode,
            selectedBookIds = current.selection,
            relinkingBookId = current.relinkingBookId,
            message = current.message,
            scrollTargetBookId = current.scrollTargetBookId,
            booksLoaded = loaded,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShelfUiState())

    init {

        viewModelScope.launch {
            combine(
                shelf.observeCategories(),
                books.observeAll(),
                controls.map { it.categoryId },
            ) { categories, all, currentId -> Triple(categories, all, currentId) }
                .collect { (categories, all, currentId) ->
                    if (all.isEmpty()) return@collect
                    if (all.any { it.categoryId == currentId }) return@collect
                    val target = categories.firstOrNull { c -> all.any { it.categoryId == c.id } }
                        ?: return@collect
                    if (target.id == currentId) return@collect
                    val currentName = categories.firstOrNull { it.id == currentId }?.name ?: "当前分类"
                    controls.update {
                        it.copy(
                            categoryId = target.id,
                            groupId = null,
                            message = "「$currentName」下没有书，已切到「${target.name}」",
                        )
                    }
                }
        }
        viewModelScope.launch {
            shelf.observeCategories().collect { list ->
                if (list.isEmpty()) return@collect
                val current = controls.value.categoryId
                if (list.none { it.id == current }) {
                    controls.update {
                        it.copy(categoryId = list.firstOrNull { c -> c.id == ShelfPolicy.DEFAULT_CATEGORY_ID }?.id
                            ?: list.first().id, groupId = null)
                    }
                }
            }
        }
        viewModelScope.launch {

            val stored = prefs.read(KEY_VIEW_MODE)
            if (stored != null) {
                controls.update { it.copy(viewMode = ShelfViewMode.fromPref(stored)) }
            }

            val storedSort = prefs.read(KEY_SORT)
            if (storedSort != null) {
                controls.update { it.copy(sort = ShelfSort.fromPref(storedSort)) }
            }
            val last = prefs.read(KEY_LAST_CATEGORY)
            if (last != null && shelf.category(last) != null) {
                controls.update { it.copy(categoryId = last) }
            }
        }
    }

    fun selectCategory(categoryId: String) {
        controls.update { it.copy(categoryId = categoryId, groupId = null) }

        viewModelScope.launch { runCatching { prefs.write(KEY_LAST_CATEGORY, categoryId) } }
    }

    fun openGroup(groupId: String) = controls.update { it.copy(groupId = groupId) }

    fun closeGroup() = controls.update { it.copy(groupId = null) }

    fun selectSort(sort: ShelfSort) {
        controls.update { it.copy(sort = sort) }
        viewModelScope.launch { runCatching { prefs.write(KEY_SORT, sort.name) } }
    }

    fun toggleViewMode() {
        val next = if (state.value.viewMode == ShelfViewMode.GRID) ShelfViewMode.LIST else ShelfViewMode.GRID
        controls.update { it.copy(viewMode = next) }
        viewModelScope.launch { prefs.write(KEY_VIEW_MODE, next.name) }
    }

    fun showSearch() = controls.update { it.copy(searchVisible = true) }

    fun hideSearch() {
        val keyword = controls.value.rawQuery.trim()
        if (keyword.isNotEmpty()) {
            viewModelScope.launch { runCatching { prefs.recordSearch(SEARCH_SCOPE, keyword) } }
        }
        controls.update { it.copy(searchVisible = false, rawQuery = "") }
    }

    fun setQuery(text: String) = controls.update { it.copy(rawQuery = text) }

    fun clearQuery() = controls.update { it.copy(rawQuery = "") }

    fun recordSearchIfNeeded() {
        val keyword = state.value.applyingQuery.trim()
        if (keyword.isEmpty()) return
        viewModelScope.launch { prefs.recordSearch(SEARCH_SCOPE, keyword) }
    }

    fun enterSelection(bookId: String) =
        controls.update { it.copy(selectionMode = true, selection = setOf(bookId)) }

    fun enterSelectionMode() =
        controls.update { it.copy(selectionMode = true, selection = emptySet()) }

    fun toggleBook(bookId: String) = controls.update {
        val next = if (bookId in it.selection) it.selection - bookId else it.selection + bookId
        it.copy(selection = next)
    }

    fun exitSelection() = controls.update { it.copy(selectionMode = false, selection = emptySet()) }

    fun selectAll() = controls.update { current ->
        val all = state.value.content.items.mapNotNull { (it as? ShelfItem.BookCard)?.book?.id }
        current.copy(selection = all.toSet())
    }

    fun clearSelection() = controls.update { it.copy(selection = emptySet()) }

    fun deleteSelected(alsoDeleteSource: Boolean = false) {
        val ids = state.value.selectedBookIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val note = if (alsoDeleteSource) deleteSources(ids) else "源文件未删除"
            books.deleteRecords(ids)
            controls.update {
                it.copy(
                    selectionMode = false,
                    selection = emptySet(),
                    message = "已删除 ${ids.size} 本书的记录，$note",
                )
            }
        }
    }

    fun deleteBook(bookId: String, alsoDeleteSource: Boolean = false) {
        viewModelScope.launch {
            val note = if (alsoDeleteSource) deleteSources(listOf(bookId)) else "源文件未删除"
            books.deleteRecords(listOf(bookId))
            controls.update {
                it.copy(selection = it.selection - bookId, message = "已移除该书记录，$note")
            }
        }
    }

    private suspend fun deleteSources(bookIds: List<String>): String {
        val port = files ?: return "源文件未删除（这个版本没有删除能力）"
        var deleted = 0
        val reasons = LinkedHashSet<String>()
        for (id in bookIds) {
            val book = runCatching { books.find(id) }.getOrNull() ?: continue
            when (val result = runCatching { port.deleteSource(book.sourceUri) }
                .getOrElse { ShelfFileResult.Rejected(it.message ?: "未知错误") }) {
                is ShelfFileResult.Done -> deleted++
                is ShelfFileResult.Rejected -> reasons += result.reason
            }
        }
        return when {
            reasons.isEmpty() -> "源文件已删除"
            deleted == 0 -> "源文件没删掉：${reasons.first()}"
            else -> "源文件删掉 $deleted 个，${reasons.size} 个没删掉"
        }
    }

    fun relinkBook(bookId: String, uri: String) {
        val port = relink ?: return

        if (controls.value.relinkingBookId != null) return
        controls.update { it.copy(relinkingBookId = bookId) }
        viewModelScope.launch {
            val message = relinkMessage(port.relink(bookId, uri))
            controls.update { it.copy(relinkingBookId = null, message = message) }
        }
    }

    fun moveSelectedToCategory(categoryId: String) {
        val ids = state.value.selectedBookIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val message = when (val result = shelf.moveBooksToCategory(ids, categoryId)) {
                is ShelfResult.Success -> "已移动 ${ids.size} 本书"
                is ShelfResult.Rejected -> describe(result.reason)
            }
            controls.update { it.copy(selectionMode = false, selection = emptySet(), message = message) }
        }
    }

    fun moveSelectedToGroup(groupId: String?) {
        val ids = state.value.selectedBookIds.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            val message = when (val result = shelf.moveBooksToGroup(ids, groupId)) {
                is ShelfResult.Success -> if (groupId == null) "已移出分组" else "已移动到分组"
                is ShelfResult.Rejected -> describe(result.reason)
            }
            controls.update { it.copy(selectionMode = false, selection = emptySet(), message = message) }
        }
    }

    fun createCategoryAndMoveSelected(name: String) {
        val ids = state.value.selectedBookIds.toList()
        createCategoryAndMove(ids, name, exitSelection = true)
    }

    fun createCategoryAndMoveBook(bookId: String, name: String) {
        createCategoryAndMove(listOf(bookId), name, exitSelection = false)
    }

    fun createGroupAndMoveSelected(name: String) {
        val ids = state.value.selectedBookIds.toList()
        createGroupAndMove(ids, name, exitSelection = true)
    }

    fun createGroupAndMoveBook(bookId: String, name: String) {
        createGroupAndMove(listOf(bookId), name, exitSelection = false)
    }

    private fun createCategoryAndMove(ids: List<String>, name: String, exitSelection: Boolean) {
        val trimmed = name.trim()
        viewModelScope.launch {
            val message = when (val created = shelf.createCategory(trimmed)) {
                is ShelfResult.Rejected -> describe(created.reason)
                is ShelfResult.Success -> {
                    val newId = created.id
                    if (newId == null || ids.isEmpty()) {
                        "已创建分类「$trimmed」"
                    } else {
                        when (val moved = shelf.moveBooksToCategory(ids, newId)) {
                            is ShelfResult.Success -> "已新建「$trimmed」，移入 ${ids.size} 本书"
                            is ShelfResult.Rejected ->
                                "已新建「$trimmed」，但书没移过去：${describe(moved.reason)}"
                        }
                    }
                }
            }
            controls.update {
                if (exitSelection) it.copy(selectionMode = false, selection = emptySet(), message = message)
                else it.copy(message = message)
            }
        }
    }

    private fun createGroupAndMove(ids: List<String>, name: String, exitSelection: Boolean) {
        val categoryId = state.value.selectedCategoryId
        val trimmed = name.trim()
        viewModelScope.launch {
            val message = when (val created = shelf.createGroup(categoryId, trimmed)) {
                is ShelfResult.Rejected -> describe(created.reason)
                is ShelfResult.Success -> {
                    val newId = created.id
                    if (newId == null || ids.isEmpty()) {
                        "已创建分组「$trimmed」"
                    } else {
                        when (val moved = shelf.moveBooksToGroup(ids, newId)) {
                            is ShelfResult.Success -> "已新建「$trimmed」，移入 ${ids.size} 本书"
                            is ShelfResult.Rejected ->
                                "已新建「$trimmed」，但书没移过去：${describe(moved.reason)}"
                        }
                    }
                }
            }
            controls.update {
                if (exitSelection) it.copy(selectionMode = false, selection = emptySet(), message = message)
                else it.copy(message = message)
            }
        }
    }

    fun createCategory(name: String) {
        viewModelScope.launch {
            val message = when (val result = shelf.createCategory(name)) {
                is ShelfResult.Success -> "已创建分类「${name.trim()}」"
                is ShelfResult.Rejected -> describe(result.reason)
            }
            controls.update { it.copy(message = message) }
        }
    }

    fun deleteCategory(categoryId: String) {
        viewModelScope.launch {
            val message = when (val result = shelf.deleteCategory(categoryId)) {
                is ShelfResult.Success -> "分类已删除，书籍已迁回「图书」"
                is ShelfResult.Rejected -> describe(result.reason)
            }

            controls.update {
                if (it.categoryId == categoryId) {
                    it.copy(categoryId = ShelfPolicy.DEFAULT_CATEGORY_ID, groupId = null, message = message)
                } else {
                    it.copy(message = message)
                }
            }
        }
    }

    fun createGroup(name: String) {
        val categoryId = state.value.selectedCategoryId
        viewModelScope.launch {
            val message = when (val result = shelf.createGroup(categoryId, name)) {
                is ShelfResult.Success -> "已创建分组「${name.trim()}」"
                is ShelfResult.Rejected -> describe(result.reason)
            }
            controls.update { it.copy(message = message) }
        }
    }

    fun deleteGroup(groupId: String) {
        viewModelScope.launch {
            val message = when (val result = shelf.deleteGroup(groupId)) {
                is ShelfResult.Success -> "分组已删除，书籍留在原分类"
                is ShelfResult.Rejected -> describe(result.reason)
            }
            controls.update {
                if (it.groupId == groupId) it.copy(groupId = null, message = message) else it.copy(message = message)
            }
        }
    }

    fun togglePin(book: Book) {
        viewModelScope.launch {
            books.setPinned(book.id, !book.pinned)
            controls.update { it.copy(message = if (book.pinned) "已取消置顶" else "已置顶") }
        }
    }

    fun renameBook(book: Book, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) {
            controls.update { it.copy(message = "书名不能为空") }
            return
        }
        if (trimmed == book.title) return
        viewModelScope.launch {
            books.renameTitle(book.id, trimmed)
            controls.update { it.copy(message = "书名已改为「$trimmed」") }
        }
    }

    fun shareBook(book: Book) {
        val port = files ?: return
        val ok = port.share(book.sourceUri, book.title)
        if (!ok) controls.update { it.copy(message = "没有能接收分享的应用") }
    }

    fun moveBookToCategory(bookId: String, categoryId: String) {
        viewModelScope.launch {
            val message = when (val result = shelf.moveBooksToCategory(listOf(bookId), categoryId)) {
                is ShelfResult.Success -> "已移动这本书"
                is ShelfResult.Rejected -> describe(result.reason)
            }
            controls.update { it.copy(message = message) }
        }
    }

    fun moveBookToGroup(bookId: String, groupId: String?) {
        viewModelScope.launch {
            val message = when (val result = shelf.moveBooksToGroup(listOf(bookId), groupId)) {
                is ShelfResult.Success -> if (groupId == null) "已移出分组" else "已移动到分组"
                is ShelfResult.Rejected -> describe(result.reason)
            }
            controls.update { it.copy(message = message) }
        }
    }

    fun replaceCover(bookId: String, imageUri: String) {
        val port = files ?: return
        viewModelScope.launch {
            val message = when (val result = port.importCover(bookId, imageUri)) {
                is ShelfFileResult.Done -> {

                    if (result.newUri == null) {
                        "这张图没能用上（格式不支持或读取失败）"
                    } else {
                        books.setCoverPath(bookId, result.newUri)
                        "封面已更换"
                    }
                }
                is ShelfFileResult.Rejected -> result.reason
            }
            controls.update { it.copy(message = message) }
        }
    }

    fun resetCover(bookId: String) {
        val port = files ?: return
        viewModelScope.launch {
            val message = when (val result = port.clearCover(bookId)) {
                is ShelfFileResult.Done -> {
                    books.setCoverPath(bookId, null)
                    "已恢复默认封面"
                }
                is ShelfFileResult.Rejected -> result.reason
            }
            controls.update { it.copy(message = message) }
        }
    }

    fun renameCategory(categoryId: String, name: String) {
        viewModelScope.launch {
            val message = when (val result = shelf.renameCategory(categoryId, name)) {
                is ShelfResult.Success -> "已重命名为「${name.trim()}」"
                is ShelfResult.Rejected -> describe(result.reason)
            }
            controls.update { it.copy(message = message) }
        }
    }

    fun moveCategory(categoryId: String, delta: Int) {
        if (categoryId == ShelfPolicy.DEFAULT_CATEGORY_ID) return
        val ordered = state.value.categories.map { it.id }
        val from = ordered.indexOf(categoryId)
        if (from < 0) return

        val floor = if (ShelfPolicy.DEFAULT_CATEGORY_ID in ordered) 1 else 0
        val to = (from + delta).coerceIn(floor, ordered.lastIndex)
        if (to == from) return
        val next = ordered.toMutableList().apply { add(to, removeAt(from)) }
        viewModelScope.launch { shelf.reorderCategories(next) }
    }

    fun renameGroup(groupId: String, name: String) {
        viewModelScope.launch {
            val message = when (val result = shelf.renameGroup(groupId, name)) {
                is ShelfResult.Success -> "已重命名为「${name.trim()}」"
                is ShelfResult.Rejected -> describe(result.reason)
            }
            controls.update { it.copy(message = message) }
        }
    }

    fun moveGroup(groupId: String, delta: Int) {
        val ordered = state.value.groupsInCategory.map { it.id }
        val from = ordered.indexOf(groupId)
        if (from < 0) return
        val to = (from + delta).coerceIn(0, ordered.lastIndex)
        if (to == from) return
        val next = ordered.toMutableList().apply { add(to, removeAt(from)) }
        viewModelScope.launch { shelf.reorderGroups(next) }
    }

    fun removeSearchHistory(keyword: String) {
        viewModelScope.launch { runCatching { prefs.removeSearch(SEARCH_SCOPE, keyword) } }
    }

    fun applySearchHistory(keyword: String) {
        controls.update { it.copy(rawQuery = keyword) }
        viewModelScope.launch { runCatching { prefs.recordSearch(SEARCH_SCOPE, keyword) } }
    }

    fun clearSearchHistory() {
        viewModelScope.launch {
            runCatching { prefs.clearSearchHistory(SEARCH_SCOPE) }
            controls.update { it.copy(message = "已清空搜索历史") }
        }
    }

    fun consumeMessage() = controls.update { it.copy(message = null) }

    fun requestScrollToBook(bookId: String) = controls.update { it.copy(scrollTargetBookId = bookId) }

    fun consumeScrollTarget() = controls.update { it.copy(scrollTargetBookId = null) }

    private fun describe(reason: ShelfResult.Reason): String = when (reason) {
        ShelfResult.Reason.NOT_FOUND -> "目标已不存在，请刷新后重试"
        ShelfResult.Reason.EMPTY_NAME -> "名称不能为空"
        ShelfResult.Reason.DUPLICATE_NAME -> "已存在同名分类"
        ShelfResult.Reason.DEFAULT_CATEGORY_PROTECTED -> "「图书」是默认分类，不能改名或删除"
        ShelfResult.Reason.GROUP_CATEGORY_MISMATCH -> "该分组不属于这些书籍所在的分类"
    }

    companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
        const val SEARCH_SCOPE = "shelf"
        const val KEY_VIEW_MODE = "shelf.viewMode"

        const val KEY_SORT = "shelf.sort"

        const val KEY_LAST_CATEGORY = "shelf.lastCategory"

        fun factory(
            books: BookRepository,
            shelf: ShelfRepository,
            prefs: PrefsRepository,
            relink: ShelfRelinkPort? = null,
            files: ShelfFilePort? = null,
        ) = viewModelFactory {
            initializer { ShelfViewModel(books, shelf, prefs, relink, files) }
        }
    }
}
