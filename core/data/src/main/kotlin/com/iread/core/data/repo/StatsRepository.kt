package com.iread.core.data.repo

import com.iread.core.database.IReadDatabase
import com.iread.core.database.entity.ReadingSessionEntity
import com.iread.core.model.BookReadingTime
import com.iread.core.model.DailyGoal
import com.iread.core.model.ReadingSession
import com.iread.core.model.ReadingStats
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class StatsRepository(
    private val db: IReadDatabase,

    private val prefs: PrefsRepository,
    private val clock: () -> Long = System::currentTimeMillis,

    private val zoneProvider: () -> ZoneId = ZoneId::systemDefault,
) {

    private val dao = db.statsDao()

    suspend fun saveSession(session: ReadingSession) = dao.saveSession(
        ReadingSessionEntity(
            id = session.id,
            bookId = session.bookId,
            startAt = session.startAt,
            endAt = session.endAt,
            durationMs = session.durationMs,
            valid = session.valid,
        ),
    )

    fun observeStats(): Flow<ReadingStats> {
        val zone = zoneProvider()
        val today = todayOf(zone)
        val from = today.minusDays((WINDOW_DAYS - 1).toLong())
            .atStartOfDay(zone).toInstant().toEpochMilli()
        return combine(
            dao.observeSlicesSince(from),
            dao.observeFinishedCount(),
            dao.observeBookDurations(from, TOP_BOOKS),
        ) { slices, finished, books ->
            ReadingStats(
                today = today,
                daily = ReadingStats.aggregate(slices, zone),
                finishedCount = finished,
                bookTimes = books.map {
                    BookReadingTime(
                        bookId = it.bookId,
                        title = it.title,
                        durationMs = it.durationMs,
                        lastReadAt = it.lastReadAt,
                    )
                },
            )
        }
    }

    suspend fun clearSessions(): Int = dao.clearAllSessions()

    suspend fun sessionCount(): Int = dao.sessionCount()

    fun observeGoal(): Flow<DailyGoal> = prefs.observe(KEY_DAILY_GOAL).map { GoalCodec.decode(it) }

    suspend fun setGoal(goal: DailyGoal) {
        prefs.write(KEY_DAILY_GOAL, GoalCodec.encode(goal))
    }

    suspend fun shouldAutoFinish(bookId: String): Boolean =
        prefs.read("$KEY_AUTO_FINISHED$bookId") != "1"

    suspend fun markAutoFinished(bookId: String) {
        prefs.write("$KEY_AUTO_FINISHED$bookId", "1")
    }

    private fun todayOf(zone: ZoneId): LocalDate =
        Instant.ofEpochMilli(clock()).atZone(zone).toLocalDate()

    private object GoalCodec {
        fun encode(goal: DailyGoal): String =
            "${goal.enabled}:${DailyGoal.normalize(goal.targetMinutes)}"

        fun decode(raw: String?): DailyGoal {
            if (raw.isNullOrBlank()) return DailyGoal()
            val parts = raw.split(':')
            val enabled = parts.getOrNull(0)?.toBooleanStrictOrNull() ?: false
            val minutes = parts.getOrNull(1)?.toIntOrNull() ?: DailyGoal.DEFAULT_MINUTES
            return DailyGoal(enabled = enabled, targetMinutes = DailyGoal.normalize(minutes))
        }
    }

    companion object {

        const val WINDOW_DAYS = 370

        const val TOP_BOOKS = 5

        const val KEY_DAILY_GOAL = "stats.daily_goal"

        private const val KEY_AUTO_FINISHED = "stats.finish_prompted."
    }
}
