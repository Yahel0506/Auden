package com.music.bitchord.playback

import org.junit.Assert.assertEquals
import org.junit.Test

class CarPartyInviteTest {
    @Test
    fun `invite uses active custom server`() {
        assertEquals(
            "https://listen.example/invite/ABC123",
            carPartyInviteUrl("abc123", "https://listen.example", "https://bitchord.kushagrasingh.in"),
        )
    }

    @Test
    fun `default party server uses the phone invite origin`() {
        assertEquals(
            "https://bitchord.kushagrasingh.in/invite/ABC123",
            carPartyInviteUrl("abc123", "https://bitchord.kushagrasingh.in", "https://bitchord.kushagrasingh.in"),
        )
    }
}
