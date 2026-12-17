package com.iread.core.data.annotate

/** 根据新旧正文重新定位笔记锚点。 */
object NoteRelocator {

    const val CONTEXT_CHARS = 24

    const val MIN_CONTEXT_MATCH = 6

    private const val MAX_CANDIDATES = 64

    data class Context(val before: String, val after: String)

    sealed interface Placement {

        data class Unchanged(val charOffset: Int) : Placement

        data class Moved(val charOffset: Int) : Placement

        data object NotFound : Placement
    }

    fun contextAround(text: String, start: Int, end: Int): Context {
        if (text.isEmpty()) return Context("", "")
        val from = start.coerceIn(0, text.length)
        val to = end.coerceIn(from, text.length)
        val beforeStart = (from - CONTEXT_CHARS).coerceAtLeast(0)
        val afterEnd = (to + CONTEXT_CHARS).coerceAtMost(text.length)
        return Context(before = text.substring(beforeStart, from), after = text.substring(to, afterEnd))
    }

    fun locate(
        text: String,
        charOffset: Int,
        quote: String,
        before: String = "",
        after: String = "",
    ): Placement {
        if (quote.isEmpty() || text.isEmpty()) return Placement.NotFound

        if (quote.length > text.length) return Placement.NotFound

        if (charOffset in 0..(text.length - quote.length) && text.regionMatches(charOffset, quote, 0, quote.length)) {
            return Placement.Unchanged(charOffset)
        }

        val candidates = ArrayList<Int>(4)
        var from = 0
        while (candidates.size < MAX_CANDIDATES) {
            val hit = text.indexOf(quote, from)
            if (hit < 0) break
            candidates += hit
            from = hit + 1
        }
        if (candidates.isEmpty()) return Placement.NotFound
        if (candidates.size == 1) return Placement.Moved(candidates.single())

        val scored = candidates.map { index -> index to contextScore(text, index, quote.length, before, after) }
        val best = scored.maxOf { it.second }
        val winners = scored.filter { it.second == best }
        if (best < MIN_CONTEXT_MATCH || winners.size != 1) {

            return Placement.NotFound
        }
        return Placement.Moved(winners.single().first)
    }

    private fun contextScore(text: String, index: Int, quoteLength: Int, before: String, after: String): Int {
        var score = 0

        var k = 0
        while (k < before.length && index - k - 1 >= 0 && before[before.length - 1 - k] == text[index - 1 - k]) k++
        score += k

        val quoteEnd = index + quoteLength
        k = 0
        while (k < after.length && quoteEnd + k < text.length && after[k] == text[quoteEnd + k]) k++
        score += k
        return score
    }
}
