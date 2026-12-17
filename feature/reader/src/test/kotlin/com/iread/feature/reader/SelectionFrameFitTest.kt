package com.iread.feature.reader

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SelectionFrameFitTest {

    @Test
    fun `第 1 章之所以看起来正常，是因为章起点是 0`() {

        val fit = fitSelectionToFrame(
            chapterStart = 0,
            frameStartChar = 0,
            frameEndChar = 900,
            selectionStart = 100,
            selectionEnd = 200,
        )
        assertTrue(fit.covers)
        assertTrue(fit.holdsStart)
        assertTrue(fit.holdsEnd)
    }

    @Test
    fun `第 5 章的选区必须照样画出来`() {

        val fit = fitSelectionToFrame(
            chapterStart = 120_000,
            frameStartChar = 120_000,
            frameEndChar = 120_900,
            selectionStart = 100,
            selectionEnd = 200,
        )
        assertTrue("这一页与选区有重叠，必须画选区层", fit.covers)
        assertTrue("起点在这一页", fit.holdsStart)
        assertTrue("终点在这一页", fit.holdsEnd)
    }

    @Test
    fun `选区在上一页时这一页仍算重叠但两端都不在手`() {

        val fit = fitSelectionToFrame(
            chapterStart = 120_000,
            frameStartChar = 120_100,
            frameEndChar = 121_000,
            selectionStart = 50,
            selectionEnd = 150,
        )
        assertTrue(fit.covers)
        assertFalse("起点在上一页", fit.holdsStart)
        assertTrue("终点在这一页", fit.holdsEnd)
    }

    @Test
    fun `完全不重叠时不画`() {
        val fit = fitSelectionToFrame(
            chapterStart = 120_000,
            frameStartChar = 121_000,
            frameEndChar = 121_900,
            selectionStart = 100,
            selectionEnd = 200,
        )
        assertFalse(fit.covers)
        assertFalse(fit.holdsStart)
        assertFalse(fit.holdsEnd)
    }

    @Test
    fun `两端都在本页之外，仍要判为重叠`() {

        val fit = fitSelectionToFrame(
            chapterStart = 120_000,
            frameStartChar = 120_100,
            frameEndChar = 120_900,
            selectionStart = 10,
            selectionEnd = 2_000,
        )
        assertTrue(fit.covers)
        assertFalse(fit.holdsStart)
        assertFalse(fit.holdsEnd)
    }
}
