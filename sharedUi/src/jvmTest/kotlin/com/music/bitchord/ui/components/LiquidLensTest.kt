package com.music.bitchord.ui.components

import androidx.compose.ui.geometry.Size
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LiquidLensTest {
    private val frame = 1f / 60f

    /** A lens nothing drives: its frames are the test's. */
    private fun lens(small: Boolean = true) =
        LiquidLens(CoroutineScope(Job().apply { cancel() }), small).apply { moveTo(20.5f, Size(37f, 24f), 0.3f, 1f) }

    private fun LiquidLens.run(seconds: Float) = repeat((seconds / frame).toInt()) { advance(frame) }

    @Test
    fun restsAsAPlainThumb() {
        assertEquals(LensPose(20.5f, 37f, 24f, 0f, 0f), lens().pose())
    }

    @Test
    fun swellsToUiUisSizeWhileHeld() {
        val lens = lens()
        lens.lift()
        lens.run(2f)
        val pose = lens.pose()
        assertEquals(58f, pose.width, 0.2f)
        assertEquals(38.33f, pose.height, 0.2f)
        assertEquals(1f, pose.lift, 0.01f)
    }

    @Test
    fun aQuickTapStillShowsItAndItComesHome() {
        val lens = lens()
        lens.lift()
        lens.drop()
        lens.run(0.2f)
        assertTrue(lens.pose().lift > 0.7f)
        var frames = 0
        while (lens.advance(frame)) assertTrue(++frames < 240, "it never rests")
        assertEquals(LensPose(20.5f, 37f, 24f, 0f, 0f), lens.pose())
    }

    @Test
    fun solidNeverLiftsAndStillSlides() {
        for (small in listOf(true, false)) {
            val lens = lens(small)
            lens.flat = true
            lens.lift()
            lens.moveTo(42.5f, Size(37f, 24f), 0.3f, 1f)
            repeat(120) {
                lens.advance(frame)
                val pose = lens.pose()
                assertEquals(0f, pose.lift)
                assertEquals(37f, pose.width, 0.01f)
                assertEquals(24f, pose.height, 0.01f)
            }
            assertEquals(42.5f, lens.pose().x, 0.05f)
        }
    }

    @Test
    fun comesDownWhenTheMaterialTurnsSolid() {
        val lens = lens()
        lens.lift()
        lens.run(1f)
        lens.flat = true
        lens.run(2f)
        assertEquals(LensPose(20.5f, 37f, 24f, 0f, 0f), lens.pose())
    }

    @Test
    fun goesWhereItIsSentWithoutOvershooting() {
        val lens = lens()
        lens.moveTo(42.5f, Size(37f, 24f), 0.3f, 1f)
        repeat(120) {
            lens.advance(frame)
            assertTrue(lens.pose().x <= 42.6f)
        }
        assertEquals(42.5f, lens.pose().x, 0.05f)
    }

    @Test
    fun staysStillWithReducedAnimation() {
        val lens = lens().apply { still = true }
        lens.lift()
        lens.moveTo(42.5f, Size(37f, 24f), 0.3f, 1f)
        assertEquals(LensPose(42.5f, 37f, 24f, 0f, 0f), lens.pose())
    }

    @Test
    fun stretchesAsItSpeedsUpAndSquashesAsItBrakes() {
        val size = Size(58f, 38f)
        assertEquals(1f to 1f, lensStretch(0f, size))
        val (fastX, fastY) = lensStretch(1500f, size)
        assertTrue(fastX > 1f && fastY < 1f)
        val (slowX, slowY) = lensStretch(-1500f, size)
        assertTrue(slowX < 1f && slowY > 1f)
        // However hard it is thrown.
        assertTrue(lensStretch(1e6f, size).first < 1.3f)
        assertTrue(lensStretch(-1e6f, size).first > 0.7f)
    }

    @Test
    fun rubberGivesLessAndLess() {
        assertEquals(0f, rubber(0f))
        assertTrue(rubber(10f) in 3f..6f)
        assertEquals(-rubber(10f), rubber(-10f))
        assertTrue(rubber(20f) - rubber(10f) < rubber(10f))
        assertFalse(abs(rubber(10_000f)) >= RUBBER_LIMIT)
    }
}
