package com.iread.core.data.export

import com.iread.core.model.Bookmark
import com.iread.core.model.Note
import com.iread.core.model.LocateState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

enum class AnnotationFormat(val extension: String, val mimeType: String) {
    MARKDOWN("md", "text/markdown"),
    PLAIN_TEXT("txt", "text/plain"),
}

object AnnotationExporter {

    data class Request(
        val bookTitle: String,
        val author: String,

        val chapterTitles: Map<Int, String>,
        val bookmarks: List<Bookmark>,
        val notes: List<Note>,
        val exportedAt: Long,
        val zone: ZoneId = ZoneId.systemDefault(),
    ) {
        val isEmpty: Boolean get() = bookmarks.isEmpty() && notes.isEmpty()
        val count: Int get() = bookmarks.size + notes.size
    }

    fun renderAll(requests: List<Request>, format: AnnotationFormat): String {
        val usable = requests.filter { !it.isEmpty }
        if (usable.isEmpty()) {
            return when (format) {
                AnnotationFormat.MARKDOWN -> "# 书签与笔记\n\n> 目前还没有任何书签或笔记。\n"
                AnnotationFormat.PLAIN_TEXT -> "书签与笔记\n\n目前还没有任何书签或笔记。\n"
            }
        }
        return buildString {
            when (format) {
                AnnotationFormat.MARKDOWN -> {
                    appendLine("# 书签与笔记（${usable.size} 本）")
                    appendLine()
                    appendLine("> 导出时间：${stampOf(usable.first())}")
                    appendLine()
                }
                AnnotationFormat.PLAIN_TEXT -> {
                    appendLine("书签与笔记（${usable.size} 本）")
                    appendLine("导出时间：${stampOf(usable.first())}")
                    appendLine()
                }
            }
            usable.forEachIndexed { index, request ->
                if (index > 0) {
                    appendLine()
                    appendLine("---")
                    appendLine()
                }
                append(render(request, format))
            }
        }
    }

    fun allFileName(format: AnnotationFormat, now: Long = System.currentTimeMillis()): String {
        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
            .withZone(ZoneId.systemDefault())
            .format(Instant.ofEpochMilli(now))
        val ext = if (format == AnnotationFormat.MARKDOWN) "md" else "txt"
        return "iread_annotations_$stamp.$ext"
    }

    fun render(request: Request, format: AnnotationFormat): String = when (format) {
        AnnotationFormat.MARKDOWN -> renderMarkdown(request)
        AnnotationFormat.PLAIN_TEXT -> renderPlainText(request)
    }

    fun fileName(request: Request, format: AnnotationFormat): String {
        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")
            .format(Instant.ofEpochMilli(request.exportedAt).atZone(request.zone))
        val safeTitle = request.bookTitle
            .replace(Regex("""[\\/:*?"<>|\n\r\t]"""), "_")
            .trim()
            .ifBlank { "未命名" }
            .take(40)
        return "$safeTitle-书签笔记-$stamp.${format.extension}"
    }

    private fun renderMarkdown(request: Request): String = buildString {
        appendLine("# 《${request.bookTitle}》书签与笔记")
        appendLine()
        if (request.author.isNotBlank()) appendLine("> 作者：${request.author}")
        appendLine("> 导出时间：${stampOf(request)}")
        appendLine("> 书签 ${request.bookmarks.size} 条 · 笔记 ${request.notes.size} 条")
        appendLine()

        if (request.isEmpty) {
            appendLine("这本书还没有书签和笔记。")
            return@buildString
        }

        for (chapterIndex in chapterOrder(request)) {
            val marks = marksOf(request, chapterIndex)
            val notes = notesOf(request, chapterIndex)
            if (marks.isEmpty() && notes.isEmpty()) continue

            appendLine("## ${titleOf(request, chapterIndex)}")
            appendLine()

            marks.forEach { mark ->
                appendLine("- **书签** ${timeOf(mark.createdAt, request.zone)}")
            }
            if (marks.isNotEmpty()) appendLine()

            notes.forEachIndexed { index, note ->
                if (index > 0) appendLine()
                appendLine("### 摘录")
                appendLine()
                appendQuoted(note.quote)
                appendLine()
                if (note.locateState == LocateState.UNRESOLVED) {
                    appendLine("> 未能定位到原文（原文可能已变化），以下内容按记录保存")
                    appendLine()
                }
                appendLine(note.content.ifBlank { "（未填写内容）" })
                appendLine()
                appendLine("<sub>${timeOf(note.createdAt, request.zone)}</sub>")
                appendLine()
            }
            appendLine("---")
            appendLine()
        }
    }

    private fun StringBuilder.appendQuoted(quote: String) {
        quote.lineSequence().forEach { line -> appendLine("> $line") }
    }

    private fun renderPlainText(request: Request): String = buildString {
        appendLine("《${request.bookTitle}》书签与笔记")
        if (request.author.isNotBlank()) appendLine("作者：${request.author}")
        appendLine("导出时间：${stampOf(request)}")
        appendLine("书签 ${request.bookmarks.size} 条，笔记 ${request.notes.size} 条")
        appendLine()

        if (request.isEmpty) {
            appendLine("这本书还没有书签和笔记。")
            return@buildString
        }

        for (chapterIndex in chapterOrder(request)) {
            val marks = marksOf(request, chapterIndex)
            val notes = notesOf(request, chapterIndex)
            if (marks.isEmpty() && notes.isEmpty()) continue

            appendLine("【${titleOf(request, chapterIndex)}】")
            appendLine()

            marks.forEach { mark ->
                appendLine("  · 书签（${timeOf(mark.createdAt, request.zone)}）")
            }
            if (marks.isNotEmpty()) appendLine()

            notes.forEachIndexed { index, note ->
                if (index > 0) appendLine()
                appendLine("  摘录：")
                note.quote.lineSequence().forEach { line -> appendLine("    $line") }
                appendLine()
                if (note.locateState == LocateState.UNRESOLVED) {
                    appendLine("  [未能定位到原文，以下内容按记录保存]")
                }
                note.content.ifBlank { "（未填写内容）" }.lineSequence().forEach { line ->
                    appendLine("  $line")
                }
                appendLine("  —— ${timeOf(note.createdAt, request.zone)}")
                appendLine()
            }
            appendLine("----------")
            appendLine()
        }
    }

    private fun marksOf(request: Request, chapterIndex: Int): List<Bookmark> =
        request.bookmarks
            .filter { it.position.chapterIndex == chapterIndex }
            .sortedBy { it.position.charOffset }

    private fun notesOf(request: Request, chapterIndex: Int): List<Note> =
        request.notes
            .filter { it.position.chapterIndex == chapterIndex }
            .sortedBy { it.position.charOffset }

    private fun chapterOrder(request: Request): List<Int> =
        (request.bookmarks.map { it.position.chapterIndex } + request.notes.map { it.position.chapterIndex })
            .distinct()
            .sorted()

    private fun titleOf(request: Request, chapterIndex: Int): String {
        val fromTable = request.chapterTitles[chapterIndex]
        val fallback = request.bookmarks.firstOrNull { it.position.chapterIndex == chapterIndex }?.chapterTitle
        return (fromTable ?: fallback)?.takeIf { it.isNotBlank() } ?: "第 ${chapterIndex + 1} 章"
    }

    private fun stampOf(request: Request): String =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .format(Instant.ofEpochMilli(request.exportedAt).atZone(request.zone))

    private fun timeOf(epochMillis: Long, zone: ZoneId): String =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .format(Instant.ofEpochMilli(epochMillis).atZone(zone))
}
