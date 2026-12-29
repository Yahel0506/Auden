package dev.auden.library.folder

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SongFolderTest {
    private fun cover(vararg images: String, folder: String = "Folder", albums: Set<String> = setOf("Album")) =
        FolderCover.pick(images.toList(), folder) { albums }

    @Test
    fun theCoverIsTheOneNamedAsCoversAre() {
        assertEquals("cover.jpg", cover("IMG_1.jpg", "cover.jpg", "folder.jpg"))
        assertEquals("Folder.png", cover("booklet 01.jpg", "Folder.png"))
        assertEquals("Portada.jpeg", cover("Portada.jpeg", "x.jpg"))
        assertEquals("AlbumArt_{1234}_Large.jpg", cover("AlbumArtSmall.jpg", "AlbumArt_{1234}_Large.jpg"))
        assertEquals("the back of the booklet is not it", "front.jpg", cover("cover back.jpg", "front.jpg"))
    }

    @Test
    fun aPictureOfAnotherNameIsTheCoverOnlyOfAnAlbumsFolder() {
        assertEquals("Un Verano Sin Ti.webp", cover("a.jpg", "Un Verano Sin Ti.webp", albums = setOf("Un verano sin ti")))
        assertEquals("the folder's name", "Discovery.jpg", cover("a.jpg", "Discovery.jpg", folder = "Discovery", albums = emptySet()))
        assertEquals("the only one there", "scan.jpg", cover("scan.jpg"))
        assertNull("two, and nothing to choose by", cover("a.jpg", "b.jpg"))
        assertNull("music of all kinds", cover("scan.jpg", folder = "Download", albums = setOf("A", "B")))
        assertEquals("but one named so is meant", "cover.jpg", cover("cover.jpg", folder = "Download", albums = setOf("A", "B")))
    }

    private fun lyrics(vararg names: String, audio: String = "03 - Señorita (feat. X).flac", title: String = "Señorita", artist: String = "Shawn Mendes, Camila Cabello") =
        FolderLyrics.pick(names.toList(), audio, title, artist)

    @Test
    fun lyricsNamedAsTheFileAreItsOwn() {
        assertEquals("03 - Señorita (feat. X).lrc", lyrics("03 - Señorita (feat. X).lrc", "03 - Señorita (feat. X).jpg"))
        assertEquals("03 - Señorita (feat. X).flac.lrc", lyrics("03 - Señorita (feat. X).flac.lrc", "04 - Otra.lrc"))
        assertEquals("the richer of two", "03 - Señorita (feat. X).ttml", lyrics("03 - Señorita (feat. X).txt", "03 - Señorita (feat. X).ttml"))
    }

    @Test
    fun lyricsWithARelatedNameAreFoundToo() {
        assertEquals("senorita.LRC", lyrics("senorita.LRC", "stitches.lrc"))
        assertEquals("Señorita.txt", lyrics("Señorita.txt"))
        assertEquals("Shawn Mendes - Señorita.lrc", lyrics("Shawn Mendes - Señorita.lrc"))
        assertEquals("Señorita (lyrics).txt", lyrics("Señorita (lyrics).txt"))
        assertEquals("3. Señorita.lrc", lyrics("3. Señorita.lrc"))
    }

    @Test
    fun anotherSongsLyricsAreNotTaken() {
        assertNull(lyrics("Love Story.lrc", "Lovely.lrc", audio = "01 Love.mp3", title = "Love", artist = "Lana Del Rey"))
        assertNull(lyrics("Song 2.lrc", audio = "Song.mp3", title = "Song", artist = "Band"))
        assertNull(lyrics("readme.txt", "info.txt"))
        assertNull(lyrics("Señorita.pdf"))
    }

    @Test
    fun aFolderIsFoundUnderTheOnePicked() {
        assertEquals("primary:Music/Daft Punk/Discovery", SongFolder.documentIdIn("primary:Music", "/storage/emulated/0/Music/Daft Punk/Discovery"))
        assertEquals("primary:Music", SongFolder.documentIdIn("primary:Music", "/storage/emulated/0/Music"))
        assertEquals("1A2B-3C4D:Música/X", SongFolder.documentIdIn("1A2B-3C4D:", "/storage/1A2B-3C4D/Música/X"))
        assertEquals("raw:/storage/emulated/0/Download/X", SongFolder.documentIdIn("raw:/storage/emulated/0/Download", "/storage/emulated/0/Download/X"))
        assertNull(SongFolder.documentIdIn("primary:Music", "/storage/emulated/0/Musica/X"))
        assertNull(SongFolder.documentIdIn("downloads", "/storage/emulated/0/Download"))
    }

    @Test
    fun anAddressThatIsNotALocalSongsCoverIsLeftAlone() {
        assertEquals("content://media/external/audio/media/7", SongFolder.songOfArtwork("content://media/external/audio/media/7/albumart"))
        assertNull(SongFolder.songOfArtwork("content://media/external/audio/media/7"))
        assertNull(SongFolder.songOfArtwork("https://example.com/albumart"))
        assertTrue(SongFolder.likePrefix("/a_b/100%") == "/a\\_b/100\\%/%")
    }
}
