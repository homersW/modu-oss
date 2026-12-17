package com.iread.feature.settings

import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.combinedClickable
import com.iread.core.designsystem.component.GlyphBack
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.iread.core.designsystem.component.IReadGroupCard
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadSize
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadType

@Composable
fun AboutScreen(
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},

    openTraces: List<com.iread.core.model.OpenTrace> = emptyList(),
    onClearOpenTraces: () -> Unit = {},
) {

    var showTraces by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val context = LocalContext.current

    val versionName = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull()
    }

    Column(modifier = modifier.fillMaxSize().background(IReadColor.AppBackground)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(IReadSize.topBar).padding(horizontal = IReadSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(IReadSize.minTouchTarget)) {
                GlyphBack(contentDescription = "返回", tint = IReadColor.TextPrimary)
            }
            Text("关于", style = IReadType.PageTitle, color = IReadColor.TextPrimary)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = IReadSpacing.screenHorizontal),
            verticalArrangement = Arrangement.spacedBy(IReadSpacing.md),
        ) {
            AboutCard(title = "应用") {
                AboutRow("名称", "墨读")
                AboutDivider()
                AboutRow(
                    label = "版本",
                    value = versionName ?: "未知",
                    onLongClick = { showTraces = !showTraces },
                )
                AboutDivider()
                AboutRow("包名", context.packageName)
            }

            if (showTraces) {
                AboutCard(title = "打开耗时（长按版本号可收起）") {
                    if (openTraces.isEmpty()) {
                        AboutRow("记录", "还没有数据")
                        AboutDivider()
                        Text(
                            text = "打开几本书再回来看。三段分别是：解析元数据、读正文、首屏分页。",
                            style = IReadType.Caption,
                            color = IReadColor.TextSecondary,
                            modifier = Modifier.padding(top = IReadSpacing.sm),
                        )
                    } else {
                        Text(
                            text = "最近 ${openTraces.size} 次 · 仅本次运行内保留",
                            style = IReadType.Caption,
                            color = IReadColor.TextSecondary,
                        )
                        openTraces.forEach { trace ->
                            AboutDivider()
                            Text(
                                text = "${trace.bookTitle}  ·  ${"%.1f".format(trace.sizeMb)} MB  ·  ${trace.chapters} 章",
                                style = IReadType.Body,
                                color = IReadColor.TextPrimary,
                                modifier = Modifier.padding(top = IReadSpacing.sm),
                            )
                            Text(
                                text = "解析 ${trace.metaMs}ms ／ 读正文 ${trace.textMs}ms ／ 首屏排版 ${trace.layoutMs}ms" +
                                    "　＝　${formatTraceTotal(trace.totalMs)}",
                                style = IReadType.Caption,
                                color = IReadColor.TextSecondary,
                            )
                        }
                        AboutDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = IReadSpacing.sm),
                            horizontalArrangement = Arrangement.End,
                        ) {
                            androidx.compose.material3.TextButton(onClick = onClearOpenTraces) {
                                Text("清空", style = IReadType.Caption, color = IReadColor.TextSecondary)
                            }
                        }
                    }
                }
            }

            AboutCard(title = "完全离线") {
                BulletRow("不声明 INTERNET 权限", "任何依赖带进网络权限，这一版就不能发。")
            }

            AboutCard(title = "数据与权限") {
                BulletRow("存储", "通过系统文件选择器授权，不申请存储权限。")
                Spacer(Modifier.height(IReadSpacing.sm))
                BulletRow("数据", "私有目录，卸载即删；无账号、无云端。")
                Spacer(Modifier.height(IReadSpacing.sm))
                BulletRow("备份", "含书架/进度/书签/笔记/设置，不含原书文件。")
                Spacer(Modifier.height(IReadSpacing.sm))
                BulletRow("统计与广告", "无。未引入分析、崩溃上报、推送 SDK。")
            }

            AboutCard(title = "开源组件") {
                Text(
                    text = "Kotlin · Jetpack Compose（Material 3）· AndroidX · Room · kotlinx.serialization · Kotlin Coroutines",
                    style = IReadType.Caption,
                    color = IReadColor.TextSecondary,
                )
            }

            Text(
                text = "本应用为个人自用的离线阅读器构建（DEC-012），不上架应用商店。",
                style = IReadType.Caption,
                color = IReadColor.TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = IReadSpacing.lg),
            )
        }
    }
}

@Composable
private fun AboutCard(title: String, content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = IReadType.CardTitle,
            color = IReadColor.TextSecondary,
            modifier = Modifier.padding(vertical = IReadSpacing.sm),
        )
        IReadGroupCard(contentPadding = PaddingValues(IReadSpacing.lg)) {
            content()
        }
    }
}

@Composable
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun AboutRow(label: String, value: String, onLongClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onLongClick == null) {
                    Modifier
                } else {
                    Modifier.combinedClickable(onClick = {}, onLongClick = onLongClick)
                },
            )
            .padding(vertical = IReadSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = IReadType.Body, color = IReadColor.TextPrimary, modifier = Modifier.weight(1f))
        Text(
            text = value,
            style = IReadType.Body,
            color = IReadColor.TextSecondary,
            textAlign = TextAlign.End,
            modifier = Modifier.padding(start = IReadSpacing.md),
        )
    }
}

@Composable
private fun BulletRow(headline: String, detail: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(headline, style = IReadType.Body, color = IReadColor.TextPrimary)
        Text(
            text = detail,
            style = IReadType.Caption,
            color = IReadColor.TextSecondary,
            modifier = Modifier.padding(top = 1.dp),
        )
    }
}

@Composable
private fun AboutDivider() {
    HorizontalDivider(color = IReadColor.Divider, thickness = 0.5.dp)
}

private fun formatTraceTotal(totalMs: Long): String =
    if (totalMs < 1000) "${totalMs}ms" else "（" + "%.1f".format(totalMs / 1000.0) + "s）"
