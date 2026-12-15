package com.music.bitchord

import com.music.bitchord.data.webdav.WebDavAuth
import com.music.bitchord.data.webdav.update
import com.music.bitchord.playback.webDavPlaybackHeaders
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** The WebDAV credential follows the server's origin and nothing written into a URL. */
class WebDavPlaybackAuthTest {

    private val basic = "Basic dXNlcjpwYXNz"

    @Before
    fun configure() {
        WebDavAuth.update("https://cloud.example.com/music", "user", "pass")
    }

    @After
    fun reset() {
        WebDavAuth.update("", "", "")
    }

    @Test
    fun `the configured origin gets the credential`() {
        val headers = webDavPlaybackHeaders("https://cloud.example.com/music/a.mp3", emptyMap())
        assertEquals(basic, headers?.get("Authorization"))
        // The default port is the same origin as the explicit one.
        assertEquals(
            basic,
            webDavPlaybackHeaders("https://CLOUD.example.com:443/music/a.mp3", emptyMap())?.get("Authorization"),
        )
    }

    @Test
    fun `another host, port or scheme gets nothing`() {
        listOf(
            "https://other.example.com/music/a.mp3",
            "https://cloud.example.com:8443/music/a.mp3",
            "http://cloud.example.com/music/a.mp3",
            "https://cloud.example.com.evil.example/music/a.mp3",
            "https://evil.example/@cloud.example.com/a.mp3",
            "bitchord://watch?v=abc",
            "not a url",
        ).forEach { assertNull(it, webDavPlaybackHeaders(it, emptyMap())) }
    }

    @Test
    fun `a fragment or marker in the URL does not ask for the credential`() {
        listOf(
            "https://other.example.com/a.mp3#auden-webdav-auth-v1",
            "https://other.example.com/a.mp3?auth=webdav",
            "https://other.example.com/a.mp3#cloud.example.com",
        ).forEach { assertNull(it, webDavPlaybackHeaders(it, emptyMap())) }
    }

    @Test
    fun `a request with its own credential keeps it`() {
        assertNull(
            webDavPlaybackHeaders("https://cloud.example.com/a.mp3", mapOf("Authorization" to "Bearer x")),
        )
    }

    @Test
    fun `nothing is attached when no server is configured`() {
        WebDavAuth.update("", "", "")
        assertNull(webDavPlaybackHeaders("https://cloud.example.com/a.mp3", emptyMap()))
    }
}
