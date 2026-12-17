package com.iread.parser.txt

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

class TxtParserBenchmarkTest {

    private val parser = StreamingTxtParser()

    @Test
    fun realCorpusMatchesBaseline() = runBlocking {
        val dir = corpusDir()
        assumeTrue("未找到真实语料目录 ../../../txt，跳过", dir != null)

        data class Case(val name: String, val encoding: TxtEncoding, val chapters: Int)

        val cases = listOf(
            Case("《黎明之剑》「精校全本」白金作者@远瞳[].txt", TxtEncoding.GB18030, 1594),

            Case("《问道红尘(仙子请自重)》全本+未删减+校对+番外同人16篇.txt", TxtEncoding.UTF8, 1179),

            Case("《好莱坞之王（完美修改版 lf）》 作者：威武威武  .txt", TxtEncoding.GB18030, 988),
            Case("《我在末世有套房》修改版 部分未删补缺作者：晨星LL.txt", TxtEncoding.GB18030, 1610),

            Case("狂神.txt", TxtEncoding.GB18030, 158),

            Case("家丁后续（亦琳文笔）  .txt", TxtEncoding.UTF16_LE, 553),
        )

        for (case in cases) {
            val file = File(dir, case.name)
            assumeTrue("缺少语料 ${case.name}", file.exists())
            val input = FileTxtInput(file)

            val detection = parser.detect(input)
            assertEquals(
                "[${case.name}] 编码判定错误",
                case.encoding,
                detection.encoding,
            )

            val doc = parser.parse(input, detection.encoding)
            assertEquals(
                "[${case.name}] 章节数不符（识别 ${doc.chapters.size}，" +
                    "totalChars=${doc.totalChars}，" +
                    "首=${doc.chapters.firstOrNull()?.title}，" +
                    "末=${doc.chapters.lastOrNull()?.title}）",
                case.chapters,
                doc.chapters.size,
            )
            assertTrue("[${case.name}] 章节位置应为递增且不重叠", positionsAreSane(doc))
            assertEquals("[${case.name}] 不应触发兜底", false, doc.usedFallback)
        }
    }

    @Test
    fun syntheticSamplesMatchBaseline() = runBlocking {
        val dir = generatedDir()
        assumeTrue("未生成合成样本，先运行 generate_txt_samples.py", dir != null)

        data class Case(val name: String, val encoding: TxtEncoding, val chapters: Int, val fallback: Boolean)

        val cases = listOf(
            Case("synthetic-50mb.txt", TxtEncoding.UTF8, 7772, false),
            Case("utf16-no-bom.txt", TxtEncoding.UTF16_LE, 20, false),
            Case("mixed-newline.txt", TxtEncoding.UTF8, 40, false),
            Case("bad-bytes.txt", TxtEncoding.UTF8, 10, false),
            Case("single-huge-chapter.txt", TxtEncoding.UTF8, 0, true),
            Case("no-chapter.txt", TxtEncoding.UTF8, 0, true),
        )

        for (case in cases) {
            val file = File(dir, case.name)
            assumeTrue("缺少合成样本 ${case.name}", file.exists())
            val input = FileTxtInput(file)

            val detection = parser.detect(input)
            assertEquals("[${case.name}] 编码判定错误", case.encoding, detection.encoding)

            val doc = parser.parse(input, detection.encoding)
            assertEquals("[${case.name}] 兜底标记不符", case.fallback, doc.usedFallback)

            if (case.fallback) {
                assertTrue("[${case.name}] 兜底应产出分段", doc.chapters.isNotEmpty())
                assertTrue(
                    "[${case.name}] 兜底标题不得伪造成「第N章」",
                    doc.chapters.all { it.isFallback && !it.title.contains("章") },
                )
            } else {
                assertEquals(
                    "[${case.name}] 章节数不符（识别出 ${doc.chapters.size}）",
                    case.chapters,
                    doc.chapters.size,
                )
            }
        }
    }

    @Test
    fun totalCharsFollowsNormalizationContract() = runBlocking {
        val dir = generatedDir()
        assumeTrue("未生成合成样本", dir != null)

        for (name in listOf("mixed-newline.txt", "no-chapter.txt", "bad-bytes.txt")) {
            val file = File(dir, name)
            assumeTrue("缺少样本 $name", file.exists())

            val expected = independentNormalizedLength(file)
            val doc = parser.parse(FileTxtInput(file), TxtEncoding.UTF8)
            assertEquals("[$name] 规整化后总字符数不符", expected, doc.totalChars)
        }
    }

    @Test
    fun largeFileParsesWithinBudget() = runBlocking {
        val dir = generatedDir()
        assumeTrue("未生成合成样本", dir != null)
        val file = File(dir, "synthetic-50mb.txt")
        assumeTrue("缺少 50MB 样本", file.exists())

        val start = System.currentTimeMillis()
        val doc = parser.parse(FileTxtInput(file), TxtEncoding.UTF8)
        val elapsed = System.currentTimeMillis() - start

        println("[benchmark] 50MB 解析耗时 ${elapsed}ms，章节 ${doc.chapters.size}，总字符 ${doc.totalChars}")
        assertTrue("50MB 解析超过 15s（实测 ${elapsed}ms）", elapsed < 15_000)
        assertEquals(7772, doc.chapters.size)
    }

    private fun positionsAreSane(doc: TxtDocument): Boolean {
        var last = -1L
        for (chapter in doc.chapters) {
            if (chapter.startChar < last) return false
            if (chapter.endChar < chapter.startChar) return false
            last = chapter.endChar
        }
        return doc.chapters.lastOrNull()?.endChar == doc.totalChars
    }

    private fun independentNormalizedLength(file: File): Long {
        val text = file.readBytes().toString(Charsets.UTF_8)
        var count = 0L
        var i = 0
        while (i < text.length) {
            val ch = text[i]
            when {
                ch == '\r' -> {
                    count++
                    if (i + 1 < text.length && text[i + 1] == '\n') i++
                }
                ch == '\uFEFF' -> Unit
                else -> count++
            }
            i++
        }
        return count
    }

    private fun corpusDir(): File? = listOf(
        File("../../../txt"),
        File("../../txt"),
        File("../txt"),
    ).firstOrNull { it.isDirectory && it.listFiles()?.any { f -> f.extension == "txt" } == true }

    private fun generatedDir(): File? = listOf(
        File("../../testing/txt_samples/generated"),
        File("../testing/txt_samples/generated"),
        File("testing/txt_samples/generated"),
    ).firstOrNull { it.isDirectory }
}
