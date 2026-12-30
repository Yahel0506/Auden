package com.music.bitchord

import com.music.bitchord.data.settings.CoverMode
import org.junit.Assert.assertEquals
import org.junit.Test

class CoverModeTest {
    @Test
    fun `the old switch answers until a mode is picked`() {
        assertEquals(CoverMode.FULL, CoverMode.of(null, wasFullScreen = true))
        assertEquals(CoverMode.CARD, CoverMode.of(null, wasFullScreen = false))
    }

    @Test
    fun `a picked mode wins over the old switch`() {
        assertEquals(CoverMode.AUTO, CoverMode.of("AUTO", wasFullScreen = false))
        assertEquals(CoverMode.CARD, CoverMode.of("CARD", wasFullScreen = true))
    }

    @Test
    fun `an unknown mode falls back to the old switch`() {
        assertEquals(CoverMode.FULL, CoverMode.of("SOMETHING", wasFullScreen = true))
    }
}
