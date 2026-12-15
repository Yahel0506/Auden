package com.music.bitchord.data.innertube

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Premium's Opus is asked for only while it answers; a failing solver stands it down for a while. */
class PremiumAudioGateTest {
    private var clock = 1_000L
    private val gate = PremiumAudioGate { clock }

    @Test
    fun onlyWhenTheListenerWantsIt() {
        assertTrue(gate.allows(wanted = true))
        assertFalse(gate.allows(wanted = false))
    }

    @Test
    fun aFailedAskStandsItDownUntilTheTimeIsUp() {
        gate.standDown()
        assertFalse(gate.allows(wanted = true))
        clock += PremiumAudioGate.STAND_DOWN_MS - 1
        assertFalse(gate.allows(wanted = true))
        clock += 1
        assertTrue(gate.allows(wanted = true))
    }

    @Test
    fun aResetLiftsItAtOnce() {
        gate.standDown()
        gate.reset()
        assertTrue(gate.allows(wanted = true))
    }
}
