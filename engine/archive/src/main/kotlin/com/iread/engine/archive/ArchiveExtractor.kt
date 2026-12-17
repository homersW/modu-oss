package com.iread.engine.archive

/** 压缩包解压接口。 */
interface ArchiveExtractor {

    fun listEntries(archive: ArchiveSource): List<ArchiveEntry>

    fun extract(
        archive: ArchiveSource,
        destination: ArchiveDestination,
        limits: ArchiveLimits,
        onProgress: (done: Int, total: Int) -> Unit,
    ): ExtractReport
}

data class ArchiveSource(val uri: String, val displayName: String)

data class ArchiveEntry(
    val path: String,
    val sizeBytes: Long,
    val isDirectory: Boolean,
)

data class ArchiveDestination(val uri: String)

data class ArchiveLimits(
    val maxEntries: Int = 2_000,
    val maxNestedDepth: Int = 3,
    val maxSingleFileBytes: Long = 200L * 1024 * 1024,
    val maxTotalBytes: Long = 500L * 1024 * 1024,
    val requireFreeSpaceRatio: Double = 0.1,
)

data class ExtractReport(
    val succeeded: List<String>,
    val failed: List<ExtractFailure>,
    val skipped: List<String>,
)

data class ExtractFailure(val path: String, val reason: String)
