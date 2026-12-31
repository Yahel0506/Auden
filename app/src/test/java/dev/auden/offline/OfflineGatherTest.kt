package dev.auden.offline

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineGatherTest {
    private fun song(id: String, title: String = id) = Song(id, title, "Artist", null)

    @Test
    fun `the cache counts in Streaming mode`() {
        val here = OfflineSearch.gatherHere(true, listOf(song("d")), listOf(song("l")), listOf(song("c")))
        assertEquals(listOf("d", "l", "c"), here.songs.map { it.first.videoId })
        assertEquals(setOf("d", "l", "c"), here.ids)
    }

    @Test
    fun `a song only in the cache is not part of Local mode`() {
        val here = OfflineSearch.gatherHere(false, listOf(song("d")), listOf(song("l")), listOf(song("c")))
        assertEquals(listOf("d", "l"), here.songs.map { it.first.videoId })
        assertFalse("c" in here.ids)
    }

    @Test
    fun `a song downloaded and cached is still there in Local mode`() {
        val here = OfflineSearch.gatherHere(false, listOf(song("a")), emptyList(), listOf(song("a")))
        assertEquals(listOf("a"), here.songs.map { it.first.videoId })
        assertTrue("a" in here.ids)
    }

    @Test
    fun `one song in two places is listed once, from the first, with both ids`() {
        val here = OfflineSearch.gatherHere(true, listOf(song("d", "Café")), emptyList(), listOf(song("c", "cafe")))
        assertEquals(listOf("d" to OfflineSearch.Where.DOWNLOADS), here.songs.map { it.first.videoId to it.second })
        assertEquals(setOf("d", "c"), here.ids)
    }
}
