package com.iread.feature.reader

import com.iread.engine.reader.ReaderLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReaderImageHitTest {

    private val metrics = ReaderMetrics(
        padLeft = 5f, padRight = 5f,
        padTop = 10f, padBottom = 10f,
        fontSizePx = 10f,
        lineHeightPx = 10f,
        indentPx = 0f,
        contentWidthPx = 100f,
        contentHeightPx = 100f,
    )

    private val tallImage = ReaderImageRef(key = "0001.png", width = 100, height = 200)

    private fun frameWith(image: ReaderImageRef?): ReaderFrame {
        val images = if (image == null) emptyMap() else mapOf(0 to image)

        val lines = buildList {
            add(ReaderLine(0, 1, 0f, isImage = image != null))
            repeat(9) { add(ReaderLine(1, 1, 0f)) }
        }
        return ReaderFrame(
            chapterIndex = 0,
            chapterTitle = "第一章",
            pageIndex = 0,
            pageCount = 1,
            chapterStart = 0,
            startChar = 0,
            endChar = 1,
            text = "\uFFFC",
            lines = lines,
            images = images,
        )
    }

    @Test
    fun `点在图片画出来的矩形内命中`() {
        val frame = frameWith(tallImage)

        assertEquals("0001.png", frame.imageKeyAt(metrics, x = 55f, y = 15f))
        assertEquals("0001.png", frame.imageKeyAt(metrics, x = 31f, y = 15f))
        assertEquals("0001.png", frame.imageKeyAt(metrics, x = 79f, y = 15f))
    }

    @Test
    fun `点在高图左右两侧的留白上不命中`() {
        val frame = frameWith(tallImage)

        assertNull(frame.imageKeyAt(metrics, x = 20f, y = 15f))
        assertNull(frame.imageKeyAt(metrics, x = 90f, y = 15f))
    }

    @Test
    fun `点图片下方补出来的空行不命中`() {
        val frame = frameWith(tallImage)

        assertNull(frame.imageKeyAt(metrics, x = 55f, y = 25f))
    }

    @Test
    fun `点页面底部正文之外的空白不命中`() {
        val frame = frameWith(tallImage)

        assertNull(frame.imageKeyAt(metrics, x = 55f, y = 111f))

        assertNull(frame.imageKeyAt(metrics, x = 55f, y = 2f))
    }

    @Test
    fun `普通文字页一处都不命中`() {
        val frame = frameWith(image = null)
        for (y in listOf(15f, 25f, 55f, 105f)) {
            assertNull(frame.imageKeyAt(metrics, x = 55f, y = y))
        }
    }

    @Test
    fun `宽图只占一行且满宽命中`() {
        val wide = ReaderImageRef(key = "0002.png", width = 200, height = 100)
        val frame = frameWith(wide)

        assertEquals("0002.png", frame.imageKeyAt(metrics, x = 55f, y = 15f))
        assertEquals("0002.png", frame.imageKeyAt(metrics, x = 8f, y = 15f))
        assertNull("第 2 行已经不是图片了", frame.imageKeyAt(metrics, x = 55f, y = 25f))
    }
}
