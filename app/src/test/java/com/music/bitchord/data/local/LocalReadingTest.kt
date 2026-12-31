package com.music.bitchord.data.local

import com.music.bitchord.data.ArtistSplitter
import dev.auden.library.db.TrackEntity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalReadingTest {
    @After
    fun reset() {
        LocalSortNames.ignoreArticles = false
    }

    @Test
    fun aFileNameSaysArtistTitleAndNumber() {
        assertEquals(NamedSong("Title", "Artist", null), LocalFileNames.parse("Artist - Title"))
        assertEquals(NamedSong("Title", null, 3), LocalFileNames.parse("03 - Title"))
        assertEquals(NamedSong("Title", null, 3), LocalFileNames.parse("3. Title"))
        assertEquals(NamedSong("Title", null, 7), LocalFileNames.parse("07 Title"))
        assertEquals(NamedSong("Title", "Artist", 12), LocalFileNames.parse("12 - Artist - Title"))
        assertEquals(NamedSong("Title", null, 2), LocalFileNames.parse("1-02 Title"))
        assertEquals(NamedSong("Title", "Artist", null), LocalFileNames.parse("Artist_-_Title"))
        assertEquals(NamedSong("Title - Live", "Artist", null), LocalFileNames.parse("Artist - Title - Live"))
    }

    @Test
    fun numbersAndDashesThatAreTheNameStayInIt() {
        for (name in listOf("99 Luftballons", "3.14", "2Pac", "1999", "Jay-Z", "Twenty-One")) {
            assertEquals(name, NamedSong(name, null, null), LocalFileNames.parse(name))
        }
        assertEquals(NamedSong("In Da Club", "50 Cent", null), LocalFileNames.parse("50 Cent - In Da Club"))
    }

    @Test
    fun articlesAreIgnoredOnlyWhenAsked() {
        assertEquals("The Cure", LocalSortNames.of("The Cure"))
        LocalSortNames.ignoreArticles = true
        assertEquals("Cure", LocalSortNames.of("The Cure"))
        assertEquals("Tri", LocalSortNames.of("El Tri"))
        assertEquals("Ley", LocalSortNames.of("La Ley"))
        assertEquals("Bunkers", LocalSortNames.of("Los Bunkers"))
        assertEquals("The", LocalSortNames.of("The"))
        assertEquals("Die Young", LocalSortNames.of("Die Young"))
        assertEquals("Lana", LocalSortNames.of("Lana"))
    }

    @Test
    fun namesWithASlashOrAPlusSurviveTheirSeparators() {
        val all = ArtistSplitter.DEFAULT_SEPARATORS + listOf("/", "+")
        assertEquals(listOf("AC/DC"), ArtistSplitter.split("AC/DC", all))
        assertEquals(listOf("Florence + The Machine"), ArtistSplitter.split("Florence + The Machine", all))
        assertEquals(listOf("Ana", "Luis"), ArtistSplitter.split("Ana/Luis", all))
        assertEquals(listOf("Ana/Luis"), ArtistSplitter.split("Ana/Luis", ArtistSplitter.DEFAULT_SEPARATORS))
    }

    @Test
    fun aLeftOutFileIsNotOfferedButItsStreamedSongStays() {
        val rows = listOf(
            TrackEntity(id = 1, localUri = "content://1", title = "file only", artist = "a"),
            TrackEntity(id = 2, localUri = "content://2", videoId = "abcdefghijk", path = "/p", title = "both", artist = "a"),
            TrackEntity(id = 3, localUri = "content://3", title = "shown", artist = "a"),
        )
        val offered = rows.withoutLeftOut(setOf("content://1", "content://2"))
        assertEquals(listOf(2L, 3L), offered.map { it.id })
        assertEquals(null, offered.first().localUri)
        assertEquals(null, offered.first().path)
    }
}
