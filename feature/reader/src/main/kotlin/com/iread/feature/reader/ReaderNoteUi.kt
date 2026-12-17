package com.iread.feature.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadType
import com.iread.core.designsystem.token.ReaderPalette

@Composable
fun ReaderNoteEditor(
    draft: ReaderViewModel.NoteDraft,
    palette: ReaderPalette,
    onChange: (String) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    AlertDialog(
        onDismissRequest = onCancel,
        containerColor = palette.chrome,
        title = {
            Text(
                text = if (draft.editingId == null) "记笔记" else "编辑笔记",
                style = IReadType.PageTitle,
                color = palette.chromeContent,
            )
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = draft.quote,
                    style = IReadType.Caption,
                    color = palette.subtle,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(IReadColor.Brand.copy(alpha = 0.10f))
                        .padding(IReadSpacing.sm),
                )
                Spacer(Modifier.height(IReadSpacing.sm))
                OutlinedTextField(
                    value = draft.content,
                    onValueChange = onChange,
                    placeholder = { Text("写点什么…", style = IReadType.Body) },
                    textStyle = IReadType.Body,
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    keyboard?.hide()
                    onSave()
                },

                enabled = draft.content.isNotBlank(),
            ) {
                Text("保存", color = if (draft.content.isNotBlank()) IReadColor.Brand else palette.subtle)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text("取消", color = palette.chromeContent)
            }
        },
    )
}

@Composable
fun ReaderUndoBar(
    undo: ReaderViewModel.UndoAction,
    palette: ReaderPalette,
    onUndo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = IReadSpacing.lg)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.chrome)
            .padding(horizontal = IReadSpacing.lg, vertical = IReadSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start,
    ) {
        Text(
            text = undo.label,
            style = IReadType.Caption,
            color = palette.chromeContent,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onUndo) {
            Text("撤销", style = IReadType.Caption, color = IReadColor.Brand)
        }
        TextButton(onClick = onDismiss) {
            Text("关闭", style = IReadType.Caption, color = palette.subtle)
        }
    }
}
