package com.music.bitchord.data.spotify

import org.junit.Assert.assertEquals
import org.junit.Test

class SpotifyQueriesTest {
    private fun track(title: String, artist: String) = SpotifyTrack("id", title, artist, null, 0, null)

    @Test
    fun theSearchIsAskedForTheTrackAsListedThenWithoutEditionNoise() {
        assertEquals(
            listOf("Song - Remastered 2011 A, B", "Song A"),
            SpotifyImporter.queriesFor(track("Song - Remastered 2011", "A, B")),
        )
        assertEquals(listOf("Song (feat. X) A", "Song A"), SpotifyImporter.queriesFor(track("Song (feat. X)", "A")))
    }

    @Test
    fun aPlainTitleIsAskedOnce() {
        assertEquals(listOf("Song A"), SpotifyImporter.queriesFor(track("Song", "A")))
    }

    @Test
    fun aTitleThatIsAllEditionKeepsItself() {
        assertEquals("(Intro)", SpotifyImporter.cleanTitle("(Intro)"))
    }
}
