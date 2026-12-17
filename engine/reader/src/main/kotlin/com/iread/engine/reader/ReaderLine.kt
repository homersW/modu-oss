package com.iread.engine.reader

data class ReaderLine(

    val start: Int,

    val end: Int,

    val indentPx: Float = 0f,

    val isTitle: Boolean = false,

    val isImage: Boolean = false,
) {
    val length: Int get() = end - start

    val isBlank: Boolean get() = end <= start
}
