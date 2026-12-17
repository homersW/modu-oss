package com.iread.feature.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.iread.core.data.backup.BackupReadResult
import com.iread.core.data.backup.BackupRepository
import com.iread.core.data.export.AnnotationFormat
import com.iread.core.data.backup.ImportPlan
import com.iread.core.data.backup.RestorePreview
import com.iread.core.data.backup.RestoreReport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 备份与恢复页 ViewModel。 */
class BackupViewModel(
    private val repository: BackupRepository,
) : ViewModel() {

    enum class ExportKind { BACKUP, ANNOTATIONS }

    data class UiState(
        val busy: Boolean = false,
        val busyLabel: String = "",
        val message: String? = null,
        val exportText: String? = null,
        val exportKind: ExportKind = ExportKind.BACKUP,
        val exportFormat: AnnotationFormat = AnnotationFormat.MARKDOWN,
        val preview: ImportPlan? = null,
        val previewSnapshotAt: Long = 0L,
        val overwriteConflicts: Boolean = false,
        val report: RestoreReport? = null,
    ) {
        val hasPreview: Boolean get() = preview != null
    }

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    fun beginExport() {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, busyLabel = "正在整理备份…", message = null) }
            try {
                val text = repository.export()
                _state.update { it.copy(busy = false, exportText = text, exportKind = ExportKind.BACKUP) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, message = "导出失败：${e.readable()}") }
            }
        }
    }

    fun beginExportAnnotations(format: AnnotationFormat) {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, busyLabel = "正在整理书签与笔记…", message = null) }
            try {
                val text = repository.exportAnnotations(format)
                _state.update {
                    it.copy(
                        busy = false,
                        exportText = text,
                        exportKind = ExportKind.ANNOTATIONS,
                        exportFormat = format,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, message = "导出失败：${e.readable()}") }
            }
        }
    }

    fun onAnnotationsExportFinished(writtenBytes: Long) {
        _state.update {
            it.copy(
                exportText = null,
                message = if (writtenBytes > 0) {
                    "书签笔记已导出（${(writtenBytes / 1024).coerceAtLeast(1)} KB）"
                } else {
                    "导出失败：无法写入所选位置"
                },
            )
        }
    }

    fun onExportFinished(writtenBytes: Long, fileName: String) {
        _state.update {
            it.copy(
                exportText = null,
                message = if (writtenBytes > 0) "已导出 $fileName（${writtenBytes / 1024} KB）" else "导出失败：无法写入所选位置",
            )
        }
    }

    fun onExportCancelled() {
        _state.update { it.copy(exportText = null) }
    }

    fun preview(text: String) {
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, busyLabel = "正在检查备份文件…", message = null, report = null) }
            try {
                when (val result = repository.preview(text)) {
                    is RestorePreview.Ready -> _state.update {
                        it.copy(
                            busy = false,
                            preview = result.plan,
                            previewSnapshotAt = result.snapshot.createdAt,
                            overwriteConflicts = false,
                        )
                    }

                    is RestorePreview.Failed -> _state.update {
                        it.copy(busy = false, preview = null, message = describe(result.reason))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, message = "读取备份失败：${e.readable()}") }
            }
        }
    }

    fun setOverwriteConflicts(overwrite: Boolean) {
        _state.update { it.copy(overwriteConflicts = overwrite) }
    }

    fun dismissPreview() {
        _state.update { it.copy(preview = null, overwriteConflicts = false) }
    }

    fun applyPreview() {
        val plan = _state.value.preview ?: return
        if (_state.value.busy) return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, busyLabel = "正在写入…", preview = null) }
            val report = try {
                repository.apply(plan, overwriteConflicts = _state.value.overwriteConflicts)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                RestoreReport(failure = e.readable())
            }
            _state.update { it.copy(busy = false, report = report, message = report.summary()) }
        }
    }

    fun dismissReport() {
        _state.update { it.copy(report = null) }
    }

    fun consumeMessage() {
        _state.update { it.copy(message = null) }
    }

    private fun describe(reason: BackupReadResult.Reason): String = when (reason) {
        BackupReadResult.Reason.NOT_JSON -> "这个文件不是备份文件（读不出 JSON）"
        BackupReadResult.Reason.NOT_BACKUP -> "这个文件不是 iread 的备份"
        BackupReadResult.Reason.VERSION_TOO_NEW -> "这个备份来自更新版本的 App，当前版本读不了"

        BackupReadResult.Reason.CHECKSUM_MISMATCH -> "备份文件校验不通过：可能没拷贝完整，或被修改过"
        BackupReadResult.Reason.EMPTY -> "这个备份里没有任何数据"
        BackupReadResult.Reason.UNKNOWN -> "备份文件读不出来"
    }

    private fun Exception.readable(): String = message ?: this::class.simpleName ?: "未知错误"
}
