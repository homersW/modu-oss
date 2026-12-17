package com.iread.app.import

import com.iread.core.data.usecase.ImportProgress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportProgressMapperTest {

    private fun map(progress: ImportProgress) = ImportProgressMapper.map(progress)

    @Test
    fun `检查阶段在起点`() {
        val (stage, fraction) = map(ImportProgress.Inspecting)
        assertEquals(ImportStage.INSPECTING, stage)
        assertEquals(0f, fraction, 0f)
    }

    @Test
    fun `各阶段的起点首尾相接，不出现空档`() {
        val hashStart = map(ImportProgress.Hashing(0f))
        val parseStart = map(ImportProgress.Parsing(0f))
        val writing = map(ImportProgress.Writing)

        assertEquals(ImportStage.HASHING, hashStart.first)
        assertEquals(0.02f, hashStart.second, 0.0001f)
        assertEquals(ImportStage.PARSING, parseStart.first)
        assertEquals(0.32f, parseStart.second, 0.0001f)
        assertEquals(ImportStage.WRITING, writing.first)
        assertEquals(0.95f, writing.second, 0.0001f)
    }

    @Test
    fun `阶段内进度线性推进且不越界`() {
        val hashEnd = map(ImportProgress.Hashing(1f))
        assertEquals(0.32f, hashEnd.second, 0.0001f)
        val parseEnd = map(ImportProgress.Parsing(1f))
        assertEquals(0.95f, parseEnd.second, 0.0001f)

        assertEquals(0.95f, map(ImportProgress.Parsing(2f)).second, 0.0001f)

        assertEquals(0.02f, map(ImportProgress.Hashing(-1f)).second, 0.0001f)
    }

    @Test
    fun `全程单调不减`() {
        val samples = buildList {
            add(ImportProgress.Inspecting)
            (0..10).forEach { add(ImportProgress.Hashing(it / 10f)) }
            (0..10).forEach { add(ImportProgress.Parsing(it / 10f)) }
            add(ImportProgress.Writing)
        }.map { map(it).second }

        samples.zipWithNext().forEach { (a, b) ->
            assertTrue("进度倒退会看起来像卡后又跳：$a → $b", b >= a - 0.0001f)
        }
        assertEquals(0f, samples.first(), 0f)
        assertEquals(0.95f, samples.last(), 0.0001f)
    }

    @Test
    fun `每个阶段都有文案`() {
        ImportStage.entries.forEach { stage ->
            assertTrue("${stage.name} 缺少文案", stage.label.isNotBlank())
        }
    }
}
