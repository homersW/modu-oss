package com.iread.feature.bookshelf

interface ShelfFilePort {

    suspend fun deleteSource(uri: String): ShelfFileResult

    fun share(uri: String, title: String): Boolean

    suspend fun importCover(bookId: String, imageUri: String): ShelfFileResult

    suspend fun clearCover(bookId: String): ShelfFileResult
}

sealed interface ShelfFileResult {

    data class Done(val newUri: String? = null, val message: String? = null) : ShelfFileResult

    data class Rejected(val reason: String) : ShelfFileResult
}
