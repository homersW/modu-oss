package com.iread.core.data.repo

import com.iread.core.database.IReadDatabase
import com.iread.core.database.entity.PreferenceEntity
import com.iread.core.database.entity.SearchHistoryEntity
import com.iread.core.model.SearchHistoryItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class PrefsRepository(
    private val db: IReadDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    private val dao = db.prefsDao()

    suspend fun read(key: String): String? = dao.read(key)

    fun observe(key: String): Flow<String?> = dao.observe(key)

    suspend fun write(key: String, value: String) =
        dao.write(PreferenceEntity(prefKey = key, prefValue = value))

    suspend fun readInt(key: String): Int? = dao.read(key)?.toIntOrNull()

    suspend fun readBoolean(key: String): Boolean? = dao.read(key)?.toBooleanStrictOrNull()

    fun observeSearchHistory(scope: String): Flow<List<SearchHistoryItem>> =
        dao.observeSearchHistory(scope).map { list ->
            list.map { SearchHistoryItem(scope = it.scope, keyword = it.keyword, lastUsedAt = it.lastUsedAt) }
        }

    suspend fun recordSearch(scope: String, keyword: String) {
        val trimmed = keyword.trim()
        if (trimmed.isEmpty()) return

        dao.upsertSearchHistory(
            SearchHistoryEntity(scope = scope, keyword = trimmed, lastUsedAt = clock()),
        )

        dao.trimSearchHistory(scope, SEARCH_HISTORY_LIMIT)
    }

    suspend fun removeSearch(scope: String, keyword: String) = dao.deleteSearchHistory(scope, keyword)

    suspend fun clearSearchHistory(scope: String) = dao.clearSearchHistory(scope)

    companion object {

        const val SEARCH_HISTORY_LIMIT = 10
    }
}
