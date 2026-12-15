package dev.auden.library

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.SongSort
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.ui.screens.sortedForDetail
import org.junit.Assert.assertEquals
import org.junit.Test

/** "Date added" on a playlist is when a song went into it, not its file's date (issues #30, #31, #32). */
class PlaylistDateAddedTest {

    private fun song(id: String, fileAdded: Long? = null) =
        Song(videoId = id, title = id, artist = "x", albumName = null, thumbnailUrl = null, localDateAddedSeconds = fileAdded)

    private fun List<Song>.ids() = map { it.videoId }

    @Test
    fun `a song added last is newest even when its file is the oldest`() {
        // b and c were downloaded long before a, but added to the playlist after it.
        val songs = listOf(song("a", fileAdded = 300), song("b", fileAdded = 100), song("c", fileAdded = 200))
        val dates = mapOf("a" to 1_000L, "b" to 2_000L, "c" to 3_000L)
        val key = { _: Int, s: Song -> dates[s.videoId] ?: 0L }

        assertEquals(listOf("c", "b", "a"), songs.sortedForDetail(SongSort.DATE_ADDED_DESC, key).ids())
        assertEquals(listOf("a", "b", "c"), songs.sortedForDetail(SongSort.DATE_ADDED_ASC, key).ids())
    }

    @Test
    fun `a reordered playlist still sorts by when each song went in`() {
        val dates = mapOf("a" to 1_000L, "b" to 2_000L, "c" to 3_000L)
        val reordered = listOf(song("c"), song("a"), song("b"))
        val key = { _: Int, s: Song -> dates[s.videoId] ?: 0L }

        assertEquals(listOf("c", "b", "a"), reordered.sortedForDetail(SongSort.DATE_ADDED_DESC, key).ids())
    }

    @Test
    fun `songs with no recorded date are the oldest, in their place`() {
        val songs = listOf(song("old1"), song("old2"), song("new"))
        val dates = mapOf("new" to 5_000L)
        val key = { _: Int, s: Song -> dates[s.videoId] ?: 0L }

        assertEquals(listOf("old1", "old2", "new"), songs.sortedForDetail(SongSort.DATE_ADDED_ASC, key).ids())
        assertEquals(listOf("new", "old2", "old1"), songs.sortedForDetail(SongSort.DATE_ADDED_DESC, key).ids())
    }

    @Test
    fun `a device playlist sorts by its own order, Liked newest first`() {
        // The last song added has the oldest file.
        val songs = listOf(song("a", fileAdded = 300), song("b", fileAdded = 200), song("c", fileAdded = 100))

        assertEquals(listOf("c", "b", "a"), songs.sortedForDetail(SongSort.DATE_ADDED_DESC, "local:offline:p1").ids())
        assertEquals(listOf("a", "b", "c"), songs.sortedForDetail(SongSort.DATE_ADDED_ASC, "local:offline:p1").ids())
        // Liked is stored newest first.
        assertEquals(listOf("a", "b", "c"), songs.sortedForDetail(SongSort.DATE_ADDED_DESC, "local:offline:liked").ids())
    }

    @Test
    fun `any other page still reads the file dates`() {
        val songs = listOf(song("a", fileAdded = 100), song("b", fileAdded = 300), song("c", fileAdded = 200))

        assertEquals(listOf("b", "c", "a"), songs.sortedForDetail(SongSort.DATE_ADDED_DESC, "local:downloads").ids())
    }

    @Test
    fun `dates are kept through reorders and removals, and given once to what is new`() {
        val before = LocalPlaylist(
            id = "p",
            title = "Mix",
            songs = listOf(song("a"), song("b"), song("old")),
            songsAddedAt = mapOf("a" to 10L, "b" to 20L),
        )
        val after = before.copy(songs = listOf(song("b"), song("new"), song("old"))).datedAgainst(before, now = 99L)

        assertEquals(mapOf("b" to 20L, "new" to 99L), after.songsAddedAt)
    }

    @Test
    fun `a date the playlist already gives a new song is kept`() {
        val before = LocalPlaylist(id = "p", title = "Mix", songs = listOf(song("a")), songsAddedAt = mapOf("a" to 10L))
        val swapped = before.copy(songs = listOf(song("a2")), songsAddedAt = mapOf("a2" to 10L)).datedAgainst(before, now = 99L)

        assertEquals(mapOf("a2" to 10L), swapped.songsAddedAt)
    }
}
