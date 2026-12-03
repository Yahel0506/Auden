package dev.auden.library.links

import com.music.bitchord.data.model.Song
import dev.auden.library.db.TrackEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UnlinkedPairsTest {
    @get:Rule val tmp = TemporaryFolder()

    private val file = "content://media/external/audio/media/42"
    private fun streamed() = Song(videoId = "abcdefghijk", title = "Blue Monday", artist = "New Order", thumbnailUrl = null, durationText = "7:29")
    private fun track() = TrackEntity(
        id = 1, localUri = file, path = "/music/blue.mp3", title = "Blue Monday", artist = "New Order", durationText = "7:29",
    )

    @Test fun `unlinking a pair vetoes it and removing restores it`() {
        val pairs = UnlinkedPairs(null)
        assertFalse(pairs.contains("abcdefghijk", file))
        assertTrue(pairs.add("abcdefghijk", file))
        assertTrue(pairs.contains("abcdefghijk", file))
        // Another file, or another song, is not part of the veto.
        assertFalse(pairs.contains("abcdefghijk", "content://other"))
        assertFalse(pairs.contains("zzzzzzzzzzz", file))
        assertTrue(pairs.remove("abcdefghijk", file))
        assertFalse(pairs.contains("abcdefghijk", file))
    }

    @Test fun `the veto survives a restart`() {
        val f = tmp.newFile("pairs.txt")
        UnlinkedPairs(f).add("abcdefghijk", file)
        UnlinkedPairs(f).also {
            assertTrue(it.contains("abcdefghijk", file))
            assertEquals(listOf("abcdefghijk" to file), it.all())
        }
        UnlinkedPairs(f).remove("abcdefghijk", file)
        assertEquals(0, UnlinkedPairs(f).size)
    }

    @Test fun `without the veto the metadata links the file`() {
        assertEquals(1, LocalMatchIndex(listOf(track())).matches(streamed()).size)
    }

    @Test fun `a vetoed pair is not matched by metadata`() {
        val pairs = UnlinkedPairs(null).apply { add("abcdefghijk", file) }
        assertTrue(LocalMatchIndex(listOf(track())).matches(streamed(), pairs::contains).isEmpty())
    }

    @Test fun `a vetoed pair is not matched by identified id either`() {
        val identified = track().copy(videoId = "abcdefghijk", title = "Something else entirely")
        val pairs = UnlinkedPairs(null).apply { add("abcdefghijk", file) }
        assertEquals(1, LocalMatchIndex(listOf(identified)).matches(streamed()).size)
        assertTrue(LocalMatchIndex(listOf(identified)).matches(streamed(), pairs::contains).isEmpty())
    }

    @Test fun `reindexing does not relink an unlinked pair but other files still match`() {
        val f = tmp.newFile("pairs2.txt")
        UnlinkedPairs(f).add("abcdefghijk", file)
        // A fresh process, then a fresh index over the same rows plus a second copy of the song.
        val loaded = UnlinkedPairs(f)
        val other = track().copy(id = 2, localUri = "content://media/external/audio/media/43", path = "/music/blue2.mp3")
        val found = LocalMatchIndex(listOf(track(), other)).matches(streamed(), loaded::contains)
        assertEquals(listOf(other.localUri), found.map { it.localUri })
    }

    @Test fun `unlinked pairs survive a reindexed copy of the same index`() {
        val pairs = UnlinkedPairs(null).apply { add("abcdefghijk", file) }
        repeat(3) { assertTrue(LocalMatchIndex(listOf(track())).matches(streamed(), pairs::contains).isEmpty()) }
    }
}
