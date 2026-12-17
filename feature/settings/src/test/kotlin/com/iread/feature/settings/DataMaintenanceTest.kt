package com.iread.feature.settings

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DataMaintenanceTest {

    @Test
    fun `真的删掉了就说条数`() {
        assertEquals("已删除 37 条书签与笔记", dangerResultMessage(DangerAction.ANNOTATIONS, 37))
        assertEquals("已清空 12 条阅读记录", dangerResultMessage(DangerAction.SESSIONS, 12))
    }

    @Test
    fun `一条都没删时要说没有，不能说已清理`() {

        assertEquals("没有可删除的标注", dangerResultMessage(DangerAction.ANNOTATIONS, 0))
        assertEquals("没有可清空的统计", dangerResultMessage(DangerAction.SESSIONS, 0))
    }

    @Test
    fun `两个动作的说明都写清了不影响什么`() {

        assertTrue(DangerAction.ANNOTATIONS.subtitle.contains("不影响"))
        assertTrue(DangerAction.ANNOTATIONS.subtitle.contains("阅读进度"))

        assertTrue(DangerAction.SESSIONS.subtitle.contains("不影响"))
        assertTrue(DangerAction.SESSIONS.subtitle.contains("进度"))
        assertTrue(DangerAction.SESSIONS.subtitle.contains("已读完"))
    }

    @Test
    fun `按动作取数量与执行时覆盖所有分支`() {

        val port = object : DataMaintenancePort {
            override suspend fun annotationCount(): Int = 3
            override suspend fun clearAnnotations(): Int = 3
            override suspend fun sessionCount(): Int = 5
            override suspend fun clearSessions(): Int = 5
        }
        runBlocking {
            assertEquals(3, port.countOf(DangerAction.ANNOTATIONS))
            assertEquals(5, port.countOf(DangerAction.SESSIONS))
            assertEquals(3, port.clear(DangerAction.ANNOTATIONS))
            assertEquals(5, port.clear(DangerAction.SESSIONS))
        }
    }
}
