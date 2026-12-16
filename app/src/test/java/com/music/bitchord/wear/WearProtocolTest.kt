package com.music.bitchord.wear

import org.junit.Assert.assertEquals
import org.junit.Test

class WearProtocolTest {

    @Test
    fun `typed stream negotiation marks virtual URIs and preserves existing query and fragment`() {
        assertEquals(
            "bitchord://watch?v=track&manifest_reopen=dash&wear_stream_v2=1#part",
            WearProtocol.streamRequestUri("bitchord://watch?v=track&manifest_reopen=dash#part"),
        )
    }

    @Test
    fun `raw resolved media URLs keep legacy stream framing`() {
        assertEquals(
            "https://cdn.example.test/segment.m4s?sig=abc",
            WearProtocol.streamRequestUri("https://cdn.example.test/segment.m4s?sig=abc"),
        )
        assertEquals(false, WearProtocol.isTypedStreamRequest("https://cdn.example.test/segment.m4s?wear_stream_v2=1"))
    }

    @Test
    fun `manifest retry marker preserves virtual URI query and fragment`() {
        assertEquals(
            "bitchord://source?id=track&manifest_reopen=hls#part",
            WearProtocol.markedForManifestReopen("bitchord://source?id=track#part", "application/x-mpegURL"),
        )
        assertEquals(true, WearProtocol.hasManifestReopenMarker("bitchord://source?id=track&manifest_reopen=hls#part"))
    }
}
