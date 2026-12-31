package com.music.bitchord.ui.components

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import com.music.bitchord.ui.components.backdrop.AtlasPlace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassAtlasTest {
    @Test
    fun `the blurs lie beside the page without touching it or each other`() {
        for (side in listOf(1, 7, 101, 1080)) {
            val place = AtlasPlace(IntRect(0, 0, side, side + 3), isSoft = false, hasBleed = true)
            assertTrue(place.strip > side)
            assertTrue(place.bleedTop > place.fill.height)
            assertTrue(place.size.width >= place.strip + maxOf(place.fill.width, place.bleed.width))
            assertTrue(place.size.height >= maxOf(side + 3, place.bleedTop + place.bleed.height))
            // Nothing of the page is left out of the small ones.
            assertTrue(place.fill.width * 4 >= side && place.bleed.width * 8 >= side)
        }
    }

    @Test
    fun `half a page leaves room for its blurs and for all of the glass`() {
        for (side in listOf(1, 7, 101, 1080)) {
            val place = AtlasPlace(IntRect(0, 0, side, side + 3), isSoft = true, hasBleed = true, by = 2)
            assertEquals(IntSize((side + 1) / 2, (side + 4) / 2), place.page)
            assertTrue(place.strip > place.page.width)
            assertTrue(place.size.width >= maxOf(side, place.strip + place.fill.width))
            assertTrue(place.size.height >= maxOf(side + 3, place.bleedTop + place.bleed.height))
        }
        // Of a panel, no more than the glass over it is.
        assertEquals(IntSize(1000, 2000), AtlasPlace(IntRect(0, 0, 1000, 2000), isSoft = true, hasBleed = true, by = 2).size)
    }

    @Test
    fun `the light glass's picture is no larger than the glass`() {
        val place = AtlasPlace(IntRect(0, 0, 1000, 201), isSoft = false, hasBleed = false, by = 4, isLean = true)
        assertEquals(IntSize(250, 51), place.page)
        assertEquals(IntSize(1000, 201), place.size)
    }

    @Test
    fun `a pool is given the smallest shader that holds it`() {
        fun held(count: Int) = GlassPool(List(count) { Rect(0f, 0f, 10f, 10f) }, 0f, 10f)
        assertEquals(listOf(1, 1, 2, 4, 4, 6, 6, 6), (0..7).map { held(it).held })
        assertEquals(16, held(3).packed.size)
        // The fourth there is none of lies far away.
        assertEquals(-100_000f, held(3).packed[12], 0f)
    }

    @Test
    fun `a pool is read only round its pieces`() {
        val box = IntSize(600, 700)
        val pool = GlassPool(listOf(Rect(200f, 400f, 332f, 532f)), 0f, 132f)
        val part = pool.bounds(50f, box)
        assertTrue(part.left <= 150 && part.top <= 350 && part.right >= 382 && part.bottom >= 582)
        assertTrue(part.width <= 300 && part.height <= 300)
        // Giving a little under a finger leaves it as it was.
        assertEquals(part, GlassPool(listOf(Rect(199f, 399f, 333f, 533f)), 0f, 132f).bounds(50f, box))
        assertEquals(IntRect(0, 0, 600, 700), GlassPool(emptyList(), 0f, 0f).bounds(50f, box))
        assertEquals(IntRect(0, 0, 600, 700), GlassPool(listOf(Rect(0f, 0f, 600f, 700f)), 0f, 0f).bounds(50f, box))
    }
}
