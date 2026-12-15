package com.music.bitchord

import com.music.bitchord.BuildConfig
import com.music.bitchord.data.Http
import com.music.bitchord.data.webdav.WebDavConfig
import com.music.bitchord.data.sources.addon.cleartextAddonRefusal
import com.music.bitchord.data.sources.cleartextPermitted
import com.music.bitchord.data.sources.isLocalNetworkHost
import okhttp3.Dns
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ProtocolException
import java.net.Proxy
import java.util.concurrent.atomic.AtomicInteger

class CleartextSourceTest {

    @Test
    fun `plain-HTTP addons outside the local network get an actionable refusal`() {
        val refusal = cleartextAddonRefusal("http://192.168.1.10:8080", cleartextAllowed = false)
        assertNotNull(refusal)
        assertTrue(refusal!!.contains("local network"))
        assertNull(cleartextAddonRefusal("https://addon.example", cleartextAllowed = false))
    }

    @Test
    fun `debug builds still allow local HTTP addon development`() {
        assertNull(cleartextAddonRefusal("http://127.0.0.1:8080", cleartextAllowed = true))
    }

    @Test
    fun `release builds refuse plain-HTTP WebDAV`() {
        val refusal = WebDavConfig.cleartextRefusal("http://dav.local", cleartextAllowed = false)
        assertNotNull(refusal)
        assertTrue(refusal!!.contains("local network"))
        assertNull(WebDavConfig.cleartextRefusal("https://dav.example", cleartextAllowed = false))
        assertNull(WebDavConfig.cleartextRefusal("http://dav.local", cleartextAllowed = true))
    }

    @Test
    fun `prod permits plain HTTP only for loopback and supported local addresses`() {
        listOf(
            "localhost", "nas.local", "NAS.LOCAL.", "127.0.0.1", "127.9.8.7", "::1", "[::1]",
            "10.0.0.5", "172.20.3.4", "192.168.1.10", "100.101.102.103", "fd12:3456::1",
        ).forEach { assertTrue(it, isLocalNetworkHost(it)) }
        listOf(
            "addon.example", "8.8.8.8", "172.32.0.1", "169.254.169.254", "fe80::1",
            "0.0.0.0", "fec0::1", "100.128.0.1", "local", "evil.local.example.com",
        ).forEach { assertFalse(it, isLocalNetworkHost(it)) }
    }

    @Test
    fun `every flavor refuses public plain HTTP and allows the local network`() {
        assertFalse(cleartextPermitted("http://addon.example/manifest.json"))
        assertFalse(cleartextPermitted("http://8.8.8.8:8080/"))
        assertTrue(cleartextPermitted("http://192.168.1.10:8080/"))
        assertTrue(cleartextPermitted("http://nas.local/music"))
    }

    @Test
    fun `the shared transport applies the policy to a redirect hop`() {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse().setResponseCode(302)
                    .setHeader("Location", "http://public.example:${server.port}/private"),
            )
            val previousPolicy = Http.cleartextAllowed
            Http.cleartextAllowed = { url -> cleartextPermitted(url) }
            try {
                val client = Http.transportClient.newBuilder().proxy(Proxy.NO_PROXY).dns { host ->
                    if (host == "public.example") listOf(InetAddress.getLoopbackAddress()) else Dns.SYSTEM.lookup(host)
                }.build()
                val error = runCatching {
                    client.newCall(Request.Builder().url(server.url("/start")).build()).execute().use { }
                }.exceptionOrNull()
                assertTrue(error is ProtocolException)
                assertEquals(1, server.requestCount)
            } finally {
                Http.cleartextAllowed = previousPolicy
            }
        }
    }

    @Test
    fun `shared transport blocks a public cleartext redirect before dispatch`() {
        MockWebServer().use { server ->
            server.enqueue(
                MockResponse().setResponseCode(302)
                    .setHeader("Location", "http://public.example:${server.port}/private"),
            )
            val previousPolicy = Http.cleartextAllowed
            val publicLookups = AtomicInteger()
            Http.cleartextAllowed = { url -> url.contains("localhost") }
            try {
                val client = Http.transportClient.newBuilder().proxy(Proxy.NO_PROXY).dns { host ->
                    if (host == "public.example") {
                        publicLookups.incrementAndGet()
                        listOf(InetAddress.getLoopbackAddress())
                    } else {
                        Dns.SYSTEM.lookup(host)
                    }
                }.build()
                val error = runCatching {
                    client.newCall(Request.Builder().url(server.url("/start")).build()).execute().use { }
                }.exceptionOrNull()
                assertTrue(error is ProtocolException)
                assertNotNull(server.takeRequest())
                assertEquals(1, server.requestCount)
                assertEquals(1, publicLookups.get())
            } finally {
                Http.cleartextAllowed = previousPolicy
            }
        }
    }
}
