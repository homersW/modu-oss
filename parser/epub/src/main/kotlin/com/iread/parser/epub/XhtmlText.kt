package com.iread.parser.epub

import com.iread.core.model.IMAGE_PLACEHOLDER

object XhtmlText {

    private val DROPPED_BLOCKS = listOf(
        Regex("(?is)<script\\b[^>]*>.*?</script\\s*>"),
        Regex("(?is)<style\\b[^>]*>.*?</style\\s*>"),
        Regex("(?is)<head\\b[^>]*>.*?</head\\s*>"),
        Regex("(?is)<rt\\b[^>]*>.*?</rt\\s*>"),
        Regex("(?is)<rp\\b[^>]*>.*?</rp\\s*>"),
        Regex("(?is)<svg\\b[^>]*>.*?</svg\\s*>"),
        Regex("(?s)<!--.*?-->"),
        Regex("(?is)<!\\[CDATA\\[.*?\\]\\]>"),

        Regex("(?is)<\\?xml[^>]*\\?>"),
        Regex("(?is)<!DOCTYPE[^>]*>"),
    )

    private const val BLOCK_TAGS =
        "p|div|br|hr|h1|h2|h3|h4|h5|h6|li|ul|ol|dl|dt|dd|tr|td|th|table|thead|tbody|" +
            "blockquote|section|article|header|footer|nav|aside|pre|figure|figcaption|center"

    private const val BOLD_OPEN = '\uE010'
    private const val BOLD_CLOSE = '\uE011'
    private const val ITALIC_OPEN = '\uE012'
    private const val ITALIC_CLOSE = '\uE013'

    private val BOLD_TAGS = Regex("(?i)</?(?:strong|b)\\s*>")
    private val ITALIC_TAGS = Regex("(?i)</?(?:em|i)\\s*>")

    private val BLOCK_OPEN = Regex("(?i)<(?:$BLOCK_TAGS)\\b[^>]*>")
    private val BLOCK_CLOSE = Regex("(?i)</(?:$BLOCK_TAGS)\\s*>")
    private val ANY_TAG = Regex("(?s)<[^>]*>")

    private val NAMED_ENTITIES = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'",
        "nbsp" to " ", "ensp" to " ", "emsp" to " ", "thinsp" to " ",
        "mdash" to "—", "ndash" to "–", "hellip" to "…", "middot" to "·",
        "ldquo" to "“", "rdquo" to "”", "lsquo" to "‘", "rsquo" to "’",
        "laquo" to "«", "raquo" to "»", "times" to "×", "divide" to "÷",
        "copy" to "©", "reg" to "®", "trade" to "™", "deg" to "°",
        "plusmn" to "±", "frac12" to "½", "sup2" to "²", "sup3" to "³",
        "bull" to "•", "dagger" to "†", "sect" to "§", "para" to "¶",
    )

    private val ENTITY = Regex("&(#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z]{2,8});")

    fun toText(xhtml: String): String = transform(xhtml, withImages = false).text

    fun toTextWithImages(xhtml: String): TextWithImages = transform(xhtml, withImages = true)

    fun splitByHeadings(xhtml: String): List<Segment> {
        val cleaned = stripIgnored(xhtml)
        val opens = HEADING_OPEN.findAll(cleaned).toList()
        if (opens.isEmpty()) {
            return listOf(Segment(heading = null, xhtml = cleaned, start = 0, end = cleaned.length))
        }
        val segments = ArrayList<Segment>(opens.size + 1)

        val preface = cleaned.substring(0, opens.first().range.first)
        if (toText(preface).isNotBlank()) {
            segments += Segment(null, preface, start = 0, end = opens.first().range.first)
        }

        opens.forEachIndexed { i, match ->
            val start = match.range.first
            val end = opens.getOrNull(i + 1)?.range?.first ?: cleaned.length
            val body = cleaned.substring(start, end)
            segments += Segment(heading = headingTextOf(body), xhtml = body, start = start, end = end)
        }
        return segments
    }

    fun anchorOffsets(xhtml: String): Map<String, Int> {
        val cleaned = stripIgnored(xhtml)
        val out = LinkedHashMap<String, Int>()
        for (match in ANCHOR_ATTR.findAll(cleaned)) {
            val id = match.groupValues[1]
            if (id.isNotEmpty()) out.putIfAbsent(decodeEntities(id), match.range.first)
        }
        return out
    }

    private val ANCHOR_ATTR = Regex("""(?i)(?:^|\s)(?:id|name)\s*=\s*["']([^"']+)["']""")

    private fun headingTextOf(xhtml: String): String? {
        val m = HEADING_FULL.find(xhtml) ?: return null
        val text = toText(m.groupValues[1]).replace('\n', ' ').trim()
        return text.ifBlank { null }
    }

    private val HEADING_OPEN = Regex("(?i)<h[12]\\b[^>]*>")
    private val HEADING_FULL = Regex("(?is)<h[12]\\b[^>]*>(.*?)</h[12]\\s*>")

    data class Segment(
        val heading: String?,
        val xhtml: String,
        val start: Int = 0,
        val end: Int = 0,
    )

    data class TextWithImages(
        val text: String,
        val images: List<InlineImage> = emptyList(),

        val styles: List<InlineStyle> = emptyList(),
    )

    data class InlineStyle(val start: Int, val end: Int, val flags: Int) {
        val isBold: Boolean get() = flags and BOLD != 0
        val isItalic: Boolean get() = flags and ITALIC != 0

        companion object {
            const val BOLD = 1
            const val ITALIC = 2
        }
    }

    data class InlineImage(val offset: Int, val src: String)

    private fun transform(xhtml: String, withImages: Boolean): TextWithImages {

        val stripped = stripIgnored(xhtml)

        val srcs = ArrayList<String>()
        val withPlaceholders = if (withImages) {

            IMAGE_TAG.replace(stripped) { match ->
                val src = srcOf(match.value)
                if (src == null) {
                    ""
                } else {
                    srcs += src
                    "\n$IMAGE_PLACEHOLDER\n"
                }
            }
        } else {
            stripped
        }

        val withBreaks = BLOCK_OPEN.replace(BLOCK_CLOSE.replace(withPlaceholders, "\n"), "\n")

        val withMarks = ITALIC_TAGS.replace(BOLD_TAGS.replace(withBreaks) { mark(it.value, BOLD_OPEN, BOLD_CLOSE) }) {
            mark(it.value, ITALIC_OPEN, ITALIC_CLOSE)
        }

        val noTags = ANY_TAG.replace(withMarks, "")
        val merged = normalize(decodeEntities(noTags))
        val (text, styles) = splitStyles(merged)
        return TextWithImages(text, pairImages(text, srcs), styles)
    }

    private fun mark(tag: String, open: Char, close: Char): String =
        if (tag.startsWith("</")) close.toString() else open.toString()

    private fun splitStyles(marked: String): Pair<String, List<InlineStyle>> {
        if (marked.none { it == BOLD_OPEN || it == ITALIC_OPEN }) {
            return marked to emptyList()
        }

        val bold = mutableListOf<IntRange>()
        val italic = mutableListOf<IntRange>()
        val boldStack = ArrayDeque<Int>()
        val italicStack = ArrayDeque<Int>()
        val kept = StringBuilder(marked.length)

        for (ch in marked) {
            when (ch) {
                BOLD_OPEN -> boldStack.addLast(kept.length)
                BOLD_CLOSE -> boldStack.removeLastOrNull()?.let { bold += it until kept.length }
                ITALIC_OPEN -> italicStack.addLast(kept.length)
                ITALIC_CLOSE -> italicStack.removeLastOrNull()?.let { italic += it until kept.length }
                else -> kept.append(ch)
            }
        }

        return kept.toString() to mergeStyles(bold, italic)
    }

    private fun mergeStyles(bold: List<IntRange>, italic: List<IntRange>): List<InlineStyle> {
        val points = sortedSetOf<Int>()
        bold.forEach { if (!it.isEmpty()) { points += it.first; points += it.last + 1 } }
        italic.forEach { if (!it.isEmpty()) { points += it.first; points += it.last + 1 } }
        if (points.size < 2) return emptyList()

        val out = ArrayList<InlineStyle>(points.size)
        val bounds = points.toList()
        for (i in 0 until bounds.size - 1) {
            val start = bounds[i]
            val end = bounds[i + 1]
            if (end <= start) continue
            var flags = 0
            if (bold.any { start >= it.first && end <= it.last + 1 }) flags = flags or InlineStyle.BOLD
            if (italic.any { start >= it.first && end <= it.last + 1 }) flags = flags or InlineStyle.ITALIC
            if (flags != 0) out += InlineStyle(start, end, flags)
        }
        return out
    }

    private fun pairImages(text: String, srcs: List<String>): List<InlineImage> {
        if (srcs.isEmpty()) return emptyList()
        val out = ArrayList<InlineImage>(srcs.size)
        var next = 0
        for (index in text.indices) {
            if (text[index] != IMAGE_PLACEHOLDER) continue
            if (next >= srcs.size) break
            out += InlineImage(index, srcs[next])
            next++
        }
        return out
    }

    private fun hoistSvgImages(xhtml: String): String {
        if (!xhtml.contains("<svg", ignoreCase = true)) return xhtml
        return SVG_BLOCK.replace(xhtml) { match ->
            IMAGE_TAG.findAll(match.value)
                .mapNotNull { srcOf(it.value) }
                .joinToString("") { src -> "<img src=\"$src\"/>" }
        }
    }

    private fun srcOf(tag: String): String? {
        val raw = IMAGE_SRC.find(tag)?.groupValues?.get(1)?.trim().orEmpty()
        if (raw.isEmpty()) return null
        if (raw.startsWith("data:", ignoreCase = true)) return null
        return decodeEntities(raw)
    }

    private val IMAGE_TAG = Regex("""(?is)<(?:img|image)\b[^>]*>""")

    private val IMAGE_SRC = Regex("""(?i)(?:^|\s)(?:xlink:href|href|src)\s*=\s*["']([^"']+)["']""")

    private val SVG_BLOCK = Regex("(?is)<svg\\b[^>]*>.*?</svg\\s*>")

    private fun stripIgnored(xhtml: String): String {
        var out = hoistSvgImages(xhtml)
        for (re in DROPPED_BLOCKS) out = re.replace(out, "")
        return out
    }

    private fun decodeEntities(text: String): String = ENTITY.replace(text) { m ->
        val token = m.groupValues[1]
        val decoded = when {
            token.startsWith("#x") || token.startsWith("#X") ->
                codePointToString(token.substring(2).toIntOrNull(16))
            token.startsWith("#") ->
                codePointToString(token.substring(1).toIntOrNull(10))
            else -> NAMED_ENTITIES[token.lowercase()]
        }

        decoded ?: m.value
    }

    private fun codePointToString(code: Int?): String? {
        if (code == null) return null
        if (code <= 0 || code > 0x10FFFF) return null
        if (code in 0xD800..0xDFFF) return null
        return String(Character.toChars(code))
    }

    private fun normalize(text: String): String {
        val lines = text.split('\n')
        val out = StringBuilder(text.length)
        var blankRun = 0
        for (raw in lines) {
            val line = raw.replace(INLINE_SPACE, " ").trim()
            if (line.isEmpty()) {
                blankRun++
                continue
            }
            if (out.isNotEmpty()) {

                out.append(if (blankRun > 0) "\n\n" else "\n")
            }
            out.append(line)
            blankRun = 0
        }
        return out.toString()
    }

    private val INLINE_SPACE = Regex("[ \\t\\u00A0\\u2000-\\u200B\\uFEFF]+")
}
