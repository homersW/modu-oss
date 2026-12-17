package com.iread.core.data.repo

import com.iread.core.model.ReaderStyle
import com.iread.core.model.ReaderStyleCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class ReaderStyleStore(
    private val prefs: PrefsRepository,
) {

    fun observe(): Flow<ReaderStyle> =
        prefs.observe(KEY).map { ReaderStyleCodec.decode(it) }

    suspend fun load(): ReaderStyle = ReaderStyleCodec.decode(prefs.read(KEY))

    suspend fun save(style: ReaderStyle) {
        prefs.write(KEY, ReaderStyleCodec.encode(style.normalized()))
    }

    suspend fun reset(): ReaderStyle {
        val default = ReaderStyle.Default
        save(default)
        return default
    }

    companion object {
        const val KEY = "reader.style"
    }
}
