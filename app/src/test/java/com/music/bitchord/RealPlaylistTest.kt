package com.music.bitchord

import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.data.spotify.realPlaylists
import dev.auden.library.LibraryKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RealPlaylistTest {
    private fun list(id: String, kind: String) = LocalPlaylist(id, id, emptyList(), kind = kind)

    @Test
    fun albumIsNotARealPlaylist() {
        assertFalse(list("a", LibraryKind.ALBUM).isRealPlaylist)
        assertTrue(list("a", LibraryKind.ALBUM).isAlbum)
        assertTrue(list("p", LibraryKind.PLAYLIST).isRealPlaylist)
    }

    @Test
    fun mixedLibraryListsOnlyThePlaylistsInThePicker() {
        val library = (1..4).map { list("p$it", LibraryKind.PLAYLIST) } + (1..30).map { list("a$it", LibraryKind.ALBUM) }
        val picker = library.shuffled().realPlaylists()
        assertEquals(4, picker.size)
        assertTrue(picker.all { it.id.startsWith("p") })
    }

    @Test
    fun kindIsReadFromTheSourceWhenSaved() {
        assertEquals(LibraryKind.ALBUM, LibraryKind.of("deezer:album:123"))
        assertEquals(LibraryKind.PLAYLIST, LibraryKind.of(null))
    }
}
