package com.iread.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AdaptiveLayoutTest {

    @Test
    fun `手机档位与改动前完全一致`() {
        for (width in listOf(320f, 360f, 393f, 411f, 480f, 599f)) {
            assertEquals("${width}dp 应该仍是 3 列", 3, AdaptiveLayout.shelfColumns(width))
            assertEquals("${width}dp 书架不该限宽", 0f, AdaptiveLayout.shelfContentMaxWidthDp(width))
            val px = width * 3f
            assertEquals(
                "${width}dp 正文不该限宽，必须原样返回视口宽度",
                px,
                AdaptiveLayout.readerContentWidthPx(px, 3f),
                0.01f,
            )
        }
    }

    @Test
    fun `8点8寸竖屏_800dp`() {
        assertEquals(AdaptiveLayout.MEDIUM, AdaptiveLayout.sizeClass(800f))
        assertEquals("800dp → 6 列", 6, AdaptiveLayout.shelfColumns(800f))
        assertEquals(800f, AdaptiveLayout.shelfContentMaxWidthDp(800f), 0.01f)

        val px = 800f * 2f
        assertEquals(
            "平板竖屏：页面感 —— 单栏铺满（留白交给用户的左右边距）",
            px,
            AdaptiveLayout.readerContentWidthPx(px, 2f),
            0.01f,
        )
    }

    @Test
    fun `11寸竖屏_900dp`() {
        assertEquals(AdaptiveLayout.EXPANDED, AdaptiveLayout.sizeClass(900f))
        assertEquals("900dp → 7 列", 7, AdaptiveLayout.shelfColumns(900f))
        assertEquals(900f, AdaptiveLayout.shelfContentMaxWidthDp(900f), 0.01f)
    }

    @Test
    fun `12寸横屏_1400dp_列数有上限不再变碎`() {
        assertEquals(AdaptiveLayout.EXPANDED, AdaptiveLayout.sizeClass(1400f))
        assertEquals("封面上限：8 列", 8, AdaptiveLayout.shelfColumns(1400f))
        assertEquals(
            "超宽屏内容区限到 1100dp",
            1100f,
            AdaptiveLayout.shelfContentMaxWidthDp(1400f),
            0.01f,
        )
        assertEquals(
            "平板单栏铺满：不受 34em 夹取",
            1400f * 2f,
            AdaptiveLayout.readerContentWidthPx(1400f * 2f, 2f),
            0.01f,
        )
    }

    @Test
    fun `列数随宽度单调不减`() {
        var last = 0
        var width = 300f
        while (width <= 1600f) {
            val columns = AdaptiveLayout.shelfColumns(width)
            assert(columns >= last) { "${width}dp 的列数比更窄时还小：$columns < $last" }
            last = columns
            width += 20f
        }
    }

    @Test
    fun `视口为 0 或密度非法时不崩`() {
        assertEquals(0f, AdaptiveLayout.readerContentWidthPx(0f, 3f), 0.01f)

        assertEquals(500f, AdaptiveLayout.readerContentWidthPx(500f, 0f), 0.01f)
    }

    @Test
    fun `手机永远单栏`() {
        for (width in listOf(320f, 360f, 411f, 480f, 599f)) {
            val r = AdaptiveLayout.readerColumns(width * 3f, 3f, fontSizeSp = 18f, doublePageEnabled = true)
            assertEquals("${width}dp 不该双页", false, r.spread)
        }
    }

    @Test
    fun `8点8寸横屏1280dp_双页`() {
        val r = AdaptiveLayout.readerColumns(
            viewportWidthPx = 1280f,
            density = 1f,
            fontSizeSp = 18f,
            doublePageEnabled = true,
            viewportHeightPx = 800f,
        )
        assertEquals(true, r.spread)

        assertEquals(640f, r.columnWidthPx, 0.01f)
    }

    @Test
    fun `竖屏800dp_单栏铺满`() {
        val r = AdaptiveLayout.readerColumns(
            viewportWidthPx = 800f,
            density = 1f,
            fontSizeSp = 18f,
            doublePageEnabled = true,
            viewportHeightPx = 1280f,
        )
        assertEquals(false, r.spread)

        assertEquals(800f, r.columnWidthPx, 0.01f)
    }

    @Test
    fun `手机横屏不被当成平板`() {

        val r = AdaptiveLayout.readerColumns(
            viewportWidthPx = 800f,
            density = 1f,
            fontSizeSp = 18f,
            doublePageEnabled = true,
            viewportHeightPx = 360f,
        )
        assertEquals(false, r.spread)
        assertEquals(612f, r.columnWidthPx, 0.01f)
    }

    @Test
    fun `12点9寸竖屏1024dp_铺满`() {
        val r = AdaptiveLayout.readerColumns(
            viewportWidthPx = 1024f,
            density = 1f,
            fontSizeSp = 18f,
            doublePageEnabled = true,
            viewportHeightPx = 1366f,
        )
        assertEquals(false, r.spread)
        assertEquals(1024f, r.columnWidthPx, 0.01f)
    }

    @Test
    fun `关掉开关后横屏也单栏_且铺满`() {
        val r = AdaptiveLayout.readerColumns(
            viewportWidthPx = 1280f,
            density = 1f,
            fontSizeSp = 18f,
            doublePageEnabled = false,
            viewportHeightPx = 800f,
        )
        assertEquals(false, r.spread)

        assertEquals(1280f, r.columnWidthPx, 0.01f)
    }

    @Test
    fun `平板铺满时字号不影响列宽`() {

        val small = AdaptiveLayout.readerColumns(800f, 1f, fontSizeSp = 18f, viewportHeightPx = 1280f)
        val large = AdaptiveLayout.readerColumns(800f, 1f, fontSizeSp = 24f, viewportHeightPx = 1280f)
        assertEquals(800f, small.columnWidthPx, 0.01f)
        assertEquals(800f, large.columnWidthPx, 0.01f)
    }

    @Test
    fun `手机上行宽仍按字号_保证每行字数`() {

        val r = AdaptiveLayout.readerColumns(360f, 1f, fontSizeSp = 18f, viewportHeightPx = 800f)
        assertEquals(360f, r.columnWidthPx, 0.01f)
        assertEquals(false, r.spread)
    }

    private fun cols(w: Float, h: Float, font: Float = 18f, enabled: Boolean = true) =
        AdaptiveLayout.readerColumns(
            viewportWidthPx = w,
            density = 1f,
            fontSizeSp = font,
            doublePageEnabled = enabled,
            viewportHeightPx = h,
        )

    @Test
    fun `宽度 860 是双页门槛`() {
        assertEquals(true, cols(860f, 540f).spread)
        assertEquals(false, cols(859f, 540f).spread)
    }

    @Test
    fun `八寸高密度机型也能双页`() {

        val r = cols(868f, 542f)
        assertEquals(true, r.spread)
        assertEquals(434f, r.columnWidthPx, 0.01f)
    }

    @Test
    fun `七寸平板也进`() {
        assertEquals(true, cols(949f, 593f).spread)
    }

    @Test
    fun `十一寸显示调大后仍是双页`() {

        assertEquals(true, cols(1152f, 720f).spread)
    }

    @Test
    fun `字号变大不影响双页判定`() {
        assertEquals(true, cols(1152f, 720f, font = 26f).spread)
    }

    @Test
    fun `平板竖屏仍是单栏铺满`() {
        val r = cols(1024f, 1366f)
        assertEquals(false, r.spread)
        assertEquals(1024f, r.columnWidthPx, 0.01f)
    }

    @Test
    fun `手机横屏仍是单栏`() {
        val r = cols(800f, 360f)
        assertEquals(false, r.spread)
        assertEquals(612f, r.columnWidthPx, 0.01f)
    }
}
