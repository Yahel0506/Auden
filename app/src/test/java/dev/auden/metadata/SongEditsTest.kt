package dev.auden.metadata

import dev.auden.metadata.tags.TagChanges
import dev.auden.metadata.tags.ReadTags
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.ShownMetadata
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class SongEditsTest {

    private val song = Song(videoId = "abc", title = "Title", artist = "Artist", thumbnailUrl = "http://cover", albumName = "Album")
    private val original = SongForm.of(song, albumArtist = null, genre = null, year = null, disc = null)

    @After fun clear() = SongEdits.publish(emptyList())

    @Test
    fun `an edit shows and the song itself is not changed`() {
        SongEdits.publish(listOf(KeyedSongEdit("abc", null, SongEdit(title = "Mine", trackNumber = 4))))

        val shown = song.edited()

        assertEquals("Mine", shown.title)
        assertEquals(4, shown.trackNumber)
        assertEquals("Artist", shown.artist)
        assertEquals("Title", song.title)
    }

    @Test
    fun `an empty field clears and an untouched one stays`() {
        val shown = song.with(SongEdit(title = "", album = "", cover = "file:///c.jpg"))

        assertEquals("Title", shown.title)
        assertNull(shown.albumName)
        assertEquals("file:///c.jpg", shown.thumbnailUrl)
    }

    @Test
    fun `a song with no edit is itself`() {
        assertSame(song, song.edited())
    }

    @Test
    fun `a local file is found by its uri as well`() {
        SongEdits.publish(listOf(KeyedSongEdit("content://media/1", "content://media/1", SongEdit(title = "Local"))))

        assertEquals("Local", SongEdits.of("somethingElse", "content://media/1")?.title)
    }

    @Test
    fun `only what differs is stored`() {
        val row = editRow(original, original.with(SongField.ARTIST, "Other ").with(SongField.YEAR, "19x99"), null, "abc", null)!!

        assertEquals("Other", row.artist)
        assertEquals(1999, row.year)
        assertNull(row.title)
        assertNull(row.album)
    }

    @Test
    fun `nothing changed stores nothing`() {
        assertNull(editRow(original, original, null, "abc", null))
        assertNull(editRow(original, original.copy(title = "  "), null, "abc", null))
    }

    @Test
    fun `clearing is stored as cleared`() {
        val tagged = original.copy(year = "2001")

        val row = editRow(tagged, tagged.copy(year = "", album = ""), null, "abc", null)!!

        assertEquals(0, row.year)
        assertEquals("", row.album)
    }

    @Test
    fun `suggestions are distinct, closest first and not what is already typed`() {
        val matches = listOf("Other Blue", "Blue", "Blue Train", "blue train", "Kind of Blue")
            .map { Song(videoId = it, title = it, artist = "A", thumbnailUrl = null) }

        assertEquals(
            listOf("Blue Train", "Other Blue", "Kind of Blue"),
            fieldSuggestions(matches, SongField.TITLE, "Blue"),
        )
        assertEquals(emptyList<String>(), fieldSuggestions(matches, SongField.YEAR, ""))
    }

    @Test
    fun `filling everything keeps what the match does not say`() {
        val match = Song(videoId = "m", title = "Real title", artist = "Real artist", thumbnailUrl = null)

        val filled = original.filledFrom(match)

        assertEquals("Real title", filled.title)
        assertEquals("Album", filled.album)
        assertEquals("Real title Real artist", suggestionQuery(filled))
    }

    @Test
    fun `what a player item shows follows the edit and keeps what it does not change`() {
        val original = ShownMetadata("Title", "Artist", "Album", "http://cover")

        assertEquals(
            ShownMetadata("Mine", "Artist", null, "http://cover"),
            original.edited(SongEdit(title = "Mine", album = "")),
        )
        assertEquals(original, original.edited(null))
    }

    @Test
    fun `a file read by its name keeps what the other half of the name said`() {
        val shown = original.copy(title = "Song", artist = "Someone", track = "4")
        val untagged = ReadTags()

        val asked = TagChanges(title = "Renamed").keeping(untagged, shown)

        assertEquals("Renamed", asked.title)
        assertEquals("Someone", asked.artist)
        assertEquals(4, asked.track)
        // Nothing is made up: not for a tagged file, an unknown artist, or a change that leaves names alone.
        assertNull(TagChanges(title = "Renamed").keeping(ReadTags(artist = "Tagged", track = 1), shown).artist)
        assertNull(TagChanges(title = "Renamed").keeping(untagged, shown.copy(artist = "Unknown Artist")).artist)
        assertNull(TagChanges(album = "A").keeping(untagged, shown).title)
    }
}
