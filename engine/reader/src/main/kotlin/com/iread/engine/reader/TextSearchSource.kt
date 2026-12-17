package com.iread.engine.reader

import com.iread.core.model.ReadingPosition

interface TextSearchSource {

    suspend fun search(
        query: String,
        limit: Int = DEFAULT_SEARCH_LIMIT,
        onProgress: (Float) -> Unit = {},
    ): TextSearchResult
}

data class TextSearchHit(

    val chapterIndex: Int,

    val charOffset: Int,

    val length: Int,

    val snippet: String,

    val snippetHitStart: Int,

    val snippetHitEnd: Int,
) {

    fun positionOf(): ReadingPosition = ReadingPosition(chapterIndex, charOffset)
}

data class TextSearchResult(
    val hits: List<TextSearchHit>,

    val truncated: Boolean,
) {
    companion object {
        val Empty = TextSearchResult(emptyList(), false)
    }
}

const val DEFAULT_SEARCH_LIMIT = 500
