package com.iread.core.data.font

data class LocalFont(
    val id: String,

    val displayName: String,
    val sizeBytes: Long,
)

sealed interface FontImportResult {
    data class Done(val font: LocalFont) : FontImportResult
    data class Rejected(val reason: String) : FontImportResult
}

interface LocalFontStore {

    suspend fun list(): List<LocalFont>

    suspend fun import(uri: String, displayName: String): FontImportResult

    suspend fun delete(id: String)

    fun fileOf(id: String): java.io.File?

    companion object {

        const val MAX_FONT_BYTES = 20L * 1024 * 1024

        const val MAX_FONT_COUNT = 20
    }
}

object NoLocalFonts : LocalFontStore {
    override suspend fun list(): List<LocalFont> = emptyList()

    override suspend fun import(uri: String, displayName: String): FontImportResult =
        FontImportResult.Rejected("这个版本不支持导入字体")

    override suspend fun delete(id: String) = Unit

    override fun fileOf(id: String): java.io.File? = null
}
