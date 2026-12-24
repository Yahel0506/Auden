package com.music.bitchord.playback

import com.music.bitchord.playback.cast.CastQueueSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** AUD-17: a song moved up to play next while casting was skipped over, with the ones after it. */
class CastQueueSyncTest {

    @Test
    fun `a song moved to the top replaces everything the receiver had ahead`() {
        assertEquals(0, CastQueueSync.matching(listOf("b", "c", "d", "e", "f"), listOf("e", "b", "c")))
    }

    @Test
    fun `rows past the ones wanted are not taken as matching`() {
        assertEquals(3, CastQueueSync.matching(listOf("e", "b", "c", "d", "e", "f"), listOf("e", "b", "c")))
    }

    @Test
    fun `a row not known yet ends the match`() {
        assertEquals(1, CastQueueSync.matching(listOf("b", null, "d"), listOf("b", "c", "d")))
    }

    @Test
    fun `a song played from a file here is looked up online, a plain file is not`() {
        assertEquals("bitchord://watch?v=826mxiKjoP0", CastQueueSync.onlineCopyOf("826mxiKjoP0"))
        assertEquals(null, CastQueueSync.onlineCopyOf("content://media/external/audio/media/139531"))
        assertEquals(null, CastQueueSync.onlineCopyOf("/sdcard/Music/song.flac"))
    }

    @Test
    fun `a receiver that moves on with the old order is sent to the phone's next`() {
        assertTrue(CastQueueSync.overrides(playing = "b", phoneNext = "e", stale = true))
    }

    @Test
    fun `it is followed when it is in step, or moved by hand on a settled queue`() {
        assertFalse(CastQueueSync.overrides(playing = "e", phoneNext = "e", stale = true))
        assertFalse(CastQueueSync.overrides(playing = "d", phoneNext = "e", stale = false))
        assertFalse(CastQueueSync.overrides(playing = "d", phoneNext = null, stale = true))
    }
}
