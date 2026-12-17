package com.iread.feature.reader

import com.iread.core.model.PageTurnMode
import com.iread.core.model.ReaderStyle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReaderAutoReadControllerTest {

    private val dispatcher = StandardTestDispatcher()

    private class FakeEnv(
        override var level: Int = 3,
        override var turnMode: PageTurnMode = PageTurnMode.SLIDE,
        override var panelOpen: Boolean = false,
        override var atLastPage: Boolean = false,
    ) : ReaderAutoReadController.ReaderAutoReadEnv {

        var onValue: Boolean = false
        override val on: Boolean get() = onValue

        var turns = 0
        val messages = mutableListOf<String>()

        override fun setOn(on: Boolean) {
            onValue = on
        }

        override fun nextPage() {
            turns++
        }

        override fun message(text: String) {
            messages += text
        }
    }

    private fun TestScope.controller(env: FakeEnv, clock: () -> Long): ReaderAutoReadController =
        ReaderAutoReadController(scope = this, now = clock, env = env)

    @Test
    fun `开启后按当前档位的间隔翻页`() = runTest(dispatcher) {
        val env = FakeEnv(level = 2)
        val ctrl = controller(env) { 0L }

        ctrl.setAutoRead(true)
        runCurrent()
        assertEquals("刚开启时不该立刻翻页", 0, env.turns)

        advanceTimeBy(11_000)
        assertEquals("没到间隔就不翻", 0, env.turns)

        advanceTimeBy(1_500)
        assertEquals("到 12s 翻一页", 1, env.turns)

        advanceTimeBy(12_000)
        assertEquals("再过一个间隔，第二页", 2, env.turns)

        ctrl.setAutoRead(false)
        runCurrent()
    }

    @Test
    fun `面板开着时不翻页_关掉面板重新起算一整页`() = runTest(dispatcher) {
        val env = FakeEnv(level = 2, panelOpen = true)
        val ctrl = controller(env) { 0L }
        ctrl.setAutoRead(true)
        runCurrent()

        advanceTimeBy(12_000 * 3)
        assertEquals("面板开着时一页都不翻", 0, env.turns)

        env.panelOpen = false
        ctrl.restartTimer()
        runCurrent()

        advanceTimeBy(11_000)
        assertEquals("重新起算，11s 时还没到", 0, env.turns)
        advanceTimeBy(1_500)
        assertEquals("满 12s 才翻", 1, env.turns)

        ctrl.setAutoRead(false)
        runCurrent()
    }

    @Test
    fun `到最后一页自动关闭并说明原因`() = runTest(dispatcher) {
        val env = FakeEnv(level = 2, atLastPage = true)
        val ctrl = controller(env) { 0L }
        ctrl.setAutoRead(true)
        runCurrent()

        advanceTimeBy(12_000)
        advanceTimeBy(1)
        runCurrent()

        assertEquals("到末页不翻页", 0, env.turns)
        assertFalse("开关要自己关掉，不能留一个点不动的开", env.on)
        assertTrue(
            "得说清为什么停：${env.messages}",
            env.messages.any { it.contains("最后一页") },
        )
    }

    @Test
    fun `暂停保留档位`() = runTest(dispatcher) {
        val env = FakeEnv(level = 3)
        val ctrl = controller(env) { 0L }
        ctrl.setAutoRead(true)
        runCurrent()

        ctrl.setAutoRead(false)
        runCurrent()

        assertFalse(env.on)
        assertEquals("速度是档位的事，暂停不该动它", 3, env.level)

        ctrl.setAutoRead(true)
        runCurrent()
        assertTrue("一键回到同一速度", env.on)
        ctrl.setAutoRead(false)
    }

    @Test
    fun `刚开启的宽限窗口内_用户操作不打断`() = runTest(dispatcher) {
        var now = 1_000L
        val env = FakeEnv(level = 2)
        val ctrl = controller(env) { now }

        ctrl.setAutoRead(true)
        runCurrent()

        now += 300
        ctrl.pauseOnInteraction()
        assertTrue("宽限窗口内不能自我打断", env.on)

        now += 400
        ctrl.pauseOnInteraction()
        assertFalse("超过宽限窗口，一碰就停", env.on)
        assertTrue(env.messages.any { it.contains("暂停") })
    }

    @Test
    fun `面板开着时_面板里的操作不关开关`() = runTest(dispatcher) {
        var now = 1_000L
        val env = FakeEnv(level = 2, panelOpen = true)
        val ctrl = controller(env) { now }
        ctrl.setAutoRead(true)
        runCurrent()

        now += 5_000
        ctrl.pauseOnInteraction()

        assertTrue(
            "在设置里每调一次速度就把自动阅读关一次，用户会以为开关坏了",
            env.on,
        )
        ctrl.setAutoRead(false)
    }

    @Test
    fun `改速度立刻按新间隔走`() = runTest(dispatcher) {
        val env = FakeEnv(level = 1)
        val ctrl = controller(env) { 0L }
        ctrl.setAutoRead(true)
        runCurrent()

        advanceTimeBy(10_000)
        assertEquals("只过了 10s，慢档还没到", 0, env.turns)

        env.level = 3
        ctrl.restartTimer()
        runCurrent()

        advanceTimeBy(5_500)
        assertEquals("换档后按 5s 走，不必等满原来的 20s", 1, env.turns)

        ctrl.setAutoRead(false)
        runCurrent()
    }

    @Test
    fun `滚动模式不建计时器`() = runTest(dispatcher) {
        val env = FakeEnv(level = 3, turnMode = PageTurnMode.SCROLL)
        val ctrl = controller(env) { 0L }
        ctrl.setAutoRead(true)
        runCurrent()

        advanceTimeBy(60_000)
        assertEquals(
            "滚动模式的匀速下移由 ContinuousReader 按帧推进，这里再建定时器就成了「一秒翻一页 + 还在滚」",
            0,
            env.turns,
        )
        assertTrue("开关仍然是开着的，只是不由这个计时器驱动", env.on)
        ctrl.setAutoRead(false)
    }

    @Test
    fun `重复开启不会叠出两个计时器`() = runTest(dispatcher) {
        val env = FakeEnv(level = 3)
        val ctrl = controller(env) { 0L }
        ctrl.setAutoRead(true)
        runCurrent()
        ctrl.setAutoRead(true)
        runCurrent()

        advanceTimeBy(5_500)
        assertEquals("只能翻一页：两个计时器会翻两页", 1, env.turns)

        ctrl.setAutoRead(false)
        runCurrent()
    }

    @Test
    fun `越界档位不崩`() = runTest(dispatcher) {
        val env = FakeEnv(level = 99)
        val ctrl = controller(env) { 0L }
        ctrl.setAutoRead(true)
        runCurrent()

        val fastest = ReaderStyle.AUTO_READ_PAGE_MS.last()
        advanceTimeBy(fastest + 100)
        assertEquals(1, env.turns)
        ctrl.setAutoRead(false)
    }
}
