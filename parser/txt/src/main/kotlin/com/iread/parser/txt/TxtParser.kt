package com.iread.parser.txt

import java.io.InputStream

/** TXT 解析器接口。 */
interface TxtParser {

    suspend fun detect(input: TxtInput): TxtDetection

    suspend fun parse(
        input: TxtInput,
        encoding: TxtEncoding,
        onProgress: (Float) -> Unit = {},
    ): TxtDocument
}

interface TxtInput {
    val sizeBytes: Long
    val displayName: String
    fun openStream(): InputStream
}

enum class TxtEncoding {
    UTF8,
    UTF8_BOM,
    GB18030,
    UTF16_LE,
    UTF16_BE,
    UNKNOWN,
    ;

    companion object {

        fun fromName(name: String?): TxtEncoding? = entries.firstOrNull { it.name == name }
    }
}

enum class DetectMethod { BOM, UTF8_STRICT, STATISTICAL, FALLBACK }

data class TxtDetection(
    val encoding: TxtEncoding,

    val confidence: Double,
    val method: DetectMethod,

    val ambiguous: Boolean = false,
)

data class TxtChapter(
    val index: Int,
    val title: String,
    val startChar: Long,
    val endChar: Long,

    val isFallback: Boolean = false,
)

data class TxtVolume(
    val title: String,
    val startChar: Long,
)

data class TxtDocument(
    val encoding: TxtEncoding,

    val totalChars: Long,
    val chapters: List<TxtChapter>,
    val volumes: List<TxtVolume>,
    val usedFallback: Boolean,
)
