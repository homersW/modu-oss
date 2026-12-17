package com.iread.core.data.session

import com.iread.core.model.SessionClock
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionClockTest {

    private class FakeClocks(val wallStart: Long = 1_700_000_000_000L) {
        var wall: Long = wallStart
        var mono: Long = 0L
        val clock = SessionClock(wallNow = { wall }, monotonicNow = { mono })
    }

    @Test
    fun `没有会话时就是壁钟`() {
        val fake = FakeClocks()

        assertEquals(fake.wallStart, fake.clock.now())
        fake.wall += 12_345
        assertEquals(fake.wall, fake.clock.now())
    }

    @Test
    fun `会话内把系统时间往前拨，时长只按真实流逝算`() {
        val fake = FakeClocks()
        fake.clock.startSession()
        fake.mono += 60_000
        fake.wall += 3_600_000
        fake.mono += 5_000

        assertEquals(fake.wallStart + 65_000, fake.clock.now())
    }

    @Test
    fun `会话内把系统时间往后拨，时间不会倒流`() {
        val fake = FakeClocks()
        fake.clock.startSession()
        fake.mono += 30_000
        fake.wall -= 3_600_000

        assertEquals(fake.wallStart + 30_000, fake.clock.now())
    }

    @Test
    fun `改完时间再开新会话，用新的壁钟做锚`() {
        val fake = FakeClocks()
        fake.clock.startSession()
        fake.mono += 10_000

        fake.wall += 86_400_000
        fake.clock.startSession()

        assertEquals(fake.wall, fake.clock.now())
    }

    @Test
    fun `单调时钟若回退也不产生负增长`() {
        val fake = FakeClocks()
        fake.clock.startSession()
        fake.mono -= 1_000

        assertEquals(fake.wallStart, fake.clock.now())
    }

    @Test
    fun `接到计时器上：改系统时间不影响已累计时长`() {
        val fake = FakeClocks()
        val tracker = ReadingSessionTracker(bookId = "b1")

        fake.clock.startSession()
        tracker.setVisible(true, fake.clock.now())
        fake.mono += 60_000
        tracker.tick(fake.clock.now())

        fake.wall += 3_600_000
        fake.mono += 5_000
        tracker.tick(fake.clock.now())

        assertEquals(65_000L, tracker.currentMs)
    }

    @Test
    fun `接到计时器上：把系统时间往后拨不会停表`() {
        val fake = FakeClocks()
        val tracker = ReadingSessionTracker(bookId = "b1")

        fake.clock.startSession()
        tracker.setVisible(true, fake.clock.now())
        fake.mono += 20_000
        tracker.tick(fake.clock.now())

        fake.wall -= 3_600_000
        fake.mono += 20_000
        tracker.tick(fake.clock.now())

        assertEquals(40_000L, tracker.currentMs)
        assertEquals(false, tracker.paused)
    }
}
