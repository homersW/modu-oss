package com.iread.parser.txt

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileInputStream

class TxtFullTextSearchTest {

    private val searcher = StreamingTxtSearcher()

    @Test
    fun `命中偏移落在对应章节区间内`() = runBlocking {
        val body = buildString {
            repeat(20) { i ->
                append("第${i + 1}章 标题\n")
                repeat(4) { append("这是第${i + 1}章的第${it + 1}行。\n") }
            }
        }
        val file = file("chapters.txt", body)
        val document = StreamingTxtParser().parse(FileTxtInput(file), TxtEncoding.UTF8)

        val result = searcher.search(source(file), TxtEncoding.UTF8, "第7章")

        assertTrue("至少要搜到「第7章」的标题", result.matches.isNotEmpty())
        val hit = result.matches.first()
        val chapter = document.chapters.first { hit.startChar >= it.startChar && hit.startChar < it.endChar }
        assertEquals("第7章 标题", chapter.title)

        assertEquals("第7章", body.substring(hit.startChar.toInt(), hit.endChar.toInt()))
    }

    @Test
    fun `能跨 64KB 读取缓冲区命中`() = runBlocking {

        val head = "开头文字".repeat(4000)
        val body = "$head 目标词 ${"结尾文字".repeat(4000)}"
        val file = file("boundary.txt", body)

        val result = searcher.search(source(file), TxtEncoding.UTF8, "目标词")

        assertEquals(1, result.matches.size)
        assertEquals(body.indexOf("目标词").toLong(), result.matches.single().startChar)
    }

    @Test
    fun `正则元字符按字面匹配`() = runBlocking {

        val file = file("meta.txt", "括号(像这样) 和 a.b 与 axb 都在这一行\n")

        assertEquals(1, searcher.search(source(file), TxtEncoding.UTF8, "(像这样)").matches.size)
        val dot = searcher.search(source(file), TxtEncoding.UTF8, "a.b")
        assertEquals("「a.b」只能匹配字面量，不能把 . 当通配符", 1, dot.matches.size)
        assertEquals("a.b", dot.matches.single().snippet.substring(dot.matches.single().snippetHitStart, dot.matches.single().snippetHitEnd))
        assertEquals(0, searcher.search(source(file), TxtEncoding.UTF8, "a.*b").matches.size)
    }

    @Test
    fun `空查询与纯空白不扫描`() = runBlocking {
        val file = file("empty.txt", "一些内容\n")

        assertEquals(0, searcher.search(source(file), TxtEncoding.UTF8, "").matches.size)

        assertEquals(0, searcher.search(source(file), TxtEncoding.UTF8, " ").matches.size)
    }

    @Test
    fun `重叠命中都要报出来`() = runBlocking {

        val file = file("overlap.txt", "aaaa\n")

        val result = searcher.search(source(file), TxtEncoding.UTF8, "aa")

        assertEquals(3, result.matches.size)
        assertEquals(listOf(0L, 1L, 2L), result.matches.map { it.startChar })
    }

    @Test
    fun `达到上限后提前停止并标记截断`() = runBlocking {
        val file = file("limit.txt", "重复重复".repeat(500) + "\n")

        val result = searcher.search(source(file), TxtEncoding.UTF8, "重复", limit = 10)

        assertEquals(10, result.matches.size)
        assertTrue("还有更多命中时必须标记，界面不能假装搜完了", result.truncated)
    }

    @Test
    fun `没有超出上限时不标记截断`() = runBlocking {
        val file = file("short.txt", "只有一次目标词在这里\n")

        val result = searcher.search(source(file), TxtEncoding.UTF8, "目标词")

        assertFalse(result.truncated)
    }

    @Test
    fun `英文匹配忽略 ASCII 大小写`() = runBlocking {
        val file = file("case.txt", "The Old Man and the sea\n")

        assertEquals(2, searcher.search(source(file), TxtEncoding.UTF8, "the").matches.size)
        assertEquals(2, searcher.search(source(file), TxtEncoding.UTF8, "THE").matches.size)
    }

    @Test
    fun `片段带上下文且不跨段落`() = runBlocking {
        val line1 = "前一段落里有目标词但后面还有字"
        val line2 = "无关的第二段"
        val file = file("snippet.txt", "$line1\n$line2\n")

        val hit = searcher.search(source(file), TxtEncoding.UTF8, "目标词").matches.single()

        assertEquals("片段不能把下一段接进来", line1, hit.snippet)
        assertFalse(hit.snippet.contains('\n'))
        assertEquals("目标词", hit.snippet.substring(hit.snippetHitStart, hit.snippetHitEnd))
    }

    @Test
    fun `CRLF 折算后偏移与规整化文本一致`() = runBlocking {

        val file = file("crlf.txt", "第一行\r\n第二行目标词\r\n")
        val normalized = "第一行\n第二行目标词\n"

        val hit = searcher.search(source(file), TxtEncoding.UTF8, "目标词").matches.single()

        assertEquals(normalized.indexOf("目标词").toLong(), hit.startChar)
    }

    private fun source(file: File) = SuspendInputStreamSource { FileInputStream(file) }

    private fun file(name: String, content: String): File {
        val target = File(dir(), name)
        target.parentFile?.mkdirs()
        target.writeBytes(content.toByteArray(Charsets.UTF_8))
        return target
    }

    private fun dir(): File = File(System.getProperty("user.dir") ?: ".", "build/tmp-test/txt-search")
}
