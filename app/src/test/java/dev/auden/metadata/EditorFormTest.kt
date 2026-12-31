package dev.auden.metadata

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EditorFormTest {
    private val song = SongForm(title = "Blue", artist = "Joni", cover = "a")
    private val tagged = song.copy(albumArtist = "Joni Mitchell", year = "1971", genre = "Folk")

    private fun row(form: SongForm) = editRow(tagged, form, null, "key", "content://1", now = 1)

    private fun choices(
        form: SongForm,
        stored: SongForm? = null,
        newCover: Boolean = false,
        hasFile: Boolean = true,
        storedInFile: Boolean = false,
    ) = saveChoices(form, row(form), stored?.let(::row), newCover, hasFile, storedInFile)

    @Test
    fun `late tags fill what was not touched and leave what was`() {
        val fields = EditorFields(song)
        fields.type(SongField.TITLE, "Blue (live)")
        fields.type(SongField.GENRE, "Jazz")
        fields.settle(tagged)
        assertEquals("Blue (live)", fields[SongField.TITLE])
        assertEquals("Jazz", fields[SongField.GENRE])
        assertEquals("1971", fields[SongField.YEAR])
        assertEquals("Joni Mitchell", fields[SongField.ALBUM_ARTIST])
    }

    @Test
    fun `a field emptied by hand stays empty when the tags arrive`() {
        val fields = EditorFields(song)
        fields.type(SongField.ARTIST, "")
        fields.settle(tagged)
        assertEquals("", fields[SongField.ARTIST])
    }

    @Test
    fun `what says the same is not a touch`() {
        val fields = EditorFields(song)
        fields.type(SongField.TITLE, "Blue")
        fields.type(SongField.YEAR, "abc")
        assertEquals(emptySet<SongField>(), fields.touched)
        fields.settle(tagged)
        assertEquals(tagged, fields.form)
    }

    @Test
    fun `nothing changed offers nothing`() {
        assertEquals(SaveChoices(), choices(tagged))
        assertNull(row(tagged))
    }

    @Test
    fun `a change can be saved either way, or only in Auden without a file`() {
        val changed = tagged.copy(title = "Green")
        assertEquals(SaveChoices(onlyAuden = true, inFile = true), choices(changed))
        assertEquals(SaveChoices(onlyAuden = true), choices(changed, hasFile = false))
    }

    @Test
    fun `a stored edit can still be written into the file, unless the file says it`() {
        val changed = tagged.copy(title = "Green")
        assertEquals(SaveChoices(inFile = true), choices(changed, stored = changed))
        assertEquals(SaveChoices(), choices(changed, stored = changed, storedInFile = true))
    }

    @Test
    fun `going back to the original only changes Auden`() {
        assertEquals(SaveChoices(onlyAuden = true), choices(tagged, stored = tagged.copy(title = "Green")))
    }

    @Test
    fun `a picked cover counts, and a song with no name saves nowhere`() {
        assertEquals(SaveChoices(onlyAuden = true, inFile = true), choices(tagged, newCover = true))
        assertEquals(SaveChoices(), choices(tagged.copy(title = " "), newCover = true))
    }

    @Test
    fun `the best match is the one called the same`() {
        fun match(id: String, title: String) = Song(videoId = id, title = title, artist = "x", thumbnailUrl = null)
        val matches = listOf(match("1", "Blue Train"), match("2", "blue"))
        assertEquals("2", bestMatch(matches, "Blue ")?.videoId)
        assertEquals("1", bestMatch(matches, "Red")?.videoId)
        assertNull(bestMatch(emptyList(), "Blue"))
    }
}
