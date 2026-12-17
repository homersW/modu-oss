package com.iread.feature.bookshelf

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.iread.core.data.policy.ShelfPolicy
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.model.SourceState

@Composable
internal fun ShelfDialogs(
    dialog: ShelfDialog,
    state: ShelfUiState,
    viewModel: ShelfViewModel,
    canTouchSourceFile: Boolean,
    relinkAvailable: Boolean,
    openDialog: (ShelfDialog) -> Unit,
    onDismiss: () -> Unit,
    onRelinkSource: (String) -> Unit,
    onPickCover: (String) -> Unit,
) {
    when (dialog) {
        ShelfDialog.None -> Unit

        ShelfDialog.CreateCategory -> InputDialog(
            title = "新建分类",
            label = "分类名称",
            confirmLabel = "创建",
            onDismiss = onDismiss,
            onConfirm = { viewModel.createCategory(it); onDismiss() },
        )

        ShelfDialog.CreateCategoryAndMove -> InputDialog(
            title = "新建分类",
            label = "分类名称",
            confirmLabel = "创建并移入",
            hint = "创建后会把选中的 ${state.selectedBookIds.size} 本书一起移进去。",
            onDismiss = onDismiss,
            onConfirm = { viewModel.createCategoryAndMoveSelected(it); onDismiss() },
        )

        ShelfDialog.CreateGroupAndMove -> InputDialog(
            title = "新建分组",
            label = "分组名称",
            confirmLabel = "创建并移入",
            hint = "分组建在「${currentCategoryName(state)}」下，创建后会把选中的 " +
                "${state.selectedBookIds.size} 本书一起移进去。",
            onDismiss = onDismiss,
            onConfirm = { viewModel.createGroupAndMoveSelected(it); onDismiss() },
        )

        is ShelfDialog.DeleteCategory -> {
            val name = state.categories.firstOrNull { it.id == dialog.categoryId }?.name ?: "该分类"
            ConfirmDialog(
                title = "删除「$name」？",
                text = "书籍会迁回「图书」并清除所属分组，该分类下的分组也会被删除。",
                confirmLabel = "删除",
                destructive = true,
                onDismiss = onDismiss,
                onConfirm = { viewModel.deleteCategory(dialog.categoryId); onDismiss() },
            )
        }

        is ShelfDialog.EditCategory -> {
            val category = state.categories.firstOrNull { it.id == dialog.categoryId }
            if (category == null) {
                onDismiss()
                return
            }
            val ordered = state.categories.map { it.id }
            val index = ordered.indexOf(category.id)

            val floor = if (ShelfPolicy.DEFAULT_CATEGORY_ID in ordered) 1 else 0
            EditActionSheet(
                title = "分类「${category.name}」",
                canMoveUp = index > floor,
                canMoveDown = index in 0 until ordered.lastIndex,
                onDismiss = onDismiss,
                onRename = { openDialog(ShelfDialog.RenameCategory(category.id, category.name)) },
                onMoveUp = { viewModel.moveCategory(category.id, -1); onDismiss() },
                onMoveDown = { viewModel.moveCategory(category.id, 1); onDismiss() },
                onDelete = { openDialog(ShelfDialog.DeleteCategory(category.id)) },
            )
        }

        is ShelfDialog.RenameCategory -> InputDialog(
            title = "重命名分类",
            label = "分类名称",
            confirmLabel = "保存",
            initial = dialog.current,
            onDismiss = onDismiss,
            onConfirm = { viewModel.renameCategory(dialog.categoryId, it); onDismiss() },
        )

        is ShelfDialog.EditGroup -> {
            val group = state.groupsInCategory.firstOrNull { it.id == dialog.groupId }
            if (group == null) {
                onDismiss()
                return
            }
            val ordered = state.groupsInCategory.map { it.id }
            val index = ordered.indexOf(group.id)
            EditActionSheet(
                title = "分组「${group.name}」",
                canMoveUp = index > 0,
                canMoveDown = index in 0 until ordered.lastIndex,
                onDismiss = onDismiss,
                onRename = { openDialog(ShelfDialog.RenameGroup(group.id, group.name)) },
                onMoveUp = { viewModel.moveGroup(group.id, -1); onDismiss() },
                onMoveDown = { viewModel.moveGroup(group.id, 1); onDismiss() },
                onDelete = { openDialog(ShelfDialog.DeleteGroup(group.id)) },
            )
        }

        is ShelfDialog.RenameGroup -> InputDialog(
            title = "重命名分组",
            label = "分组名称",
            confirmLabel = "保存",
            initial = dialog.current,
            onDismiss = onDismiss,
            onConfirm = { viewModel.renameGroup(dialog.groupId, it); onDismiss() },
        )

        is ShelfDialog.DeleteGroup -> {
            val name = state.groupsInCategory.firstOrNull { it.id == dialog.groupId }?.name ?: "该分组"
            ConfirmDialog(
                title = "删除分组「$name」？",
                text = "组里的 ${state.groupsInCategory.firstOrNull { it.id == dialog.groupId }?.memberCount ?: 0} 本书会留在原分类里，只删掉分组本身。",
                confirmLabel = "删除分组",
                destructive = true,
                onDismiss = onDismiss,
                onConfirm = { viewModel.deleteGroup(dialog.groupId); onDismiss() },
            )
        }

        is ShelfDialog.DeleteRecords -> DeleteConfirmDialog(
            bookCount = dialog.bookIds.size,
            alsoDeleteSource = dialog.alsoDeleteSource,

            canDeleteSource = canTouchSourceFile,
            onToggleDeleteSource = { openDialog(dialog.copy(alsoDeleteSource = it)) },
            onConfirm = {
                if (dialog.fromSelection) {
                    viewModel.deleteSelected(dialog.alsoDeleteSource)
                } else {
                    dialog.bookIds.firstOrNull()?.let { viewModel.deleteBook(it, dialog.alsoDeleteSource) }
                }
                onDismiss()
            },
            onDismiss = onDismiss,
        )

        is ShelfDialog.InvalidSource -> InvalidSourceDialog(
            title = dialog.title,
            relinkAvailable = relinkAvailable,
            onDismiss = onDismiss,
            onRelink = { onRelinkSource(dialog.bookId) },
            onRemoveRecord = { viewModel.deleteBook(dialog.bookId); onDismiss() },
        )

        ShelfDialog.MoveToCategory -> ChoiceDialog(
            title = "移动到分类",
            options = state.categories.map { it.id to it.name },
            onDismiss = onDismiss,
            onSelect = { viewModel.moveSelectedToCategory(it); onDismiss() },
            createLabel = "新建分类并移入",
            onCreate = { openDialog(ShelfDialog.CreateCategoryAndMove) },
        )

        ShelfDialog.MoveToGroup -> {
            val options: List<Pair<String?, String>> = buildList {
                add(null to "移出分组")
                state.groupsInCategory.forEach { add(it.id to it.name) }
            }
            ChoiceDialog(
                title = "移动到分组",
                options = options,
                onDismiss = onDismiss,
                onSelect = { viewModel.moveSelectedToGroup(it); onDismiss() },
                createLabel = "新建分组并移入",
                onCreate = { openDialog(ShelfDialog.CreateGroupAndMove) },
            )
        }

        is ShelfDialog.BookActions -> {
            val book = state.bookById(dialog.bookId)
            if (book == null) {
                onDismiss()
                return
            }
            BookActionSheet(
                book = book,

                canReadSourceFile = canTouchSourceFile && book.sourceState == SourceState.OK,
                onDismiss = onDismiss,
                onDetail = { openDialog(ShelfDialog.BookDetail(book.id)) },
                onRename = { openDialog(ShelfDialog.RenameBook(book.id)) },
                onShare = { viewModel.shareBook(book); onDismiss() },
                onMoveToCategory = { openDialog(ShelfDialog.BookMoveToCategory(book.id)) },
                onMoveToGroup = { openDialog(ShelfDialog.BookMoveToGroup(book.id)) },
                onPickCover = { onPickCover(book.id) },
                onResetCover = {
                    viewModel.resetCover(book.id)
                    onDismiss()
                },
                onTogglePin = { viewModel.togglePin(book); onDismiss() },
                onEnterSelection = { viewModel.enterSelection(book.id); onDismiss() },
                onDelete = { openDialog(ShelfDialog.DeleteRecords(listOf(book.id), fromSelection = false)) },
            )
        }

        is ShelfDialog.BookDetail -> {
            val book = state.bookById(dialog.bookId)
            if (book == null) {
                onDismiss()
                return
            }
            BookDetailDialog(
                book = book,
                categoryName = state.categories.firstOrNull { it.id == book.categoryId }?.name,
                groupName = state.groupsInCategory.firstOrNull { it.id == book.groupId }?.name,
                onDismiss = onDismiss,
            )
        }

        is ShelfDialog.RenameBook -> {
            val book = state.bookById(dialog.bookId)
            if (book == null) {
                onDismiss()
                return
            }
            InputDialog(
                title = "修改书名",
                label = "书名",
                confirmLabel = "保存",
                initial = book.title,
                onDismiss = onDismiss,
                onConfirm = { viewModel.renameBook(book, it); onDismiss() },
            )
        }

        is ShelfDialog.BookMoveToCategory -> ChoiceDialog(
            title = "移动到分类",
            options = state.categories.map { it.id to it.name },
            onDismiss = onDismiss,
            onSelect = { viewModel.moveBookToCategory(dialog.bookId, it); onDismiss() },
            createLabel = "新建分类并移入",
            onCreate = { openDialog(ShelfDialog.BookCreateCategoryAndMove(dialog.bookId)) },
        )

        is ShelfDialog.BookCreateCategoryAndMove -> InputDialog(
            title = "新建分类",
            label = "分类名称",
            confirmLabel = "创建并移入",
            hint = "创建后会把这本书一起移进去。",
            onDismiss = onDismiss,
            onConfirm = { viewModel.createCategoryAndMoveBook(dialog.bookId, it); onDismiss() },
        )

        is ShelfDialog.BookMoveToGroup -> {

            val groups = state.groupsInCategory
            val options: List<Pair<String?, String>> = buildList {
                add(null to "移出分组")
                groups.forEach { add(it.id to it.name) }
            }
            ChoiceDialog(
                title = if (groups.isEmpty()) "当前分类还没有分组" else "移动到分组",
                options = options,
                onDismiss = onDismiss,
                onSelect = { viewModel.moveBookToGroup(dialog.bookId, it); onDismiss() },
                createLabel = "新建分组并移入",
                onCreate = { openDialog(ShelfDialog.BookCreateGroupAndMove(dialog.bookId)) },
            )
        }

        is ShelfDialog.BookCreateGroupAndMove -> InputDialog(
            title = "新建分组",
            label = "分组名称",
            confirmLabel = "创建并移入",
            hint = "分组建在「${currentCategoryName(state)}」下，创建后会把这本书一起移进去。",
            onDismiss = onDismiss,
            onConfirm = { viewModel.createGroupAndMoveBook(dialog.bookId, it); onDismiss() },
        )
    }
}

@Composable
internal fun InvalidSourceDialog(
    title: String,
    relinkAvailable: Boolean,
    onDismiss: () -> Unit,
    onRelink: () -> Unit,
    onRemoveRecord: () -> Unit,
) {
    val removeButton: @Composable () -> Unit = {
        TextButton(
            onClick = onRemoveRecord,
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) { Text("移除记录") }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Text(
                if (relinkAvailable) {
                    "源文件已失效，无法打开正文。\n\n" +
                        "重新选择这个文件在设备上的新位置就能继续读：章节会按新文件重建，" +
                        "阅读进度、书签与笔记仍保留在这条记录里。\n\n" +
                        "也可以只移除书架记录 —— 源文件不会被删除。"
                } else {
                    "源文件已失效，无法打开正文。可以移除这条记录 —— 源文件不会被删除。"
                },
            )
        },
        confirmButton = {
            if (relinkAvailable) {
                TextButton(onClick = onRelink) { Text("重新选择文件") }
            } else {
                removeButton()
            }
        },
        dismissButton = {
            Row {
                if (relinkAvailable) removeButton()
                TextButton(onClick = onDismiss) { Text("取消") }
            }
        },
    )
}

@Composable
internal fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    destructive: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = if (destructive) {
                    ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                } else {
                    ButtonDefaults.textButtonColors()
                },
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
internal fun InputDialog(
    title: String,
    label: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    initial: String = "",
    hint: String? = null,
) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    label = { Text(label) },
                )
                if (hint != null) {
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = IReadColor.TextSecondary,
                        modifier = Modifier.padding(top = IReadSpacing.sm),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(text) }, enabled = text.isNotBlank()) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

internal sealed interface ShelfDialog {
    data object None : ShelfDialog
    data object CreateCategory : ShelfDialog

    data object CreateCategoryAndMove : ShelfDialog
    data object CreateGroupAndMove : ShelfDialog
    data class DeleteCategory(val categoryId: String) : ShelfDialog
    data class EditCategory(val categoryId: String) : ShelfDialog
    data class RenameCategory(val categoryId: String, val current: String) : ShelfDialog
    data class EditGroup(val groupId: String) : ShelfDialog
    data class RenameGroup(val groupId: String, val current: String) : ShelfDialog
    data class DeleteGroup(val groupId: String) : ShelfDialog
    data class InvalidSource(val bookId: String, val title: String) : ShelfDialog
    data object MoveToCategory : ShelfDialog
    data object MoveToGroup : ShelfDialog

    data class BookActions(val bookId: String) : ShelfDialog
    data class BookDetail(val bookId: String) : ShelfDialog
    data class RenameBook(val bookId: String) : ShelfDialog
    data class BookMoveToCategory(val bookId: String) : ShelfDialog
    data class BookMoveToGroup(val bookId: String) : ShelfDialog
    data class BookCreateCategoryAndMove(val bookId: String) : ShelfDialog
    data class BookCreateGroupAndMove(val bookId: String) : ShelfDialog

    data class DeleteRecords(
        val bookIds: List<String>,
        val fromSelection: Boolean,
        val alsoDeleteSource: Boolean = false,
    ) : ShelfDialog
}
