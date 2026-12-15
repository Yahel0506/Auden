package dev.auden.library

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.LocalPlaylist
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryCoverStoreTest {
    private fun song(id: String, thumb: String?) = Song(videoId = id, title = id, artist = "a", thumbnailUrl = thumb)

    @Test
    fun theLibraryAsksForEveryCoverItShowsOnce() {
        val a = "https://lh3.googleusercontent.com/abc=w544-h544-l90-rj"
        val b = "https://i.ytimg.com/vi/aaaaaaaaaaa/hqdefault.jpg"
        val playlist = LocalPlaylist("1", "P", listOf(song("1", b), song("2", "https://i.ytimg.com/vi/bbbbbbbbbbb/hqdefault.jpg")), coverUrl = a)
        val wanted = LibraryCoverStore.wanted(
            listOf(playlist),
            artistCovers = listOf("https://lh3.googleusercontent.com/abc=w226-h226"),
            recentCovers = listOf(b),
        )
        // The artist's picture is the playlist's at another size: one cover, not two.
        assertEquals(3, wanted.size)
        assertTrue(wanted.keys.any { it.startsWith("g:") })
        assertTrue(wanted.keys.contains("yt:aaaaaaaaaaa"))
    }

    @Test
    fun deviceFilesAreNotFetched() {
        val playlist = LocalPlaylist("1", "P", listOf(song("1", "content://media/x")), coverUrl = "file:///a.jpg")
        assertTrue(LibraryCoverStore.wanted(listOf(playlist), emptyList(), emptyList()).isEmpty())
    }
}
