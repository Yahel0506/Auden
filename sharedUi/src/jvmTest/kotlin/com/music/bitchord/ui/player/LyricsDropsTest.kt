package com.music.bitchord.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LyricsDropsTest {
    private fun at(amount: Float) = lyricsDrops(amount, side = 42f, gap = 10f, fusion = 26f)

    @Test
    fun `closed there is one button`() {
        assertNull(at(0f).upper)
        assertEquals(0f, at(0f).reach)
    }

    @Test
    fun `the second starts out hidden in the first`() {
        val drops = at(0.02f)
        val upper = drops.upper!!
        assertTrue(upper.top > drops.lower.top && upper.bottom < drops.lower.bottom)
        assertTrue(drops.reach < 2f)
    }

    @Test
    fun `open they are two rounds of a size that do not touch`() {
        val drops = at(1f)
        val upper = drops.upper!!
        assertEquals(42f, upper.width, 0.01f)
        assertEquals(10f, drops.lower.top - upper.bottom, 0.01f)
        assertEquals(0f, drops.reach, 0.001f)
    }

    @Test
    fun `on the way it only rises and they hold on to each other`() {
        val centres = (1..20).map { at(it / 20f).upper!!.center.y }
        assertEquals(centres.sortedDescending(), centres)
        assertTrue(at(0.5f).reach > 20f)
    }
}
