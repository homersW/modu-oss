package com.iread.parser.txt

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface TxtTextReader {

    suspend fun read(
        source: SuspendInputStreamSource,
        encoding: TxtEncoding,
        fromChar: Long,
        toChar: Long,
    ): String
}

class StreamingTxtTextReader : TxtTextReader {

    override suspend fun read(
        source: SuspendInputStreamSource,
        encoding: TxtEncoding,
        fromChar: Long,
        toChar: Long,
    ): String = withContext(Dispatchers.IO) {
        if (toChar <= fromChar || fromChar < 0L) return@withContext ""

        val out = StringBuilder(estimatedCapacity(fromChar, toChar))
        streamNormalized(open = { source.open() }, encoding = encoding) { ch, offset ->
            when {
                offset < fromChar -> true
                offset >= toChar -> false
                else -> {
                    out.append(ch)
                    true
                }
            }
        }
        out.toString()
    }

    private fun estimatedCapacity(fromChar: Long, toChar: Long): Int {
        val span = (toChar - fromChar).coerceAtLeast(0L)

        return span.coerceAtMost(MAX_PREALLOC).toInt()
    }

    private companion object {
        const val MAX_PREALLOC = 64L * 1024
    }
}
