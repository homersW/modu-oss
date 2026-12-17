package com.iread.core.data.export

import com.iread.core.model.Bookmark
import com.iread.core.model.Note
import com.iread.core.model.LocateState
import com.iread.core.model.ReadingPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class AnnotationExporterTest {

    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")

    private fun ts(day: Int, hour: Int, minute: Int = 0): Long =
        LocalDateTime.of(2026, 11, day, hour, minute).atZone(zone).toInstant().toEpochMilli()

    private fun bookmark(id: String, chapter: Int, offset: Int, title: String = "") = Bookmark(
        id = id,
        bookId = "b1",
        position = ReadingPosition(chapter, offset),
        chapterTitle = title,
        createdAt = ts(2, 9),
    )

    private fun note(
        id: String,
        chapter: Int,
        offset: Int,
        quote: String = "摘录原文",
        content: String = "我的想法",
        locateState: LocateState = LocateState.RESOLVED,
    ) = Note(
        id = id,
        bookId = "b1",
        position = ReadingPosition(chapter, offset),
        quote = quote,
        content = content,
        locateState = locateState,
        createdAt = ts(2, 10),
    )

    private fun request(
        bookmarks: List<Bookmark> = emptyList(),
        notes: List<Note> = emptyList(),
        titles: Map<Int, String> = mapOf(0 to "第一章 开端", 1 to "第二章 转折"),
    ) = AnnotationExporter.Request(
        bookTitle = "测试之书",
        author = "某作者",
        chapterTitles = titles,
        bookmarks = bookmarks,
        notes = notes,
        exportedAt = ts(2, 12, 30),
        zone = zone,
    )

    @Test
    fun `空数据也产出合法文件而不是空字符串`() {
        val text = AnnotationExporter.render(request(), AnnotationFormat.MARKDOWN)

        assertTrue("必须带书名", text.contains("测试之书"))
        assertTrue("必须说明为什么是空的", text.contains("还没有书签和笔记"))
    }

    @Test
    fun `按章号与章内位置升序而不是按创建时间`() {
        val text = AnnotationExporter.render(
            request(
                notes = listOf(
                    note("n-late-chapter", chapter = 1, offset = 0, content = "第二章的笔记"),
                    note("n-early-deep", chapter = 0, offset = 900, content = "第一章靠后的笔记"),
                    note("n-early-top", chapter = 0, offset = 10, content = "第一章靠前的笔记"),
                ),
            ),
            AnnotationFormat.MARKDOWN,
        )

        val top = text.indexOf("第一章靠前的笔记")
        val deep = text.indexOf("第一章靠后的笔记")
        val late = text.indexOf("第二章的笔记")

        assertTrue("章内应按位置升序", top in 0 until deep)
        assertTrue("章号小的在前", deep in 0 until late)
    }

    @Test
    fun `章节标题缺失时退回第 N 章`() {
        val text = AnnotationExporter.render(
            request(notes = listOf(note("n1", chapter = 7, offset = 0)), titles = emptyMap()),
            AnnotationFormat.MARKDOWN,
        )

        assertTrue(text.contains("第 8 章"))
    }

    @Test
    fun `同一章只出现一次标题`() {
        val text = AnnotationExporter.render(
            request(notes = listOf(note("n1", 0, 10), note("n2", 0, 50))),
            AnnotationFormat.MARKDOWN,
        )

        val occurrences = Regex("第一章 开端").findAll(text).count()
        assertEquals(1, occurrences)
    }

    @Test
    fun `多行摘录每行都带引用符号`() {
        val text = AnnotationExporter.render(
            request(notes = listOf(note("n1", 0, 0, quote = "第一行\n第二行"))),
            AnnotationFormat.MARKDOWN,
        )

        assertTrue(text.contains("> 第一行"))
        assertTrue(text.contains("> 第二行"))
    }

    @Test
    fun `未定位笔记有明确提示`() {
        val text = AnnotationExporter.render(
            request(notes = listOf(note("n1", 0, 0, locateState = LocateState.UNRESOLVED))),
            AnnotationFormat.MARKDOWN,
        )

        assertTrue(text.contains("未能定位到原文"))
    }

    @Test
    fun `空内容笔记不产生空标题`() {
        val text = AnnotationExporter.render(
            request(notes = listOf(note("n1", 0, 0, content = ""))),
            AnnotationFormat.MARKDOWN,
        )

        assertTrue(text.contains("（未填写内容）"))
    }

    @Test
    fun `书签与笔记都进同一个文件`() {
        val text = AnnotationExporter.render(
            request(bookmarks = listOf(bookmark("m1", 0, 0)), notes = listOf(note("n1", 0, 20))),
            AnnotationFormat.MARKDOWN,
        )

        assertTrue(text.contains("书签"))
        assertTrue(text.contains("摘录"))
        assertTrue(text.contains("摘录原文"))
    }

    @Test
    fun `纯文本不带 Markdown 记号`() {
        val text = AnnotationExporter.render(
            request(notes = listOf(note("n1", 0, 0))),
            AnnotationFormat.PLAIN_TEXT,
        )

        assertFalse("纯文本不该有标题井号", text.contains("# "))
        assertFalse("纯文本不该有引用符号", text.contains("> "))
        assertTrue(text.contains("摘录原文"))
    }

    @Test
    fun `文件名去掉路径分隔符并保留可读书名`() {
        val req = request().copy(bookTitle = "a/b:c*? 书名")

        val name = AnnotationExporter.fileName(req, AnnotationFormat.MARKDOWN)

        assertTrue(name.endsWith(".md"))
        assertFalse("不能含路径分隔符", name.contains("/"))
        assertFalse(name.contains(":"))
        assertFalse(name.contains("*"))
        assertTrue("时间戳要能看出来", name.contains("20261102-1230"))
    }

    @Test
    fun `书名全是非法字符时有兜底名`() {
        val name = AnnotationExporter.fileName(request().copy(bookTitle = "///"), AnnotationFormat.PLAIN_TEXT)

        assertTrue(name.startsWith("_"))
        assertTrue(name.endsWith(".txt"))
    }

    @Test
    fun `摘录里的 Markdown 特殊字符不会破坏结构`() {
        val text = AnnotationExporter.render(
            request(notes = listOf(note("n1", 0, 0, quote = "# 这不是标题", content = ""))),
            AnnotationFormat.MARKDOWN,
        )

        assertTrue(text.contains("> # 这不是标题"))
    }
}
