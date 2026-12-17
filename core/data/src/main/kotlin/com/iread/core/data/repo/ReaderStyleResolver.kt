package com.iread.core.data.repo

import com.iread.core.model.ReaderStyle

class ReaderStyleResolver(
    private val global: ReaderStyleStore,
    private val overrides: BookStyleOverrideStore,
    private val prefs: PrefsRepository,
) {

    suspend fun resolve(bookId: String): ReaderStyle {
        val base = global.load()
        if (!isPerBook(bookId)) return base
        return overrides.resolve(base, overrides.overridesOf(bookId))
    }

    suspend fun isPerBook(bookId: String): Boolean = prefs.read(flagKey(bookId)) == "1"

    suspend fun setPerBook(bookId: String, perBook: Boolean, current: ReaderStyle) {
        if (perBook) {
            prefs.write(flagKey(bookId), "1")

            overrides.saveDiff(bookId, global.load(), current)
        } else {
            prefs.write(flagKey(bookId), "0")
            overrides.clear(bookId)
        }
    }

    suspend fun saveEdit(bookId: String, style: ReaderStyle) {
        if (!isPerBook(bookId)) {
            global.save(style)
            return
        }
        overrides.saveDiff(bookId, global.load(), style)
    }

    suspend fun resetToGlobal(bookId: String) {
        prefs.write(flagKey(bookId), "0")
        overrides.clear(bookId)
    }

    private fun flagKey(bookId: String): String = "$PER_BOOK_PREFIX.$bookId"

    companion object {
        const val PER_BOOK_PREFIX = "book.style.perbook"
    }
}
