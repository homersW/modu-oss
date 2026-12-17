package com.iread.parser.epub

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import java.io.File
import java.io.InputStream

class EpubBenchmarkSamplesTest {

    private fun sample(name: String): File {
        val dir = locateSamples()
        Assume.assumeTrue("缺少 EPUB 样本目录，跳过", dir != null)
        val file = File(dir, name)
        Assume.assumeTrue("缺少样本 $name，跳过", file.isFile)
        return file
    }

    private suspend fun extract(name: String): EpubExtraction {
        val file = sample(name)
        return EpubTextExtractor(open = { file.inputStream() as InputStream }).extract()
    }

    @Test
    fun `01 EPUB2 NCX 目录`() = runTest {
        val result = extract("01-epub2-ncx.epub")
        assertEquals(listOf("第一章 起点", "第二章 转折"), result.chapters.map { it.title })
        assertTrue(result.text.contains("这是第一章的正文，用于验证 NCX 目录解析。"))
        assertEquals("EPUB2 标准样本", result.title)
    }

    @Test
    fun `02 EPUB3 nav 目录（无 NCX）`() = runTest {
        val result = extract("02-epub3-nav.epub")

        assertEquals(listOf("第1章", "第2章", "第3章"), result.chapters.map { it.title })
        assertTrue(result.text.contains("第 3 段正文"))
    }

    @Test
    fun `12 深层相对路径`() = runTest {
        val result = extract("12-deep-path.epub")
        assertEquals(listOf("深层路径章"), result.chapters.map { it.title })
        assertTrue(result.text.contains("深层目录中的章节"))
    }

    @Test
    fun `13 目录锚点不额外切章`() = runTest {
        val result = extract("13-toc-fragment.epub")
        assertEquals(listOf("锚点章"), result.chapters.map { it.title })
        assertTrue(result.text.contains("第二节起始段落。"))
    }

    @Test
    fun `06 脚本注入被剥掉且不残留源码`() = runTest {
        val result = extract("06-script-inject.epub")

        assertTrue("正文应保留", result.text.contains("带内联事件属性的段落。"))
        assertFalse("脚本源码不得进入正文", result.text.contains("alert"))
        assertFalse("脚本改写的内容不得出现", result.text.contains("被脚本改写"))
        assertFalse("`javascript:` 伪协议不应出现在正文", result.text.contains("javascript:"))
    }

    @Test
    fun `07 远程资源不进正文也不访问网络`() = runTest {
        val result = extract("07-remote-resource.epub")

        assertTrue(result.text.contains("远程资源章"))
        assertFalse("远程 URL 不得进入正文", result.text.contains("example.com"))
        assertFalse("远程 CSS 不得进入正文", result.text.contains("remote.css"))
    }

    @Test
    fun `08 DRM 明确拒绝`() = runTest {
        val error = runCatching { extract("08-drm.epub") }.exceptionOrNull()
        assertTrue("应报 DRM，实际：$error", error is EpubDrmProtectedException)

        assertTrue("提示应说明是加密保护", error!!.message!!.contains("DRM"))
    }

    @Test
    fun `09 截断的 ZIP 明确报错而不是崩溃`() = runTest {
        val file = sample("09-truncated.epub")
        val error = runCatching {
            EpubTextExtractor(open = { file.inputStream() as InputStream }).extract()
        }.exceptionOrNull()

        assertTrue("应报结构错误，实际：$error", error is EpubNotValidException)
        assertTrue("提示应说清是文件不完整", error!!.message!!.contains("不完整"))
    }

    @Test
    fun `03 复杂 CSS 不影响取字`() = runTest {
        val result = extract("03-complex-css.epub")
        assertTrue(result.chapters.isNotEmpty())
        assertTrue(result.text.isNotBlank())
    }

    @Test
    fun `04 脚注正文被抽出`() = runTest {
        val result = extract("04-footnote.epub")
        assertTrue(result.text.contains("正文中的脚注引用"))

        assertTrue(result.text.contains("这是一个脚注的正文内容"))
    }

    @Test
    fun `05 缺图不影响取字`() = runTest {
        val result = extract("05-missing-image.epub")
        assertTrue(result.chapters.isNotEmpty())
        assertTrue(result.text.isNotBlank())
    }

    @Test
    fun `10 固定版式仍能取出文字`() = runTest {
        val result = extract("10-fixed-layout.epub")
        assertTrue(result.chapters.isNotEmpty())
        assertTrue(result.text.isNotBlank())
    }

    @Test
    fun `11 无目录时阅读顺序仍来自 spine`() = runTest {
        val result = extract("11-no-toc.epub")
        assertEquals(listOf("无目录章一", "无目录章二"), result.chapters.map { it.title })

        assertTrue(result.text.indexOf("本书既没有 NCX 也没有 nav") < result.text.indexOf("阅读顺序只能来自 spine"))
    }

    @Test
    fun `所有可读样本的章节区间自洽`() = runTest {
        val readable = listOf(
            "01-epub2-ncx.epub", "02-epub3-nav.epub", "03-complex-css.epub", "04-footnote.epub",
            "05-missing-image.epub", "06-script-inject.epub", "07-remote-resource.epub",
            "10-fixed-layout.epub", "11-no-toc.epub", "12-deep-path.epub", "13-toc-fragment.epub",
        )
        for (name in readable) {
            val result = extract(name)
            val chapters = result.chapters
            assertEquals("$name：首章应从 0 开始", 0, chapters.first().startChar)
            assertEquals("$name：末章应到全文末尾", result.text.length, chapters.last().endChar)
            chapters.forEachIndexed { i, chapter ->
                assertEquals("$name：第 $i 章索引不连续", i, chapter.index)
                assertTrue("$name：第 $i 章区间为空", chapter.endChar > chapter.startChar)
                assertEquals("$name：第 $i 章标题应出现在区间开头", chapter.title, result.text.substring(chapter.startChar).lineSequence().first())
                if (i < chapters.lastIndex) {
                    assertEquals("$name：第 $i 章与下一章之间有空洞", chapter.endChar, chapters[i + 1].startChar)
                }
            }
        }
    }

    private fun locateSamples(): File? {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        repeat(6) {
            val candidate = File(dir, "testing/epub_samples/samples")
            if (candidate.isDirectory) return candidate
            dir = dir?.parentFile ?: return null
        }
        return null
    }
}
