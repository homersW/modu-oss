package com.iread.feature.bookshelf

import com.iread.core.designsystem.component.GlyphAdd
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.iread.core.data.repo.BookRepository
import com.iread.core.data.repo.PrefsRepository
import com.iread.core.data.repo.ShelfRepository
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadIconSize
import com.iread.core.model.Book
import com.iread.core.model.SourceState

/** 书架主页面。 */
@Composable
fun BookshelfScreen(
    books: BookRepository,
    shelf: ShelfRepository,
    prefs: PrefsRepository,
    onOpenBook: (String) -> Unit = {},
    onOpenImport: () -> Unit = {},

    onOpenImportFolder: (() -> Unit)? = null,
    onSelectionModeChange: (Boolean) -> Unit = {},

    onOpenManage: () -> Unit = {},
    modifier: Modifier = Modifier,

    relink: ShelfRelinkPort? = null,

    files: ShelfFilePort? = null,
    viewModel: ShelfViewModel = viewModel(factory = ShelfViewModel.factory(books, shelf, prefs, relink, files)),
) {
    val state by viewModel.state.collectAsState()

    val backTarget = ShelfInteractionRules.backTarget(state)

    androidx.activity.compose.BackHandler(enabled = backTarget == ShelfBackTarget.EXIT_SELECTION) {
        viewModel.exitSelection()
    }

    androidx.activity.compose.BackHandler(enabled = backTarget == ShelfBackTarget.EXIT_GROUP) {
        viewModel.closeGroup()
    }

    androidx.activity.compose.BackHandler(enabled = backTarget == ShelfBackTarget.EXIT_SEARCH) {
        viewModel.clearQuery()
        viewModel.hideSearch()
    }
    val snackbar = remember { SnackbarHostState() }

    val scrollScope = rememberCoroutineScope()
    var menuOpen by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<ShelfDialog>(ShelfDialog.None) }

    var relinkTarget by remember { mutableStateOf<String?>(null) }
    val relinkLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val bookId = relinkTarget
        relinkTarget = null
        if (bookId != null && uri != null) viewModel.relinkBook(bookId, uri.toString())
    }

    var coverTarget by remember { mutableStateOf<String?>(null) }
    val coverLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val bookId = coverTarget
        coverTarget = null
        if (bookId != null && uri != null) viewModel.replaceCover(bookId, uri.toString())
    }

    LaunchedEffect(state.message) {
        val message = state.message ?: return@LaunchedEffect
        snackbar.showSnackbar(message)
        viewModel.consumeMessage()
    }

    LaunchedEffect(state.selectionMode) { onSelectionModeChange(state.selectionMode) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(IReadColor.AppBackground),
    ) {
        Column(Modifier.fillMaxSize()) {
            if (state.selectionMode) {
                SelectionTopBar(
                    selectedCount = state.selectedBookIds.size,
                    totalCount = state.content.items.count { it is ShelfItem.BookCard },
                    allSelected = state.selectedBookIds.isNotEmpty() &&
                        state.selectedBookIds.size == state.content.items.count { it is ShelfItem.BookCard },
                    onExit = viewModel::exitSelection,
                    onSelectAll = viewModel::selectAll,
                    onClearSelection = viewModel::clearSelection,
                )
            } else {
                ShelfTopBar(

                    title = state.groupTitle ?: "书架",
                    showBack = state.groupFilter != null,
                    onBack = viewModel::closeGroup,
                    menuOpen = menuOpen,
                    onMenuOpenChange = { menuOpen = it },
                    onSearch = viewModel::showSearch,
                    onOpenImport = onOpenImport,
                    onOpenImportFolder = onOpenImportFolder,
                    onToggleViewMode = viewModel::toggleViewMode,
                    viewMode = state.viewMode,
                    totalBooks = state.content.matchCount,
                    categories = state.categories,
                    selectedCategoryId = state.selectedCategoryId,
                    onSelectCategory = viewModel::selectCategory,
                    sort = state.sort,
                    onSelectSort = viewModel::selectSort,
                    onEnterSelection = viewModel::enterSelectionMode,
                    onOpenManage = onOpenManage,
                )
            }

            if (state.relinking) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            CategoryChips(
                state = state,
                onSelect = viewModel::selectCategory,
                onCreate = { dialog = ShelfDialog.CreateCategory },
                onEdit = { dialog = ShelfDialog.EditCategory(it) },
                onEnterSelection = viewModel::enterSelectionMode,
            )

            if (state.searchVisible) {
                SearchBar(
                    query = state.query,
                    onQueryChange = viewModel::setQuery,
                    onClear = viewModel::clearQuery,
                    onClose = viewModel::hideSearch,
                    onSearch = viewModel::recordSearchIfNeeded,
                )
                if (state.query.isBlank()) {

                    SearchHistorySection(
                        history = state.searchHistory,
                        onPick = viewModel::applySearchHistory,
                        onRemove = viewModel::removeSearchHistory,
                        onClearAll = viewModel::clearSearchHistory,
                    )
                } else {

                    SearchResultHint(
                        matchCount = state.content.matchCount,
                        keyword = state.applyingQuery.ifBlank { state.query },
                    )
                }
            }

            val group = state.groupsInCategory.firstOrNull { it.id == state.groupFilter }
            if (group != null) {
                GroupContextBar(
                    group = group,
                    onEdit = { dialog = ShelfDialog.EditGroup(group.id) },
                )
            }

            val gridState = rememberLazyGridState()
            val listState = rememberLazyListState()

            rememberShelfFrameProbe(state.viewMode)

            val keyboard = LocalSoftwareKeyboardController.current

            LaunchedEffect(state.scrollTargetBookId, state.content.items) {
                val target = state.scrollTargetBookId ?: return@LaunchedEffect
                if (state.content.items.isEmpty()) return@LaunchedEffect
                fun indexOfTarget(): Int = scrollTargetIndex(state.content.items, target)
                val isGrid = state.viewMode == ShelfViewMode.GRID
                fun visible(at: Int): Boolean = if (isGrid) {
                    gridState.layoutInfo.visibleItemsInfo.any { it.index == at }
                } else {
                    listState.layoutInfo.visibleItemsInfo.any { it.index == at }
                }
                suspend fun scrollTo(at: Int) {
                    if (isGrid) gridState.scrollToItem(at) else listState.scrollToItem(at)
                }

                val index = indexOfTarget()
                if (index < 0) {

                    viewModel.consumeScrollTarget()
                    return@LaunchedEffect
                }
                val wasVisible = visible(index)
                if (!wasVisible) scrollTo(index)

                delay(SCROLL_TARGET_SETTLE_MS)
                val settled = indexOfTarget()
                if (settled >= 0 && settled != index && !visible(settled)) scrollTo(settled)

                viewModel.consumeScrollTarget()
            }

            val openBookFromShelf: (Book) -> Unit = { book ->

                if (!state.selectionMode) {
                    keyboard?.hide()

                    viewModel.requestScrollToBook(book.id)
                }
                handleBookClick(book, state, viewModel, onOpenBook) { dialog = it }
            }

            val openGroupInShelf: (String) -> Unit = { groupId -> viewModel.openGroup(groupId) }
            val longPressBookInShelf: (Book) -> Unit = { book ->
                handleBookLongPress(book, state, viewModel) { dialog = it }
            }
            val longPressGroupInShelf: (String) -> Unit = { groupId ->
                dialog = ShelfDialog.EditGroup(groupId)
            }

            Box(
                Modifier
                    .weight(1f)

                    .pointerInput(state.searchVisible) {
                        if (!state.searchVisible) return@pointerInput
                        detectTapGestures { keyboard?.hide() }
                    }
                    .pointerInput(state.selectionMode, state.selectedCategoryId, state.categories) {
                        var dragX = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { dragX = 0f },
                            onHorizontalDrag = { _, amount -> dragX += amount },
                            onDragEnd = {
                                val moved = if (dragX < 0f) -dragX else dragX
                                if (moved < 64.dp.toPx()) return@detectHorizontalDragGestures
                                if (state.selectionMode) {
                                    viewModel.exitSelection()
                                    return@detectHorizontalDragGestures
                                }
                                val list = state.categories
                                val index = list.indexOfFirst { it.id == state.selectedCategoryId }
                                if (index < 0) return@detectHorizontalDragGestures

                                val target = list.getOrNull(index + if (dragX < 0) 1 else -1)
                                if (target != null) viewModel.selectCategory(target.id)
                            },
                        )
                    },
            ) {

                when (shelfPhaseOf(state.content, state.searchVisible, state.booksLoaded)) {
                    ShelfPhase.NO_MATCH -> NoMatchHint(
                        query = state.applyingQuery,
                        onClear = viewModel::clearQuery,
                    )
                    ShelfPhase.LOADING -> ShelfLoading()
                    ShelfPhase.EMPTY -> EmptyShelf(
                        categoryName = state.categories.firstOrNull { it.id == state.selectedCategoryId }?.name,
                        onOpenImport = onOpenImport,
                    )
                    ShelfPhase.CONTENT -> if (state.viewMode == ShelfViewMode.GRID) {
                        ShelfGrid(
                            items = state.content.items,
                            selectionMode = state.selectionMode,
                            selectedIds = state.selectedBookIds,
                            onOpenBook = openBookFromShelf,
                            onOpenGroup = openGroupInShelf,
                            onLongPressBook = longPressBookInShelf,
                            onLongPressGroup = longPressGroupInShelf,
                            state = gridState,
                        )
                    } else {
                        ShelfList(
                            items = state.content.items,
                            selectionMode = state.selectionMode,
                            selectedIds = state.selectedBookIds,
                            onOpenBook = openBookFromShelf,
                            onOpenGroup = openGroupInShelf,
                            onLongPressBook = longPressBookInShelf,
                            onLongPressGroup = longPressGroupInShelf,
                            state = listState,
                        )
                    }
                }

                ShelfScrollAffordances(
                    isGrid = state.viewMode == ShelfViewMode.GRID,
                    selectionMode = state.selectionMode,
                    gridState = gridState,
                    listState = listState,
                    onBackToTop = {

                        scrollScope.launch {
                            if (state.viewMode == ShelfViewMode.GRID) gridState.scrollToItem(0)
                            else listState.scrollToItem(0)
                        }
                    },
                )
            }

            if (state.selectionMode) {
                SelectionActionBar(
                    enabled = state.selectedBookIds.isNotEmpty(),
                    onMoveToCategory = { dialog = ShelfDialog.MoveToCategory },
                    onMoveToGroup = { dialog = ShelfDialog.MoveToGroup },
                    onDelete = {
                        dialog = ShelfDialog.DeleteRecords(
                            bookIds = state.selectedBookIds.toList(),
                            fromSelection = true,
                        )
                    },
                )
            }
        }

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (state.selectionMode) 72.dp else 12.dp),
        )
    }

    ShelfDialogs(
        dialog = dialog,
        state = state,
        viewModel = viewModel,
        canTouchSourceFile = files != null,
        relinkAvailable = relink != null,
        openDialog = { dialog = it },
        onDismiss = { dialog = ShelfDialog.None },
        onRelinkSource = { bookId ->
            dialog = ShelfDialog.None
            relinkTarget = bookId

            relinkLauncher.launch(BOOK_MIME_TYPES)
        },
        onPickCover = { bookId ->
            dialog = ShelfDialog.None
            coverTarget = bookId
            coverLauncher.launch(IMAGE_MIME_TYPES)
        },
    )
}

internal fun handleBookClick(
    book: Book,
    state: ShelfUiState,
    viewModel: ShelfViewModel,
    onOpenBook: (String) -> Unit,
    openDialog: (ShelfDialog) -> Unit,
) {
    when {
        state.selectionMode -> viewModel.toggleBook(book.id)
        book.sourceState != SourceState.OK -> openDialog(ShelfDialog.InvalidSource(book.id, book.title))
        else -> onOpenBook(book.id)
    }
}

internal fun handleBookLongPress(
    book: Book,
    state: ShelfUiState,
    viewModel: ShelfViewModel,
    openDialog: (ShelfDialog) -> Unit,
) {
    if (state.selectionMode) viewModel.toggleBook(book.id) else openDialog(ShelfDialog.BookActions(book.id))
}

internal val CATEGORY_MENU_MAX_HEIGHT = 240.dp

internal const val MENU_CATEGORY_LIMIT = 12

internal val CHOICE_LIST_MAX_HEIGHT = 320.dp

internal val CategoryLabelSpacing = 1.sp

internal val ChipGap = 8.dp

internal val ChipHeight = 36.dp

internal val ChipMinWidth = 56.dp

internal val FAST_SCROLL_WIDTH_DP = 22.dp

internal fun currentCategoryName(state: ShelfUiState): String =
    state.categories.firstOrNull { it.id == state.selectedCategoryId }?.name ?: "图书"

@Composable
internal fun <T> ChoiceDialog(
    title: String,
    options: List<Pair<T, String>>,
    onDismiss: () -> Unit,
    onSelect: (T) -> Unit,
    createLabel: String? = null,
    onCreate: (() -> Unit)? = null,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = CHOICE_LIST_MAX_HEIGHT)
                    .verticalScroll(rememberScrollState()),
            ) {
                options.forEach { (value, label) ->

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { onSelect(value) }
                            .padding(vertical = IReadSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = IReadColor.TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "›",
                            style = MaterialTheme.typography.bodyLarge,
                            color = IReadColor.TextSecondary,
                        )
                    }
                }
                if (createLabel != null && onCreate != null) {
                    HorizontalDivider(color = IReadColor.Divider, thickness = 0.5.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onCreate() }
                            .padding(vertical = IReadSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlyphAdd(tint = IReadColor.Brand, modifier = Modifier.size(IReadIconSize.md))
                        Text(
                            text = createLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = IReadColor.Brand,
                            modifier = Modifier.padding(start = IReadSpacing.xs),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

internal val BOOK_MIME_TYPES = arrayOf("*/*")

internal val IMAGE_MIME_TYPES = arrayOf("image/*")

internal const val SCROLL_TARGET_SETTLE_MS = 180L

internal val SHELF_TOP_BAR_HEIGHT = 56.dp
