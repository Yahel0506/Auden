package dev.auden.profile

import com.music.bitchord.data.TrackedSockets
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What going offline by hand closes among the connections already open. */
class OfflineSocketsTest {

    @Test
    fun `a socket to this network stays open and one going nowhere known is closed`() {
        val loopback = InetAddress.getByName("127.0.0.1")
        ServerSocket(0, 1, loopback).use { server ->
            val home = TrackedSockets.createSocket()
            home.connect(InetSocketAddress(loopback, server.localPort))
            val dialing = TrackedSockets.createSocket()

            TrackedSockets.cutInternet()

            assertFalse(home.isClosed)
            assertTrue(dialing.isClosed)
            home.close()
        }
    }
}
