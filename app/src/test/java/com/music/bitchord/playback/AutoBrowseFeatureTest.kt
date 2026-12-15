package com.music.bitchord.playback

import com.music.bitchord.data.model.SPOTIFY_MISSING_PREFIX
import com.music.bitchord.data.model.SPOTIFY_PENDING_PREFIX
import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AutoBrowseFeatureTest {

    @Test
    fun `mood browse ids preserve the browse id and params`() {
        val id = moodMediaId("FEmusic_moods_and_genres_category", "ggMPOg1u==")
        assertEquals("FEmusic_moods_and_genres_category" to "ggMPOg1u==", parseMoodMediaId(id))
        assertEquals("browse-id" to null, parseMoodMediaId(moodMediaId("browse-id", null)))
        assertNull(parseMoodMediaId("playlist:PLx"))
        assertNull(parseMoodMediaId("mood:|params"))
    }

    @Test
    fun `shuffle starts on a playable song from the list`() {
        val songs = listOf(
            song("${SPOTIFY_PENDING_PREFIX}x"),
            song("first"),
            song("${SPOTIFY_MISSING_PREFIX}y"),
            song("second"),
        )
        repeat(100) { seed ->
            val index = shuffleStartIndex(songs, Random(seed))!!
            assertTrue("seed $seed selected index $index", index == 1 || index == 3)
        }
    }

    @Test
    fun `shuffle has no start when no track is playable`() {
        assertNull(shuffleStartIndex(emptyList(), Random(1)))
        assertNull(shuffleStartIndex(listOf(song("${SPOTIFY_PENDING_PREFIX}x")), Random(1)))
        assertEquals(0, shuffleStartIndex(listOf(song("only")), Random(1)))
    }

    @Test
    fun `only playable song rows receive queue actions`() {
        assertTrue(isCarSongRow("auto-browse:token:0", playable = true, browsable = false))
        assertTrue(!isCarSongRow("playlist:id", playable = true, browsable = true))
        assertTrue(!isCarSongRow("auto-shuffle:token", playable = true, browsable = false))
        assertTrue(!isCarSongRow("msg:offline", playable = true, browsable = false))
    }

    private fun song(id: String) = Song(videoId = id, title = id, artist = "A", thumbnailUrl = null)
}
