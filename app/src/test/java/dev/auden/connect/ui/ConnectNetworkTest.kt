package dev.auden.connect.ui

import com.music.bitchord.ui.player.ConnectUi
import com.music.bitchord.ui.player.withNetwork
import dev.auden.connect.link.LinkedDevice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectNetworkTest {
    private val away = LinkedDevice("a", "Desk", online = false)

    @Test
    fun aPhoneOnItsOwnOffersToAddADevice() {
        assertTrue(ConnectUi().withNetwork(phone = true, enabled = true, others = emptyList()).offerLink)
    }

    @Test
    fun devicesThatAreAwayAreSaidToBe() {
        assertTrue(ConnectUi().withNetwork(phone = true, enabled = true, others = listOf(away)).othersOffline)
        assertFalse(ConnectUi().withNetwork(phone = true, enabled = false, others = listOf(away)).othersOffline)
    }

    @Test
    fun otherPlatformsAreLeftAlone() {
        assertEquals(ConnectUi(), ConnectUi().withNetwork(phone = false, enabled = true, others = emptyList()))
    }
}
