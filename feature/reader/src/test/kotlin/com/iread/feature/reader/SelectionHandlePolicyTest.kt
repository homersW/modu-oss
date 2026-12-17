package com.iread.feature.reader

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionHandlePolicyTest {

    @Test
    fun `单栏时两个手柄都画`() {
        val l = handleLayers(
            leftVisible = true, rightVisible = false,
            leftHoldsStart = true, leftHoldsEnd = true,
            rightHoldsStart = false, rightHoldsEnd = false,
        )
        assertTrue(l.startOnLeft)
        assertTrue(l.endOnLeft)
        assertFalse(l.startOnRight)
        assertFalse(l.endOnRight)
    }

    @Test
    fun `单栏且终点超出本页，终点手柄仍要画`() {

        val l = handleLayers(
            leftVisible = true, rightVisible = false,
            leftHoldsStart = false, leftHoldsEnd = false,
            rightHoldsStart = false, rightHoldsEnd = false,
        )
        assertTrue("起点在上一页也要有手柄", l.startOnLeft)
        assertTrue("终点在下一页也要有手柄", l.endOnLeft)
    }

    @Test
    fun `双页且端点都在左栏`() {
        val l = handleLayers(
            leftVisible = true, rightVisible = true,
            leftHoldsStart = true, leftHoldsEnd = true,
            rightHoldsStart = false, rightHoldsEnd = false,
        )
        assertTrue(l.startOnLeft)
        assertTrue(l.endOnLeft)
        assertFalse("右栏不该再画第二个手柄", l.startOnRight)
        assertFalse(l.endOnRight)
        assertTrue("浮栏跟终点走", l.barOnLeft)
        assertFalse(l.barOnRight)
    }

    @Test
    fun `双页且端点都在右栏`() {
        val l = handleLayers(
            leftVisible = true, rightVisible = true,
            leftHoldsStart = false, leftHoldsEnd = false,
            rightHoldsStart = true, rightHoldsEnd = true,
        )
        assertFalse(l.startOnLeft)
        assertFalse(l.endOnLeft)
        assertTrue(l.startOnRight)
        assertTrue(l.endOnRight)
        assertTrue(l.barOnRight)
    }

    @Test
    fun `双页跨栏选区，起点在左终点在右`() {
        val l = handleLayers(
            leftVisible = true, rightVisible = true,
            leftHoldsStart = true, leftHoldsEnd = false,
            rightHoldsStart = false, rightHoldsEnd = true,
        )
        assertTrue(l.startOnLeft)
        assertFalse(l.startOnRight)
        assertFalse(l.endOnLeft)
        assertTrue(l.endOnRight)
    }

    @Test
    fun `双页且两端都超出本屏，手柄分别钉在最外侧`() {

        val l = handleLayers(
            leftVisible = true, rightVisible = true,
            leftHoldsStart = false, leftHoldsEnd = false,
            rightHoldsStart = false, rightHoldsEnd = false,
        )
        assertTrue(l.startOnLeft)
        assertTrue(l.endOnRight)
        assertFalse(l.endOnLeft)
        assertFalse(l.startOnRight)
    }

    @Test
    fun `浮栏永远跟着终点手柄，不会跑到另一栏`() {

        val cases = listOf(
            handleLayers(true, true, true, true, false, false),
            handleLayers(true, true, false, false, true, true),
            handleLayers(true, true, true, false, false, true),
            handleLayers(true, false, true, true, false, false),
        )
        cases.forEach { l ->
            assertTrue("浮栏与终点手柄必须同栏：$l", l.barOnLeft == l.endOnLeft && l.barOnRight == l.endOnRight)
        }
    }
}
