package com.music.bitchord

import com.music.bitchord.ui.components.cropTravel
import org.junit.Assert.assertEquals
import org.junit.Test

class CoverCropperTest {
    @Test
    fun `a picture a hair smaller than the square stays put`() {
        assertEquals(0f, cropTravel(12f, 999.9999f, 1000f), 0f)
        assertEquals(0f, cropTravel(-12f, 999.9999f, 1000f), 0f)
    }

    @Test
    fun `a larger picture moves until its edge meets the square's`() {
        assertEquals(100f, cropTravel(140f, 1200f, 1000f), 0f)
        assertEquals(-100f, cropTravel(-140f, 1200f, 1000f), 0f)
        assertEquals(30f, cropTravel(30f, 1200f, 1000f), 0f)
    }

    @Test
    fun `every picture size filling the square is safe to clamp`() {
        for (side in 1..3000) {
            val window = 984.3f
            val fill = window / side
            cropTravel(5f, side * fill * 1f, window)
        }
    }
}
