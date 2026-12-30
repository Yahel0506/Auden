package com.music.bitchord.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidMorphTest {
    private val frame = 1f / 120f
    private val panel = Rect(24f, 24f, 280f, 624f)
    private val button = Rect(244f, 24f, 280f, 60f)

    /** The top bar's: three buttons in a pill, the ⋯ among them. */
    private val bubble = Rect(140f, 20f, 284f, 64f)

    private fun morph(panel: Rect = this.panel, button: Rect = this.button, anchor: Float = 0f, bubble: Rect? = null) =
        LiquidMorph().apply { place(panel, button, bubble, 33f, anchor, 1f) }

    private fun LiquidMorph.settle(each: () -> Unit = {}): Float {
        var frames = 0
        while (advance(frame)) {
            each()
            assertTrue("it never rests", ++frames < 360)
        }
        return frames * frame
    }

    private fun assertRect(expected: Rect, actual: Rect, within: Float = 0.01f) {
        assertEquals(expected.left, actual.left, within)
        assertEquals(expected.top, actual.top, within)
        assertEquals(expected.right, actual.right, within)
        assertEquals(expected.bottom, actual.bottom, within)
    }

    @Test
    fun endsAsThePanel() {
        for (bubble in listOf(null, bubble)) {
            val morph = morph(bubble = bubble)
            morph.startOpening()
            morph.settle()
            val last = morph.drops()
            assertRect(panel, last.panel)
            assertEquals(33f, last.panelRadius, 0.01f)
            assertEquals(0f, last.blend, 0f)
            assertEquals(1f, morph.share(), 0f)
            assertEquals(1f, morph.presence(), 0f)
            assertEquals("the button is still there", 0f, morph.glyphs().alpha, 0f)
            // What is left of its drop is inside the panel, where it is not seen.
            assertTrue(last.button.left >= panel.left && last.button.right <= panel.right && last.button.top >= panel.top)
        }
    }

    @Test
    fun aBubbleStartsAndEndsAsItself() {
        val morph = morph(bubble = bubble)
        morph.startOpening()
        // Whole from the first frame, with its glyphs in their place: nothing to see change hands.
        assertRect(bubble, morph.drops().button)
        assertEquals(1f, morph.presence(), 0f)
        assertEquals(1f, morph.glyphs().alpha, 0f)
        morph.settle()
        morph.startClosing()
        var before = morph.drops().button
        var glyphs = 0f
        val took = morph.settle {
            before = morph.drops().button
            glyphs = morph.glyphs().alpha
            assertEquals("the bubble fades", 1f, morph.presence(), 0f)
        }
        assertRect(bubble, before, within = 2.5f)
        assertEquals(1f, glyphs, 0.01f)
        assertTrue("it lingers: $took s", took < 0.75f)
    }

    @Test
    fun aGlyphComesBackWithNoGlassOverIt() {
        val morph = morph()
        morph.startOpening()
        assertEquals("glass over the glyph before it moves", 0f, morph.presence(), 0.001f)
        morph.settle()
        morph.startClosing()
        var glass = 1f
        var away = 100f
        val took = morph.settle {
            glass = morph.presence()
            away = morph.glyphs().away.getDistance()
            // No drop waits over the button for the panel to arrive.
            val now = morph.drops()
            if (now.panel.height > 200f) assertTrue(now.button.width < 14f)
        }
        assertTrue("$glass of it is left", glass < 0.1f)
        assertTrue("$away away", away < 1.5f)
        assertTrue("it lingers: $took s", took < 0.75f)
        assertTrue(!morph.isOut)
    }

    @Test
    fun anAlertIsGoneQuicklyAndWhereItCameFrom() {
        val row = Rect(80f, 700f, 136f, 756f)
        val alert = Rect(45f, 250f, 315f, 450f)
        val morph = LiquidMorph(closing = 0.6f).apply { place(alert, row, null, 34f, 1f, 1f, Offset(10f, 20f)) }
        morph.startOpening()
        morph.settle()
        assertTrue(morph.isSettled)
        assertRect(alert.translate(-10f, -20f), morph.drops().panel)
        // Only what they are drawn in moves: they don't.
        morph.place(alert, row, null, 34f, 1f, 1f, Offset.Zero)
        assertRect(alert, morph.drops().panel)
        morph.startClosing()
        var last = morph.drops().panel
        val took = morph.settle { last = morph.drops().panel }
        assertTrue("its answer waits $took s", took < 0.5f)
        assertTrue("it ends at ${last.center}", (last.center - row.center).getDistance() < 2f)
    }

    @Test
    fun aMenuClosedHalfwayTurnsBackWithoutAJump() {
        val morph = morph()
        morph.startOpening()
        repeat(12) { morph.advance(frame) }
        val before = morph.drops().panel
        morph.startClosing()
        assertRect(before, morph.drops().panel)
        morph.settle()
        assertEquals(0f, morph.presence(), 0f)
        assertEquals(1f, morph.glyphs().alpha, 0f)
    }

    @Test
    fun aPanelThatMovesWhileItComesEndsWhereItWasMovedTo() {
        val morph = morph()
        morph.startOpening()
        repeat(10) { morph.advance(frame) }
        val moved = Rect(24f, 24f, 280f, 424f)
        morph.place(moved, button, null, 33f, 0f, 1f)
        morph.settle()
        assertRect(moved, morph.drops().panel)
    }

    /** The glass is drawn in a box 44 dp larger than the panel and its button: nothing may swing out of it. */
    @Test
    fun staysInTheRoomItIsGiven() {
        val cases = listOf(
            Triple(panel, button, 0f),
            Triple(Rect(24f, 24f, 280f, 824f), button, 0f),
            Triple(Rect(24f, 24f, 280f, 160f), button, 0f),
            Triple(panel, Rect(244f, 588f, 280f, 624f), 1f),
            Triple(panel, Rect(244f, 700f, 280f, 736f), 1f),
            Triple(Rect(24f, 24f, 344f, 324f), Rect(100f, 360f, 148f, 408f), 1f),
        )
        for ((panel, button, anchor) in cases) {
            val morph = morph(panel, button, anchor)
            val check = {
                val now = morph.drops()
                for (drop in listOf(now.panel, now.button)) {
                    val out = maxOf(
                        minOf(panel.left, button.left) - drop.left, minOf(panel.top, button.top) - drop.top,
                        drop.right - maxOf(panel.right, button.right), drop.bottom - maxOf(panel.bottom, button.bottom),
                    )
                    assertTrue("$panel from $button swings $out out", out < 42f)
                }
            }
            morph.startOpening()
            morph.settle(check)
            morph.startClosing()
            morph.settle(check)
        }
    }

    @Test
    fun aHeldRowOrCardIsThePanelsDropFromTheStart() {
        for (item in listOf(Rect(16f, 500f, 376f, 560f), Rect(200f, 100f, 360f, 310f))) {
            val menu = Rect(24f, 200f, 304f, 700f)
            val morph = LiquidMorph().apply { place(menu, item, null, 33f, 0f, 1f, card = true) }
            morph.startOpening()
            // As it lies in its list, with no glass yet and all that is on it.
            assertRect(item, morph.drops().panel)
            assertEquals(0f, morph.presence(), 0f)
            assertEquals(1f, morph.glyphs().alpha, 0f)
            morph.settle { assertEquals("a second drop", 0f, morph.drops().button.width, 0f) }
            assertRect(menu, morph.drops().panel)
            assertEquals(1f, morph.presence(), 0f)
            assertEquals(1f, morph.scale(), 0f)
            assertEquals(0f, morph.away().getDistance(), 0.01f)
            assertEquals(0f, morph.glyphs().alpha, 0f)
            morph.startClosing()
            var last = morph.drops().panel
            var glass = 1f
            val took = morph.settle {
                last = morph.drops().panel
                glass = morph.presence()
            }
            assertRect(item, last, within = 1.5f)
            assertTrue("$glass of it is left", glass < 0.05f)
            assertTrue("it lingers: $took s", took < 0.75f)
            assertTrue(!morph.isOut)
        }
    }

    @Test
    fun aBubbleIsBackInItsPlaceBeforeTheGlassOverItIsGone() = kotlinx.coroutines.runBlocking {
        val morph = morph(bubble = bubble)
        morph.startOpening()
        morph.settle()
        var landed = 0
        var heldAtLanding = 0f
        var last = 1f
        kotlinx.coroutines.withContext(Frames()) {
            morph.close(onLanded = { landed++; heldAtLanding = morph.held(); assertRect(bubble, morph.drops().button, within = 1f) })
        }
        assertEquals(1, landed)
        assertEquals("it is gone the moment the bubble is back", 1f, heldAtLanding, 0f)
        assertTrue(!morph.isOut)
        last = morph.held()
        assertEquals("the next opening starts whole", 1f, last, 0f)
    }

    @Test
    fun aBubbleThatIsTouchedHasNothingLeftOverIt() = kotlinx.coroutines.runBlocking {
        // Pressed on the way back, or while the drop melts into it.
        for (after in listOf(0, 5)) {
            val morph = morph(bubble = bubble)
            morph.startOpening()
            morph.settle()
            val frames = Frames()
            var landed = 0
            kotlinx.coroutines.withContext(frames) {
                morph.close(isTouched = { landed > 0 && frames.count >= landed + after }, onLanded = { landed = frames.count })
            }
            assertTrue("it never landed", landed > 0)
            assertTrue("it stays ${frames.count - landed} frames over it", frames.count - landed <= after)
            assertTrue(!morph.isOut)
            assertEquals(1f, morph.held(), 0f)
        }
    }

    @Test
    fun withNowhereToGoBackToItIsGoneAtOnce() = kotlinx.coroutines.runBlocking {
        val morph = morph(bubble = bubble)
        morph.startOpening()
        morph.settle()
        val frames = Frames()
        var landed = false
        kotlinx.coroutines.withContext(frames) { morph.close(isThere = { frames.count < 10 }, onLanded = { landed = true }) }
        assertTrue("a drop is left lying for ${frames.count} frames", frames.count < 40)
        assertTrue("it went back into nothing", !landed)
        assertTrue(!morph.isOut)
        // And opened again it is all there.
        morph.startOpening()
        morph.settle()
        assertEquals(1f, morph.presence(), 0f)
    }

    private inner class Frames : androidx.compose.runtime.MonotonicFrameClock {
        var count = 0
        override suspend fun <R> withFrameNanos(onFrame: (Long) -> R): R {
            kotlinx.coroutines.yield()
            return onFrame(++count * (frame * 1_000_000_000L).toLong())
        }
    }
}
