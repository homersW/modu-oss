package com.iread.parser.epub

data class EpubExtraction(

    val text: String,
    val chapters: List<EpubChapter>,

    val title: String?,

    val author: String?,

    val styles: List<EpubChapterStyle> = emptyList(),
    val cover: EpubImage? = null,

    val toc: List<EpubTocItem> = emptyList(),

    val images: List<EpubImageAnchor> = emptyList(),
)

fun interface ImageSink {

    fun save(resourcePath: String, bytes: ByteArray): SavedImage?
}

data class EpubImageAnchor(
    val charOffset: Int,

    val resourcePath: String,

    val key: String,
    val width: Int,
    val height: Int,
)

data class SavedImage(

    val key: String,
    val width: Int,
    val height: Int,
)

data class EpubTocItem(
    val title: String,
    val startChar: Int,

    val level: Int = 0,
)

data class EpubTocLink(

    val path: String,

    val fragment: String?,
    val title: String,
    val level: Int = 0,
)

data class EpubImage(

    val path: String,
    val bytes: ByteArray,
    val mediaType: String,
) {

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EpubImage) return false
        return path == other.path && mediaType == other.mediaType && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int =
        (path.hashCode() * 31 + mediaType.hashCode()) * 31 + bytes.contentHashCode()
}

data class EpubChapter(
    val index: Int,
    val title: String,
    val startChar: Int,
    val endChar: Int,

    val isFallback: Boolean = false,
)

sealed class EpubException(message: String) : Exception(message)

class EpubNotValidException(reason: String) : EpubException("这本 EPUB 结构有问题：$reason")

class EpubDrmProtectedException :
    EpubException("这本 EPUB 有 DRM 保护，无法打开")

class EpubNoTextException : EpubException("这本 EPUB 里没有可读的文字")

data class EpubChapterStyle(
    val chapterIndex: Int,
    val start: Int,
    val end: Int,

    val flags: Int,
)
