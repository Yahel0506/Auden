package com.music.bitchord.download

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Test

class CollectionTracklistTest {
    private fun file(id: String, title: String = id) = Song(videoId = id, title = title, artist = "a", thumbnailUrl = null, localUri = "file:///$id")
    private fun track(id: String, title: String = id) = SavedTrack(videoId = id, title = title, artist = "a")

    @Test
    fun withNoTrackListTheFilesStandAsTheyCame() {
        val files = listOf(file("b"), file("a"))
        assertEquals(files, CollectionTracklist.merge(files, emptyList()))
    }

    @Test
    fun everyTrackOfTheAlbumHasItsPlaceInTheAlbumsOrder() {
        val merged = CollectionTracklist.merge(listOf(file("c"), file("a")), listOf(track("a"), track("b"), track("c"), track("d")))
        assertEquals(listOf("a", "b", "c", "d"), merged.map { it.videoId })
        // The ones with a file keep it; the others are rows with none, which is what offline locks.
        assertNotNull(merged[0].localUri)
        assertNull(merged[1].localUri)
        assertNotNull(merged[2].localUri)
        assertNull(merged[3].localUri)
    }

    @Test
    fun aFileUnderAnotherIdAnswersForTheTrackByItsTitle() {
        val merged = CollectionTracklist.merge(listOf(file("video-id", "Café")), listOf(track("x"), track("song-id", "cafe")))
        assertEquals(listOf("x", "video-id"), merged.map { it.videoId })
        assertNotNull(merged[1].localUri)
    }

    @Test
    fun aFileTheListDoesNotNameIsKeptAfterIt() {
        val merged = CollectionTracklist.merge(listOf(file("bonus"), file("a")), listOf(track("a"), track("b")))
        assertEquals(listOf("a", "b", "bonus"), merged.map { it.videoId })
    }
}
