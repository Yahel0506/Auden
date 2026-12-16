package com.music.bitchord.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class FilmGateTest {
    private fun gate(manual: Boolean, strikes: Int = 0, encoder: Boolean = true, lowRam: Boolean = false, calm: Boolean = true, charging: Boolean = false, level: Int = 100) =
        filmGate(manual, strikes, 3, encoder, lowRam, calm, charging, level)

    @Test fun manualIgnoresSaverWarmthStrikesLowRamAndBattery() {
        assertNull(gate(manual = true, strikes = 3, lowRam = true, calm = false, level = 5))
    }

    @Test fun automaticObeysEveryCondition() {
        assertNull(gate(manual = false))
        assertNotNull(gate(manual = false, strikes = 3))
        assertNotNull(gate(manual = false, lowRam = true))
        assertEquals("battery saver or phone warm", gate(manual = false, calm = false))
        assertEquals("battery at 20% and not charging", gate(manual = false, level = 20))
        assertNull(gate(manual = false, level = 20, charging = true))
    }

    @Test fun noEncoderRefusesBoth() {
        assertNotNull(gate(manual = true, encoder = false))
        assertNotNull(gate(manual = false, encoder = false))
    }
}
