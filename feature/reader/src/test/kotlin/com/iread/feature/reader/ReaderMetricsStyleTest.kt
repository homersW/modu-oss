package com.iread.feature.reader

import com.iread.core.model.ReaderFontWeight
import com.iread.core.model.ReaderLayoutMode
import com.iread.core.model.ReaderStyle
import com.iread.core.model.ReaderTextAlign
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderMetricsStyleTest {

    private val base = ReaderStyle(fontSizeSp = 20f, lineHeightMultiplier = 2f)

    private fun metrics(style: ReaderStyle) = readerMetrics(
        style = style,
        widthPx = 1000f,
        heightPx = 2000f,
        density = 1f,
        fontScale = 1f,
    )

    @Test
    fun `段距已停用_配置里的值不再影响排版`() {
        val withSpacing = metrics(base.copy(paragraphSpacingEm = 0.5f))
        val plain = metrics(base.copy(paragraphSpacingEm = 0f))

        assertEquals(0f, withSpacing.paragraphSpacingPx, 0.001f)
        assertEquals(plain.effectiveLineHeightPx, withSpacing.effectiveLineHeightPx, 0.001f)
        assertEquals(0f, withSpacing.toPageLayout().paragraphSpacingPx, 0.001f)
        assertEquals(plain.toPageLayout().effectiveLineHeight, withSpacing.toPageLayout().effectiveLineHeight, 0.001f)
    }

    @Test
    fun `段距为 0 时行为与旧版本完全一致`() {
        val plain = metrics(base)
        assertEquals(plain.lineHeightPx, plain.effectiveLineHeightPx, 0.001f)
        assertEquals(0f, plain.paragraphSpacingPx, 0f)
        assertTrue(plain.absorbLeadingBlanks)
        assertTrue(plain.styleChapterTitle)
    }

    @Test
    fun `标准模式给出引擎缩进`() {
        val m = metrics(base.copy(firstLineIndentEm = 2f))
        assertEquals(40f, m.indentPx, 0.001f)
        assertTrue(m.toPageLayout().absorbLeadingBlanks)
    }

    @Test
    fun `保留原书模式不加缩进不吃空白不当标题`() {
        val m = metrics(base.copy(firstLineIndentEm = 2f, layoutMode = ReaderLayoutMode.ORIGINAL))

        assertEquals("引擎缩进必须为 0", 0f, m.indentPx, 0f)
        assertFalse("不吸收原文段首空白", m.absorbLeadingBlanks)
        assertFalse("章首行不按标题排版", m.styleChapterTitle)
        assertFalse(m.toPageLayout().absorbLeadingBlanks)
        assertFalse(m.toPageLayout().styleChapterTitle)
    }

    @Test
    fun `对齐方式不影响分页几何`() {
        assertEquals(metrics(base.copy(textAlign = ReaderTextAlign.LEFT)).toPageLayout(),
            metrics(base.copy(textAlign = ReaderTextAlign.JUSTIFY)).toPageLayout())
    }

    @Test
    fun `字重与字距不体现在分页几何里`() {
        val normal = metrics(base)
        val bold = metrics(base.copy(fontWeight = ReaderFontWeight.BOLD))

        assertEquals(
            "几何相同 —— 正因如此，改字重时必须由调用方强制重排",
            normal.toPageLayout(),
            bold.toPageLayout(),
        )
        assertEquals(
            normal.toPageLayout(),
            metrics(base.copy(letterSpacingEm = 0.2f)).toPageLayout(),
        )
    }

    @Test
    fun `极端字号下仍有可用高度与行数`() {
        val huge = metrics(base.copy(fontSizeSp = 36f, lineHeightMultiplier = 3f))
        assertTrue(huge.linesPerPage >= 1)
        assertTrue(huge.contentHeightPx > 0f)
    }

    @Test
    fun `四向边距各自生效不取平均`() {
        val m = metrics(
            base.copy(
                paddingLeftDp = 40f,
                paddingRightDp = 10f,
                paddingTopDp = 60f,
                paddingBottomDp = 20f,
            ),
        )

        assertEquals(40f, m.padLeft, 0.001f)
        assertEquals(10f, m.padRight, 0.001f)
        assertEquals(60f, m.padTop, 0.001f)
        assertEquals(20f, m.padBottom, 0.001f)

        assertEquals(950f, m.contentWidthPx, 0.001f)
    }
}
