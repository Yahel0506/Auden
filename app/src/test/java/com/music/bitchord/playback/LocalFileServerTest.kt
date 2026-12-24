package com.music.bitchord.playback

import com.music.bitchord.playback.cast.LocalFileServer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL

class LocalFileServerTest {

    private val bytes = ByteArray(200_000) { (it % 251).toByte() }
    private val source = LocalFileServer.Source(bytes.size.toLong(), "audio/flac") { offset ->
        bytes.inputStream().apply { skip(offset) }
    }

    private fun request(url: String, range: String? = null) =
        (URL(url).openConnection() as HttpURLConnection).apply {
            range?.let { setRequestProperty("Range", it) }
        }

    @Test
    fun `a published file is served whole and in parts`() {
        val server = LocalFileServer()
        try {
            val url = server.publish(InetAddress.getByName("127.0.0.1"), "a", source)
            request(url).let {
                assertEquals(200, it.responseCode)
                assertEquals("audio/flac", it.contentType)
                assertArrayEquals(bytes, it.inputStream.readBytes())
            }
            request(url, "bytes=150000-").let {
                assertEquals(206, it.responseCode)
                assertEquals("bytes 150000-199999/200000", it.getHeaderField("Content-Range"))
                assertArrayEquals(bytes.copyOfRange(150_000, 200_000), it.inputStream.readBytes())
            }
            assertEquals(url, server.publish(InetAddress.getByName("127.0.0.1"), "a", source))
            assertEquals(404, request(url.substringBeforeLast('/') + "/other").responseCode)
        } finally {
            server.stop()
        }
    }

    @Test
    fun `ranges are read the way a player asks them`() {
        assertEquals(0L..99L, LocalFileServer.bytesAsked(null, 100))
        assertEquals(10L..19L, LocalFileServer.bytesAsked("bytes=10-19", 100))
        assertEquals(90L..99L, LocalFileServer.bytesAsked("bytes=-10", 100))
        assertEquals(50L..99L, LocalFileServer.bytesAsked("bytes=50-500", 100))
        assertNull(LocalFileServer.bytesAsked("bytes=100-", 100))
    }
}
