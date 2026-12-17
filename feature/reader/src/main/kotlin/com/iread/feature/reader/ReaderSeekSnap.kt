package com.iread.feature.reader

import com.iread.engine.reader.ChapterSpan

internal fun snapToChapterStart(offset: Int, chapters: List<ChapterSpan>): Int {
    if (chapters.isEmpty()) return offset
    var found = 0
    var lo = 0
    var hi = chapters.lastIndex
    while (lo <= hi) {
        val mid = (lo + hi) ushr 1
        if (chapters[mid].startChar <= offset) {
            found = mid
            lo = mid + 1
        } else {
            hi = mid - 1
        }
    }
    return chapters[found].startChar
}

internal val TXT_VOLUME_TITLE = Regex(
    """^\s{0,6}(第\s*[0-9零一二三四五六七八九十百千万两〇]+\s*[卷部册季]|卷\s*[0-9零一二三四五六七八九十]+|[上中下终]部)""",
)

internal fun tocLevelsForTitles(titles: List<String>): List<Int> {
    if (titles.isEmpty()) return emptyList()
    val isVolume = titles.map { TXT_VOLUME_TITLE.containsMatchIn(it) }
    val volumeIndexes = isVolume.indices.filter { isVolume[it] }
    val totalChapters = isVolume.count { !it }
    val lastVolume = volumeIndexes.lastOrNull()

    val tailChapters = if (lastVolume == null) 0 else
        (lastVolume until titles.size).count { !isVolume[it] }
    val floatTail = lastVolume != null &&
        totalChapters >= MIN_CHAPTERS_FOR_VOLUME_LAYOUT &&
        tailChapters * 10 >= totalChapters * 7

    var inVolume = false
    return titles.mapIndexed { index, _ ->
        when {
            isVolume[index] -> {
                inVolume = true
                0
            }
            floatTail && index > lastVolume -> 0
            inVolume -> 1
            else -> 0
        }
    }
}

private const val MIN_CHAPTERS_FOR_VOLUME_LAYOUT = 50
