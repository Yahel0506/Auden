package dev.auden.connect.ui

import com.music.bitchord.ui.player.ConnectUi
import com.music.bitchord.ui.player.withComputers
import dev.auden.connect.link.LinkedComputer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectComputersTest {
    private val away = LinkedComputer("a", "Desk", online = false)

    @Test
    fun aPhoneWithNoComputerOffersToLinkOne() {
        assertTrue(ConnectUi().withComputers(phone = true, enabled = true, computers = emptyList()).offerLink)
    }

    @Test
    fun linkedComputersThatAreAwayAreSaidToBe() {
        assertTrue(ConnectUi().withComputers(phone = true, enabled = true, computers = listOf(away)).computersOffline)
        assertFalse(ConnectUi().withComputers(phone = true, enabled = false, computers = listOf(away)).computersOffline)
    }

    @Test
    fun otherPlatformsAreLeftAlone() {
        assertEquals(ConnectUi(), ConnectUi().withComputers(phone = false, enabled = true, computers = emptyList()))
    }
}
