package com.iread.app.fonts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iread.core.data.font.FontImportResult
import com.iread.core.data.font.LocalFont
import com.iread.core.data.font.LocalFontStore
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadSize
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadType
import com.iread.core.designsystem.token.IReadSheetShape
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FontManagerSheet(
    store: LocalFontStore,

    currentFontId: String,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var fonts by remember { mutableStateOf<List<LocalFont>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var importing by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }

    var reloadToken by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadToken) {
        fonts = runCatching { store.list() }.getOrDefault(emptyList())
        loading = false
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        importing = true
        message = null
        scope.launch {

            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            when (val result = runCatching { store.import(uri.toString(), displayNameOf(context, uri)) }
                .getOrElse { FontImportResult.Rejected("导入失败：${it.message ?: it::class.simpleName}") }) {
                is FontImportResult.Done -> {
                    message = "已导入「${result.font.displayName}」"
                    reloadToken++
                    onPick(result.font.id)
                }
                is FontImportResult.Rejected -> message = result.reason
            }
            importing = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = IReadColor.ContentCard,
        shape = IReadSheetShape,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(IReadSize.readerPanelHeightRatio)
                .padding(horizontal = IReadSpacing.xl),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "本地字体",
                    style = IReadType.PageTitle,
                    color = IReadColor.TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    onClick = {

                        picker.launch(arrayOf("*/*"))
                    },
                    enabled = !importing && fonts.size < LocalFontStore.MAX_FONT_COUNT,
                ) {
                    Text(if (importing) "导入中…" else "导入字体", style = IReadType.Caption, color = IReadColor.Brand)
                }
            }

            Text(
                text = message
                    ?: "支持 .ttf / .otf，单个不超过 ${LocalFontStore.MAX_FONT_BYTES / 1024 / 1024} MB，" +
                    "最多 ${LocalFontStore.MAX_FONT_COUNT} 款。字体会被拷贝到应用内，删掉原文件也不影响。",
                style = IReadType.Caption,
                color = if (message != null) IReadColor.Brand else IReadColor.TextSecondary,
                modifier = Modifier.fillMaxWidth().padding(bottom = IReadSpacing.sm),
            )

            if (importing) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = IReadSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Text(
                        text = "正在校验并拷贝…",
                        style = IReadType.Caption,
                        color = IReadColor.TextSecondary,
                        modifier = Modifier.padding(start = IReadSpacing.sm),
                    )
                }
            }

            if (loading) {
                Text("正在读取…", style = IReadType.Caption, color = IReadColor.TextSecondary)
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().weight(1f)) {

                    item(key = "__builtin__") {
                        FontRow(
                            title = "内置字体",
                            subtitle = "跟随上面的「正文字体」设置",
                            selected = currentFontId.isEmpty(),
                            onClick = { onPick("") },
                        )
                    }
                    if (fonts.isEmpty()) {
                        item(key = "__empty__") {
                            Text(
                                text = "还没有导入过字体。点右上角「导入字体」从本机选一个 .ttf / .otf。",
                                style = IReadType.Caption,
                                color = IReadColor.TextSecondary,
                                modifier = Modifier.padding(vertical = IReadSpacing.md),
                            )
                        }
                    }
                    items(fonts, key = { it.id }) { font ->
                        FontRow(
                            title = font.displayName,
                            subtitle = formatSize(font.sizeBytes),
                            selected = font.id == currentFontId,
                            onClick = { onPick(font.id) },
                            onDelete = {
                                scope.launch {
                                    runCatching { store.delete(font.id) }

                                    if (font.id == currentFontId) onPick("")
                                    message = "已删除「${font.displayName}」"
                                    reloadToken++
                                }
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(IReadSpacing.lg))
        }
    }
}

@Composable
private fun FontRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = IReadSize.minTouchTarget)
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) IReadColor.Brand.copy(alpha = 0.08f) else IReadColor.ContentCard)
            .clickable(onClick = onClick)
            .padding(horizontal = IReadSpacing.sm, vertical = IReadSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .border(
                    width = 1.dp,
                    color = if (selected) IReadColor.Brand else IReadColor.Divider,
                    shape = RoundedCornerShape(50),
                ),
            contentAlignment = Alignment.Center,
        ) {

            if (selected) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .background(IReadColor.Brand, RoundedCornerShape(50)),
                )
            }
        }
        Column(modifier = Modifier.weight(1f).padding(start = IReadSpacing.sm)) {
            Text(
                text = title,
                style = IReadType.Body,
                color = IReadColor.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(text = subtitle, style = IReadType.Caption, color = IReadColor.TextSecondary)
        }
        if (onDelete != null) {
            TextButton(onClick = onDelete) {
                Text("删除", style = IReadType.Caption, color = IReadColor.TextSecondary)
            }
        }
    }
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1024f / 1024f)
    bytes >= 1024L -> "${bytes / 1024} KB"
    else -> "$bytes B"
}

private fun displayNameOf(context: Context, uri: Uri): String {
    val fromProvider = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
            }
    }.getOrNull()
    return fromProvider?.takeIf { it.isNotBlank() }
        ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        ?: "未命名字体"
}
