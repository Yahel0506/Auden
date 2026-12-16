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

    /** The straightforward version this replaced, kept to hold the indexed one to the same answers. */
    private fun reference(downloaded: List<Song>, tracks: List<SavedTrack>): List<Song> {
        if (tracks.isEmpty()) return downloaded
        fun fold(text: String) = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "").lowercase(java.util.Locale.ROOT).trim()
        val used = HashSet<Song>()
        val byId = downloaded.associateBy { it.videoId }
        val merged = tracks.map { track ->
            val file = byId[track.videoId]?.takeIf { it !in used }
                ?: downloaded.firstOrNull { it !in used && fold(it.title) == fold(track.title) }
            if (file != null) {
                used += file
                file
            } else {
                Song(videoId = track.videoId, title = track.title, artist = track.artist, thumbnailUrl = track.thumbnailUrl,
                    durationText = track.durationText, artistId = track.artistId, albumId = track.albumId, albumName = track.albumName)
            }
        }
        return merged + downloaded.filter { it !in used }
    }

    @Test
    fun theIndexedMergeAnswersLikeTheOneItReplacedOnFiveHundredTracks() {
        val random = java.util.Random(7)
        val titles = listOf("Café", "cafe", "Sérénade", "serenade", "Intro", "Outro", "Naïve", "naive", "X")
        val tracks = (0 until 500).map { track("t$it", "${titles[random.nextInt(titles.size)]} ${random.nextInt(60)}") }
        val files = (0 until 450).map {
            // Some files carry the track's id, some only its title under another id, and a few are bonus tracks.
            when (random.nextInt(3)) {
                0 -> file(tracks[random.nextInt(500)].videoId, "any ${random.nextInt(9)}")
                1 -> file("alt$it", tracks[random.nextInt(500)].title.uppercase())
                else -> file("bonus$it", "Bonus ${random.nextInt(40)}")
            }
        }.distinct()
        assertEquals(reference(files, tracks), CollectionTracklist.mergeOrdered(files, tracks))
        assertEquals(reference(files.reversed(), tracks.reversed()), CollectionTracklist.mergeOrdered(files.reversed(), tracks.reversed()))
    }
}
