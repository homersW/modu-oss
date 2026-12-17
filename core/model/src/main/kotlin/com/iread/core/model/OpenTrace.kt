package com.iread.core.model

data class OpenTrace(

    val at: Long,
    val bookTitle: String,
    val format: String,
    val sizeBytes: Long,
    val chapters: Int,
    val metaMs: Long,
    val textMs: Long,
    val layoutMs: Long,
) {
    val totalMs: Long get() = metaMs + textMs + layoutMs

    val sizeMb: Double get() = sizeBytes / 1024.0 / 1024.0
}
