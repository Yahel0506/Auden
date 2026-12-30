package com.music.bitchord.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StillUnderClipTest {
    @Test
    fun theStillIsWholeUntilTheClipIsWellInAndGoneOnceItIsThere() {
        assertEquals(1f, stillUnderClip(0f), 0f)
        assertEquals(1f, stillUnderClip(0.5f), 0f)
        assertEquals(0f, stillUnderClip(1f), 0f)
        val way = (0..100).map { stillUnderClip(it / 100f) }
        assertTrue(way.zipWithNext().all { (before, after) -> after <= before })
    }
}
