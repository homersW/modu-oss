package com.iread.app.reading

import com.iread.core.model.SourceState
import com.iread.core.storage.AccessState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SourceStateMappingTest {

    @Test
    fun `可读就是正常`() {
        assertEquals(SourceState.OK, sourceStateOf(AccessState.GRANTED))
    }

    @Test
    fun `文件不存在与授权失效不能混为一谈`() {
        assertEquals(SourceState.MISSING, sourceStateOf(AccessState.MISSING))
        assertEquals(SourceState.PERMISSION_LOST, sourceStateOf(AccessState.PERMISSION_LOST))
        assertNotEquals(sourceStateOf(AccessState.MISSING), sourceStateOf(AccessState.PERMISSION_LOST))
    }

    @Test
    fun `只有 GRANTED 会被判成正常 — 将来加了新状态也不会漏`() {
        val normal = AccessState.entries.filter { sourceStateOf(it) == SourceState.OK }
        assertEquals(listOf(AccessState.GRANTED), normal)
    }
}
