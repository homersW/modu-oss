package com.iread.core.data.policy

object BookMetaGuesser {

    private val TITLE_BRACKETS = listOf('《' to '》', '「' to '」', '『' to '』')

    private val AUTHOR_PATTERNS = listOf(
        Regex("""作者\s*[:：]\s*([^\s\]\)）】]+)"""),
        Regex("""著\s*[:：]\s*([^\s\]\)）】]+)"""),
    )

    data class Meta(val title: String, val author: String)

    fun guess(displayName: String): Meta {
        val withoutExt = displayName.substringBeforeLast('.', displayName).trim()
        val title = extractBracketed(withoutExt) ?: withoutExt
        val author = AUTHOR_PATTERNS.firstNotNullOfOrNull { regex ->
            regex.find(withoutExt)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotEmpty() }
        } ?: ""
        return Meta(
            title = title.ifEmpty { displayName },
            author = author,
        )
    }

    private fun extractBracketed(text: String): String? {
        for ((open, close) in TITLE_BRACKETS) {
            val start = text.indexOf(open)
            if (start < 0) continue
            val end = text.indexOf(close, start + 1)
            if (end <= start + 1) continue
            return text.substring(start + 1, end).trim().takeIf { it.isNotEmpty() }
        }
        return null
    }
}
