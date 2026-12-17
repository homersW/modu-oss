package com.iread.parser.txt

import kotlinx.coroutines.ensureActive
import java.io.BufferedReader
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.io.Reader
import java.nio.charset.Charset
import kotlin.coroutines.coroutineContext

fun interface SuspendInputStreamSource {
    suspend fun open(): InputStream?
}

internal const val READ_BUFFER = 64 * 1024

internal fun openDecodedReader(raw: InputStream, encoding: TxtEncoding): Reader = when (encoding) {
    TxtEncoding.UTF16_LE -> BufferedReader(Utf16RealignReader(raw, littleEndian = true), READ_BUFFER)
    TxtEncoding.UTF16_BE -> BufferedReader(Utf16RealignReader(raw, littleEndian = false), READ_BUFFER)
    else -> BufferedReader(InputStreamReader(raw, charsetOf(encoding)), READ_BUFFER)
}

internal fun charsetOf(encoding: TxtEncoding): Charset = when (encoding) {
    TxtEncoding.UTF8, TxtEncoding.UTF8_BOM -> Charsets.UTF_8
    TxtEncoding.UTF16_LE -> Charsets.UTF_16LE
    TxtEncoding.UTF16_BE -> Charsets.UTF_16BE
    TxtEncoding.GB18030, TxtEncoding.UNKNOWN -> Charset.forName("GB18030")
}

internal suspend fun streamNormalized(
    open: suspend () -> InputStream?,
    encoding: TxtEncoding,
    onBytesRead: (Long) -> Unit = {},
    onChar: (Char, Long) -> Boolean,
) {
    val raw = open() ?: throw IOException("输入流打不开")
    raw.use { stream ->
        val reader = openDecodedReader(stream, encoding)
        val buffer = CharArray(READ_BUFFER)
        var offset = 0L

        var skipLf = false
        var firstChar = true

        while (true) {
            coroutineContext.ensureActive()
            val n = reader.read(buffer)
            if (n < 0) break
            if (n == 0) continue

            for (i in 0 until n) {
                val ch = buffer[i]

                if (firstChar) {
                    firstChar = false

                    if (ch == '\uFEFF') continue
                }

                val normalized = when (ch) {
                    '\r' -> '\n'
                    '\n' -> if (skipLf) {
                        skipLf = false
                        continue
                    } else {
                        '\n'
                    }
                    else -> ch
                }

                skipLf = ch == '\r'

                if (!onChar(normalized, offset)) return
                offset++
            }

            onBytesRead(n.toLong())
        }
    }
}
