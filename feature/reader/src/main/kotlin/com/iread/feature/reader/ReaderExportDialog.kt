package com.iread.feature.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.iread.core.data.export.AnnotationFormat
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadSize
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadType

@Composable
fun ReaderExportDialog(
    itemCount: Int,
    onSelect: (AnnotationFormat) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("导出书签与笔记", style = IReadType.CardTitle, color = IReadColor.TextPrimary) },
        text = {
            Column {
                Text(
                    text = "共 $itemCount 条，按原文顺序排列。",
                    style = IReadType.Caption,
                    color = IReadColor.TextSecondary,
                    modifier = Modifier.padding(bottom = IReadSpacing.sm),
                )
                FormatOption(
                    title = "Markdown（.md）",
                    subtitle = "带章节标题与引用格式，适合导入笔记软件",
                    onClick = { onSelect(AnnotationFormat.MARKDOWN) },
                )
                FormatOption(
                    title = "纯文本（.txt）",
                    subtitle = "缩进对齐，任何地方都能打开",
                    onClick = { onSelect(AnnotationFormat.PLAIN_TEXT) },
                )
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", style = IReadType.Caption, color = IReadColor.TextSecondary)
            }
        },
    )
}

@Composable
private fun FormatOption(title: String, subtitle: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IReadSize.minTouchTarget)
            .clickable(onClick = onClick)
            .padding(vertical = IReadSpacing.sm),
    ) {
        Text(text = title, style = IReadType.Body, color = IReadColor.TextPrimary)
        Text(text = subtitle, style = IReadType.Caption, color = IReadColor.TextSecondary)
    }
}
