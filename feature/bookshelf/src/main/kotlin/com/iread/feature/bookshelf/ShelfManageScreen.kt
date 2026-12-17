package com.iread.feature.bookshelf

import com.iread.core.designsystem.component.GlyphMore
import com.iread.core.designsystem.component.GlyphAdd
import com.iread.core.designsystem.component.GlyphBack
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.iread.core.data.repo.BookRepository
import com.iread.core.data.repo.ShelfRepository
import com.iread.core.designsystem.component.IReadGroupCard
import com.iread.core.designsystem.component.StyleRow
import com.iread.core.designsystem.theme.IReadSettingsFeedback
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadIconSize
import com.iread.core.designsystem.token.IReadSize
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadType

@Composable
fun ShelfManageScreen(
    shelf: ShelfRepository,
    books: BookRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ShelfManageViewModel = viewModel(factory = ShelfManageViewModel.factory(shelf, books)),
) {
    val state by viewModel.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    var dialog by remember { mutableStateOf<ManageDialog>(ManageDialog.None) }
    var menuTarget by remember { mutableStateOf<ManageTarget?>(null) }
    var categoryPickerOpen by remember { mutableStateOf(false) }

    LaunchedEffect(state.message) {
        val text = state.message ?: return@LaunchedEffect
        snackbar.showSnackbar(text)
        viewModel.consumeMessage()
    }

    IReadSettingsFeedback {
        Box(modifier = modifier.fillMaxSize().background(IReadColor.AppBackground)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IReadSize.topBar)
                        .padding(horizontal = IReadSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack, modifier = Modifier.size(IReadSize.minTouchTarget)) {
                        GlyphBack(contentDescription = "返回", tint = IReadColor.TextPrimary)
                    }
                    Text("分类与分组", style = IReadType.PageTitle, color = IReadColor.TextPrimary)
                }

                Spacer(Modifier.height(IReadSpacing.sm))

                ManageCard(title = "分类", actionLabel = "新建分类", onAction = { dialog = ManageDialog.CreateCategory }) {
                    state.categories.forEachIndexed { index, category ->
                        val count = state.bookCountByCategory[category.id] ?: 0
                        val target = ManageTarget.Category(
                            id = category.id,
                            name = category.name,
                            bookCount = count,
                            canMoveUp = !category.isDefault && index > 1,
                            canMoveDown = !category.isDefault && index < state.categories.lastIndex,
                        )
                        ManageRow(
                            title = category.name,
                            subtitle = if (category.isDefault) "默认分类 · 不可改名或删除" else "$count 本",
                            target = if (category.isDefault) null else target,
                            menuOpen = menuTarget == target,
                            onMenuOpen = { menuTarget = target },
                            onMenuDismiss = { menuTarget = null },
                            onRename = { dialog = ManageDialog.RenameCategory(category.id, category.name) },
                            onMoveUp = { viewModel.moveCategory(category.id, -1) },
                            onMoveDown = { viewModel.moveCategory(category.id, 1) },
                            onDelete = { dialog = ManageDialog.DeleteCategory(category.id, category.name, count) },
                        )
                    }
                    if (state.categories.size <= 1) {
                        ManageHint("还没有自建分类。点右上角「新建分类」加一个，书可以按题材分开放。")
                    }
                }

                Spacer(Modifier.height(IReadSpacing.lg))

                ManageCard(
                    title = "分组",
                    actionLabel = "新建分组",
                    onAction = { dialog = ManageDialog.CreateGroup },
                    header = {
                        Box {
                            TextButton(onClick = { categoryPickerOpen = true }) {
                                Text(
                                    "分类：${state.selectedCategoryName} ▾",
                                    style = IReadType.Body,
                                    color = IReadColor.Brand,
                                )
                            }
                            DropdownMenu(
                                expanded = categoryPickerOpen,
                                onDismissRequest = { categoryPickerOpen = false },
                            ) {
                                state.categories.forEach { category ->
                                    DropdownMenuItem(
                                        text = { Text(category.name, style = IReadType.Body) },
                                        onClick = {
                                            categoryPickerOpen = false
                                            viewModel.selectCategory(category.id)
                                        },
                                    )
                                }
                            }
                        }
                    },
                ) {
                    state.groups.forEachIndexed { index, group ->
                        val target = ManageTarget.Group(
                            id = group.id,
                            name = group.name,
                            memberCount = group.memberCount,
                            canMoveUp = index > 0,
                            canMoveDown = index < state.groups.lastIndex,
                        )
                        ManageRow(
                            title = group.name,
                            subtitle = "${group.memberCount} 本",
                            target = target,
                            menuOpen = menuTarget == target,
                            onMenuOpen = { menuTarget = target },
                            onMenuDismiss = { menuTarget = null },
                            onRename = { dialog = ManageDialog.RenameGroup(group.id, group.name) },
                            onMoveUp = { viewModel.moveGroup(group.id, -1) },
                            onMoveDown = { viewModel.moveGroup(group.id, 1) },
                            onDelete = { dialog = ManageDialog.DeleteGroup(group.id, group.name, group.memberCount) },
                        )
                    }
                    if (state.groups.isEmpty()) {
                        ManageHint("「${state.selectedCategoryName}」下还没有分组。分组可以把同一套书、同一个系列收在一起。")
                    }
                }

                Spacer(Modifier.height(IReadSpacing.xxl))
            }
            SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter))
        }
    }

    when (val current = dialog) {
        ManageDialog.None -> Unit
        is ManageDialog.CreateCategory, is ManageDialog.RenameCategory -> ManageNameDialog(
            title = if (current is ManageDialog.CreateCategory) "新建分类" else "重命名分类",
            initial = (current as? ManageDialog.RenameCategory)?.current.orEmpty(),
            onDismiss = { dialog = ManageDialog.None },
            onConfirm = { name ->
                when (current) {
                    is ManageDialog.CreateCategory -> viewModel.createCategory(name)
                    is ManageDialog.RenameCategory -> viewModel.renameCategory(current.id, name)
                    else -> Unit
                }
            },
        )
        is ManageDialog.CreateGroup, is ManageDialog.RenameGroup -> ManageNameDialog(
            title = if (current is ManageDialog.CreateGroup) "新建分组" else "重命名分组",
            initial = (current as? ManageDialog.RenameGroup)?.current.orEmpty(),
            hint = "将建在「${state.selectedCategoryName}」下",
            onDismiss = { dialog = ManageDialog.None },
            onConfirm = { name ->
                when (current) {
                    is ManageDialog.CreateGroup -> viewModel.createGroup(name)
                    is ManageDialog.RenameGroup -> viewModel.renameGroup(current.id, name)
                    else -> Unit
                }
            },
        )
        is ManageDialog.DeleteCategory -> AlertDialog(
            onDismissRequest = { dialog = ManageDialog.None },
            title = { Text("删除分类「${current.name}」？", style = IReadType.CardTitle) },
            text = {
                Text(
                    "分类下 ${current.bookCount} 本书将移至「图书」，其下分组一并删除。书本身不会删除。",
                    style = IReadType.Body,
                    color = IReadColor.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    dialog = ManageDialog.None
                    viewModel.deleteCategory(current.id)
                }) { Text("删除", color = IReadColor.Danger) }
            },
            dismissButton = {
                TextButton(onClick = { dialog = ManageDialog.None }) { Text("取消") }
            },
        )
        is ManageDialog.DeleteGroup -> AlertDialog(
            onDismissRequest = { dialog = ManageDialog.None },
            title = { Text("删除分组「${current.name}」？", style = IReadType.CardTitle) },
            text = {
                Text(
                    "${current.memberCount} 本书会移出分组，仍留在「${state.selectedCategoryName}」里；书本身不会删除。",
                    style = IReadType.Body,
                    color = IReadColor.TextSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    dialog = ManageDialog.None
                    viewModel.deleteGroup(current.id)
                }) { Text("删除", color = IReadColor.Danger) }
            },
            dismissButton = {
                TextButton(onClick = { dialog = ManageDialog.None }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun ManageCard(
    title: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    header: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = IReadSpacing.screenHorizontal)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = IReadType.Caption.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
                color = IReadColor.TextSecondary,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = IReadSpacing.xxs, bottom = IReadSpacing.sm),
            )
            TextButton(onClick = onAction) {
                GlyphAdd(tint = IReadColor.Brand, modifier = Modifier.size(IReadIconSize.sm))
                Text(actionLabel, style = IReadType.Caption, color = IReadColor.Brand)
            }
        }
        IReadGroupCard(
            contentPadding = PaddingValues(horizontal = IReadSpacing.lg, vertical = IReadSpacing.sm),
        ) {
            if (header != null) {
                header()
                HorizontalDivider(color = IReadColor.Divider, thickness = 0.5.dp)
            }
            content()
        }
    }
}

@Composable
private fun ColumnScope.ManageHint(text: String) {
    Text(
        text = text,
        style = IReadType.Caption,
        color = IReadColor.TextSecondary,
        modifier = Modifier.padding(vertical = IReadSpacing.md),
    )
}

@Composable
private fun ManageRow(
    title: String,
    subtitle: String,
    target: ManageTarget?,
    menuOpen: Boolean,
    onMenuOpen: () -> Unit,
    onMenuDismiss: () -> Unit,
    onRename: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = StyleRow.height)
            .padding(vertical = IReadSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = IReadSpacing.md)) {
            Text(title, style = IReadType.Body, color = IReadColor.TextPrimary, maxLines = 1)
            Spacer(Modifier.height(IReadSpacing.xxs))
            Text(subtitle, style = IReadType.Caption, color = IReadColor.TextSecondary)
        }
        if (target != null) {
            Box {
                IconButton(onClick = onMenuOpen, modifier = Modifier.size(IReadSize.minTouchTarget)) {
                    GlyphMore(
                        contentDescription = "$title 的更多操作",
                        tint = IReadColor.TextSecondary,
                        modifier = Modifier.size(IReadIconSize.md),
                    )
                }
                ManageActions(
                    expanded = menuOpen,
                    target = target,
                    onDismiss = onMenuDismiss,
                    onRename = { onMenuDismiss(); onRename() },
                    onMoveUp = { onMenuDismiss(); onMoveUp() },
                    onMoveDown = { onMenuDismiss(); onMoveDown() },
                    onDelete = { onMenuDismiss(); onDelete() },
                )
            }
        }
    }
}

@Composable
private fun ManageActions(
    expanded: Boolean,
    target: ManageTarget,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(text = { Text("重命名") }, onClick = onRename)
        if (target.canMoveUp) {
            DropdownMenuItem(text = { Text("前移") }, onClick = onMoveUp)
        }
        if (target.canMoveDown) {
            DropdownMenuItem(text = { Text("后移") }, onClick = onMoveDown)
        }
        HorizontalDivider(color = IReadColor.Divider, thickness = 0.5.dp)
        DropdownMenuItem(
            text = { Text("删除", color = IReadColor.Danger) },
            onClick = onDelete,
        )
    }
}

@Composable
private fun ManageNameDialog(
    title: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    hint: String? = null,
) {
    var name by remember(initial) { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = IReadType.CardTitle) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("名称") },
                )
                if (hint != null) {
                    Text(
                        hint,
                        style = IReadType.Caption,
                        color = IReadColor.TextSecondary,
                        modifier = Modifier.padding(top = IReadSpacing.sm),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onDismiss(); onConfirm(name.trim()) },
            ) { Text("确定", color = IReadColor.Brand) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

private sealed interface ManageTarget {
    val canMoveUp: Boolean
    val canMoveDown: Boolean

    data class Category(
        val id: String,
        val name: String,
        val bookCount: Int,
        override val canMoveUp: Boolean,
        override val canMoveDown: Boolean,
    ) : ManageTarget

    data class Group(
        val id: String,
        val name: String,
        val memberCount: Int,
        override val canMoveUp: Boolean,
        override val canMoveDown: Boolean,
    ) : ManageTarget
}

private sealed interface ManageDialog {
    data object None : ManageDialog
    data object CreateCategory : ManageDialog
    data object CreateGroup : ManageDialog
    data class RenameCategory(val id: String, val current: String) : ManageDialog
    data class RenameGroup(val id: String, val current: String) : ManageDialog
    data class DeleteCategory(val id: String, val name: String, val bookCount: Int) : ManageDialog
    data class DeleteGroup(val id: String, val name: String, val memberCount: Int) : ManageDialog
}
