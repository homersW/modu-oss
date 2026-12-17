package com.iread.feature.bookshelf

import android.content.Context
import android.util.Log
import android.view.Choreographer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import java.io.File
import kotlin.math.max

internal object ShelfFrameProbe {

    private const val TAG = "ShelfFrames"

    private const val JANKY_MS = 24L

    private const val MIN_FRAMES = 120

    private const val BAD_MAX_MS = 50L

    private const val MAX_SAMPLES = 20_000

    private var running = false
    private var mode: String = ""
    private var context: Context? = null
    private var lastFrameNs = 0L
    private val intervals = ArrayList<Long>(1024)

    @Volatile
    var itemCompositions: Long = 0L
        private set

    @Volatile
    var decodeCount: Long = 0L
        private set

    @Volatile
    var decodeMillis: Long = 0L
        private set

    fun noteDecode(millis: Long) {
        decodeCount++
        decodeMillis += millis
    }

    private val callback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (!running) return
            if (lastFrameNs != 0L && intervals.size < MAX_SAMPLES) {

                val delta = (frameTimeNanos - lastFrameNs) / 1_000_000
                if (delta > 0) intervals += delta
            }
            lastFrameNs = frameTimeNanos
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    fun noteItemComposition() {

        itemCompositions++
    }

    fun start(ctx: Context, modeName: String) {
        if (running) stop()
        context = ctx.applicationContext
        mode = modeName
        intervals.clear()
        itemCompositions = 0L
        decodeCount = 0L
        decodeMillis = 0L
        lastFrameNs = 0L
        running = true
        Choreographer.getInstance().postFrameCallback(callback)
    }

    fun stop() {
        if (!running) return
        running = false
        runCatching { Choreographer.getInstance().removeFrameCallback(callback) }
        val line = buildLine() ?: return
        Log.i(TAG, line)
        val ctx = context ?: return

        io.execute {
            listOfNotNull(ctx.filesDir, ctx.getExternalFilesDir(null)).forEach { dir ->
                runCatching {
                    val file = File(dir, "shelf_frames.txt")
                    file.appendText(line + "\n")

                    val lines = file.readLines()
                    if (lines.size > 40) file.writeText(lines.takeLast(40).joinToString("\n") + "\n")
                }
            }
        }
    }

    private val io = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "shelf-frames").apply { isDaemon = true }
    }

    private fun buildLine(): String? = summarizeFrames(
        mode = mode,
        intervals = intervals,
        compositions = itemCompositions,
        decodes = decodeCount,
        decodeMillis = decodeMillis,
        stamp = java.text.SimpleDateFormat("MM-dd HH:mm:ss", java.util.Locale.US)
            .format(java.util.Date()),
    )
}

internal fun summarizeFrames(
    mode: String,
    intervals: List<Long>,
    compositions: Long,
    stamp: String,
    decodes: Long = 0L,
    decodeMillis: Long = 0L,
): String? {
    if (intervals.size < 120) return null
    val sorted = intervals.sorted()
    val janky = sorted.count { it >= 24L }
    val maxMs = sorted.last()
    val ratio = janky.toFloat() / sorted.size
    if (ratio < 0.03f && maxMs < 50L) return null

    fun p(percent: Float) = sorted[((sorted.size - 1) * percent).toInt()]
    return buildString {
        append(stamp)
        append(" mode=").append(mode)
        append(" frames=").append(sorted.size)
        append(" janky=").append(janky).append("(").append((ratio * 100).toInt()).append("%)")
        append(" p50=").append(p(0.5f)).append("ms")
        append(" p95=").append(p(0.95f)).append("ms")
        append(" max=").append(maxMs).append("ms")
        append(" cardCompositions=").append(compositions)
        append(" perFrame=").append(
            String.format(java.util.Locale.US, "%.1f", compositions.toFloat() / sorted.size.coerceAtLeast(1)),
        )
        append(" decodes=").append(decodes)
        append(" decodeAvg=").append(
            if (decodes > 0) "${decodeMillis / decodes}ms" else "-",
        )
        append(" decodeTotal=").append(decodeMillis).append("ms")
    }
}

@Composable
internal fun rememberShelfFrameProbe(mode: ShelfViewMode) {
    val context = LocalContext.current
    DisposableEffect(mode) {
        ShelfFrameProbe.start(context, mode.name)
        onDispose { ShelfFrameProbe.stop() }
    }
}
