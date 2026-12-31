package dev.auden.profile

import com.music.bitchord.data.isOwnNetworkHost
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What offline mode still lets a request reach: the listener's own network, and nothing of the internet. */
class OwnNetworkHostTest {
    @Test
    fun `the home network is reachable`() {
        listOf("localhost", "nas", "nas.local", "music.lan", "192.168.1.4", "10.0.0.9", "172.20.0.1", "127.0.0.1", "::1", "fd00::2")
            .forEach { assertTrue(it, isOwnNetworkHost(it)) }
    }

    @Test
    fun `the internet is not`() {
        listOf("music.youtube.com", "8.8.8.8", "172.32.0.1", "192.169.1.1", "local.example.com", "2606:4700::1111", "")
            .forEach { assertFalse(it, isOwnNetworkHost(it)) }
    }
}
