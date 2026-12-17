package com.iread.core.data.repo

import com.iread.core.model.ReaderPresetId
import com.iread.core.model.ReaderStyle
import com.iread.core.model.ReaderStyleCodec

class ReaderPresetStore(
    private val prefs: PrefsRepository,
) {

    suspend fun load(): Map<ReaderPresetId, ReaderStyle> =
        ReaderPresetId.entries.associateWith { id ->

            prefs.read(keyOf(id))?.let { ReaderStyleCodec.decode(it) } ?: id.style
        }

    suspend fun save(id: ReaderPresetId, style: ReaderStyle) {
        prefs.write(keyOf(id), ReaderStyleCodec.encode(style.normalized()))
    }

    suspend fun reset(id: ReaderPresetId) {
        prefs.write(keyOf(id), ReaderStyleCodec.encode(id.style.normalized()))
    }

    private fun keyOf(id: ReaderPresetId): String = "$KEY_PREFIX.${id.name}"

    companion object {
        const val KEY_PREFIX = "reader.preset"
    }
}
