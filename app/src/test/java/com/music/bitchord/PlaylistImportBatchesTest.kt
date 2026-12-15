package com.music.bitchord

import com.music.bitchord.ui.addImportBatches
import com.music.bitchord.ui.playlistImportBatches
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistImportBatchesTest {
    @Test
    fun aVideoMatchedTwiceIsSentOnce() {
        // Two Spotify tracks matched to "v7": sent as-is, the second batch
        // repeats a video the first already put in the playlist.
        val ids = (1..50).map { "v$it" } + "v7" + listOf("x", "y")
        val batches = playlistImportBatches(ids)
        assertEquals(listOf(50, 2), batches.map { it.size })
        assertEquals(ids.toSet(), batches.flatten().toSet())
        assertEquals(batches.flatten().size, batches.flatten().toSet().size)
    }

    @Test
    fun batchesHoldFiftyAtMost() {
        val batches = playlistImportBatches((1..120).map { "v$it" })
        assertEquals(listOf(50, 50, 20), batches.map { it.size })
    }

    @Test
    fun aFailedBatchIsRetriedThenReportedAndNotCounted() = runBlocking {
        val batches = playlistImportBatches((1..120).map { "v$it" })
        val calls = mutableListOf<String>()
        val outcome = addImportBatches(batches) { chunk ->
            calls += chunk.first()
            if (chunk.first() == "v51") Result.failure<Unit>(Exception("no")) else Result.success(Unit)
        }
        // seed 50 + last batch 20; the middle one failed both tries
        assertEquals(70, outcome.added)
        assertEquals(listOf(batches[1]), outcome.failed)
        assertEquals(120, outcome.total)
        assertEquals(listOf("v51", "v51", "v101"), calls)
    }

    @Test
    fun aBatchThatFailsOnceIsRetriedAndCounted() = runBlocking {
        val batches = playlistImportBatches((1..80).map { "v$it" })
        var tries = 0
        val outcome = addImportBatches(batches) {
            if (tries++ == 0) Result.failure<Unit>(Exception("blip")) else Result.success(Unit)
        }
        assertEquals(80, outcome.added)
        assertEquals(emptyList<List<String>>(), outcome.failed)
    }
}
