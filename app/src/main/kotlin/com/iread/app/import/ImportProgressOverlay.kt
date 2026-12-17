package com.iread.app.import

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadRadius
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadType
import kotlin.math.roundToInt

@Composable
fun ImportProgressOverlay(
    state: ImportUiState?,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,

    scanning: String? = null,
) {
    val current = state
    if (current == null && scanning == null) return
    Box(
        modifier = modifier.fillMaxSize(),

        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = IReadSpacing.lg, vertical = IReadSpacing.xxl)
                .fillMaxWidth()
                .clip(RoundedCornerShape(IReadRadius.lg))
                .background(IReadColor.ContentCard)
                .padding(horizontal = IReadSpacing.lg, vertical = IReadSpacing.md),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(IReadSpacing.sm),
            ) {
                Text(
                    text = current?.displayName ?: scanning.orEmpty(),
                    style = IReadType.Body,
                    color = IReadColor.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (current != null) {
                    Text(

                        text = "${(current.fraction * 100).roundToInt()}%",
                        style = IReadType.Caption,
                        color = IReadColor.Brand,
                    )
                }
            }
            if (current != null) {
                LinearProgressIndicator(
                    progress = { current.fraction.coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = IReadSpacing.sm),
                    color = IReadColor.Brand,
                    trackColor = IReadColor.Divider,
                )
            } else {

                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = IReadSpacing.sm),
                    color = IReadColor.Brand,
                    trackColor = IReadColor.Divider,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = current?.stage?.label ?: "正在列出文件夹里的书（大目录会慢一些）",
                    style = IReadType.Caption,
                    color = IReadColor.TextSecondary,
                    modifier = Modifier.weight(1f),
                )

                if (current?.stage != ImportStage.WRITING) {
                    TextButton(onClick = onCancel) {
                        Text("取消", style = IReadType.Caption, color = IReadColor.TextSecondary)
                    }
                }
            }
        }
    }
}

@Composable
fun BatchImportResultCard(
    summary: BatchImportSummary,
    onRetryFailed: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,

    onResume: () -> Unit = {},
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = IReadSpacing.lg, vertical = IReadSpacing.xxl)
                .fillMaxWidth()
                .clip(RoundedCornerShape(IReadRadius.lg))
                .background(IReadColor.ContentCard)
                .padding(IReadSpacing.lg),
        ) {
            Text(
                text = if (summary.cancelled) "已停止导入" else "导入完成",
                style = IReadType.CardTitle,
                color = IReadColor.TextPrimary,
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = IReadSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(IReadSpacing.lg),
            ) {

                if (summary.imported > 0) ResultStat("导入", summary.imported, IReadColor.TextPrimary)
                if (summary.existing > 0) ResultStat("已在书架", summary.existing, IReadColor.TextSecondary)
                if (summary.duplicates > 0) ResultStat("跳过重复", summary.duplicates, IReadColor.TextSecondary)
                if (summary.failed > 0) ResultStat("失败", summary.failed, IReadBrandDangerSafe)
            }

            val untouched = summary.total - summary.processed
            if (summary.cancelled && untouched > 0) {
                Text(
                    text = if (summary.pending > 0) {
                        "还有 $untouched 本没有开始，可直接继续（不必从头再扫一遍）"
                    } else {
                        "还有 $untouched 本没有开始"
                    },
                    style = IReadType.Caption,
                    color = IReadColor.TextSecondary,
                    modifier = Modifier.padding(top = IReadSpacing.sm),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = IReadSpacing.md),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onDismiss) {
                    Text("完成", style = IReadType.Body, color = IReadColor.TextSecondary)
                }
                if (summary.pending > 0) {
                    TextButton(onClick = onResume) {
                        Text(
                            text = "继续导入剩余 ${summary.pending} 本",
                            style = IReadType.Body,
                            color = IReadColor.Brand,
                        )
                    }
                }
                if (summary.failedItems.isNotEmpty()) {
                    TextButton(onClick = onRetryFailed) {
                        Text(
                            text = "重试失败的 ${summary.failedItems.size} 本",
                            style = IReadType.Body,
                            color = IReadColor.Brand,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ResultStat(label: String, value: Int, color: androidx.compose.ui.graphics.Color) {
    Column {

        Text(text = "$value", style = IReadType.MetricNumber, color = color)
        Text(text = label, style = IReadType.Caption, color = IReadColor.TextSecondary)
    }
}

private val IReadBrandDangerSafe = IReadColor.Brand
