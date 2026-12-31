package com.music.bitchord.data.stats

import com.music.bitchord.data.model.Song
import dev.auden.metadata.SongEdit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class EditedTotalsTest {

    private fun song(id: String, artist: String, album: String?, ms: Long, plays: Int) =
        RankedSong(Song(videoId = id, title = id, artist = artist, thumbnailUrl = null, albumName = album), ms, plays)

    private fun entry(title: String, subtitle: String?, ms: Long, plays: Int, page: String? = null) =
        RankedEntry(title, subtitle, null, page, ms, plays)

    private val summary = ReplaySummary(
        period = ReplayPeriod.ALL_TIME,
        label = "",
        totalMs = 600,
        totalPlays = 6,
        songs = listOf(
            song("a", "Misspelt", "Wrong", 300, 3),
            song("b", "Misspelt", "Wrong", 100, 1),
            song("c", "Other & Guest", "Third", 200, 2),
        ),
        artists = listOf(entry("Misspelt", null, 400, 4), entry("Other", null, 200, 2)),
        albums = listOf(entry("Wrong", "Misspelt", 400, 4), entry("Third", "Other & Guest", 200, 2, page = "page")),
        genres = emptyList(),
        hourOfDay = emptyList(),
        busiestDay = null,
        busiestDayMs = 0,
        distinctSongs = 3,
        distinctArtists = 2,
        distinctAlbums = 2,
        since = null,
    )

    private fun under(vararg edits: Pair<String, SongEdit>) =
        summary.underEditedNames(editOf = { mapOf(*edits)[it.videoId] })

    private fun List<RankedEntry>.read() = map { Triple(it.title, it.ms, it.plays) }

    @Test
    fun `with nothing edited the summary is the same one`() {
        assertSame(summary, under())
        assertSame(summary, under("a" to SongEdit(title = "Renamed")))
    }

    @Test
    fun `one song renamed takes its own listening to the new artist`() {
        val edited = under("b" to SongEdit(artist = "Right"))

        assertEquals(
            listOf(Triple("Misspelt", 300L, 3), Triple("Other", 200L, 2), Triple("Right", 100L, 1)),
            edited.artists.read(),
        )
        assertEquals(3, edited.distinctArtists)
        assertEquals(600, edited.totalMs)
    }

    @Test
    fun `every song renamed leaves no row under the old name`() {
        val edited = under("a" to SongEdit(artist = "Other"), "b" to SongEdit(artist = "Other"))

        assertEquals(listOf(Triple("Other", 600L, 6)), edited.artists.read())
        assertEquals(1, edited.distinctArtists)
    }

    @Test
    fun `an edited album moves the listening, and the old page is not carried to a new name`() {
        val edited = under("c" to SongEdit(album = "Wrong Two"))

        assertEquals(listOf("Wrong", "Wrong Two"), edited.albums.map { it.title })
        assertEquals(null, edited.albums.last().browseId)
        // The lead artist did not change, so the artist chart is as it was.
        assertEquals(summary.artists, edited.artists)
    }

    @Test
    fun `a cleared album leaves the album chart`() {
        val edited = under("c" to SongEdit(album = ""))

        assertEquals(listOf(Triple("Wrong", 400L, 4)), edited.albums.read())
        assertEquals(1, edited.distinctAlbums)
    }
}
