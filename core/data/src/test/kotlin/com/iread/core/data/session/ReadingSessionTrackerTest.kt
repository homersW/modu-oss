package com.iread.core.data.session

import com.iread.core.model.ReadingSessionRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadingSessionTrackerTest {

    private val second = 1_000L
    private val minute = 60 * second

    private fun tracker(): ReadingSessionTracker {
        var n = 0
        return ReadingSessionTracker(bookId = "book-1", newId = { "s-${++n}" })
    }

    @Test
    fun `一直有操作时全程累计`() {
        val t = tracker()
        t.setVisible(true, now = 0L)
        repeat(11) { step ->
            t.onInteraction(step * 30 * second.toLong())
            t.tick(step * 30 * second.toLong())
        }
        t.snapshot(5 * minute)

        assertEquals(5 * minute, t.currentMs)
        assertFalse(t.paused)
    }

    @Test
    fun `五分钟无操作后暂停且宽限期计入`() {
        val t = tracker()
        t.setVisible(true, now = 0L)

        t.tick(10 * minute)

        assertEquals(ReadingSessionRule.IDLE_PAUSE_MS, t.currentMs)
        assertTrue(t.paused)
    }

    @Test
    fun `暂停后继续不补中间空白`() {
        val t = tracker()
        t.setVisible(true, now = 0L)
        t.tick(10 * minute)

        t.onInteraction(20 * minute)
        t.tick(22 * minute)

        assertFalse(t.paused)

        assertEquals(7 * minute, t.currentMs)
    }

    @Test
    fun `关闭可见时吐出会话并清空`() {
        val t = tracker()
        t.setVisible(true, now = 0L)
        t.onInteraction(0L)

        val closed = t.setVisible(false, now = 2 * minute)

        assertNotNull(closed)
        assertEquals(2 * minute, closed!!.durationMs)
        assertEquals(0L, closed.startAt)
        assertTrue(closed.valid)
        assertEquals("book-1", closed.bookId)
        assertEquals(0L, t.currentMs)
    }

    @Test
    fun `重复设为可见不会切开当前会话`() {
        val t = tracker()
        t.setVisible(true, now = 0L)
        t.tick(1 * minute)

        t.setVisible(true, now = 1 * minute)
        t.tick(2 * minute)

        assertEquals(2 * minute, t.currentMs)
    }

    @Test
    fun `正文被遮挡期间不计时`() {
        val t = tracker()
        t.setVisible(true, now = 0L)
        t.onInteraction(0L)
        t.tick(1 * minute)

        val closed = t.setVisible(false, now = 1 * minute)

        assertEquals(1 * minute, closed!!.durationMs)
        assertNull(t.tick(30 * minute))
        assertNull(t.snapshot(30 * minute))
        assertEquals(0L, t.currentMs)
    }

    @Test
    fun `不足一秒不落行`() {
        val t = tracker()
        t.setVisible(true, now = 0L)

        val closed = t.setVisible(false, now = 300L)

        assertNull(closed)
    }

    @Test
    fun `不足五秒记为无效会话`() {
        val t = tracker()
        t.setVisible(true, now = 0L)

        val closed = t.setVisible(false, now = 3 * second)

        assertNotNull(closed)
        assertFalse(closed!!.valid)
    }

    @Test
    fun `心跳按三秒节流而不是每跳都写`() {
        val t = tracker()
        t.setVisible(true, now = 0L)

        assertNull(t.tick(5 * second))
        assertNull(t.tick(10 * second))
        assertNull(t.tick(25 * second))

        assertNotNull(t.tick(30 * second))
        assertNull(t.tick(35 * second))
        assertNotNull(t.tick(60 * second))
    }

    @Test
    fun `时钟倒退不会产生负累计`() {
        val t = tracker()
        t.setVisible(true, now = 100 * second)

        t.tick(90 * second)

        assertEquals(0L, t.currentMs)
    }

    @Test
    fun `再次可见是新会话`() {
        val t = tracker()
        t.setVisible(true, now = 0L)
        val first = t.setVisible(false, now = 2 * minute)
        t.setVisible(true, now = 10 * minute)
        val second = t.setVisible(false, now = 11 * minute)

        assertNotNull(first)
        assertNotNull(second)
        assertNotEquals(first!!.id, second!!.id)
        assertEquals(1 * minute, second.durationMs)
    }
}
