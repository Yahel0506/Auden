package com.music.bitchord

import androidx.compose.ui.geometry.Rect
import com.music.bitchord.ui.player.morphPlayerShare
import com.music.bitchord.ui.player.PlayerSheetMotion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The card against a recording of the animation it follows, measured frame by frame, in the recording's own pixels. */
class PlayerMorphTest {
    private val bar = Rect(29f, 515f, 273f, 546f)
    private val screen = Rect(15f, 18f, 288f, 608f)

    @Test
    fun `the card's four edges are where the recording has them`() {
        // Progress, then top, bottom, left and right.
        val frames = listOf(
            listOf(0.169f, 431f, 557f, 27f, 276f),
            listOf(0.306f, 363f, 566f, 25f, 278f),
            listOf(0.437f, 298f, 573f, 24f, 279.5f),
            listOf(0.541f, 246f, 580f, 22f, 281f),
            listOf(0.644f, 195f, 586f, 20.5f, 283f),
            listOf(0.726f, 154f, 591f, 19f, 284f),
        )
        for ((t, top, bottom, left, right) in frames) {
            // The card is given in the player's own pixels, whose top is the card's own.
            val origin = screen.top + (bar.top - screen.top) * (1f - t)
            val card = morphCard(bar.translate(-screen.left, -origin), screen.width, screen.bottom - origin, t, morphFloor(t, t, released = false))
                .translate(screen.left, origin)
            assertEquals(top, card.top, 2f)
            assertEquals(bottom, card.bottom, 2f)
            assertEquals(left, card.left, 2f)
            assertEquals(right, card.right, 2f)
        }
    }

    @Test
    fun `let go of by a finger, the card stands on the screen's bottom until the artwork lands`() {
        // Where the player's top is, the artwork's width, then the card's left, right and bottom.
        val frames = listOf(
            listOf(280f, 229f, 17f, 287f, 607f),
            listOf(361f, 172f, 20f, 284f, 607f),
            listOf(432f, 116f, 23f, 280f, 606f),
        )
        for ((top, artWidth, left, right, bottom) in frames) {
            val art = (artWidth - 21f) / 220f
            val card = morphCard(bar.translate(-screen.left, -top), screen.width, screen.bottom - top, art, morphFloor(0.5f, art, released = true))
                .translate(screen.left, top)
            assertEquals(top, card.top, 0.01f)
            assertEquals(left, card.left, 2f)
            assertEquals(right, card.right, 2f)
            assertEquals(bottom, card.bottom, 2f)
        }
        assertEquals(0f, morphFloor(0f, 0f, released = true), 0f)
    }

    @Test
    fun `the artwork never strays from the card, however hard the flick`() {
        for (gap in listOf(-5000f, -80f, 0f, 80f, 5000f)) {
            val trailed = PlayerSheetMotion.trail(gap, 100f)
            assertTrue(kotlin.math.abs(trailed) < 100f)
            if (kotlin.math.abs(gap) < 1000f) assertEquals(gap, PlayerSheetMotion.slack(trailed, 100f), 0.1f)
        }
    }

    @Test
    fun `the page comes back to its place as the player goes down onto the bar`() {
        assertEquals(1f, PlayerSheetMotion.awayAt(0f, 2000f), 0f)
        assertEquals(0.5f, PlayerSheetMotion.awayAt(1000f, 2000f), 0f)
        assertEquals(0f, PlayerSheetMotion.awayAt(2000f, 2000f), 0f)
        assertEquals(0f, PlayerSheetMotion.awayAt(2300f, 2000f), 0f)
    }

    @Test
    fun `what is left of the mini player under the player is what the recording shows`() {
        for ((t, seen) in listOf(0.307f to 0.59f, 0.434f to 0.44f, 0.548f to 0.31f, 0.644f to 0.22f, 0.788f to 0.09f)) {
            assertEquals(seen, 1f - morphPlayerShare(t), 0.07f)
        }
    }
}
