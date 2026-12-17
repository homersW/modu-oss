package com.iread.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class ReadingStats(

    val today: LocalDate,

    val daily: Map<LocalDate, Long> = emptyMap(),

    val finishedCount: Int = 0,

    val bookTimes: List<BookReadingTime> = emptyList(),
) {

    val todayMs: Long get() = daily[today] ?: 0L

    val totalMs: Long get() = daily.values.sum()

    val hasAnyData: Boolean get() = daily.values.any { it > 0L }

    val streakDays: Int
        get() {
            var cursor = if (todayMs > 0L) today else today.minusDays(1)
            var count = 0
            while ((daily[cursor] ?: 0L) > 0L) {
                count++
                cursor = cursor.minusDays(1)
            }
            return count
        }

    val longestStreakDays: Int
        get() {
            if (daily.isEmpty()) return 0
            var best = 0
            var run = 0
            var cursor: LocalDate? = daily.keys.minOrNull()
            val last = daily.keys.maxOrNull() ?: return 0
            while (cursor != null && !cursor.isAfter(last)) {
                if ((daily[cursor] ?: 0L) > 0L) {
                    run++
                    if (run > best) best = run
                } else {
                    run = 0
                }
                cursor = cursor.plusDays(1)
            }
            return best
        }

    fun recentDays(count: Int): List<DailyReading> {
        if (count <= 0) return emptyList()
        val start = today.minusDays((count - 1).toLong())
        return (0 until count).map { offset ->
            val day = start.plusDays(offset.toLong())
            DailyReading(day = day, durationMs = daily[day] ?: 0L)
        }
    }

    fun peakMs(count: Int): Long =
        recentDays(count).maxOfOrNull { it.durationMs }?.coerceAtLeast(1L) ?: 1L

    fun monthGrid(month: YearMonth): List<LocalDate?> {
        val first = month.atDay(1)

        val leading = first.dayOfWeek.value - 1
        val length = month.lengthOfMonth()
        return (0 until GRID_CELLS).map { index ->
            val dayOfMonth = index - leading + 1
            if (dayOfMonth in 1..length) month.atDay(dayOfMonth) else null
        }
    }

    fun msOf(day: LocalDate): Long = daily[day] ?: 0L

    companion object {
        const val GRID_CELLS = 42

        val Empty: ReadingStats get() = ReadingStats(today = LocalDate.of(1970, 1, 1))

        fun aggregate(
            sessions: List<ReadingSessionSlice>,
            zone: ZoneId,
        ): Map<LocalDate, Long> {
            if (sessions.isEmpty()) return emptyMap()
            val out = HashMap<LocalDate, Long>()
            for (session in sessions) {
                if (session.durationMs <= 0L) continue
                val day = Instant.ofEpochMilli(session.startAt).atZone(zone).toLocalDate()
                out[day] = (out[day] ?: 0L) + session.durationMs
            }
            return out
        }
    }
}

data class ReadingSessionSlice(
    val startAt: Long,
    val durationMs: Long,
)

object ReadingSessionRule {

    const val IDLE_PAUSE_MS = 5 * 60 * 1000L

    const val MIN_RECORD_MS = 1_000L

    const val MIN_VALID_MS = 5_000L

    const val FLUSH_INTERVAL_MS = 30_000L

    const val TICK_MS = 5_000L
}

data class DailyReading(val day: LocalDate, val durationMs: Long)

data class BookReadingTime(
    val bookId: String,
    val title: String,
    val durationMs: Long,

    val lastReadAt: Long,
)

data class DailyGoal(
    val enabled: Boolean = false,
    val targetMinutes: Int = DEFAULT_MINUTES,
) {
    val targetMs: Long get() = targetMinutes.toLong() * ONE_MINUTE_MS

    fun progress(todayMs: Long): Float {
        if (!enabled) return 0f
        return (todayMs.toFloat() / targetMs.toFloat()).coerceIn(0f, 1f)
    }

    companion object {
        const val DEFAULT_MINUTES = 30
        const val MIN_MINUTES = 5
        const val MAX_MINUTES = 240
        const val STEP_MINUTES = 5
        const val ONE_MINUTE_MS = 60_000L

        fun normalize(minutes: Int): Int =
            ((minutes / STEP_MINUTES) * STEP_MINUTES).coerceIn(MIN_MINUTES, MAX_MINUTES)
    }
}

fun formatReadingDuration(ms: Long): String {
    if (ms <= 0L) return "0 分钟"
    val totalSeconds = ms / 1000
    if (totalSeconds < 60) return "${totalSeconds.coerceAtLeast(1)} 秒"
    val totalMinutes = ms / DailyGoal.ONE_MINUTE_MS
    if (totalMinutes < 60) return "$totalMinutes 分钟"
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (minutes == 0L) "$hours 小时" else "$hours 小时 $minutes 分"
}
