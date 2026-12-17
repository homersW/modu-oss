package com.iread.core.model

class SessionClock(
    private val wallNow: () -> Long = System::currentTimeMillis,
    private val monotonicNow: () -> Long = { System.nanoTime() / 1_000_000L },
) {

    private var anchorWall: Long = 0L
    private var anchorMonotonic: Long = 0L
    private var anchored: Boolean = false

    fun startSession() {
        anchorWall = wallNow()
        anchorMonotonic = monotonicNow()
        anchored = true
    }

    fun now(): Long {
        if (!anchored) return wallNow()
        val elapsed = monotonicNow() - anchorMonotonic
        return anchorWall + elapsed.coerceAtLeast(0L)
    }
}
