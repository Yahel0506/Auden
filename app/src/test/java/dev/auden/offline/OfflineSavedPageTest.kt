package dev.auden.offline

import com.music.bitchord.data.model.ShelfItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OfflineSavedPageTest {
    private fun card(title: String, subtitle: String, id: String) =
        ShelfItem(title = title, subtitle = subtitle, thumbnailUrl = null, videoId = null, browseId = id)

    @Test
    fun anAlbumIsFoundByNameWhateverTheAccentsOrCase() {
        val cards = listOf(card("Mosca", "Nsqk", "album:mosca"), card("Otro", "X", "album:otro"))
        assertEquals("album:mosca", OfflineSearch.pickAlbum(cards, "MOSCA", "Nsqk"))
        assertNull(OfflineSearch.pickAlbum(cards, "Nada", "Nsqk"))
    }

    @Test
    fun twoAlbumsWithOneNameAreToldApartByTheirArtist() {
        val cards = listOf(card("Greatest Hits", "A", "album:a"), card("Greatest Hits", "B", "album:b"))
        assertEquals("album:b", OfflineSearch.pickAlbum(cards, "Greatest Hits", "B"))
        assertEquals("album:a", OfflineSearch.pickAlbum(cards, "Greatest Hits", "Nobody"))
    }

    @Test
    fun anArtistIsFoundByTheFirstOfItsCreditsThatHasAPage() {
        val cards = listOf(card("Nsqk", "", "artist:nsqk"))
        assertEquals("artist:nsqk", OfflineSearch.pickArtist(cards, "Nsqk"))
        assertEquals("artist:nsqk", OfflineSearch.pickArtist(cards, "Someone, Nsqk"))
        assertNull(OfflineSearch.pickArtist(cards, "Someone Else"))
    }
}
