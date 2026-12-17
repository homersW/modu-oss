package com.iread.feature.bookshelf

import com.iread.core.designsystem.component.GlyphChevronDown
import com.iread.core.designsystem.component.GlyphChevronUp
import com.iread.core.designsystem.component.GlyphCheck
import com.iread.core.designsystem.component.GlyphBack
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.iread.core.designsystem.component.GlyphClose
import com.iread.core.designsystem.component.GlyphGridView
import com.iread.core.designsystem.component.GlyphListView
import com.iread.core.designsystem.component.GlyphMenu
import com.iread.core.designsystem.component.GlyphSearch
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadRadius
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadType
import com.iread.core.designsystem.token.IReadIconSize
import com.iread.core.model.Category
import com.iread.core.model.Group

@Composable
internal fun ShelfTopBar(
    title: String,
    showBack: Boolean,
    onBack: () -> Unit,
    menuOpen: Boolean,
    onMenuOpenChange: (Boolean) -> Unit,
    onSearch: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenImportFolder: (() -> Unit)?,
    onToggleViewMode: () -> Unit,
    viewMode: ShelfViewMode,

    totalBooks: Int,
    categories: List<Category>,
    selectedCategoryId: String,
    onSelectCategory: (String) -> Unit,
    sort: ShelfSort,
    onSelectSort: (ShelfSort) -> Unit,
    onEnterSelection: () -> Unit,

    onOpenManage: () -> Unit,
) {

    var sortExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(IReadColor.AppBackground),
    ) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(SHELF_TOP_BAR_HEIGHT)
            .padding(horizontal = IReadSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            IconButton(
                onClick = { if (showBack) onBack() else onMenuOpenChange(true) },
                modifier = Modifier.semantics {
                    contentDescription = if (showBack) "返回分类" else "书架菜单"
                },
            ) {
                if (showBack) {
                    GlyphBack(tint = IReadColor.TextPrimary)
                } else {

                    GlyphMenu(tint = IReadColor.TextPrimary)
                }
            }

            DropdownMenu(
                expanded = menuOpen && !showBack,
                onDismissRequest = { onMenuOpenChange(false); sortExpanded = false },

                shape = RoundedCornerShape(18.dp),
                containerColor = IReadColor.ContentCard,
                modifier = Modifier.widthIn(min = 280.dp, max = 300.dp),
            ) {

                Column(modifier = Modifier.padding(horizontal = IReadSpacing.lg, vertical = IReadSpacing.md)) {
                    Text("墨读", style = IReadType.CardTitle.copy(fontSize = 16.sp), color = IReadColor.TextPrimary)
                    Text(
                        text = "私人书房 · 完全离线",
                        style = IReadType.Caption,
                        color = IReadColor.TextSecondary,
                        modifier = Modifier.padding(top = 1.dp),
                    )
                    Text(
                        text = "本地书库 · 共 $totalBooks 本",
                        style = IReadType.Caption.copy(fontSize = 11.sp),
                        color = IReadColor.TextSecondary.copy(alpha = 0.8f),
                        modifier = Modifier.padding(top = 1.dp),
                    )
                }
                HorizontalDivider(color = IReadColor.Divider, thickness = 0.5.dp)

                Column(modifier = Modifier.padding(horizontal = IReadSpacing.md, vertical = IReadSpacing.sm)) {
                    categories.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(bottom = IReadSpacing.xs),
                            horizontalArrangement = Arrangement.spacedBy(IReadSpacing.xs),
                        ) {
                            pair.forEach { category ->
                                val isCurrent = category.id == selectedCategoryId
                                val shape = RoundedCornerShape(IReadRadius.md)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp)
                                        .clip(shape)
                                        .background(if (isCurrent) IReadColor.BrandSoft else IReadColor.AppBackground)
                                        .border(
                                            width = 1.dp,
                                            color = if (isCurrent) IReadColor.Brand.copy(alpha = 0.5f) else IReadColor.Divider,
                                            shape = shape,
                                        )
                                        .clickable {
                                            onSelectCategory(category.id)
                                            onMenuOpenChange(false)
                                        },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = category.name,
                                        style = IReadType.Caption.copy(fontSize = 12.sp),
                                        color = if (isCurrent) IReadColor.Brand else IReadColor.TextPrimary,
                                        maxLines = 1,
                                    )
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
                HorizontalDivider(color = IReadColor.Divider, thickness = 0.5.dp)

                if (categories.isNotEmpty()) {
                    Column(
                        modifier = Modifier
                            .heightIn(max = CATEGORY_MENU_MAX_HEIGHT)
                            .verticalScroll(rememberScrollState()),
                    ) {

                        categories.take(MENU_CATEGORY_LIMIT).forEach { category ->
                            val selected = category.id == selectedCategoryId
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = category.name,
                                        style = IReadType.Body,
                                        color = if (selected) IReadColor.Brand else IReadColor.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },

                                trailingIcon = if (selected) {
                                    {
                                        GlyphCheck(
                                            contentDescription = "当前分类",
                                            tint = IReadColor.Brand,
                                            modifier = Modifier.size(IReadIconSize.md),
                                        )
                                    }
                                } else {
                                    null
                                },
                                onClick = {
                                    onMenuOpenChange(false)
                                    if (!selected) onSelectCategory(category.id)
                                },
                            )
                        }
                    }
                    HorizontalDivider(color = IReadColor.Divider, thickness = 0.5.dp)
                }

                DropdownMenuItem(
                    text = { Text("导入文件") },
                    onClick = { onMenuOpenChange(false); onOpenImport() },
                )
                if (onOpenImportFolder != null) {
                    DropdownMenuItem(
                        text = { Text("导入文件夹") },
                        onClick = { onMenuOpenChange(false); onOpenImportFolder() },
                    )
                }

                HorizontalDivider(color = IReadColor.Divider, thickness = 0.5.dp)

                DropdownMenuItem(
                    text = { Text("排序：${sort.label}") },
                    trailingIcon = {
                        if (sortExpanded) {
                            GlyphChevronUp(tint = IReadColor.TextSecondary)
                        } else {
                            GlyphChevronDown(tint = IReadColor.TextSecondary)
                        }
                    },
                    onClick = { sortExpanded = !sortExpanded },
                )
                if (sortExpanded) {
                    ShelfSort.entries.forEach { option ->
                        val selected = option == sort
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = option.label,
                                    style = IReadType.Body,
                                    color = if (selected) IReadColor.Brand else IReadColor.TextPrimary,
                                    modifier = Modifier.padding(start = IReadSpacing.lg),
                                )
                            },
                            onClick = {
                                onMenuOpenChange(false)
                                sortExpanded = false
                                if (!selected) onSelectSort(option)
                            },
                        )
                    }
                }

                HorizontalDivider(color = IReadColor.Divider, thickness = 0.5.dp)

                DropdownMenuItem(
                    text = { Text("编辑 / 多选") },
                    onClick = { onMenuOpenChange(false); onEnterSelection() },
                )

                HorizontalDivider(color = IReadColor.Divider, thickness = 0.5.dp)

                DropdownMenuItem(
                    text = { Text("分类与分组管理") },
                    onClick = { onMenuOpenChange(false); onOpenManage() },
                )

            }
        }

        Text(
            text = title,

            style = IReadType.PageTitle,
            color = IReadColor.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(start = IReadSpacing.xs),
        )

        IconButton(
            onClick = onSearch,
            modifier = Modifier.semantics { contentDescription = "搜索" },
        ) {
            GlyphSearch(tint = IReadColor.TextPrimary)
        }

        IconButton(
            onClick = onToggleViewMode,
            modifier = Modifier.semantics {
                contentDescription = if (viewMode == ShelfViewMode.GRID) "切换到列表视图" else "切换到网格视图"
            },
        ) {

            if (viewMode == ShelfViewMode.GRID) {
                GlyphListView(tint = IReadColor.TextPrimary)
            } else {
                GlyphGridView(tint = IReadColor.TextPrimary)
            }
        }

    }
        HorizontalDivider(color = IReadColor.Divider, thickness = 0.5.dp)
    }
}

@Composable
internal fun SelectionTopBar(
    selectedCount: Int,

    totalCount: Int,
    allSelected: Boolean,
    onExit: () -> Unit,
    onSelectAll: () -> Unit,
    onClearSelection: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(SHELF_TOP_BAR_HEIGHT)
            .padding(horizontal = IReadSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = onExit,
            modifier = Modifier.semantics { contentDescription = "退出多选" },
        ) {
            GlyphClose(tint = IReadColor.TextPrimary)
        }
        Text(
            text = "已选 $selectedCount / $totalCount",

            style = IReadType.PageTitle,
            color = IReadColor.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = if (allSelected) onClearSelection else onSelectAll) {
            Text(if (allSelected) "取消全选" else "全选")
        }
        TextButton(onClick = onExit) { Text("完成") }
    }
}

@Composable
internal fun GroupContextBar(group: Group, onEdit: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = IReadSpacing.screenHorizontal, end = IReadSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "分组：${group.name}",
            style = MaterialTheme.typography.bodyMedium,
            color = IReadColor.TextPrimary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "${group.memberCount} 本",
            style = MaterialTheme.typography.bodySmall,
            color = IReadColor.TextSecondary,
        )

        TextButton(onClick = onEdit) { Text("编辑") }
    }
}

@Composable
internal fun SelectionActionBar(
    enabled: Boolean,
    onMoveToCategory: () -> Unit,
    onMoveToGroup: () -> Unit,
    onDelete: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(SHELF_TOP_BAR_HEIGHT)
            .background(IReadColor.ContentCard)
            .padding(horizontal = IReadSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        TextButton(onClick = onMoveToCategory, enabled = enabled) { Text("移动到分类") }
        TextButton(onClick = onMoveToGroup, enabled = enabled) { Text("移动到分组") }
        TextButton(
            onClick = onDelete,
            enabled = enabled,
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        ) { Text("删除记录") }
    }
}
