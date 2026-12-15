package com.music.bitchord.data

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Test

class LocalArtistShelvesTest {
    private fun song(id: String, album: String?, dur: String? = "3:30") =
        Song(videoId = id, title = id, artist = "Nsqk", thumbnailUrl = null, durationText = dur, albumName = album)

    @Test
    fun albumsAndSinglesAreToldApart() {
        val songs = (1..9).map { song("a$it", "mosca") } + song("s1", "Solo") + listOf(song("e1", "Duo"), song("e2", "Duo")) + song("n", null)
        val shelves = LocalArtistShelves.of("local:all", "Nsqk", songs, "Albums", "Singles & EPs")
        assertEquals(listOf("Albums", "Singles & EPs"), shelves.map { it.title })
        assertEquals(listOf("mosca"), shelves[0].items.map { it.title })
        assertEquals(listOf("Duo", "Solo"), shelves[1].items.map { it.title })
    }

    @Test
    fun aLongReleaseOfFewTracksIsStillAnAlbum() {
        val songs = (1..4).map { song("a$it", "Opus", "12:00") }
        assertEquals(listOf("Albums"), LocalArtistShelves.of("local:all", "X", songs, "Albums", "Singles & EPs").map { it.title })
    }

    @Test
    fun nothingWithoutAnAlbumMakesAShelf() {
        assertEquals(emptyList<Any>(), LocalArtistShelves.of("local:all", "X", listOf(song("a", null)), "Albums", "Singles & EPs"))
    }
}
