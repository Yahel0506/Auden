package com.music.bitchord.ui.navigation

import com.music.bitchord.ui.components.draggedScale
import com.music.bitchord.ui.components.draggedX
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackDragTest {
    private val width = 1080f
    private fun drag() = BackDrag(pageWidth = width, windowWidth = width)

    @Test
    fun `the edge is under a finger from the left`() {
        val drag = drag()
        assertEquals(0f, drag.move(40f, 0.02f, true), 0f)
        for (x in listOf(200f, 540f, 900f, 300f)) assertEquals(x / width, drag.move(x, x / width, true), 0.001f)
    }

    @Test
    fun `it catches up without a jump and never runs ahead`() {
        val drag = drag()
        var last = drag.move(60f, 0.03f, true)
        for (x in 62..400 step 2) {
            val now = drag.move(x.toFloat(), x / width, true)
            assertTrue(now >= last && now - last < 0.005f)
            assertTrue(now <= x / width + 0.0001f)
            last = now
        }
    }

    @Test
    fun `from the right it goes as far as the finger`() {
        val drag = drag()
        drag.move(1050f, 0.02f, false)
        assertEquals(0.5f, drag.move(540f, 0.5f, false), 0.001f)
    }

    @Test
    fun `a progress behind a finger at rest does not move the page`() {
        val drag = drag()
        drag.move(20f, 0f, true)
        drag.move(540f, 0.2f, true)
        for (progress in listOf(0.3f, 0.4f, 0.48f)) assertEquals(0.5f, drag.move(540f, progress, true), 0.001f)
        drag.move(432f, 0.47f, true)
        for (progress in listOf(0.44f, 0.41f, 0.385f)) assertEquals(0.4f, drag.move(432f, progress, true), 0.001f)
    }

    @Test
    fun `let go of early it goes back with the system`() {
        val drag = drag()
        drag.move(20f, 0f, true)
        drag.move(540f, 0.48f, true)
        val back = listOf(0.4f, 0.2f, 0.1f, 0f).map { drag.move(540f, it, true) }
        assertEquals(back.sortedDescending(), back)
        assertTrue(back.last() < 0.05f)
    }

    @Test
    fun `without a finger there is the progress`() {
        assertEquals(0.3f, drag().move(Float.NaN, 0.3f, true), 0f)
    }

    @Test
    fun `the page goes the way the finger does and shrinks`() {
        assertEquals(0f, draggedX(width, 0f, -1), 0f)
        assertTrue(draggedX(width, 0.5f, 1) > 0f)
        assertEquals(-draggedX(width, 0.5f, 1), draggedX(width, 0.5f, -1), 0f)
        assertEquals(1f, draggedScale(0f), 0f)
        assertTrue(draggedScale(0.6f) < draggedScale(0.3f))
    }
}
