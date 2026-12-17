package com.iread.app.reading

import com.iread.core.model.ReaderStyle
import com.iread.core.data.repo.BookRepository
import com.iread.core.data.usecase.RebuildChaptersUseCase
import com.iread.core.data.usecase.RebuildOutcome
import com.iread.core.data.repo.ReaderRepository
import com.iread.core.data.repo.ReaderPresetStore
import com.iread.core.data.repo.ReaderStyleResolver
import com.iread.core.data.repo.StatsRepository
import com.iread.core.model.Book
import com.iread.core.model.BookFormat
import com.iread.core.model.Bookmark
import com.iread.core.model.Chapter
import com.iread.core.model.Note
import com.iread.core.model.ReadState
import com.iread.core.model.ReaderPresetId
import com.iread.core.model.ReadingPosition
import com.iread.core.model.ReadingSession
import com.iread.core.model.SourceState
import com.iread.core.storage.AccessState
import com.iread.core.storage.LocalFileSourceAccess
import com.iread.core.storage.SourceAccess
import com.iread.engine.reader.ChapterSpan
import com.iread.engine.reader.ChapterTextSource
import com.iread.feature.reader.ReaderGateway
import com.iread.feature.reader.ReaderImageRef
import com.iread.feature.reader.ReaderImages
import com.iread.feature.reader.ReaderOpenException
import com.iread.feature.reader.ReaderTocLink
import com.iread.feature.reader.TextEncodingOption
import com.iread.parser.txt.TxtEncoding
import kotlinx.coroutines.flow.Flow

/** 阅读页网关：提供书籍、章节、样式与统计能力。 */
class IReadReaderGateway(
    private val books: BookRepository,
    private val reader: ReaderRepository,

    private val styleResolver: ReaderStyleResolver,

    private val presetStore: ReaderPresetStore,
    private val access: SourceAccess,
    private val stats: StatsRepository,

    private val epubArtifacts: EpubArtifactStore,

    private val chapterRebuild: RebuildChaptersUseCase? = null,
) : ReaderGateway {

    private val epubAccess = LocalFileSourceAccess(root = epubArtifacts.rootDir())

    override suspend fun book(bookId: String): Book? = books.find(bookId)

    override suspend fun chapters(bookId: String): List<Chapter> = reader.chapters(bookId)

    override suspend fun loadToc(book: Book, chapters: List<Chapter>): List<ReaderTocLink> {
        if (book.format != BookFormat.EPUB) return emptyList()
        return epubArtifacts.tocFor(book.id).map { ReaderTocLink(it.title, it.startChar, it.level) }
    }

    override suspend fun progress(bookId: String): ReadingPosition? = reader.progress(bookId)

    override suspend fun images(book: Book, chapters: List<Chapter>): ReaderImages? {
        if (book.format != BookFormat.EPUB) return null
        val anchors = epubArtifacts.imagesFor(book.id)
        if (anchors.isEmpty()) return null

        val spans = chapters.map {
            ChapterSpan(it.index, it.title, it.startChar, it.endChar, it.isFallback)
        }
        val byChapter = HashMap<Int, MutableMap<Int, ReaderImageRef>>()
        for (anchor in anchors) {
            val span = spans.firstOrNull { anchor.charOffset in it.startChar until it.endChar } ?: continue
            val offset = anchor.charOffset - span.startChar
            byChapter.getOrPut(span.index) { HashMap() }[offset] =
                ReaderImageRef(key = anchor.key, width = anchor.width, height = anchor.height)
        }
        if (byChapter.isEmpty()) return null

        val bookId = book.id
        return ReaderImages(byChapter) { key -> epubArtifacts.imageBytes(bookId, key) }
    }

    override suspend fun renameChapter(bookId: String, chapterIndex: Int, title: String) =
        reader.renameChapter(bookId, chapterIndex, title)

    override val canRebuildChapters: Boolean get() = chapterRebuild != null

    override val textEncodings: List<TextEncodingOption> = listOf(
        TextEncodingOption(TxtEncoding.UTF8.name, "UTF-8"),
        TextEncodingOption(TxtEncoding.GB18030.name, "GB18030 / GBK（国标）"),
        TextEncodingOption(TxtEncoding.UTF16_LE.name, "UTF-16 小端"),
        TextEncodingOption(TxtEncoding.UTF16_BE.name, "UTF-16 大端"),
    )

    override suspend fun rebuildChapters(bookId: String, encoding: String?): RebuildOutcome =
        chapterRebuild?.rebuild(bookId, encoding)
            ?: RebuildOutcome.Failed(RebuildOutcome.Failure.PARSE_ERROR)

    override suspend fun saveProgress(
        bookId: String,
        position: ReadingPosition,
        progressPercent: Int,
        virtualPage: Int,
    ) = reader.saveProgress(bookId, position, progressPercent, virtualPage)

    override suspend fun loadStyle(bookId: String): ReaderStyle = styleResolver.resolve(bookId)

    override suspend fun saveStyle(bookId: String, style: ReaderStyle) = styleResolver.saveEdit(bookId, style)

    override suspend fun isPerBookStyle(bookId: String): Boolean = styleResolver.isPerBook(bookId)

    override suspend fun setPerBookStyle(bookId: String, perBook: Boolean, current: ReaderStyle) =
        styleResolver.setPerBook(bookId, perBook, current)

    override suspend fun resetStyleToGlobal(bookId: String) = styleResolver.resetToGlobal(bookId)

    override suspend fun presets(): Map<ReaderPresetId, ReaderStyle> = presetStore.load()

    override suspend fun savePreset(id: ReaderPresetId, style: ReaderStyle) = presetStore.save(id, style)

    override suspend fun resetPreset(id: ReaderPresetId) = presetStore.reset(id)

    override suspend fun openTextSource(book: Book, chapters: List<Chapter>): ChapterTextSource {
        val spans = chapters.map {
            ChapterSpan(
                index = it.index,
                title = it.title,
                startChar = it.startChar,
                endChar = it.endChar,
                isFallback = it.isFallback,
            )
        }
        return when (book.format) {
            BookFormat.TXT -> {

                ensureSourceReadable(book)
                TxtChapterTextSource.open(
                    access = access,
                    uri = book.sourceUri,
                    displayName = book.title,
                    sizeBytes = book.fileSize,
                    chapters = spans,

                    storedEncoding = book.encoding,
                )
            }

            BookFormat.EPUB -> {
                val artifact = try {
                    epubArtifacts.ensure(book)
                } catch (e: Exception) {

                    ensureSourceReadable(book)

                    throw e
                }
                TxtChapterTextSource.open(
                    access = epubAccess,

                    uri = android.net.Uri.fromFile(artifact).toString(),
                    displayName = book.title,
                    sizeBytes = artifact.length(),
                    chapters = spans,

                    storedEncoding = TxtEncoding.UTF8.name,
                )
            }
        }
    }

    private suspend fun ensureSourceReadable(book: Book) {
        val state = runCatching { access.checkAccess(book.sourceUri) }.getOrNull() ?: return
        val next = sourceStateOf(state)
        if (book.sourceState != next) {
            runCatching { books.updateSourceState(book.id, next) }
        }
        if (next == SourceState.OK) return

        throw ReaderOpenException(
            if (next == SourceState.MISSING) {
                "源文件已经找不到了（可能被删除或移动）。回书架长按这本书可以重新选择文件 —— 阅读进度、书签和笔记都会保留。"
            } else {
                "读不到这个文件了（授权可能已失效）。回书架长按这本书可以重新选择文件 —— 阅读进度、书签和笔记都会保留。"
            },
        )
    }

    override fun observeBookmarks(bookId: String): Flow<List<Bookmark>> = reader.observeBookmarks(bookId)

    override suspend fun addBookmark(bookmark: Bookmark) = reader.addBookmark(bookmark)

    override suspend fun deleteBookmark(bookmarkId: String) = reader.deleteBookmark(bookmarkId)

    override fun observeNotes(bookId: String): Flow<List<Note>> = reader.observeNotes(bookId)

    override suspend fun saveNote(note: Note) = reader.saveNote(note)

    override suspend fun deleteNote(noteId: String) = reader.deleteNote(noteId)

    override suspend fun recordSession(session: ReadingSession) = stats.saveSession(session)

    override suspend fun shouldAutoFinish(bookId: String): Boolean = stats.shouldAutoFinish(bookId)

    override suspend fun markAutoFinished(bookId: String) = stats.markAutoFinished(bookId)

    override suspend fun setReadState(bookId: String, state: ReadState) = books.setReadState(bookId, state)

}

internal fun sourceStateOf(state: AccessState): SourceState = when (state) {
    AccessState.GRANTED -> SourceState.OK
    AccessState.MISSING -> SourceState.MISSING
    AccessState.PERMISSION_LOST -> SourceState.PERMISSION_LOST
}
