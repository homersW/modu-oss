package com.iread.feature.bookshelf

import com.iread.core.designsystem.token.IReadType
import com.iread.core.designsystem.component.GlyphArrowDown
import com.iread.core.designsystem.component.GlyphArrowUp
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import com.iread.core.designsystem.component.GlyphClose
import androidx.compose.ui.graphics.Color
import com.iread.core.designsystem.component.GlyphDelete
import com.iread.core.designsystem.component.GlyphChecklist
import com.iread.core.designsystem.component.GlyphStar
import com.iread.core.designsystem.component.GlyphImage
import com.iread.core.designsystem.component.GlyphFolder
import com.iread.core.designsystem.component.GlyphMove
import com.iread.core.designsystem.component.GlyphShare
import com.iread.core.designsystem.component.GlyphEdit
import com.iread.core.designsystem.component.GlyphInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadSize
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadSheetShape
import com.iread.core.designsystem.token.IReadIconSize
import com.iread.core.model.Book
import com.iread.core.model.BookFormat
import com.iread.core.model.ReadState
import com.iread.core.model.SearchHistoryItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BookActionSheet(
    book: Book,

    canReadSourceFile: Boolean,
    onDismiss: () -> Unit,
    onDetail: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onMoveToCategory: () -> Unit,
    onMoveToGroup: () -> Unit,
    onPickCover: () -> Unit,

    onResetCover: () -> Unit = {},
    onTogglePin: () -> Unit,
    onEnterSelection: () -> Unit,
    onDelete: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = IReadColor.ContentCard,
        shape = IReadSheetShape,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = IReadSpacing.lg)) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = IReadSpacing.xl)) {
                Text(
                    text = book.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = IReadColor.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = buildString {
                        append(if (book.format == BookFormat.EPUB) "EPUB" else "TXT")
                        if (book.fileSize > 0) append(" · ").append(formatFileSize(book.fileSize))
                        if (book.chapterCount > 0) append(" · ${book.chapterCount} 章")
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = IReadColor.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(IReadSpacing.sm))
            HorizontalDivider(color = IReadColor.Divider, thickness = 0.5.dp)

            ActionRow({ c -> GlyphInfo(tint = c, modifier = Modifier.size(IReadIconSize.lg)) }, "查看详情", onDetail)

            ActionRow({ c -> GlyphEdit(tint = c, modifier = Modifier.size(IReadIconSize.lg)) }, "修改书名", onRename)
            if (canReadSourceFile) {
                ActionRow({ c -> GlyphShare(tint = c, modifier = Modifier.size(IReadIconSize.lg)) }, "分享", onShare)
            }
            ActionRow({ c -> GlyphMove(tint = c, modifier = Modifier.size(IReadIconSize.lg)) }, "移动到分类", onMoveToCategory)
            ActionRow({ c -> GlyphFolder(tint = c, modifier = Modifier.size(IReadIconSize.lg)) }, "移动到分组", onMoveToGroup)

            ActionRow(
                { c -> GlyphImage(tint = c, modifier = Modifier.size(IReadIconSize.lg)) },
                "更换封面",
                onPickCover,
            )

            if (book.format == BookFormat.TXT && !book.coverPath.isNullOrBlank()) {

                ActionRow(
                    { c -> GlyphImage(tint = c, modifier = Modifier.size(IReadIconSize.lg)) },
                    "恢复默认封面",
                    onResetCover,
                )
            }

            ActionRow(
                { c -> GlyphStar(tint = c, filled = book.pinned, modifier = Modifier.size(IReadIconSize.lg)) },
                if (book.pinned) "取消置顶" else "置顶",
                onTogglePin,
            )
            ActionRow({ c -> GlyphChecklist(tint = c, modifier = Modifier.size(IReadIconSize.lg)) }, "多选", onEnterSelection)
            ActionRow({ c -> GlyphDelete(tint = c, modifier = Modifier.size(IReadIconSize.lg)) }, "删除", danger = true, onClick = onDelete)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditActionSheet(
    title: String,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = IReadColor.ContentCard,
        shape = IReadSheetShape,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = IReadSpacing.lg)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = IReadColor.TextPrimary,
                modifier = Modifier.padding(horizontal = IReadSpacing.xl),
            )
            Spacer(Modifier.height(IReadSpacing.sm))
            HorizontalDivider(color = IReadColor.Divider, thickness = 0.5.dp)

            ActionRow({ c -> GlyphEdit(tint = c, modifier = Modifier.size(IReadIconSize.lg)) }, "重命名", onRename)
            ActionRow({ c -> GlyphArrowUp(tint = c, modifier = Modifier.size(IReadIconSize.lg)) }, "前移", onMoveUp, enabled = canMoveUp)
            ActionRow({ c -> GlyphArrowDown(tint = c, modifier = Modifier.size(IReadIconSize.lg)) }, "后移", onMoveDown, enabled = canMoveDown)
            ActionRow({ c -> GlyphDelete(tint = c, modifier = Modifier.size(IReadIconSize.lg)) }, "删除", onDelete, danger = true)
        }
    }
}

@Composable
private fun ActionRow(

    icon: @Composable (Color) -> Unit,
    label: String,
    onClick: () -> Unit,
    danger: Boolean = false,
    enabled: Boolean = true,
) {
    val tint = when {
        !enabled -> IReadColor.TextSecondary.copy(alpha = 0.4f)
        danger -> IReadColor.Brand
        else -> IReadColor.TextPrimary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IReadSize.minTouchTarget)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = IReadSpacing.xl, vertical = IReadSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon(tint)
        Column(modifier = Modifier.weight(1f).padding(start = IReadSpacing.md)) {

            Text(text = label, style = IReadType.CardTitle, color = tint)
        }
    }
}

@Composable
internal fun BookDetailDialog(
    book: Book,
    categoryName: String?,
    groupName: String?,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("书籍详情", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column {
                DetailRow("书名", book.title)
                DetailRow("作者", book.author.ifBlank { "未知" })
                DetailRow("格式", book.format.name)
                DetailRow("大小", formatFileSize(book.fileSize))

                DetailRow("章节数", if (book.chapterCount > 0) "${book.chapterCount} 章" else "未知")
                DetailRow("阅读进度", "${book.progressPercent}%")
                DetailRow("分类", categoryName ?: book.categoryId)
                DetailRow("分组", groupName ?: "未分组")
                DetailRow("导入时间", formatTimestamp(book.createdAt))
                DetailRow("最后阅读", if (hasBeenRead(book)) formatTimestamp(book.updatedAt) else "还没读过")
                DetailRow("置顶", if (book.pinned) "是" else "否")
                DetailRow("源文件", readablePath(book.sourceUri))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } },
    )
}

private fun hasBeenRead(book: Book): Boolean =
    book.updatedAt > 0L && (book.progressPercent > 0 || book.readState == ReadState.FINISHED)

@Composable
private fun DetailRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = IReadColor.TextSecondary,
            modifier = Modifier.padding(end = IReadSpacing.sm),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = IReadColor.TextPrimary,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun readablePath(uri: String): String {
    val decoded = runCatching { android.net.Uri.decode(uri) }.getOrDefault(uri)
    return decoded.removePrefix("content://").ifBlank { uri }
}

private fun formatTimestamp(millis: Long): String {
    if (millis <= 0L) return "未知"
    return runCatching {
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(millis))
    }.getOrDefault("未知")
}

@Composable
internal fun DeleteConfirmDialog(
    bookCount: Int,
    alsoDeleteSource: Boolean,
    canDeleteSource: Boolean,
    onToggleDeleteSource: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (bookCount > 1) "删除 $bookCount 本书？" else "删除这本书？") },
        text = {
            Column {
                Text(
                    text = "只会从书架移除，记录、书签、笔记、阅读进度会一起删掉。",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (canDeleteSource) {

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = IReadSize.minTouchTarget)
                            .toggleable(
                                value = alsoDeleteSource,
                                role = Role.Checkbox,
                                onValueChange = onToggleDeleteSource,
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = alsoDeleteSource, onCheckedChange = null)
                        Text(
                            text = "同时删除源文件",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (alsoDeleteSource) IReadColor.Brand else IReadColor.TextPrimary,
                        )
                    }
                    if (alsoDeleteSource) {
                        Text(
                            text = "源文件会从设备上真正删掉，找不回来。",
                            style = MaterialTheme.typography.bodySmall,
                            color = IReadColor.Brand,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("删除", color = IReadColor.Brand)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
internal fun SearchHistorySection(
    history: List<SearchHistoryItem>,
    onPick: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClearAll: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = IReadSpacing.sm)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = IReadSpacing.screenHorizontal),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "最近搜索",
                style = MaterialTheme.typography.labelMedium,
                color = IReadColor.TextSecondary,
                modifier = Modifier.weight(1f),
            )

            if (history.isNotEmpty()) {
                Box(
                    modifier = Modifier

                        .heightIn(min = IReadSize.minTouchTarget)
                        .clickable(onClick = onClearAll)
                        .padding(horizontal = IReadSpacing.sm),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "清空",
                        style = MaterialTheme.typography.bodySmall,
                        color = IReadColor.TextSecondary,
                    )
                }
            } else {
                Text(

                    text = "暂无搜索记录",
                    style = MaterialTheme.typography.bodySmall,
                    color = IReadColor.TextSecondary,
                )
            }
        }
        if (history.isEmpty()) return@Column

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = IReadSpacing.screenHorizontal, vertical = IReadSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(IReadSpacing.sm),
        ) {
            history.forEach { item ->
                HistoryChip(
                    keyword = item.keyword,
                    onPick = { onPick(item.keyword) },
                    onRemove = { onRemove(item.keyword) },
                )
            }
        }
    }
}

@Composable
private fun HistoryChip(keyword: String, onPick: () -> Unit, onRemove: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(IReadColor.AppBackground)
            .clickable(onClick = onPick)
            .padding(start = IReadSpacing.md, end = IReadSpacing.xs, top = IReadSpacing.xs, bottom = IReadSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = keyword, style = MaterialTheme.typography.bodySmall, color = IReadColor.TextPrimary)

        GlyphClose(
            contentDescription = "删除「$keyword」",
            tint = IReadColor.TextSecondary,
            modifier = Modifier
                .padding(start = IReadSpacing.xs)
                .size(IReadIconSize.sm)
                .clickable(onClick = onRemove),
        )
    }
}
