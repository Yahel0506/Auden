package com.music.bitchord.data

import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.Song
import dev.auden.metadata.KeyedSongEdit
import dev.auden.metadata.SongEdit
import dev.auden.metadata.SongEdits
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalGroupsTest {
    @Test
    fun albumsOfOneNameAreToldApartByAlbumArtistWhenGroupingByIt() {
        val songs = listOf(
            song("a", "Hits").copy(artist = "Ana feat. Eva", localAlbumArtist = "Ana"),
            song("b", "Hits").copy(artist = "Luis", localAlbumArtist = "Luis"),
        )
        val albums = LocalGroups.albumsOf("local:all", songs, emptyList())
        assertEquals(listOf("Ana", "Luis"), albums.map { it.subtitle }.sorted())
        for (album in albums) {
            assertEquals(album.songs, LocalGroups.songsOf(album.browseId, songs))
            assertEquals(album.subtitle, LocalGroups.groupOf(album.browseId, album.songs)?.subtitle)
        }
        assertEquals(listOf("Ana", "Luis"), LocalGroups.artistsOf("local:all", songs).map { it.title })
    }

    @Test
    fun anEditedAlbumArtistAndArtistAreWhatTheTabsGroupBy() {
        val songs = listOf(
            song("a", "Hits").copy(artist = "Ana", localAlbumArtist = "Ana"),
            song("b", "Hits").copy(artist = "Anna", localAlbumArtist = "Anna"),
        )
        SongEdits.publish(listOf(KeyedSongEdit("b", null, SongEdit(artist = "Ana", albumArtist = "Ana"))))
        try {
            val album = LocalGroups.albumsOf("local:all", songs, emptyList()).single()
            assertEquals("Ana", album.subtitle)
            assertEquals(listOf("a", "b"), LocalGroups.songsOf(album.browseId, songs).map { it.videoId })
            assertEquals(listOf("Ana"), LocalGroups.artistsOf("local:all", songs).map { it.title })
            // The rows themselves stay as the files have them.
            assertEquals(listOf("Ana", "Anna"), album.songs.map { it.artist }.sorted())
        } finally {
            SongEdits.publish(emptyList())
        }
    }

    private fun song(
        id: String,
        album: String? = "Opus",
        track: Int? = null,
        disc: Int? = null,
        path: String? = null,
    ) = Song(
        videoId = id, title = id, artist = "Nsqk", thumbnailUrl = null, albumName = album,
        trackNumber = track, discNumber = disc, localPath = path,
    )

    @Test
    fun anAlbumIdOpensAsAnAlbumAndAFolderAsAPlaylist() {
        assertEquals(BrowseType.ALBUM, LocalGroups.typeOf(LocalGroups.albumPageId("local:all", "Opus")))
        assertEquals(BrowseType.ALBUM, LocalGroups.typeOf(LocalGroups.albumPageId("local:downloads", "A: B")))
        assertEquals(BrowseType.PLAYLIST, LocalGroups.typeOf(LocalGroups.directoryPageId("local:all", "/m/Rock")))
        assertEquals(BrowseType.OTHER, LocalGroups.typeOf(LocalGroups.genrePageId("local:all", "Rock")))
    }

    @Test
    fun theShelfIdOfAnAlbumReadsBackItsFolderAndItsTracksWhateverTheCaseOrSpacing() {
        val shelf = LocalArtistShelves.of("local:downloads", "Nsqk", listOf(song("a", "Mosca"), song("b", "mosca "), song("c", "Other")), "Albums", "Singles")
        val id = shelf.flatMap { it.items }.first { it.title == "Mosca" }.browseId!!
        assertEquals("local:downloads", LocalGroups.folderOf(id))
        assertEquals(BrowseType.ALBUM, LocalGroups.typeOf(id))
        val all = listOf(song("a", "Mosca"), song("b", "mosca "), song("c", "Other"))
        assertEquals(listOf("a", "b"), LocalGroups.songsOf(id, all).map { it.videoId })
    }

    @Test
    fun anAlbumReadsByDiscThenTrack() {
        val songs = listOf(
            song("d2t1", track = 1, disc = 2), song("d1t2", track = 2, disc = 1), song("d1t1", track = 1, disc = 1), song("d2t2", track = 2, disc = 2),
        )
        assertEquals(listOf("d1t1", "d1t2", "d2t1", "d2t2"), songs.sortedForAlbum().map { it.videoId })
    }

    @Test
    fun untaggedRowsTakeTheirNumberFromTheFileName() {
        val songs = listOf(
            song("c", path = "/m/Opus/03 - C.mp3"), song("a", path = "/m/Opus/01 A.mp3"), song("b", path = "/m/Opus/2-02 - B.mp3"),
        )
        assertEquals(listOf("a", "b", "c"), songs.sortedForAlbum().map { it.videoId })
    }

    @Test
    fun aListWithNothingToOrderByIsLeftAsItCame() {
        val songs = listOf(song("z"), song("a"))
        assertEquals(listOf("z", "a"), songs.sortedForAlbum().map { it.videoId })
    }

    @Test
    fun theDiscComesOutOfMediaStorePackedNumber() {
        assertEquals(2, LocalMediaRepository.discNumberFromMediaStore(2003))
        assertEquals(null, LocalMediaRepository.discNumberFromMediaStore(3))
    }
}
