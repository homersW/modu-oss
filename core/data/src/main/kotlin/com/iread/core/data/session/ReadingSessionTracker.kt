package com.iread.core.data.session

import com.iread.core.model.ReadingSession
import com.iread.core.model.ReadingSessionRule
import java.util.UUID

class ReadingSessionTracker(
    private val bookId: String,
    private val newId: () -> String = { UUID.randomUUID().toString() },
    private val idlePauseMs: Long = ReadingSessionRule.IDLE_PAUSE_MS,
) {

    private var sessionId: String? = null
    private var startedAt: Long = 0L

    private var countedTo: Long = 0L
    private var lastInteractionAt: Long = 0L
    private var accumulatedMs: Long = 0L

    private var lastFlushedMs: Long = 0L

    var visible: Boolean = false
        private set

    var paused: Boolean = false
        private set

    val currentMs: Long get() = accumulatedMs

    fun setVisible(visible: Boolean, now: Long): ReadingSession? {
        if (visible == this.visible) {

            return null
        }
        if (visible) {
            sessionId = newId()
            startedAt = now
            countedTo = now
            lastInteractionAt = now
            accumulatedMs = 0L
            lastFlushedMs = 0L
            paused = false
            this.visible = true
            return null
        }
        val closing = sessionId
        accumulate(now)
        this.visible = false
        paused = false
        val result = build(closing, now)
        sessionId = null
        accumulatedMs = 0L
        return result?.takeIf { it.durationMs >= ReadingSessionRule.MIN_RECORD_MS }
    }

    fun onInteraction(now: Long) {
        if (!visible) return
        lastInteractionAt = now
        if (paused) {

            paused = false
            countedTo = maxOf(countedTo, now)
        }
    }

    fun tick(now: Long): ReadingSession? {
        if (!visible) return null
        accumulate(now)
        if (!paused && now - lastInteractionAt >= idlePauseMs) {
            paused = true
        }
        return if (accumulatedMs - lastFlushedMs >= ReadingSessionRule.FLUSH_INTERVAL_MS) {
            lastFlushedMs = accumulatedMs
            build(sessionId, now)
        } else {
            null
        }
    }

    fun snapshot(now: Long): ReadingSession? {
        if (!visible) return null
        accumulate(now)
        return build(sessionId, now)
    }

    private fun accumulate(now: Long) {
        if (!visible) return

        val countedUntil = minOf(now, lastInteractionAt + idlePauseMs)
        if (countedUntil > countedTo) {
            accumulatedMs += countedUntil - countedTo
            countedTo = countedUntil
        }
    }

    private fun build(id: String?, now: Long): ReadingSession? {
        if (id == null || accumulatedMs <= 0L) return null
        return ReadingSession(
            id = id,
            bookId = bookId,
            startAt = startedAt,
            endAt = now,
            durationMs = accumulatedMs,
            valid = accumulatedMs >= ReadingSessionRule.MIN_VALID_MS,
        )
    }
}
