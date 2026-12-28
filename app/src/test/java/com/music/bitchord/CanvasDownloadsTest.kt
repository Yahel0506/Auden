package com.music.bitchord

import com.music.bitchord.data.canvas.CanvasSource
import com.music.bitchord.data.canvas.ClipKind
import com.music.bitchord.data.canvas.ClipSlot
import com.music.bitchord.data.canvas.HlsClip
import com.music.bitchord.data.canvas.SavedClip
import com.music.bitchord.data.canvas.SongClips
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CanvasDownloadsTest {

    private val master = """
        #EXTM3U
        #EXT-X-STREAM-INF:AVERAGE-BANDWIDTH=9000000,BANDWIDTH=12000000,CODECS="hvc1.2.4.L150",RESOLUTION=2048x2732
        tall/2048.m3u8
        #EXT-X-STREAM-INF:AVERAGE-BANDWIDTH=2800000,BANDWIDTH=3000000,CODECS="hvc1.2.4.L120",RESOLUTION=1080x1440
        tall/1080-hevc.m3u8
        #EXT-X-STREAM-INF:AVERAGE-BANDWIDTH=4000000,BANDWIDTH=5000000,CODECS="avc1.640028",RESOLUTION=1080x1440
        tall/1080.m3u8
        #EXT-X-STREAM-INF:AVERAGE-BANDWIDTH=900000,BANDWIDTH=1000000,CODECS="avc1.64001f",RESOLUTION=486x648
        tall/486.m3u8
        #EXT-X-I-FRAME-STREAM-INF:BANDWIDTH=100,URI="tall/i.m3u8"
    """.trimIndent()

    @Test
    fun theRenditionKept_isTheSharpestForAPhone_inH264() {
        val variants = HlsClip.variants(master)
        assertEquals(4, variants.size)
        assertEquals(5_000_000L, variants[2].bandwidth)
        assertEquals("tall/1080.m3u8", HlsClip.choose(variants)?.uri)
        assertEquals("without H.264, what there is", "tall/1080-hevc.m3u8", HlsClip.choose(variants.filter { "avc1" !in it.codecs })?.uri)
        assertEquals("only too large ones", "tall/2048.m3u8", HlsClip.choose(variants.take(1))?.uri)
    }

    @Test
    fun aRendition_isSavedOnceForEachFile_andKeepsItsRanges() {
        val playlist = """
            #EXTM3U
            #EXT-X-MAP:URI="clip.mp4",BYTERANGE="900@0"
            #EXTINF:5.0,
            #EXT-X-BYTERANGE:1000@900
            clip.mp4
            #EXTINF:5.0,
            #EXT-X-BYTERANGE:1200@1900
            clip.mp4
            #EXT-X-ENDLIST
        """.trimIndent()
        assertTrue(HlsClip.variants(playlist).isEmpty())
        assertNull(HlsClip.choose(emptyList()))
        assertEquals(listOf("clip.mp4"), HlsClip.files(playlist))
        val local = HlsClip.localized(playlist, mapOf("clip.mp4" to "part-0.mp4"))
        assertEquals(playlist.replace("clip.mp4", "part-0.mp4"), local)
        assertFalse(HlsClip.isEncrypted(playlist))
        assertTrue(HlsClip.isEncrypted("#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"k\""))
    }

    @Test
    fun aSavedClip_neverTakesThePlaceOfAPreferredOneNobodyLookedFor() {
        val canvas = SavedClip("k", "clip.mp4", "https://x/c.mp4", CanvasSource.SPOTIFY)
        val order = listOf(ClipKind.COVER, ClipKind.VIDEO)
        val song = SongClips("A", "X", video = ClipSlot(clip = canvas))
        assertNull("a cover may exist", song.choose(order, settledOnly = true))
        assertEquals("offline, it is what there is", canvas, song.choose(order, settledOnly = false))
        assertEquals("there is no cover", canvas, song.copy(cover = ClipSlot(none = true)).choose(order, settledOnly = true))
        assertEquals(canvas, song.choose(order.reversed(), settledOnly = true))
        assertNull("Canvas turned off", song.choose(listOf(ClipKind.COVER), settledOnly = false))
    }
}
