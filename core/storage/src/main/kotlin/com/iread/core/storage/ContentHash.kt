package com.iread.core.storage

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

object ContentHash {

    const val ALGORITHM = "SHA-256"

    private const val CHUNK = 64 * 1024

    suspend fun of(
        stream: InputStream,
        onProgress: (bytesRead: Long) -> Unit = {},
    ): String = withContext(Dispatchers.IO) {
        val digest = MessageDigest.getInstance(ALGORITHM)
        val buffer = ByteArray(CHUNK)
        var total = 0L
        while (true) {
            coroutineContext.ensureActive()
            val read = stream.read(buffer)
            if (read < 0) break
            if (read == 0) continue
            digest.update(buffer, 0, read)
            total += read
            onProgress(total)
        }
        digest.digest().toHex()
    }

    suspend fun ofFile(file: File): String = file.inputStream().use { of(it) }

    private fun ByteArray.toHex(): String {
        val out = StringBuilder(size * 2)
        for (byte in this) {
            val value = byte.toInt() and 0xFF
            out.append(HEX[value ushr 4]).append(HEX[value and 0x0F])
        }
        return out.toString()
    }

    private const val HEX = "0123456789abcdef"
}
