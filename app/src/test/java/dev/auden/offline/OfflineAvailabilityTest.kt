package dev.auden.offline

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

class OfflineAvailabilityTest {
    private fun song(id: String, title: String = id, uri: String? = null) =
        Song(videoId = id, title = title, artist = "Nsqk", thumbnailUrl = null, localUri = uri)

    @Test
    fun aStreamedSongTiedToAFileOnTheDeviceIsHere() {
        val streamed = song("yt1", "Hombre De Bien")
        // Nothing in the ids (the file is Local music, with an id of its own), but the file is that song by what it is.
        assertEquals(true, OfflineSearch.isHere(streamed, emptySet()) { it.title == "Hombre De Bien" })
        assertEquals(false, OfflineSearch.isHere(song("yt2", "Otra"), emptySet()) { it.title == "Hombre De Bien" })
    }

    @Test
    fun itsOwnFileOrAKnownIdIsHereWithoutAsking() {
        assertEquals(true, OfflineSearch.isHere(song("a", uri = "content://a"), emptySet()) { false })
        assertEquals(true, OfflineSearch.isHere(song("b"), setOf("b")) { false })
        assertEquals(false, OfflineSearch.isHere(song("c"), setOf("b")) { false })
    }

    @Test
    fun `an empty list is not one with nothing to play here`() {
        assertEquals(true, OfflineSearch.offersHere(emptyList(), emptySet()) { false })
        assertEquals(false, OfflineSearch.offersHere(listOf(song("yt3", "Streamed")), emptySet()) { false })
    }
}
