package com.iread.engine.reader

data class ChapterPages(
    val chapterIndex: Int,
    val chapterStart: Int,
    val chapterEnd: Int,
    val pages: List<PageSlice>,
) {

    init {
        require(pages.isNotEmpty()) { "章节分页结果不能为空：chapter=$chapterIndex" }
    }

    val pageCount: Int get() = pages.size

    fun pageIndexOf(charOffset: Int): Int {
        if (charOffset <= chapterStart) return 0
        if (charOffset >= chapterEnd) return pageCount - 1

        var low = 0
        var high = pageCount - 1
        while (low <= high) {
            val mid = (low + high) / 2
            val page = pages[mid]
            when {
                charOffset < page.startChar -> high = mid - 1
                charOffset >= page.endChar -> low = mid + 1
                else -> return mid
            }
        }
        return (low - 1).coerceIn(0, pageCount - 1)
    }

    fun virtualPageOf(charOffset: Int): Int = pageIndexOf(charOffset) + 1

    fun sliceOf(pageIndex: Int): PageSlice = pages[pageIndex.coerceIn(0, pageCount - 1)]

    fun startOfPage(pageIndex: Int): Int = sliceOf(pageIndex).startChar

    fun contains(charOffset: Int): Boolean = charOffset in chapterStart..chapterEnd
}
