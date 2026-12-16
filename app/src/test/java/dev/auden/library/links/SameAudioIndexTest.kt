package dev.auden.library.links

import com.music.bitchord.data.model.Song
import com.music.bitchord.download.SavedSongMetadata
import dev.auden.library.io.PlaylistMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SameAudioIndexTest {
    private fun download(i: Int, title: String = "Song number $i") = SavedSongMetadata(
        videoId = "dl-$i", title = title, artist = "Artist", durationText = "3:${10 + i % 40}",
        albumName = "Album", uri = "file:///dl-$i.m4a",
    )

    private fun song(id: String, title: String, duration: String) =
        Song(videoId = id, title = title, artist = "Artist", thumbnailUrl = null, durationText = duration, albumName = "Other")

    private val downloads = (0 until 1000).associate { "dl-$it" to download(it) } +
        ("dl-x" to download(5000, "Aquí Te Espero (Official Video)").copy(videoId = "dl-x", durationText = "2:31"))

    private fun slow(song: Song) = downloads.values
        .filter { PlaylistMatcher.normalize(it.title) == PlaylistMatcher.normalize(song.title) && SameAudio.of(song, it) }
        .map { it.videoId }

    @Test
    fun answersMatchTheFullScan() {
        val index = SameAudioIndex(downloads)
        val songs = (0 until 1000 step 37).map { song("s-$it", "SONG number $it", "3:${10 + it % 40}") } +
            song("s-a", "Aquí te espero", "2:31") + song("s-b", "Nothing", "2:31") + song("s-c", "", "2:31") +
            song("s-d", "Song number 3", "9:59")
        for (s in songs) assertEquals(s.title, slow(s), index.idsFor(s))
        assertEquals(listOf("dl-3"), index.idsFor(song("s-e", "Song number 3", "3:13")))
    }

    @Test
    fun lookupsNormaliseNothingOnceAnswered() {
        var calls = 0
        val index = SameAudioIndex(downloads) { calls++; PlaylistMatcher.normalize(it) }
        assertEquals(downloads.size, calls) // built once, one pass
        val s = song("s-1", "Song number 7", "3:17")
        index.idsFor(s)
        assertEquals(downloads.size + 1, calls) // one for the asked song, not one per download
        repeat(100) { index.idsFor(s) }
        assertEquals(downloads.size + 1, calls)
    }

    @Test
    fun lookupsAfterARevisionBumpNormaliseNothingAndMatchTheFullScan() {
        // A bump swaps nothing in the index: rows keep asking the same instance, which has already answered.
        var calls = 0
        val index = SameAudioIndex(downloads) { calls++; PlaylistMatcher.normalize(it) }
        val songs = (0 until 200).map { song("s-$it", "Song number $it", "3:${10 + it % 40}") }
        val first = songs.map { index.idsFor(it) }
        val afterFirst = calls
        // revision bump: rows ask again
        val second = songs.map { index.idsFor(it) }
        assertEquals(afterFirst, calls)
        assertEquals(first, second)
        songs.forEachIndexed { i, s -> assertEquals(slow(s), second[i]) }
    }

    @Test
    fun stressThousandDownloadsFiveHundredRows() {
        val index = SameAudioIndex(downloads)
        val rows = (0 until 500).map { song("s-$it", "Song number ${it * 2}", "3:${10 + (it * 2) % 40}") }
        val start = System.nanoTime()
        repeat(5) { rows.forEach { index.idsFor(it) } }
        val ms = (System.nanoTime() - start) / 1_000_000
        assertTrue("took ${ms}ms", ms < 5_000)
    }
}
