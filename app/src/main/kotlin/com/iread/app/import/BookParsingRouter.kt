package com.iread.app.import

import com.iread.core.data.usecase.BookParsingPort
import com.iread.core.data.usecase.ParsedBook
import com.iread.core.storage.SourceAccess

class BookParsingRouter(
    private val txt: BookParsingPort,
    private val epub: BookParsingPort,
) : BookParsingPort {

    override suspend fun parse(
        uri: String,
        displayName: String,
        access: SourceAccess,
        encodingOverride: String?,
        onProgress: (Float) -> Unit,
    ): ParsedBook {
        val extension = displayName.substringAfterLast('.', "").lowercase()
        val target = when (extension) {
            "epub" -> epub
            "txt" -> txt

            else -> if (looksLikeZip(uri, access)) epub else txt
        }
        return target.parse(uri, displayName, access, encodingOverride, onProgress)
    }

    private suspend fun looksLikeZip(uri: String, access: SourceAccess): Boolean = runCatching {
        access.openStream(uri)?.use { stream ->
            val head = ByteArray(4)
            if (stream.read(head) < ZIP_MAGIC.size) return@use false
            head.contentEquals(ZIP_MAGIC)
        } ?: false
    }.getOrDefault(false)

    private companion object {

        val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
    }
}
