package com.iread.feature.reader

import android.graphics.Typeface

object ReaderFonts {

    private val cache = HashMap<String, Typeface>()
    private val missing = HashSet<String>()

    @Volatile
    private var loader: ((String) -> Typeface?)? = null

    fun install(resolver: ((String) -> Typeface?)?) {
        synchronized(cache) {
            cache.clear()
            missing.clear()
            loader = resolver
        }
    }

    fun local(fontId: String): Typeface? {
        if (fontId.isEmpty()) return null
        val resolve = loader ?: return null

        synchronized(cache) {
            cache[fontId]?.let { return it }

            if (fontId in missing) return null

            val typeface = runCatching { resolve(fontId) }.getOrNull()
            if (typeface == null) {
                missing += fontId
                return null
            }
            cache[fontId] = typeface
            return typeface
        }
    }
}
