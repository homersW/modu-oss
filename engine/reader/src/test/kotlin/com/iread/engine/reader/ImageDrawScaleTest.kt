package com.iread.engine.reader

import org.junit.Assert.assertEquals
import org.junit.Test

class ImageDrawScaleTest {

    @Test
    fun `小图会被放大到填满可用宽度`() {

        assertEquals(1.8f, imageDrawScale(600, 800, 1080f, 2000f), 1e-3f)
    }

    @Test
    fun `大图仍然等比缩小`() {
        assertEquals(0.5f, imageDrawScale(2000, 1000, 1000f, 4000f), 1e-3f)
    }

    @Test
    fun `放大有上限_装饰性小图不会变成色块`() {
        assertEquals(MAX_IMAGE_UPSCALE, imageDrawScale(20, 20, 1080f, 2000f), 1e-3f)

        assertEquals(MAX_IMAGE_UPSCALE, imageDrawScale(1, 1, 1080f, 2000f), 1e-3f)
    }

    @Test
    fun `高度受限时按高度收缩`() {
        assertEquals(0.25f, imageDrawScale(1000, 4000, 4000f, 1000f), 1e-3f)
    }

    @Test
    fun `尺寸异常时退回 1 倍_不崩`() {
        assertEquals(1f, imageDrawScale(0, 100, 1000f, 1000f), 1e-6f)
        assertEquals(1f, imageDrawScale(100, 100, 0f, 1000f), 1e-6f)
    }
}
