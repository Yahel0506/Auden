package dev.auden.library

import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryKindTest {
    @Test
    fun albumsAreReadOffEveryServicesAlbumId() {
        listOf("MPREb_x", "OLAK5uy_x", "VLMPREb_x", "VLOLAK5uy_x", "spotify:album:1", "apple:album:1", "tidal:album:1", "deezer:album:1")
            .forEach { assertEquals(it, LibraryKind.ALBUM, LibraryKind.of(it)) }
    }

    @Test
    fun everythingElseIsAPlaylist() {
        listOf("PL1", "VLPL1", "LM", "spotify:playlist:1", "apple:playlist:1", "tidal:playlist:1", "deezer:playlist:1", "", null)
            .forEach { assertEquals(it, LibraryKind.PLAYLIST, LibraryKind.of(it)) }
    }
}
