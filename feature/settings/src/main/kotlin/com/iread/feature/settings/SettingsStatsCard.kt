package com.iread.feature.settings

import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.iread.core.data.repo.StatsRepository
import com.iread.core.designsystem.component.IReadGroupCard
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadType

private val STATS_SIDE_INSET = 12.dp

@Composable
internal fun SettingsStatsCard(
    stats: StatsRepository?,
    modifier: Modifier = Modifier,
) {
    if (stats == null) return
    val data by stats.observeStats().collectAsState(initial = null)
    val current = data ?: return

    IReadGroupCard(
        modifier = modifier,
        contentPadding = PaddingValues(
            start = CARD_PADDING + STATS_SIDE_INSET,
            end = CARD_PADDING + STATS_SIDE_INSET,
            top = CARD_PADDING,
            bottom = CARD_PADDING,
        ),
    ) {
        Text(
            text = "阅读统计",
            style = IReadType.CardTitle,
            color = IReadColor.TextPrimary,
        )

        Row(modifier = Modifier.fillMaxWidth().padding(top = IReadSpacing.md)) {
            Text(
                text = "总时长",
                style = IReadType.Caption,
                color = IReadColor.TextSecondary,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = "今日",
                style = IReadType.Caption,
                color = IReadColor.TextSecondary,
            )
        }
        Row(modifier = Modifier.fillMaxWidth().padding(top = IReadSpacing.xxs)) {
            Text(
                text = formatReadingDuration(current.totalMs),
                style = IReadType.CardTitle,
                color = IReadColor.TextPrimary,
                maxLines = 1,
                modifier = Modifier.weight(1f).alignByBaseline(),
            )
            Text(
                text = formatReadingDuration(current.todayMs),
                style = IReadType.Body,
                color = IReadColor.TextPrimary,
                maxLines = 1,
                modifier = Modifier.alignByBaseline(),
            )
        }
        HorizontalDivider(
            color = IReadColor.Divider,
            thickness = 0.5.dp,
            modifier = Modifier.padding(vertical = IReadSpacing.md),
        )

        Row(modifier = Modifier.fillMaxWidth()) {
            StatCell("连续天数", "${current.streakDays} 天", Modifier.weight(1f))
            StatCell(
                label = "已读完",
                value = "${current.finishedCount} 本",
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.End,
            )
        }
    }
}

@Composable
private fun StatCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,

    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
) {

    Column(modifier = modifier, horizontalAlignment = horizontalAlignment) {
        Text(
            text = label,
            style = IReadType.Caption,
            color = IReadColor.TextSecondary,
        )
        Text(
            text = value,
            style = IReadType.Body,
            color = IReadColor.TextPrimary,
            maxLines = 1,
            modifier = Modifier.padding(top = IReadSpacing.xxs),
        )
    }
}

internal fun formatReadingDuration(ms: Long): String {
    if (ms <= 0L) return "0 分钟"
    val totalMinutes = ms / 60_000L
    if (totalMinutes < 1L) return "不足 1 分钟"
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return if (hours > 0L) {
        if (minutes == 0L) "$hours 小时" else "$hours 小时 $minutes 分"
    } else {
        "$minutes 分钟"
    }
}
