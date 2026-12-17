package com.iread.engine.reader

import com.iread.core.model.ReadingPosition
import kotlin.math.roundToInt

fun interface ChapterTextSource {
    suspend fun textOf(chapterIndex: Int): String
}

data class ChapterContent(
    val pages: ChapterPages,
    val text: String,
)

/** 阅读会话：加载章节并维护分页与当前位置。 */
class ReaderSession(
    chapters: List<ChapterSpan>,
    private val textSource: ChapterTextSource,
    initialLayout: PageLayout,
    private val paginator: ChapterPaginator,
    cacheCapacity: Int = 3,

    private val paginationProgress: ((Float) -> Unit)? = null,

    private val images: ChapterImages? = null,
) : ReadingLocator {

    private val toc: List<ChapterSpan> = chapters.sortedBy { it.index }

    val totalChars: Int = toc.lastOrNull()?.endChar ?: 0

    var layout: PageLayout = initialLayout
        private set

    private val cache = object : LinkedHashMap<Int, ChapterContent>(cacheCapacity, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Int, ChapterContent>): Boolean =
            size > cacheCapacity
    }

    init {
        require(toc.isNotEmpty()) { "目录为空：ReaderSession 至少需要一个章节" }
    }

    suspend fun contentOf(chapterIndex: Int): ChapterContent {
        cache[chapterIndex]?.let { return it }

        val span = chapterOf(chapterIndex)
        val text = textSource.textOf(span.index)
        val pages = paginator.paginate(text, span.startChar, layout, paginationProgress, rowsOf(span.index))
        val result = ChapterContent(
            pages = ChapterPages(
                chapterIndex = span.index,
                chapterStart = span.startChar,
                chapterEnd = span.endChar,
                pages = pages,
            ),
            text = text,
        )
        cache[span.index] = result
        return result
    }

    suspend fun pagesOf(chapterIndex: Int): ChapterPages = contentOf(chapterIndex).pages

    suspend fun linesOfPage(chapterIndex: Int, pageIndex: Int): List<ReaderLine> {
        val content = contentOf(chapterIndex)
        val slice = content.pages.sliceOf(pageIndex)
        val base = content.pages.chapterStart
        return paginator.linesOf(
            text = content.text,
            from = slice.startChar - base,
            to = slice.endChar - base,
            layout = layout,
            imageRows = rowsOf(chapterIndex),
        )
    }

    private fun rowsOf(chapterIndex: Int): ImageRowCounter? {
        val source = images ?: return null
        return ImageRowCounter { index ->
            source.aspectAt(chapterIndex, index)?.let { aspect -> imageRowsOf(aspect, layout) } ?: 0
        }
    }

    suspend fun prefetch(chapterIndex: Int) {
        listOf(chapterIndex + 1, chapterIndex - 1).forEach { index ->

            if (chapterOrNull(index) != null) pagesOf(index)
        }
    }

    override suspend fun describe(position: ReadingPosition): PositionSnapshot {
        val span = chapterOf(position.chapterIndex)
        val pages = pagesOf(span.index)
        val offset = position.charOffset.coerceIn(span.startChar, span.endChar)
        return PositionSnapshot(
            chapterIndex = span.index,
            chapterTitle = span.title,
            charOffset = offset,
            virtualPage = pages.virtualPageOf(offset),
            chapterPageCount = pages.pageCount,
            percent = percentOf(offset),
            chapterPercent = chapterPercentOf(span, offset),
        )
    }

    override suspend fun positionAtPage(chapterIndex: Int, pageIndex: Int): ReadingPosition {
        val pages = pagesOf(chapterIndex)
        return ReadingPosition(chapterIndex = pages.chapterIndex, charOffset = pages.startOfPage(pageIndex))
    }

    override suspend fun repaginate(layout: PageLayout, anchor: ReadingPosition): PositionSnapshot {
        if (layout != this.layout) {
            this.layout = layout

            cache.clear()
        }
        return describe(anchor)
    }

    suspend fun nextPage(position: ReadingPosition): ReadingPosition? {
        val pages = pagesOf(position.chapterIndex)
        val pageIndex = pages.pageIndexOf(position.charOffset)

        if (pageIndex + 1 < pages.pageCount) {
            return ReadingPosition(pages.chapterIndex, pages.startOfPage(pageIndex + 1))
        }
        val next = nextChapter(pages.chapterIndex) ?: return null
        return ReadingPosition(next.index, next.startChar)
    }

    suspend fun previousPage(position: ReadingPosition): ReadingPosition? {
        val pages = pagesOf(position.chapterIndex)
        val pageIndex = pages.pageIndexOf(position.charOffset)

        if (pageIndex > 0) {
            return ReadingPosition(pages.chapterIndex, pages.startOfPage(pageIndex - 1))
        }
        val previous = previousChapter(pages.chapterIndex) ?: return null
        val previousPages = pagesOf(previous.index)
        return ReadingPosition(previous.index, previousPages.pages.last().startChar)
    }

    fun percentOf(charOffset: Int): Float {
        if (totalChars <= 0) return 0f
        return (charOffset.toFloat() / totalChars).coerceIn(0f, 1f)
    }

    fun chapterPercentOf(chapterIndex: Int, charOffset: Int): Float =
        chapterPercentOf(chapterOf(chapterIndex), charOffset)

    fun percentIntOf(charOffset: Int): Int = (percentOf(charOffset) * 100).roundToInt()

    private fun chapterPercentOf(span: ChapterSpan, charOffset: Int): Float {
        val length = span.endChar - span.startChar
        if (length <= 0) return 0f
        return ((charOffset - span.startChar).toFloat() / length).coerceIn(0f, 1f)
    }

    fun chapterOf(chapterIndex: Int): ChapterSpan =
        toc.firstOrNull { it.index == chapterIndex }
            ?: throw NoSuchElementException("章节目录里没有第 $chapterIndex 章（共 ${toc.size} 章）")

    fun chapterOrNull(chapterIndex: Int): ChapterSpan? = toc.firstOrNull { it.index == chapterIndex }

    fun nextChapter(chapterIndex: Int): ChapterSpan? =
        toc.indexOfFirst { it.index == chapterIndex }.let { position ->
            if (position < 0) null else toc.getOrNull(position + 1)
        }

    fun previousChapter(chapterIndex: Int): ChapterSpan? =
        toc.indexOfFirst { it.index == chapterIndex }.let { position ->
            if (position <= 0) null else toc[position - 1]
        }

    fun chapters(): List<ChapterSpan> = toc

    fun cachedChapterCount(): Int = cache.size

    fun dropCache() = cache.clear()
}
