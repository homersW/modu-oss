package com.iread.feature.backup

import androidx.compose.runtime.saveable.rememberSaveable
import com.iread.core.designsystem.component.GlyphBack
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.iread.core.data.export.AnnotationExporter
import com.iread.core.data.export.AnnotationFormat
import com.iread.core.data.backup.BackupRepository
import com.iread.core.data.backup.ImportPlan
import com.iread.core.designsystem.component.IReadGroupCard
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadSize
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadType
import com.iread.core.designsystem.token.IReadIconSize
import com.iread.core.designsystem.token.IReadRadius
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun BackupScreen(
    repository: BackupRepository,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},

    autoExport: Boolean = false,
) {
    val viewModel: BackupViewModel = viewModel { BackupViewModel(repository) }
    val state by viewModel.state.collectAsState()
    val context = LocalContext.current

    var pendingWrite by remember { mutableStateOf<String?>(null) }
    var exportFormatDialog by remember { mutableStateOf(false) }
    var lastExportName by remember { mutableStateOf("") }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        val text = pendingWrite
        pendingWrite = null
        if (uri == null) {

            viewModel.onExportCancelled()
            return@rememberLauncherForActivityResult
        }
        if (text == null) return@rememberLauncherForActivityResult
        val written = runCatching { writeText(context, uri, text) }.getOrNull() ?: -1L
        viewModel.onExportFinished(if (written > 0) written else 0L, lastExportName.ifBlank { "备份文件" })
    }

    val annotationsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain"),
    ) { uri: Uri? ->
        val text = pendingWrite
        pendingWrite = null
        if (uri == null) {
            viewModel.onExportCancelled()
            return@rememberLauncherForActivityResult
        }
        if (text == null) return@rememberLauncherForActivityResult
        val written = runCatching { writeText(context, uri, text) }.getOrNull() ?: -1L
        viewModel.onAnnotationsExportFinished(if (written > 0) written else 0L)
    }

    if (exportFormatDialog) {
        AlertDialog(
            onDismissRequest = { exportFormatDialog = false },
            title = { Text("导出书签笔记", style = IReadType.CardTitle) },
            text = { Text("选择格式，再选保存位置。范围是全部书籍。", style = IReadType.Body, color = IReadColor.TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    exportFormatDialog = false
                    viewModel.beginExportAnnotations(AnnotationFormat.MARKDOWN)
                }) { Text("Markdown") }
            },
            dismissButton = {
                TextButton(onClick = {
                    exportFormatDialog = false
                    viewModel.beginExportAnnotations(AnnotationFormat.PLAIN_TEXT)
                }) { Text("纯文本") }
            },
        )
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching { readText(context, uri) }.getOrNull()
        if (text.isNullOrBlank()) {
            Toast.makeText(context, "读不出这个文件", Toast.LENGTH_LONG).show()
            return@rememberLauncherForActivityResult
        }
        viewModel.preview(text)
    }

    if (autoExport) {
        var autoExportFired by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            if (!autoExportFired) {
                autoExportFired = true
                viewModel.beginExport()
            }
        }
    }

    LaunchedEffect(state.exportText, state.exportKind) {
        val text = state.exportText ?: return@LaunchedEffect
        pendingWrite = text
        when (state.exportKind) {
            BackupViewModel.ExportKind.BACKUP -> {
                lastExportName = defaultFileName()
                exportLauncher.launch(lastExportName)
            }
            BackupViewModel.ExportKind.ANNOTATIONS -> {
                annotationsLauncher.launch(AnnotationExporter.allFileName(state.exportFormat))
            }
        }
    }

    LaunchedEffect(state.message) {
        if (state.message != null) {
            delay(MESSAGE_MS)
            viewModel.consumeMessage()
        }
    }

    Column(modifier = modifier.fillMaxSize().background(IReadColor.AppBackground)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(IReadSize.topBar).padding(horizontal = IReadSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(IReadSize.minTouchTarget)) {
                GlyphBack(contentDescription = "返回", tint = IReadColor.TextPrimary)
            }
            Text("本地备份与恢复", style = IReadType.PageTitle, color = IReadColor.TextPrimary)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = IReadSpacing.screenHorizontal),
            verticalArrangement = Arrangement.spacedBy(IReadSpacing.lg),
        ) {
            SectionCard(title = "备份内容") {
                Text(
                    text = "书架信息、阅读进度、书签、笔记。",
                    style = IReadType.Body,
                    color = IReadColor.TextPrimary,
                )
                Spacer(Modifier.height(IReadSpacing.xs))
                Text(

                    text = "不包含原书文件、排版设置、统计与搜索历史 —— 换机后需要重新导入原书，" +
                        "书签与笔记会自动对回原位置。",
                    style = IReadType.Caption,
                    color = IReadColor.TextSecondary,
                )
            }

            SectionCard(title = "导出") {
                Button(
                    onClick = viewModel::beginExport,
                    enabled = !state.busy,
                    colors = ButtonDefaults.buttonColors(containerColor = IReadColor.Brand),

                    shape = RoundedCornerShape(IReadRadius.lg),
                    modifier = Modifier.fillMaxWidth().heightIn(min = IReadSize.minTouchTarget),
                ) {
                    Text("导出备份", style = IReadType.Body)
                }
                Spacer(Modifier.height(IReadSpacing.md))

                OutlinedButton(
                    onClick = { exportFormatDialog = true },
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = IReadSize.minTouchTarget),
                ) {
                    Text("导出书签笔记", style = IReadType.Body, color = IReadColor.Brand)
                }
            }

            SectionCard(title = "恢复") {
                Text(

                    text = "先检查，再确认，不会直接覆盖。",
                    style = IReadType.Caption,
                    color = IReadColor.TextSecondary,
                )
                Spacer(Modifier.height(IReadSpacing.md))
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                    enabled = !state.busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = IReadSize.minTouchTarget),
                ) {
                    Text("选择备份文件", style = IReadType.Body, color = IReadColor.Brand)
                }
            }

            if (state.busy) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(IReadSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(IReadIconSize.md),
                        color = IReadColor.Brand,
                        strokeWidth = 2.dp,
                    )
                    Spacer(Modifier.size(IReadSpacing.sm))
                    Text(state.busyLabel, style = IReadType.Caption, color = IReadColor.TextSecondary)
                }
            }

            state.message?.let { message ->
                Text(
                    text = message,
                    style = IReadType.Body,
                    color = IReadColor.TextPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(IReadColor.ContentCard)
                        .padding(IReadSpacing.md),
                )
            }
            Spacer(Modifier.height(IReadSpacing.xxl))
        }
    }

    state.preview?.let { plan ->
        RestorePreviewDialog(
            plan = plan,
            snapshotAt = state.previewSnapshotAt,
            overwriteConflicts = state.overwriteConflicts,
            onOverwriteChange = viewModel::setOverwriteConflicts,
            onConfirm = viewModel::applyPreview,
            onDismiss = viewModel::dismissPreview,
        )
    }

    state.report?.let { report ->
        AlertDialog(
            onDismissRequest = viewModel::dismissReport,
            containerColor = IReadColor.ContentCard,
            title = { Text(if (report.failed) "恢复失败" else "恢复结果", style = IReadType.PageTitle, color = IReadColor.TextPrimary) },
            text = {
                Column {
                    Text(report.summary(), style = IReadType.Body, color = IReadColor.TextPrimary)
                    if (report.sourcesMissing > 0) {
                        Spacer(Modifier.height(IReadSpacing.sm))
                        Text(
                            "这些书的原文件不在原位置了。重新导入同一本书即可重新关联，笔记和书签都还在。",
                            style = IReadType.Caption,
                            color = IReadColor.TextSecondary,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::dismissReport) {
                    Text("知道了", color = IReadColor.Brand)
                }
            },
        )
    }
}

@Composable
private fun RestorePreviewDialog(
    plan: ImportPlan,
    snapshotAt: Long,
    overwriteConflicts: Boolean,
    onOverwriteChange: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {

    var showAllConflicts by remember(plan) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = IReadColor.ContentCard,
        title = {
            Column {
                Text("检查结果", style = IReadType.PageTitle, color = IReadColor.TextPrimary)
                if (snapshotAt > 0) {
                    Text(
                        "备份时间：${formatTime(snapshotAt)}",
                        style = IReadType.Caption,
                        color = IReadColor.TextSecondary,
                    )
                }
            }
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(plan.headline(), style = IReadType.Body, color = IReadColor.TextPrimary)
                Spacer(Modifier.height(IReadSpacing.md))
                HorizontalDivider(color = IReadColor.Divider)
                Spacer(Modifier.height(IReadSpacing.md))

                PreviewLine("新增书目", plan.newBooks.size, IReadColor.TextPrimary)
                if (plan.duplicateBooks.isNotEmpty()) {
                    PreviewLine("已在书架（跳过）", plan.duplicateBooks.size, IReadColor.TextSecondary)
                }
                if (plan.bookmarksToAdd.isNotEmpty()) PreviewLine("书签", plan.bookmarksToAdd.size, IReadColor.TextPrimary)
                if (plan.notesToAdd.isNotEmpty()) PreviewLine("笔记", plan.notesToAdd.size, IReadColor.TextPrimary)
                if (plan.progressToApply.isNotEmpty()) PreviewLine("阅读进度", plan.progressToApply.size, IReadColor.TextPrimary)
                if (plan.categoriesToCreate.isNotEmpty()) {
                    PreviewLine("新分类", plan.categoriesToCreate.size, IReadColor.TextSecondary)
                }
                if (plan.groupsToCreate.isNotEmpty()) {
                    PreviewLine("新分组", plan.groupsToCreate.size, IReadColor.TextSecondary)
                }

                if (plan.lookalikeBooks.isNotEmpty()) {
                    Spacer(Modifier.height(IReadSpacing.sm))
                    Text(
                        "另有 ${plan.lookalikeBooks.size} 本内容相同但记录不同，按规则不会自动合并，会各留一条。",
                        style = IReadType.Caption,
                        color = IReadColor.TextSecondary,
                    )
                }
                val orphan = plan.orphanProgress + plan.orphanBookmarks + plan.orphanNotes
                if (orphan > 0) {
                    Spacer(Modifier.height(IReadSpacing.xs))
                    Text(
                        "有 $orphan 条记录找不到对应的书，已跳过。",
                        style = IReadType.Caption,
                        color = IReadColor.TextSecondary,
                    )
                }

                if (plan.conflictBooks.isNotEmpty()) {
                    Spacer(Modifier.height(IReadSpacing.md))
                    HorizontalDivider(color = IReadColor.Divider)
                    Spacer(Modifier.height(IReadSpacing.md))
                    Text(
                        "冲突 ${plan.conflictBooks.size} 本（同一本书记录不同）",
                        style = IReadType.CardTitle,
                        color = IReadColor.TextPrimary,
                    )
                    Spacer(Modifier.height(IReadSpacing.xs))

                    val shownConflicts by remember(plan) {
                        mutableStateOf(if (showAllConflicts) plan.conflictBooks else plan.conflictBooks.take(MAX_CONFLICT_ROWS))
                    }
                    shownConflicts.forEach { conflict ->
                        Text(
                            "· ${conflict.incoming.title} —— ${conflict.reason}",
                            style = IReadType.Caption,
                            color = IReadColor.TextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (plan.conflictBooks.size > MAX_CONFLICT_ROWS) {
                        Text(
                            text = if (showAllConflicts) {
                                "收起"
                            } else {
                                "还有 ${plan.conflictBooks.size - MAX_CONFLICT_ROWS} 本，查看全部"
                            },
                            style = IReadType.Caption,
                            color = IReadColor.Brand,
                            modifier = Modifier
                                .clickable { showAllConflicts = !showAllConflicts }
                                .padding(vertical = IReadSpacing.xs),
                        )
                    }
                    Spacer(Modifier.height(IReadSpacing.sm))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switch(checked = overwriteConflicts, onCheckedChange = onOverwriteChange)
                        Spacer(Modifier.size(IReadSpacing.sm))
                        Text(
                            "用备份里的版本覆盖这几本",
                            style = IReadType.Body,
                            color = IReadColor.TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text(
                        "不勾选时保留本机现有记录，只合并其它内容。",
                        style = IReadType.Caption,
                        color = IReadColor.TextSecondary,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = plan.hasAnythingToApply) {
                Text(
                    if (plan.hasAnythingToApply) "开始恢复" else "没有可恢复的内容",
                    color = if (plan.hasAnythingToApply) IReadColor.Brand else IReadColor.TextSecondary,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消", color = IReadColor.TextSecondary)
            }
        },
    )
}

@Composable
private fun PreviewLine(label: String, count: Int, color: androidx.compose.ui.graphics.Color) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = IReadType.Body, color = color)
        Text("$count", style = IReadType.Body, color = color)
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {

    IReadGroupCard(contentPadding = PaddingValues(IReadSpacing.lg)) {
        Text(title, style = IReadType.CardTitle, color = IReadColor.TextPrimary)
        Spacer(Modifier.height(IReadSpacing.sm))
        content()
    }
}

private const val MAX_BACKUP_BYTES = 64L * 1024 * 1024

private const val MESSAGE_MS = 2_000L

private const val MAX_CONFLICT_ROWS = 5

private fun readText(context: Context, uri: Uri): String? {
    val stream = context.contentResolver.openInputStream(uri) ?: return null
    return stream.use { input ->
        val buffer = ByteArray(64 * 1024)
        val builder = java.io.ByteArrayOutputStream()
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read <= 0) break
            total += read
            if (total > MAX_BACKUP_BYTES) throw IllegalArgumentException("文件超过 64MB，不是备份文件")
            builder.write(buffer, 0, read)
        }
        builder.toByteArray().toString(Charsets.UTF_8)
    }
}

private fun writeText(context: Context, uri: Uri, text: String): Long {
    val bytes = text.toByteArray(Charsets.UTF_8)
    val out = context.contentResolver.openOutputStream(uri) ?: return 0L
    out.use { it.write(bytes) }
    return bytes.size.toLong()
}

private fun defaultFileName(): String {
    val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
    return "iread_backup_$stamp.json"
}

private fun formatTime(millis: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(millis))
