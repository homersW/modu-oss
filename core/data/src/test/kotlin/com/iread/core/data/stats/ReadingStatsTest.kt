package com.iread.core.data.stats

import com.iread.core.model.DailyGoal
import com.iread.core.model.ReadingSessionSlice
import com.iread.core.model.ReadingStats
import com.iread.core.model.formatReadingDuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

class ReadingStatsTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val today: LocalDate = LocalDate.of(2026, 11, 2)

    private fun at(day: LocalDate, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(day, java.time.LocalTime.of(hour, minute)).atZone(zone).toInstant().toEpochMilli()

    private fun slice(startAt: Long, minutes: Long) =
        ReadingSessionSlice(startAt = startAt, durationMs = minutes * 60_000L)

    @Test
    fun `同一天多条会话累加`() {
        val daily = ReadingStats.aggregate(
            listOf(slice(at(today, 9), 20), slice(at(today, 21), 15)),
            zone,
        )

        assertEquals(35 * 60_000L, daily[today])
    }

    @Test
    fun `跨零点会话整体归开始那一天`() {
        val yesterday = today.minusDays(1)
        val daily = ReadingStats.aggregate(
            listOf(slice(at(yesterday, 23, 50), 30)),
            zone,
        )

        assertEquals(30 * 60_000L, daily[yesterday])
        assertEquals(null, daily[today])
    }

    @Test
    fun `无效时长为零的记录被忽略`() {
        val daily = ReadingStats.aggregate(
            listOf(slice(at(today, 9), 0), slice(at(today, 10), 5)),
            zone,
        )

        assertEquals(5 * 60_000L, daily[today])
    }

    @Test
    fun `今日时长与总时长`() {
        val stats = ReadingStats(
            today = today,
            daily = mapOf(today to 10 * 60_000L, today.minusDays(1) to 25 * 60_000L),
        )

        assertEquals(10 * 60_000L, stats.todayMs)
        assertEquals(35 * 60_000L, stats.totalMs)
        assertTrue(stats.hasAnyData)
    }

    @Test
    fun `今天还没读不算断连续`() {
        val stats = ReadingStats(
            today = today,
            daily = mapOf(today.minusDays(1) to 60_000L, today.minusDays(2) to 60_000L),
        )

        assertEquals(2, stats.streakDays)
    }

    @Test
    fun `连续天数遇到缺口就停`() {
        val stats = ReadingStats(
            today = today,
            daily = mapOf(
                today to 60_000L,
                today.minusDays(1) to 60_000L,
                today.minusDays(3) to 60_000L,
            ),
        )

        assertEquals(2, stats.streakDays)
        assertEquals(2, stats.longestStreakDays)
    }

    @Test
    fun `完全没有记录时连续天数与总时长都是零`() {
        val stats = ReadingStats(today = today)

        assertEquals(0, stats.streakDays)
        assertEquals(0L, stats.totalMs)
        assertFalse(stats.hasAnyData)
    }

    @Test
    fun `近七天缺口补零且按日期升序`() {
        val stats = ReadingStats(
            today = today,
            daily = mapOf(today to 60_000L, today.minusDays(2) to 120_000L),
        )

        val days = stats.recentDays(7)

        assertEquals(7, days.size)
        assertEquals(today.minusDays(6), days.first().day)
        assertEquals(today, days.last().day)
        assertEquals(0L, days[5].durationMs)
        assertEquals(120_000L, days[4].durationMs)
        assertEquals(120_000L, stats.peakMs(7))
    }

    @Test
    fun `月历固定四十二格且首格为周一`() {
        val stats = ReadingStats(today = today)

        val grid = stats.monthGrid(YearMonth.of(2026, 11))

        assertEquals(ReadingStats.GRID_CELLS, grid.size)

        assertEquals(LocalDate.of(2026, 11, 1).dayOfWeek.value, 7)
        assertEquals(listOf(null, null, null, null, null, null, LocalDate.of(2026, 11, 1)), grid.take(7))
        assertEquals(LocalDate.of(2026, 11, 30), grid[6 + 29])
    }

    @Test
    fun `每日目标默认关闭且进度为零`() {
        val goal = DailyGoal()

        assertFalse(goal.enabled)
        assertEquals(0f, goal.progress(100 * 60_000L), 0.0001f)
    }

    @Test
    fun `每日目标进度封顶为一`() {
        val goal = DailyGoal(enabled = true, targetMinutes = 30)

        assertEquals(0.5f, goal.progress(15 * 60_000L), 0.0001f)
        assertEquals(1f, goal.progress(90 * 60_000L), 0.0001f)
    }

    @Test
    fun `每日目标分钟数按步长归一`() {
        assertEquals(30, DailyGoal.normalize(30))
        assertEquals(30, DailyGoal.normalize(32))
        assertEquals(DailyGoal.MIN_MINUTES, DailyGoal.normalize(0))
        assertEquals(DailyGoal.MAX_MINUTES, DailyGoal.normalize(9999))
    }

    @Test
    fun `时长文案按量级换单位`() {
        assertEquals("45 秒", formatReadingDuration(45_000L))
        assertEquals("12 分钟", formatReadingDuration(12 * 60_000L))
        assertEquals("1 小时", formatReadingDuration(60 * 60_000L))
        assertEquals("1 小时 23 分", formatReadingDuration(83 * 60_000L))
        assertEquals("0 分钟", formatReadingDuration(0L))
    }
}
