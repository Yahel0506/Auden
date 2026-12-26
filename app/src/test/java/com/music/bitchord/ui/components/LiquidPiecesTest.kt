package com.music.bitchord.ui.components

import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The bar's bubbles going from one page's to the next's. */
class LiquidPiecesTest {
    private val width = 400f
    private val back = Rect(16f, 0f, 60f, 44f)
    private val field = Rect(16f, 0f, 332f, 44f)
    private val avatar = Rect(340f, 0f, 384f, 44f)
    private val libraryPill = Rect(231f, 0f, 332f, 44f)
    private val albumPill = Rect(229f, 0f, 384f, 44f)

    private fun pieces(vararg bubbles: LiquidPieces.Bubble) = LiquidPieces().also {
        it.width = width
        it.arrange(bubbles.toList())
    }

    private fun bubble(owner: Any, rect: Rect, solid: Boolean = false) = LiquidPieces.Bubble(owner, rect, solid)

    private fun LiquidPieces.run(each: () -> Unit = {}) {
        var frames = 0
        while (advance(1f / 120f)) {
            each()
            assertTrue("never comes to rest", ++frames < 480)
        }
    }

    @Test
    fun theFirstBubblesAreJustThere() {
        val row = pieces(bubble("actions", avatar))
        assertFalse(row.isMoving)
        assertEquals(avatar, row.of("actions")!!.rect)
    }

    @Test
    fun theBackButtonSwellsUpFromNothingAndDrainsAway() {
        val row = pieces(bubble("actions", avatar))
        row.arrange(listOf(bubble("actions", avatar), bubble("back", back)))
        assertEquals(0f, row.of("back")!!.rect.width, 0.01f)
        assertTrue(row.of("back")!!.center.x < back.center.x)
        row.run()
        assertEquals(back, row.of("back")!!.rect)
        assertEquals(avatar, row.of("actions")!!.rect)

        row.arrange(listOf(bubble("actions", avatar)))
        assertNull(row.of("back"))
        assertEquals(2, row.pieces.size)
        row.run()
        assertEquals(1, row.pieces.size)
    }

    @Test
    fun theLibrarysPillPartsFromThePhoto() {
        val row = pieces(bubble("actions", avatar))
        val drop = row.of("actions")
        // The same buttons' place now holds others: it is where they lie that counts, not whose they are.
        row.arrange(listOf(bubble("actions", libraryPill), bubble("profile", avatar)))
        assertSame(drop, row.of("profile"))
        val pill = row.of("actions")!!
        assertTrue(pill.isBorn)
        assertTrue("it starts inside the photo's", pill.rect.left >= avatar.left && pill.rect.right <= avatar.right)
        var reached = 0f
        row.run { reached = maxOf(reached, row.blend) }
        assertTrue(reached > 16f)
        assertEquals(0f, row.blend, 0f)
        assertEquals(libraryPill, row.of("actions")!!.rect)
    }

    @Test
    fun twoRunIntoOne() {
        val row = pieces(bubble("actions", libraryPill), bubble("profile", avatar))
        val drop = row.of("actions")
        row.arrange(listOf(bubble("actions", albumPill)))
        assertSame(drop, row.of("actions"))
        row.run {
            row.pieces.filter { it.owner == null }.forEach { assertTrue(it.rect.right <= albumPill.right + 1f) }
        }
        assertEquals(1, row.pieces.size)
        assertEquals(albumPill, row.of("actions")!!.rect)
    }

    @Test
    fun theSearchFieldBecomesTheBackButton() {
        val row = pieces(bubble("field", field, solid = true), bubble("actions", avatar))
        val drop = row.of("field")
        row.arrange(listOf(bubble("back", back), bubble("actions", albumPill)))
        assertSame(drop, row.of("back"))
        assertEquals(1f, drop!!.solid, 0f)
        row.run()
        assertEquals(0f, drop.solid, 0f)
        assertEquals(back, drop.rect)
    }

    @Test
    fun aNudgeIsFollowedAsItIs() {
        val row = pieces(bubble("actions", avatar))
        val wider = avatar.copy(left = avatar.left - 6f)
        row.arrange(listOf(bubble("actions", wider)))
        assertFalse(row.isMoving)
        assertEquals(wider, row.of("actions")!!.rect)
    }

    @Test
    fun changingItsMindHalfwayGoesOnFromThere() {
        val row = pieces(bubble("actions", avatar))
        row.arrange(listOf(bubble("actions", avatar), bubble("back", back)))
        repeat(20) { row.advance(1f / 120f) }
        val drop = row.of("back")!!
        val there = drop.rect
        row.arrange(listOf(bubble("actions", avatar)))
        repeat(3) { row.advance(1f / 120f) }
        row.arrange(listOf(bubble("actions", avatar), bubble("back2", back)))
        assertSame(drop, row.of("back2"))
        assertTrue(drop.rect.width > there.width * 0.5f)
        row.run()
        assertEquals(back, row.of("back2")!!.rect)
    }

    @Test
    fun reducedAnimationIsThereAtOnce() {
        val row = pieces(bubble("actions", avatar))
        row.arrange(listOf(bubble("actions", libraryPill), bubble("profile", avatar)), still = true)
        assertFalse(row.isMoving)
        assertEquals(libraryPill, row.of("actions")!!.rect)
    }
}
