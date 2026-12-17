package com.iread.parser.epub

import java.io.InputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

class EpubTextExtractor(
    private val open: suspend () -> java.io.InputStream?,
    private val io: CoroutineDispatcher = Dispatchers.IO,

    private val maxChars: Int = MAX_TEXT_CHARS,

    private val imageSink: ImageSink? = null,
) {

    suspend fun extract(onProgress: (Float) -> Unit = {}): EpubExtraction = withContext(io) {
        try {
            extractStandard(onProgress)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: EpubDrmProtectedException) {
            throw e
        } catch (e: EpubNotValidException) {
            bestEffortOrRethrow(e, onProgress)
        } catch (e: EpubNoTextException) {
            bestEffortOrRethrow(e, onProgress)
        }
    }

    private suspend fun bestEffortOrRethrow(
        cause: EpubException,
        onProgress: (Float) -> Unit,
    ): EpubExtraction = try {
        extractBestEffort(onProgress)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        throw cause
    }

    private suspend fun extractBestEffort(onProgress: (Float) -> Unit): EpubExtraction {
        val docs = EpubArchive.scan({ opener() }) { isContentDocument(it) }
        if (docs.isEmpty()) throw EpubNotValidException("书里没有任何 XHTML/HTML 文档")

        val names = docs.keys
            .filterNot { isTocDocument(it, navPath = null) }
            .sortedWith(::naturalCompare)

        val pieces = ArrayList<Piece>()
        var totalChars = 0
        names.forEachIndexed { index, href ->
            onProgress(index.toFloat() / names.size * TEXT_PROGRESS_SHARE)
            totalChars = appendPiecesOf(
                out = pieces,
                href = href,
                bytes = docs.getValue(href),

                docTitle = humanNameOf(href),
                anchorsWanted = emptySet(),
                charsSoFar = totalChars,
            )
        }
        val saved = saveImages(pieces) { fraction ->
            onProgress(TEXT_PROGRESS_SHARE + fraction * (1f - TEXT_PROGRESS_SHARE))
        }
        onProgress(1f)
        if (pieces.isEmpty()) throw EpubNoTextException()

        return build(pieces, title = null, author = null, cover = null, savedImages = saved)
    }

    private suspend fun extractStandard(onProgress: (Float) -> Unit): EpubExtraction = withContext(io) {

        val container = scan(setOf(EpubPackageReader.CONTAINER_PATH))[EpubPackageReader.CONTAINER_PATH]
            ?: throw EpubNotValidException("缺少 META-INF/container.xml，可能不是 EPUB 文件")
        val opfHref = EpubPackageReader.readRootfile(container)
            ?: throw EpubNotValidException("container.xml 里没有 rootfile")

        val packageFiles = scan(setOf(opfHref, EpubPackageReader.ENCRYPTION_PATH))
        val opfPath: String
        val opfBytes: ByteArray
        if (packageFiles[opfHref] != null) {
            opfPath = opfHref
            opfBytes = packageFiles.getValue(opfHref)
        } else {

            val anyOpf = EpubArchive.scan({ opener() }) { it.endsWith(".opf", ignoreCase = true) }
            val chosen = anyOpf.entries.minByOrNull { it.key.length }
                ?: throw EpubNotValidException("包文件 $opfHref 不存在，包里也没有 .opf")
            opfPath = chosen.key
            opfBytes = chosen.value
        }
        if (EpubPackageReader.encryptsContentDocuments(packageFiles[EpubPackageReader.ENCRYPTION_PATH])) {
            throw EpubDrmProtectedException()
        }

        val pkg = EpubPackageReader.readOpf(opfBytes, opfPath)

        val files = HashMap<String, ByteArray>()
        files.putAll(
            scan(
                buildSet {
                    addAll(pkg.spineHrefs)
                    pkg.navPath?.let { add(it) }
                    pkg.ncxPath?.let { add(it) }

                    pkg.coverPath?.let { add(it) }
                },
            ),
        )

        val spineHrefs = if (pkg.spineHrefs.isNotEmpty()) {
            pkg.spineHrefs
        } else {
            val docs = EpubArchive.scan({ opener() }) { isContentDocument(it) }
            if (docs.isEmpty()) {
                throw EpubNotValidException("书里没有正文文档（spine 为空，也找不到 XHTML）")
            }
            files.putAll(docs)
            docs.keys.sortedBy { it.lowercase() }
        }
        if (spineHrefs.isEmpty()) {
            throw EpubNotValidException("书里没有正文文档（spine 为空，也找不到 XHTML）")
        }
        val toc = EpubPackageReader.readToc(files, pkg)

        val cover = pkg.coverPath?.let { path ->
            files[path]?.takeIf { it.isNotEmpty() }?.let { bytes ->
                EpubImage(path = path, bytes = bytes, mediaType = EpubPackageReader.mediaTypeOf(path))
            }
        }

        coroutineContext.ensureActive()

        val tocLinks = EpubPackageReader.readTocLinks(files, pkg)
        val fragmentsByDoc = tocLinks.mapNotNull { link -> link.fragment?.let { link.path to it } }
            .groupBy({ it.first }, { it.second })
            .mapValues { entry -> entry.value.toSet() }

        val pieces = ArrayList<Piece>()
        var totalChars = 0
        val spineTotal = spineHrefs.size.coerceAtLeast(1)

        spineHrefs.forEachIndexed outer@{ spineIndex, href ->

            onProgress(spineIndex.toFloat() / spineTotal * TEXT_PROGRESS_SHARE)

            if (isTocDocument(href, pkg.navPath)) return@outer
            val bytes = files[href] ?: return@outer
            totalChars = appendPiecesOf(
                out = pieces,
                href = href,
                bytes = bytes,

                docTitle = lookupTocTitle(toc, href) ?: humanNameOf(href),
                anchorsWanted = fragmentsByDoc[href].orEmpty(),
                charsSoFar = totalChars,
            )
        }

        val saved = saveImages(pieces) { fraction ->
            onProgress(TEXT_PROGRESS_SHARE + fraction * (1f - TEXT_PROGRESS_SHARE))
        }
        onProgress(1f)

        if (pieces.isEmpty()) throw EpubNoTextException()

        build(pieces, pkg.title, pkg.author, cover, tocLinks, saved)
    }

    private fun appendPiecesOf(
        out: MutableList<Piece>,
        href: String,
        bytes: ByteArray,
        docTitle: String?,
        anchorsWanted: Set<String>,
        charsSoFar: Int,
    ): Int {
        var totalChars = charsSoFar
        val raw = decodeXhtml(bytes)

        val resolvedTitle = docTitle ?: documentTitleOf(raw)
        val segments = XhtmlText.splitByHeadings(raw)
        val anchors: Map<String, Int> = if (anchorsWanted.isEmpty()) {
            emptyMap()
        } else {
            XhtmlText.anchorOffsets(raw).filterKeys { it in anchorsWanted }
        }
        segments.forEachIndexed segment@{ index, segment ->

            val extracted = XhtmlText.toTextWithImages(segment.xhtml)

            val body = withoutLeadingHeading(extracted.text, segment.heading ?: resolvedTitle)
            if (body.isBlank()) return@segment
            val title = segment.heading ?: if (index == 0) {
                resolvedTitle ?: fallbackTitle(out.size)
            } else {
                resolvedTitle?.let { "$it（续）" } ?: fallbackTitle(out.size)
            }

            val synthesized = segment.heading == null && resolvedTitle == null
            totalChars += title.length + body.length + 2
            if (totalChars > maxChars) {
                throw EpubNotValidException("正文超过 ${maxChars / 10_000} 万字，超出可索引范围")
            }
            out += Piece(
                title = title,
                body = body,
                isFallback = synthesized,
                docPath = href,
                anchors = anchors.filterValues { it in segment.start until segment.end }.keys,
                images = localImages(extracted, extracted.text.length - body.length, href),
                styles = localStyles(
                    extracted = extracted,
                    shift = extracted.text.length - body.length,
                    bodyLength = body.length,
                ),
            )
        }
        return totalChars
    }

    private fun localImages(
        extracted: XhtmlText.TextWithImages,
        shift: Int,
        docPath: String,
    ): List<XhtmlText.InlineImage> {
        if (extracted.images.isEmpty()) return emptyList()
        val baseDir = EpubArchive.dirOf(docPath)
        return extracted.images.mapNotNull { image ->
            val offset = image.offset - shift
            if (offset < 0) return@mapNotNull null

            XhtmlText.InlineImage(offset = offset, src = EpubArchive.resolve(baseDir, image.src))
        }
    }

    private fun localStyles(
        extracted: XhtmlText.TextWithImages,
        shift: Int,
        bodyLength: Int,
    ): List<XhtmlText.InlineStyle> {
        if (extracted.styles.isEmpty()) return emptyList()
        return extracted.styles.mapNotNull { style ->
            val start = (style.start - shift).coerceAtLeast(0)
            val end = (style.end - shift).coerceAtMost(bodyLength)
            if (end <= start) null else XhtmlText.InlineStyle(start, end, style.flags)
        }
    }

    private suspend fun saveImages(
        pieces: List<Piece>,
        onProgress: (Float) -> Unit,
    ): Map<String, SavedImage> {
        val sink = imageSink ?: return emptyMap()
        val wanted = pieces.asSequence()
            .flatMap { it.images.asSequence() }
            .map { it.src }
            .filter { it.isNotEmpty() }
            .toSet()
        if (wanted.isEmpty()) return emptyMap()

        val saved = HashMap<String, SavedImage>(wanted.size)

        val reopen: suspend () -> InputStream = { open() ?: throw EpubNotValidException("源文件打不开") }
        var done = 0
        EpubArchive.forEachEntry(reopen, { it in wanted && it !in saved }) { path, bytes ->
            sink.save(path, bytes)?.let { saved[path] = it }
            done++

            onProgress((done.toFloat() / wanted.size).coerceIn(0f, 1f))
        }
        return saved
    }

    private fun build(
        pieces: List<Piece>,
        title: String?,
        author: String?,
        cover: EpubImage?,
        tocLinks: List<EpubTocLink> = emptyList(),
        savedImages: Map<String, SavedImage> = emptyMap(),
    ): EpubExtraction {
        val sb = StringBuilder()
        val chapters = ArrayList<EpubChapter>(pieces.size)
        val starts = IntArray(pieces.size)
        val images = ArrayList<EpubImageAnchor>()
        val chapterStyles = ArrayList<EpubChapterStyle>()
        for ((i, piece) in pieces.withIndex()) {
            if (sb.isNotEmpty()) sb.append("\n\n")
            val start = sb.length
            starts[i] = start
            if (chapters.isNotEmpty()) {
                val last = chapters.removeAt(chapters.lastIndex)
                chapters += last.copy(endChar = start)
            }
            sb.append(piece.title).append("\n\n").append(piece.body)

            val bodyStart = start + piece.title.length + 2

            val bodyOffsetInChapter = piece.title.length + 2
            for (style in piece.styles) {
                chapterStyles += EpubChapterStyle(
                    chapterIndex = i,
                    start = bodyOffsetInChapter + style.start,
                    end = bodyOffsetInChapter + style.end,
                    flags = style.flags,
                )
            }
            for (image in piece.images) {
                val saved = savedImages[image.src] ?: continue
                images += EpubImageAnchor(
                    charOffset = bodyStart + image.offset,
                    resourcePath = image.src,
                    key = saved.key,
                    width = saved.width,
                    height = saved.height,
                )
            }
            chapters += EpubChapter(
                index = chapters.size,
                title = piece.title,
                startChar = start,
                endChar = sb.length,
                isFallback = piece.isFallback,
            )
        }
        return EpubExtraction(
            text = sb.toString(),
            chapters = chapters,
            title = title,
            author = author,
            cover = cover,
            toc = buildToc(tocLinks, pieces, starts, chapters),
            images = images,
            styles = chapterStyles,
        )
    }

    private fun buildToc(
        links: List<EpubTocLink>,
        pieces: List<Piece>,
        starts: IntArray,
        chapters: List<EpubChapter>,
    ): List<EpubTocItem> {
        if (links.isEmpty() || pieces.isEmpty()) return emptyList()

        val firstPieceOfDoc = HashMap<String, Int>()
        val pieceOfAnchor = HashMap<String, Int>()
        pieces.forEachIndexed { index, piece ->
            firstPieceOfDoc.putIfAbsent(piece.docPath, index)
            for (anchor in piece.anchors) pieceOfAnchor.putIfAbsent("${piece.docPath}#$anchor", index)
        }

        val resolved = LinkedHashMap<Int, EpubTocItem>()
        for (link in links) {
            val pieceIndex = link.fragment?.let { pieceOfAnchor["${link.path}#$it"] }
                ?: firstPieceOfDoc[link.path]
                ?: continue
            val offset = starts[pieceIndex]
            resolved.putIfAbsent(offset, EpubTocItem(link.title, offset, link.level))
        }
        if (resolved.isEmpty()) return emptyList()

        val anchors = resolved.values.sortedBy { it.startChar }
        val rows = ArrayList<EpubTocItem>(chapters.size + anchors.size)
        var cursor = 0
        for (chapter in chapters) {
            val atStart = anchors.getOrNull(cursor)?.takeIf { it.startChar == chapter.startChar }
            if (atStart != null) {
                rows += atStart
                cursor++
            } else {
                rows += EpubTocItem(chapter.title, chapter.startChar, 0)
            }

            while (cursor < anchors.size && anchors[cursor].startChar < chapter.endChar) {
                rows += anchors[cursor]
                cursor++
            }
        }

        while (cursor < anchors.size) {
            rows += anchors[cursor]
            cursor++
        }
        return rows
    }

    private data class Piece(
        val title: String,
        val body: String,
        val isFallback: Boolean,

        val docPath: String = "",

        val anchors: Set<String> = emptySet(),

        val images: List<XhtmlText.InlineImage> = emptyList(),

        val styles: List<XhtmlText.InlineStyle> = emptyList(),
    )

    private suspend fun opener(): InputStream = open() ?: throw EpubNotValidException("源文件打不开")

    private suspend fun scan(want: Set<String>): Map<String, ByteArray> {
        if (want.isEmpty()) return emptyMap()
        val wantedLower = want.mapTo(HashSet(want.size)) { it.trimStart('/').lowercase() }
        val raw = EpubArchive.scan({ opener() }) { entryMatches(it, wantedLower) }
        if (raw.isEmpty()) return emptyMap()
        val index = RealNameIndex(raw.keys)
        val result = HashMap<String, ByteArray>(raw.size)
        for (path in want) {
            val real = index.resolve(path) ?: continue
            raw[real]?.let { result[path] = it }
        }
        return result
    }

    private fun withoutLeadingHeading(body: String, heading: String?): String =
        stripLeadingHeadingOf(body, heading)

    private fun humanNameOf(href: String): String? {
        val base = href.substringAfterLast('/').substringBeforeLast('.')
        if (base.isBlank()) return null
        if (MACHINE_NAME.matches(base)) return null
        return base
    }

    private fun fallbackTitle(index: Int): String = "第 ${index + 1} 部分"

    private fun decodeXhtml(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val declared = ENCODING_DECL.find(String(bytes, 0, minOf(bytes.size, 256), Charsets.ISO_8859_1))
        val charset = declared?.groupValues?.get(1)?.let {
            runCatching { java.nio.charset.Charset.forName(it) }.getOrNull()
        } ?: Charsets.UTF_8
        return String(bytes, charset).removePrefix("\uFEFF")
    }

    private companion object {

        const val MAX_TEXT_CHARS = 8_000_000

        const val TEXT_PROGRESS_SHARE = 0.85f

        val ENCODING_DECL = Regex("(?i)encoding\\s*=\\s*[\"']([A-Za-z0-9._-]+)[\"']")

        val MACHINE_NAME = Regex("(?i)^(ch|chapter|part|sec|section|split|text|page)?[-_ ]?\\d{1,4}$")
    }
}

internal fun lookupTocTitle(toc: Map<String, String>, path: String): String? {
    if (toc.isEmpty()) return null
    toc[path]?.let { return it }
    val lower = path.trimStart('/').lowercase()
    toc.entries.firstOrNull { it.key.trimStart('/').lowercase() == lower }?.let { return it.value }

    var slash = lower.indexOf('/')
    while (slash >= 0) {
        val suffix = lower.substring(slash + 1)
        toc.entries.firstOrNull { entry ->
            val key = entry.key.trimStart('/').lowercase()
            key == suffix || key.endsWith("/$suffix")
        }?.let { return it.value }
        slash = lower.indexOf('/', slash + 1)
    }
    return null
}

internal fun documentTitleOf(xhtml: String): String? {
    val rawTitle = TITLE_TAG.find(xhtml)?.groupValues?.get(1) ?: return null
    val text = rawTitle
        .replace(TAG_ANY, " ")
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace(WS_RUN, " ")
        .trim()
    if (text.isEmpty() || text.length > 80) return null
    return text
}

private val TITLE_TAG = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val TAG_ANY = Regex("<[^>]+>")
private val WS_RUN = Regex("\\s+")

internal fun normalizeHeading(text: String): String = text.filterNot { ch ->
    ch.isWhitespace() || ch in "：:，,。.、·—–-｜|/\\()（）【】[]「」《》<>\"'“”‘’!！?？…"
}

internal fun stripLeadingHeadingOf(body: String, heading: String?): String {
    if (heading == null) return body

    val rest = body.trimStart('\n')
    val firstLine = rest.substringBefore('\n')
    val a = normalizeHeading(firstLine)
    val b = normalizeHeading(heading)
    if (a.isEmpty() || b.isEmpty()) return body
    val matches = a == b || (a.startsWith(b) && a.length - b.length <= 6)
    if (!matches) return body
    return rest.substringAfter('\n', "").trimStart('\n')
}

internal fun isTocDocument(href: String, navPath: String?): Boolean {
    val target = href.trimStart('/').lowercase()
    if (navPath != null) {
        val declared = navPath.trimStart('/').lowercase()
        if (target == declared || target.endsWith("/$declared") || declared.endsWith("/$target")) return true
    }
    val name = target.substringAfterLast('/').substringBeforeLast('.')
    return name in TOC_DOCUMENT_NAMES
}

private val TOC_DOCUMENT_NAMES = setOf("nav", "toc", "contents", "mulu", "directory", "index")
