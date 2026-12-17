package com.iread.feature.reader

import androidx.compose.runtime.Immutable
import com.iread.core.model.ReaderStyle
import com.iread.core.data.usecase.RebuildOutcome
import com.iread.core.model.Book
import com.iread.core.model.Bookmark
import com.iread.core.model.Chapter
import com.iread.core.model.Note
import com.iread.core.model.ReadState
import com.iread.core.model.ReadingPosition
import com.iread.core.model.ReadingSession
import com.iread.core.model.ReaderPresetId
import com.iread.engine.reader.ChapterSpan
import com.iread.engine.reader.ChapterTextSource
import com.iread.engine.reader.PageLayout
import com.iread.engine.reader.ReaderLine
import kotlinx.coroutines.flow.Flow

interface ReaderGateway {

    suspend fun book(bookId: String): Book?

    suspend fun chapters(bookId: String): List<Chapter>

    suspend fun renameChapter(bookId: String, chapterIndex: Int, title: String) = Unit

    suspend fun rebuildChapters(bookId: String, encoding: String?): RebuildOutcome =
        RebuildOutcome.Failed(RebuildOutcome.Failure.PARSE_ERROR)

    val canRebuildChapters: Boolean get() = false

    val textEncodings: List<TextEncodingOption> get() = emptyList()

    suspend fun loadToc(book: Book, chapters: List<Chapter>): List<ReaderTocLink> = emptyList()

    suspend fun progress(bookId: String): ReadingPosition?

    suspend fun saveProgress(
        bookId: String,
        position: ReadingPosition,
        progressPercent: Int,
        virtualPage: Int,
    )

    suspend fun loadStyle(bookId: String): ReaderStyle

    suspend fun saveStyle(bookId: String, style: ReaderStyle)

    suspend fun isPerBookStyle(bookId: String): Boolean = false

    suspend fun setPerBookStyle(bookId: String, perBook: Boolean, current: ReaderStyle) = Unit

    suspend fun resetStyleToGlobal(bookId: String) = Unit

    suspend fun presets(): Map<ReaderPresetId, ReaderStyle> = emptyMap()

    suspend fun savePreset(id: ReaderPresetId, style: ReaderStyle) = Unit

    suspend fun resetPreset(id: ReaderPresetId) = Unit

    suspend fun openTextSource(book: Book, chapters: List<Chapter>): ChapterTextSource

    suspend fun images(book: Book, chapters: List<Chapter>): ReaderImages? = null

    fun observeBookmarks(bookId: String): Flow<List<Bookmark>>

    suspend fun addBookmark(bookmark: Bookmark)

    suspend fun saveBookmark(bookmark: Bookmark) = addBookmark(bookmark)

    suspend fun deleteBookmark(bookmarkId: String)

    fun observeNotes(bookId: String): Flow<List<Note>>

    suspend fun saveNote(note: Note)

    suspend fun deleteNote(noteId: String)

    suspend fun recordSession(session: ReadingSession)

    suspend fun shouldAutoFinish(bookId: String): Boolean

    suspend fun markAutoFinished(bookId: String)

    suspend fun setReadState(bookId: String, state: ReadState)
}

@Immutable
data class ReaderFrame(
    val chapterIndex: Int,
    val chapterTitle: String,
    val pageIndex: Int,
    val pageCount: Int,
    val chapterStart: Int,
    val startChar: Int,
    val endChar: Int,
    val text: String,
    val lines: List<ReaderLine>,

    val images: Map<Int, ReaderImageRef> = emptyMap(),
) {

    val key: String get() = "c$chapterIndex-p$pageIndex"

    val virtualPage: Int get() = pageIndex + 1

    fun contains(charOffset: Int): Boolean = charOffset in startChar..maxOf(startChar, endChar)
}

fun readerMetrics(
    style: ReaderStyle,
    widthPx: Float,
    heightPx: Float,
    density: Float,
    fontScale: Float = 1f,

    extraTopInsetPx: Float = 0f,
): ReaderMetrics {
    val fontSizePx = (style.fontSizeSp * density * fontScale).coerceAtLeast(1f)
    val lineHeightPx = (fontSizePx * style.lineHeightMultiplier).coerceAtLeast(fontSizePx)

    val paragraphSpacingPx = 0f

    val padLeft = style.paddingLeftDp * density
    val padRight = style.paddingRightDp * density
    val padTop = style.paddingTopDp * density + extraTopInsetPx.coerceAtLeast(0f)
    val padBottom = style.paddingBottomDp * density

    val infoReserve = INFO_RESERVE_DP * density

    val standard = style.layoutMode.isStandard

    return ReaderMetrics(
        padLeft = padLeft,
        padRight = padRight,
        padTop = padTop,
        padBottom = padBottom,
        fontSizePx = fontSizePx,
        lineHeightPx = lineHeightPx,
        indentPx = if (standard) fontSizePx * style.firstLineIndentEm else 0f,
        contentWidthPx = (widthPx - padLeft - padRight).coerceAtLeast(fontSizePx),
        contentHeightPx = (heightPx - padTop - padBottom - infoReserve).coerceAtLeast(lineHeightPx),
        paragraphSpacingPx = paragraphSpacingPx,
        absorbLeadingBlanks = standard,
        styleChapterTitle = standard,
    )
}

@Immutable
data class ReaderMetrics(

    val padLeft: Float,
    val padRight: Float,
    val padTop: Float,
    val padBottom: Float,
    val fontSizePx: Float,
    val lineHeightPx: Float,
    val indentPx: Float,
    val contentWidthPx: Float,
    val contentHeightPx: Float,

    val paragraphSpacingPx: Float = 0f,

    val absorbLeadingBlanks: Boolean = true,

    val styleChapterTitle: Boolean = true,
) {

    val effectiveLineHeightPx: Float get() = lineHeightPx + paragraphSpacingPx

    fun toPageLayout(): PageLayout = PageLayout(
        widthPx = contentWidthPx,
        heightPx = contentHeightPx,
        fontSizePx = fontSizePx,
        lineHeightPx = lineHeightPx,
        firstLineIndentPx = indentPx,
        paragraphSpacingPx = paragraphSpacingPx,
        absorbLeadingBlanks = absorbLeadingBlanks,
        styleChapterTitle = styleChapterTitle,
    )

    val linesPerPage: Int get() = toPageLayout().linesPerPage
}

fun readerPageLayout(
    style: ReaderStyle,
    widthPx: Float,
    heightPx: Float,
    density: Float,
    fontScale: Float = 1f,
    extraTopInsetPx: Float = 0f,
): PageLayout =
    readerMetrics(style, widthPx, heightPx, density, fontScale, extraTopInsetPx).toPageLayout()

private const val INFO_RESERVE_DP = 18f

data class TextEncodingOption(val id: String, val label: String)

data class TocEntry(
    val chapterIndex: Int,
    val title: String,
    val span: ChapterSpan,

    val charOffset: Int = span.startChar,

    val level: Int = 0,
)

data class ReaderTocLink(
    val title: String,
    val charOffset: Int,
    val level: Int = 0,
)

@Immutable
data class ReaderImageRef(

    val key: String,

    val width: Int,
    val height: Int,
) {

    val aspect: Float get() = if (width <= 0 || height <= 0) 1f else width.toFloat() / height.toFloat()
}

class ReaderImages(
    private val byChapter: Map<Int, Map<Int, ReaderImageRef>>,

    val load: suspend (key: String) -> ByteArray?,
) {

    val isEmpty: Boolean get() = byChapter.isEmpty()

    fun refAt(chapterIndex: Int, offsetInChapter: Int): ReaderImageRef? =
        byChapter[chapterIndex]?.get(offsetInChapter)

    fun refsOf(chapterIndex: Int): Map<Int, ReaderImageRef> = byChapter[chapterIndex].orEmpty()

    companion object {

        val None: ReaderImages = ReaderImages(emptyMap()) { null }
    }
}
