package com.iread.feature.settings

interface CacheStatsSource {

    suspend fun stats(): CacheStats

    suspend fun clearDerived(): Long
}

data class CacheStats(

    val derivedBytes: Long = 0L,

    val coverBytes: Long = 0L,
) {
    val totalBytes: Long get() = derivedBytes + coverBytes
    val isEmpty: Boolean get() = totalBytes == 0L
}

fun formatCacheBytes(bytes: Long): String = when {
    bytes <= 0L -> "0 KB"
    bytes < 1024L -> "<1 KB"
    bytes < 1024L * 1024L -> String.format("%.0f KB", bytes / 1024.0)
    bytes < 1024L * 1024L * 1024L -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    else -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
}
