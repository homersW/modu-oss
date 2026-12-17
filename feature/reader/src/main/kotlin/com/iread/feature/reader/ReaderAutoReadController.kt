package com.iread.feature.reader

import com.iread.core.model.PageTurnMode
import com.iread.core.model.ReaderStyle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

internal class ReaderAutoReadController(
    private val scope: CoroutineScope,
    private val now: () -> Long,
    private val env: ReaderAutoReadEnv,
) {

    internal interface ReaderAutoReadEnv {

        val on: Boolean

        val level: Int

        val turnMode: PageTurnMode

        val panelOpen: Boolean

        val atLastPage: Boolean

        fun setOn(on: Boolean)

        fun nextPage()

        fun message(text: String)
    }

    private var job: Job? = null

    private var startedAt = 0L

    fun setAutoRead(on: Boolean, message: String? = null) {
        if (env.on == on) {

            message?.let(env::message)
            return
        }

        startedAt = now()
        env.setOn(on)
        restartTimer()
        env.message(message ?: if (on) "自动阅读 ${label()}" else "已停止自动阅读")
    }

    fun toggle() = setAutoRead(!env.on)

    fun restartTimer() {
        job?.cancel()
        job = null
        if (!env.on) return
        startedAt = now()
        if (env.turnMode == PageTurnMode.SCROLL) return

        job = scope.launch {
            while (isActive) {
                delay(intervalMs())
                if (!env.on) break

                if (env.panelOpen) continue
                if (env.atLastPage) {
                    halt()
                    env.message("已到最后一页，自动阅读停止")
                    break
                }
                env.nextPage()
            }
        }
    }

    fun pauseOnInteraction() {
        if (!env.on) return
        if (env.panelOpen) return
        if (now() - startedAt < GRACE_MS) return
        halt()
        env.message("已暂停自动阅读")
    }

    private fun halt() {
        job?.cancel()
        job = null
        if (env.on) env.setOn(false)
    }

    private fun intervalMs(): Long {
        val level = env.level.coerceIn(1, ReaderStyle.AUTO_READ_PAGE_MS.size)
        return ReaderStyle.AUTO_READ_PAGE_MS[level - 1]
    }

    private fun label(): String {
        val level = env.level.coerceIn(1, ReaderStyle.AUTO_READ_LABELS.size)
        return ReaderStyle.AUTO_READ_LABELS[level - 1]
    }

    private companion object {

        const val GRACE_MS = 600L
    }
}
