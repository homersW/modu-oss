package com.iread.engine.reader

import com.iread.core.model.ReadingPosition

interface ReadingLocator {

    suspend fun describe(position: ReadingPosition): PositionSnapshot

    suspend fun positionAtPage(chapterIndex: Int, pageIndex: Int): ReadingPosition

    suspend fun repaginate(layout: PageLayout, anchor: ReadingPosition): PositionSnapshot
}

data class PositionSnapshot(
    val chapterIndex: Int,
    val chapterTitle: String,
    val charOffset: Int,

    val virtualPage: Int,
    val chapterPageCount: Int,

    val percent: Float,

    val chapterPercent: Float,
)
