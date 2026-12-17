package com.iread.core.data.benchmark

import com.iread.core.model.OpenTrace
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

object OpenTraceLog {

    const val MAX = 20

    private val _traces = MutableStateFlow<List<OpenTrace>>(emptyList())

    val traces: StateFlow<List<OpenTrace>> = _traces

    fun record(trace: OpenTrace) {
        _traces.value = (listOf(trace) + _traces.value).take(MAX)
    }

    fun clear() {
        _traces.value = emptyList()
    }
}
