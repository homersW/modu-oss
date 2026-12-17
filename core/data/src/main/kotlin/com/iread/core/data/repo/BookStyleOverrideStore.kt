package com.iread.core.data.repo

import com.iread.core.database.IReadDatabase
import com.iread.core.database.entity.BookStyleOverrideEntity
import com.iread.core.model.ReaderStyle
import com.iread.core.model.ReaderStyleFields
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class BookStyleOverrideStore(
    private val db: IReadDatabase,
) {

    private val dao = db.bookStyleOverrideDao()

    suspend fun overridesOf(bookId: String): Map<String, String> =
        dao.overridesOf(bookId).associate { it.styleKey to it.styleValue }

    fun observe(bookId: String): Flow<Map<String, String>> =
        dao.observe(bookId).map { rows -> rows.associate { it.styleKey to it.styleValue } }

    suspend fun save(bookId: String, overrides: Map<String, String>) {

        dao.clear(bookId)
        if (overrides.isEmpty()) return
        dao.upsert(overrides.map { (key, value) -> BookStyleOverrideEntity(bookId, key, value) })
    }

    suspend fun clear(bookId: String) = dao.clear(bookId)

    suspend fun saveDiff(bookId: String, global: ReaderStyle, resolved: ReaderStyle) {
        save(bookId, ReaderStyleFields.diff(global, resolved))
    }

    fun resolve(global: ReaderStyle, overrides: Map<String, String>): ReaderStyle =
        ReaderStyleFields.apply(global, overrides)
}
