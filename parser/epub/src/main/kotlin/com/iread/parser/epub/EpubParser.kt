package com.iread.parser.epub

/** EPUB 解析器接口。 */
interface EpubParser {

    fun open(source: EpubSource): EpubOpenResult

    fun tableOfContents(publication: Publication): List<EpubTocEntry>
}

data class EpubSource(val uri: String)

sealed interface EpubOpenResult {
    data class Success(val publication: Publication) : EpubOpenResult
    data object DrmProtected : EpubOpenResult
    data class Failed(val reason: String) : EpubOpenResult
}

data class Publication(
    val title: String,
    val author: String,
    val coverUri: String?,
    val spine: List<EpubSpineItem>,
    val epubVersion: Int,
)

data class EpubSpineItem(
    val index: Int,

    val contentUri: String,
    val mediaType: String,
)

data class EpubTocEntry(
    val title: String,
    val spineIndex: Int,
    val fragment: String?,
    val children: List<EpubTocEntry> = emptyList(),
)
