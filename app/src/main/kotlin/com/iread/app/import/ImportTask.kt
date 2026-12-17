package com.iread.app.import

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateOf
import com.iread.core.data.usecase.ImportOutcome
import com.iread.core.data.usecase.importDiagnostic
import com.iread.core.data.usecase.ImportProgress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicIntegerArray
import kotlin.coroutines.coroutineContext

enum class ImportStage(val label: String) {
    INSPECTING("正在检查文件"),
    HASHING("正在校验内容"),
    PARSING("正在解析正文"),
    WRITING("正在写入书架"),
}

data class ImportUiState(
    val displayName: String,
    val stage: ImportStage,
    val fraction: Float,
) {
    companion object {
        const val FALLBACK_NAME = "正在导入"
    }
}

internal object ImportProgressMapper {

    private const val INSPECT_END = 0.02f
    private const val HASH_END = 0.32f
    private const val PARSE_END = 0.95f

    fun map(progress: ImportProgress): Pair<ImportStage, Float> = when (progress) {
        ImportProgress.Inspecting -> ImportStage.INSPECTING to 0f
        is ImportProgress.Hashing -> {
            val ratio = progress.fraction.coerceIn(0f, 1f)
            ImportStage.HASHING to lerp(INSPECT_END, HASH_END, ratio)
        }
        is ImportProgress.Parsing -> {
            val ratio = progress.fraction.coerceIn(0f, 1f)
            ImportStage.PARSING to lerp(HASH_END, PARSE_END, ratio)
        }
        ImportProgress.Writing -> ImportStage.WRITING to PARSE_END
    }

    private fun lerp(from: Float, to: Float, ratio: Float): Float = from + (to - from) * ratio
}

@Stable

private const val TAG = "IReadImport"

/** 导入任务的状态与调度。 */
class ImportTask(
    private val scope: CoroutineScope,
    private val importer: ImportPort,

    private val workers: Int = DEFAULT_WORKERS,
) {

    var state: ImportUiState? by mutableStateOf(null)
        private set

    var job: Job? by mutableStateOf(null)
        private set

    var result: BatchImportSummary? by mutableStateOf(null)
        private set

    val running: Boolean get() = job?.isActive == true

    fun start(
        uri: String,
        displayName: String? = null,

        force: Boolean = false,
        onFinished: (ImportOutcome?) -> Unit,
    ) {
        if (running) return
        val name = displayName?.takeIf { it.isNotBlank() } ?: ImportUiState.FALLBACK_NAME
        state = ImportUiState(name, ImportStage.INSPECTING, 0f)
        val task = scope.launch {

            val self = coroutineContext[Job]

            fun report(progress: ImportProgress) {
                self?.ensureActive()
                val (stage, fraction) = ImportProgressMapper.map(progress)
                state = ImportUiState(name, stage, fraction)
            }
            try {
                val outcome = importer.settleBook(importer.prepareBook(uri, force, ::report), ::report)
                onFinished(outcome)
            } catch (_: CancellationException) {
                onFinished(null)
            } catch (e: Exception) {

                android.util.Log.e(TAG, "单本导入失败 uri=$uri", e)
                onFinished(
                    ImportOutcome.Failed(
                        ImportOutcome.Failure.PARSE_ERROR,
                        detail = e.importDiagnostic(),
                    ),
                )
            } finally {
                state = null
                job = null
            }
        }
        job = task
    }

    fun cancel() {
        if (state?.stage == ImportStage.WRITING) return
        job?.cancel()
    }

    fun startBatch(
        files: List<ImportCandidate>,
        onFinished: (BatchImportSummary) -> Unit = {},
    ) {
        if (running) return

        result = null
        if (files.isEmpty()) {
            onFinished(BatchImportSummary(total = 0))
            return
        }
        val total = files.size
        state = ImportUiState(batchLabel(0, total, files[0].name), ImportStage.INSPECTING, 0f)

        val task = scope.launch {
            val self = coroutineContext[Job]
            var imported = 0
            var existing = 0
            var duplicates = 0
            var failed = 0
            val failedItems = mutableListOf<ImportCandidate>()

            val settledFlags = BooleanArray(total)
            val settledCount = AtomicInteger(0)
            var cancelled = false

            val publishLock = Any()
            var published = 0f

            fun publish(stage: ImportStage, label: String, fraction: Float) {
                synchronized(publishLock) {
                    val capped = fraction.coerceIn(0f, 1f)
                    if (capped <= published) return
                    published = capped
                    state = ImportUiState(label, stage, capped)
                }
            }

            try {
                var start = 0
                while (start < total) {

                    self?.ensureActive()
                    val end = chunkEndOf(files, start, workers)
                    val chunk = files.subList(start, end)

                    val slots = AtomicIntegerArray(chunk.size)

                    val prepared = coroutineScope {
                        chunk.mapIndexed { offset, file ->
                            async(Dispatchers.Default) {
                                val report: (ImportProgress) -> Unit = { progress ->

                                    self?.ensureActive()
                                    val (stage, fraction) = ImportProgressMapper.map(progress)
                                    slots.set(offset, (fraction * 1000).toInt())
                                    val inFlight = slots.totalPermille() / 1000f
                                    publish(
                                        stage = stage,
                                        label = batchLabel(start + offset, total, file.name),
                                        fraction = (settledCount.get() + inFlight) / total,
                                    )
                                }
                                offset to importer.prepareBook(uri = file.uri, onProgress = report)
                            }
                        }.awaitAll()
                    }

                    for ((offset, preparation) in prepared.sortedBy { it.first }) {
                        val index = start + offset
                        val file = chunk[offset]
                        val label = batchLabel(index, total, file.name)
                        val outcome = try {
                            importer.settleBook(preparation) { progress ->
                                self?.ensureActive()

                                val (stage, _) = ImportProgressMapper.map(progress)
                                publish(stage, label, settledCount.get().toFloat() / total)
                            }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {

                            android.util.Log.e(TAG, "批量导入单本落库失败 uri=${file.uri}", e)
                            ImportOutcome.Failed(
                                ImportOutcome.Failure.PARSE_ERROR,
                                detail = e.importDiagnostic(),
                            )
                        }
                        settledFlags[index] = true
                        settledCount.incrementAndGet()
                        when (outcome) {
                            is ImportOutcome.Imported -> imported++
                            is ImportOutcome.OpenedExisting -> existing++
                            is ImportOutcome.SkippedDuplicate -> duplicates++
                            is ImportOutcome.Failed -> {
                                failed++

                                failedItems += file
                            }
                        }
                        publish(ImportStage.WRITING, label, settledCount.get().toFloat() / total)
                    }
                    start = end
                }
            } catch (_: CancellationException) {

                cancelled = true
            } finally {
                state = null
                job = null
            }

            val summary = BatchImportSummary(
                total = total,
                imported = imported,
                existing = existing,
                duplicates = duplicates,
                failed = failed,
                cancelled = cancelled,
                failedItems = failedItems,

                remaining = if (cancelled) {
                    files.filterIndexed { index, _ -> !settledFlags[index] }
                } else {
                    emptyList()
                },
            )
            result = summary
            onFinished(summary)
        }
        job = task
    }

    fun retryFailed(onFinished: (BatchImportSummary) -> Unit = {}) {
        val pending = result?.failedItems.orEmpty()
        if (pending.isEmpty() || running) return
        startBatch(pending, onFinished)
    }

    fun resumeBatch(onFinished: (BatchImportSummary) -> Unit = {}) {
        val pending = result?.remaining.orEmpty()
        if (pending.isEmpty() || running) return
        startBatch(pending, onFinished)
    }

    fun dismissResult() {
        result = null
    }

    private fun batchLabel(index: Int, total: Int, name: String): String =
        "${index + 1}/$total · ${name.ifBlank { ImportUiState.FALLBACK_NAME }}"
}

internal fun chunkEndOf(files: List<ImportCandidate>, start: Int, workers: Int): Int {
    if (files[start].sizeBytes >= HEAVY_BOOK_BYTES) return start + 1
    var end = start + 1
    while (end < files.size && end - start < workers && files[end].sizeBytes < HEAVY_BOOK_BYTES) end++
    return end
}

data class ImportCandidate(
    val uri: String,
    val name: String,

    val sizeBytes: Long = 0L,
)

private const val HEAVY_BOOK_BYTES = 12L * 1024 * 1024

private val DEFAULT_WORKERS: Int =
    (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)

private fun AtomicIntegerArray.totalPermille(): Int {
    var sum = 0
    for (i in 0 until length()) sum += get(i)
    return sum
}

data class BatchImportSummary(
    val total: Int,
    val imported: Int = 0,

    val existing: Int = 0,

    val duplicates: Int = 0,
    val failed: Int = 0,
    val cancelled: Boolean = false,

    val failedItems: List<ImportCandidate> = emptyList(),

    val remaining: List<ImportCandidate> = emptyList(),
) {
    val processed: Int get() = imported + existing + duplicates + failed

    val pending: Int get() = remaining.size
}
