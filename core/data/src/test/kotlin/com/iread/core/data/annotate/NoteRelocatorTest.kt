package com.iread.core.data.annotate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteRelocatorTest {

    @Test
    fun `偏移处就是原句时不动`() {
        val text = "第一段。第二段有重点。第三段。"
        val offset = text.indexOf("重点")
        assertEquals(
            NoteRelocator.Placement.Unchanged(offset),
            NoteRelocator.locate(text, offset, "重点"),
        )
    }

    @Test
    fun `摘录等于全文时也算原位`() {
        val text = "只有这一句"
        assertEquals(NoteRelocator.Placement.Unchanged(0), NoteRelocator.locate(text, 0, text))
    }

    @Test
    fun `偏移越界时退回搜索`() {
        val text = "甲。乙。重要的地方。丙。"
        val offset = text.indexOf("重要")
        assertEquals(NoteRelocator.Placement.Moved(offset), NoteRelocator.locate(text, -5, "重要"))
        assertEquals(NoteRelocator.Placement.Moved(offset), NoteRelocator.locate(text, 9999, "重要"))
    }

    @Test
    fun `偏移错了但摘录只出现一次就移过去`() {
        val text = "第一章的正文，这里有一句很特别的话，后面还有很多字。"
        val real = text.indexOf("很特别的话")
        val stale = text.length - 1
        assertEquals(NoteRelocator.Placement.Moved(real), NoteRelocator.locate(text, stale, "很特别的话"))
    }

    @Test
    fun `同一句出现两次时靠上下文选对`() {

        val text = "甲说：他笑了。然后走了。乙说：他笑了。接着也走了。"
        val second = text.lastIndexOf("他笑了")
        val note = NoteRelocator.contextAround(text, second, second + 3)

        assertEquals(
            NoteRelocator.Placement.Moved(second),
            NoteRelocator.locate(text, 0, "他笑了", note.before, note.after),
        )
    }

    @Test
    fun `重复出现且没有上下文时不猜`() {
        val text = "甲说：他笑了。然后走了。乙说：他笑了。接着也走了。"
        assertEquals(NoteRelocator.Placement.NotFound, NoteRelocator.locate(text, 0, "他笑了"))
    }

    @Test
    fun `只有一侧上下文对上但足够长时可以选对`() {
        val text = "开头。目标句子。后面是完全不同的内容。中间。目标句子。又是别的东西。"
        val second = text.lastIndexOf("目标句子")
        val after = NoteRelocator.contextAround(text, second, second + 4).after
        assertEquals(
            NoteRelocator.Placement.Moved(second),
            NoteRelocator.locate(text, 0, "目标句子", before = "", after = after),
        )
    }

    @Test
    fun `两侧都只有一两个字对得上时不认`() {
        val text = "甲乙。句子。丙丁。戊己。句子。庚辛。"

        assertEquals(
            NoteRelocator.Placement.NotFound,
            NoteRelocator.locate(text, 0, "句子", before = "丁", after = "庚"),
        )
    }

    @Test
    fun `两个候选上下文打成平手时不猜`() {

        val text = "一样的上文。重点。一样的下文。分隔。一样的上文。重点。一样的下文。"
        val note = NoteRelocator.contextAround(text, 0, 2)
        assertEquals(
            NoteRelocator.Placement.NotFound,
            NoteRelocator.locate(text, 9999, "重点", note.before, note.after),
        )
    }

    @Test
    fun `摘录不在这一章里就是找不到`() {
        val text = "全是不相干的内容。"
        assertEquals(NoteRelocator.Placement.NotFound, NoteRelocator.locate(text, 3, "另一个时空的句子"))
    }

    @Test
    fun `空摘录不参与定位`() {
        assertEquals(NoteRelocator.Placement.NotFound, NoteRelocator.locate("有内容", 0, ""))
    }

    @Test
    fun `空正文不参与定位`() {
        assertEquals(NoteRelocator.Placement.NotFound, NoteRelocator.locate("", 0, "任意"))
    }

    @Test
    fun `摘录比正文还长时直接判找不到`() {
        assertEquals(NoteRelocator.Placement.NotFound, NoteRelocator.locate("短", 0, "很长很长的摘录内容"))
    }

    @Test
    fun `采集上下文前后各二十四字`() {
        val text = "a".repeat(50) + "目标" + "b".repeat(50)
        val start = 50
        val context = NoteRelocator.contextAround(text, start, start + 2)
        assertEquals(NoteRelocator.CONTEXT_CHARS, context.before.length)
        assertEquals(NoteRelocator.CONTEXT_CHARS, context.after.length)
        assertTrue("前文必须紧贴摘录", context.before.endsWith("a"))
        assertTrue("后文必须从摘录之后开始", context.after.startsWith("b"))
    }

    @Test
    fun `开头与结尾的上下文短于上限`() {
        val text = "短文本"
        val head = NoteRelocator.contextAround(text, 0, 1)
        assertEquals("", head.before)
        assertEquals("文本", head.after)

        val tail = NoteRelocator.contextAround(text, 2, 3)
        assertEquals("短文", tail.before)
        assertEquals("", tail.after)
    }

    @Test
    fun `上下文采集对越界输入做夹取`() {
        val text = "0123456789"
        val context = NoteRelocator.contextAround(text, -10, 999)
        assertEquals("", context.before)
        assertEquals("", context.after)

        val reversed = NoteRelocator.contextAround(text, 5, 2)
        assertEquals("01234", reversed.before)
        assertEquals("56789", reversed.after)
    }

    @Test
    fun `空文本的上下文为空`() {
        val context = NoteRelocator.contextAround("", 0, 0)
        assertEquals("", context.before)
        assertEquals("", context.after)
    }
}
