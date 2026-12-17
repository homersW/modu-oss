package com.iread.parser.txt

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import java.io.File
import java.io.FileInputStream

class TxtTextReaderTest {

    private val reader = StreamingTxtTextReader()
    private val parser = StreamingTxtParser()

    @Test
    fun `孤立 CR 后接普通字符再换行_不能吞掉换行`() = runBlocking {

        val file = file("cr-then-char.txt", "A\rB\nC")

        val text = readAll(file)
        assertEquals("A\nB\nC", text)

        val document = parser.parse(FileTxtInput(file), TxtEncoding.UTF8)
        assertEquals(5L, document.totalChars)
    }

    @Test
    fun `CRLF 与孤立 CR 都折算成一个换行`() = runBlocking {
        val file = file("mixed-newline.txt", "A\r\nB\rC\nD")
        assertEquals("A\nB\nC\nD", readAll(file))
    }

    @Test
    fun `BOM 不占偏移`() = runBlocking {
        val file = file("bom.txt", "第一行\n第二行\n", withBom = true)

        assertEquals("第一行", reader.read(source(file), TxtEncoding.UTF8_BOM, 0, 3))
        assertEquals("第二行", reader.read(source(file), TxtEncoding.UTF8_BOM, 4, 7))
    }

    @Test
    fun `按章节区间读取_拼接后与全文完全一致`() = runBlocking {
        val body = buildString {
            repeat(30) { i ->
                append("第${i + 1}章 标题\n")
                repeat(5) { append("这是第${i + 1}章的正文第${it + 1}行。\n") }
            }
        }
        val file = file("chapters.txt", body)
        val document = parser.parse(FileTxtInput(file), TxtEncoding.UTF8)
        assertEquals(30, document.chapters.size)

        val joined = buildString {
            document.chapters.forEach { chapter ->
                append(reader.read(source(file), TxtEncoding.UTF8, chapter.startChar, chapter.endChar))
            }
        }
        val whole = reader.read(source(file), TxtEncoding.UTF8, 0, document.totalChars)

        assertEquals(whole.length.toLong(), document.totalChars)
        assertEquals(whole, joined)
    }

    @Test
    fun `区间越界时截断而不是抛异常`() = runBlocking {
        val file = file("short.txt", "第一行\n")
        val document = parser.parse(FileTxtInput(file), TxtEncoding.UTF8)

        val text = reader.read(source(file), TxtEncoding.UTF8, 0, document.totalChars + 1_000)
        assertEquals("第一行\n", text)
        assertEquals("", reader.read(source(file), TxtEncoding.UTF8, 99, 120))
        assertEquals("", reader.read(source(file), TxtEncoding.UTF8, 5, 2))
    }

    @Test
    fun `真实语料_首章正文以标题开头且与第二章不重叠`() = runBlocking {
        val file = corpus()
        val input = FileTxtInput(file)
        val document = parser.parse(input, parser.detect(input).encoding)

        val first = document.chapters[0]
        val second = document.chapters[1]
        val text = reader.read(source(file), document.encoding, first.startChar, first.endChar)

        assertTrue(text.isNotEmpty())
        assertEquals(first.endChar, second.startChar)

        assertTrue(
            "首章应以「${first.title}」开头，实际：${text.take(20)}",
            text.trimStart().startsWith(first.title.take(4)),
        )
    }

    @Test
    fun `落库编码名字可以还原_非法值退回重新检测`() {
        assertEquals(TxtEncoding.UTF16_LE, TxtEncoding.fromName("UTF16_LE"))
        assertEquals(TxtEncoding.GB18030, TxtEncoding.fromName("GB18030"))

        assertEquals(null, TxtEncoding.fromName("SHIFT_JIS"))
        assertEquals(null, TxtEncoding.fromName(null))
    }

    private fun source(file: File) = SuspendInputStreamSource { FileInputStream(file) }

    private suspend fun readAll(file: File): String {
        val document = parser.parse(FileTxtInput(file), TxtEncoding.UTF8)
        return reader.read(source(file), TxtEncoding.UTF8, 0, document.totalChars)
    }

    private fun file(name: String, content: String, withBom: Boolean = false): File {
        val target = File(dir(), name)
        target.parentFile?.mkdirs()
        val bytes = content.toByteArray(Charsets.UTF_8)
        target.writeBytes(
            if (!withBom) bytes else byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + bytes,
        )
        return target
    }

    private fun dir(): File = File(System.getProperty("user.dir") ?: ".", "build/tmp-test/txt-reader")

    private fun corpus(): File {

        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        repeat(5) {
            val candidate = dir?.let { File(it, "txt") }
            if (candidate != null && candidate.isDirectory) {
                val file = candidate.listFiles()?.firstOrNull {
                    it.isFile && it.name.contains("家丁")
                }
                if (file != null) return file
            }
            dir = dir?.parentFile
        }
        Assume.assumeTrue("缺少真实语料 txt/家丁后续", false)
        error("不可达")
    }
}
