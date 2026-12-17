package com.iread.parser.txt

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val DEFAULT_SEARCH_LIMIT = 500

const val SEARCH_CONTEXT_CHARS = 18

interface TxtSearcher {

    suspend fun search(
        source: SuspendInputStreamSource,
        encoding: TxtEncoding,
        query: String,
        limit: Int = DEFAULT_SEARCH_LIMIT,
        onBytesRead: (Long) -> Unit = {},
    ): TxtSearchResult
}

data class TxtMatch(

    val startChar: Long,

    val endChar: Long,

    val snippet: String,

    val snippetHitStart: Int,

    val snippetHitEnd: Int,
)

data class TxtSearchResult(
    val matches: List<TxtMatch>,

    val truncated: Boolean,
)

class StreamingTxtSearcher : TxtSearcher {

    override suspend fun search(
        source: SuspendInputStreamSource,
        encoding: TxtEncoding,
        query: String,
        limit: Int,
        onBytesRead: (Long) -> Unit,
    ): TxtSearchResult = withContext(Dispatchers.IO) {
        if (query.isEmpty() || limit <= 0) return@withContext TxtSearchResult(emptyList(), false)

        val pattern = asciiLowerCase(query)
        val fail = prefixFunction(pattern)
        val patternLength = pattern.length

        val matches = ArrayList<TxtMatch>(minOf(limit, 128))
        var truncated = false

        val para = StringBuilder(PARA_INITIAL)
        var paraStart = 0L
        val pending = ArrayList<PendingHit>()

        fun emit(hit: PendingHit) {
            if (matches.size >= limit) return
            val relStart = (hit.startChar - paraStart).toInt()
            val relEnd = (hit.endChar - paraStart).toInt()

            if (relStart < 0 || relStart >= para.length) return
            val from = (relStart - SEARCH_CONTEXT_CHARS).coerceAtLeast(0)
            val to = (relEnd + SEARCH_CONTEXT_CHARS).coerceAtMost(para.length)
            if (from >= to) return
            matches += TxtMatch(
                startChar = hit.startChar,
                endChar = hit.endChar,
                snippet = para.substring(from, to),
                snippetHitStart = relStart - from,
                snippetHitEnd = (relEnd.coerceAtMost(to)) - from,
            )
        }

        fun flushPending() {
            pending.forEach { emit(it) }
            pending.clear()
        }

        var matched = 0

        streamNormalized(open = { source.open() }, encoding = encoding, onBytesRead = onBytesRead) { ch, offset ->

            if (ch == '\n') {
                flushPending()
                para.setLength(0)
                paraStart = offset + 1
                matched = 0
                return@streamNormalized true
            }

            para.append(ch)

            val c = ch.asciiLower()
            while (matched > 0 && pattern[matched] != c) matched = fail[matched - 1]
            if (pattern[matched] == c) matched++
            if (matched == patternLength) {
                val start = offset - patternLength + 1
                pending += PendingHit(start, offset + 1)
                matched = fail[matched - 1]
                if (matches.size + pending.size >= limit) {
                    flushPending()
                    truncated = true
                    return@streamNormalized false
                }
            }

            if (para.length > PARA_CAP) {
                val drop = para.length - PARA_KEEP
                val dropUntil = paraStart + drop
                val keep = ArrayList<PendingHit>(pending.size)
                for (hit in pending) {
                    if (hit.endChar <= dropUntil) emit(hit) else keep.add(hit)
                }
                pending.clear()
                pending.addAll(keep)
                para.delete(0, drop)
                paraStart = dropUntil
            }
            true
        }

        flushPending()
        TxtSearchResult(matches, truncated)
    }

    private data class PendingHit(val startChar: Long, val endChar: Long)

    private companion object {
        const val PARA_INITIAL = 256
        const val PARA_CAP = 4096
        const val PARA_KEEP = 2048

        fun prefixFunction(pattern: String): IntArray {
            val fail = IntArray(pattern.length)
            var k = 0
            for (i in 1 until pattern.length) {
                while (k > 0 && pattern[i] != pattern[k]) k = fail[k - 1]
                if (pattern[i] == pattern[k]) k++
                fail[i] = k
            }
            return fail
        }

        fun Char.asciiLower(): Char = if (this in 'A'..'Z') this + 32 else this

        fun asciiLowerCase(text: String): String {
            var needsFold = false
            for (i in text.indices) {
                if (text[i] in 'A'..'Z') {
                    needsFold = true
                    break
                }
            }
            if (!needsFold) return text
            val out = CharArray(text.length) { text[it].asciiLower() }
            return String(out)
        }
    }
}
