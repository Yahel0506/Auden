package com.music.bitchord.download

import com.music.bitchord.data.model.Song
import com.music.bitchord.download.ListDownload.Phase
import org.junit.Assert.assertEquals
import org.junit.Test

class ListDownloadTest {
    private fun song(id: String, localUri: String? = null) = Song(videoId = id, title = id, artist = "a", thumbnailUrl = null, localUri = localUri)

    private val list = listOf(song("a"), song("b"), song("c"), song("d"))

    @Test
    fun nothingDownloadedIsIdle() {
        val state = ListDownload.of(list, saved = emptyMap(), active = emptyMap())
        assertEquals(Phase.IDLE, state.phase)
        assertEquals(0f, state.progress, 0f)
    }

    @Test
    fun progressFollowsSavedSongsAndTheOnesRunning() {
        val state = ListDownload.of(
            list,
            saved = mapOf("a" to "x"),
            active = mapOf("b" to DownloadState.Running(0.5f), "c" to DownloadState.Queued, "d" to DownloadState.Failed("no")),
        )
        assertEquals(Phase.RUNNING, state.phase)
        assertEquals((1 + 0.5f) / 4f, state.progress, 0.001f)
        assertEquals(listOf("b", "c"), state.inFlight)
    }

    @Test
    fun everySongSavedIsDone() {
        val state = ListDownload.of(list, saved = list.associate { it.videoId to "x" }, active = emptyMap())
        assertEquals(Phase.DONE, state.phase)
        assertEquals(1f, state.progress, 0f)
    }

    @Test
    fun stoppingLeavesTheFinishedOnesAndGoesBackToIdle() {
        val state = ListDownload.of(list, saved = mapOf("a" to "x", "b" to "x"), active = emptyMap())
        assertEquals(Phase.IDLE, state.phase)
        assertEquals(0.5f, state.progress, 0f)
    }

    @Test
    fun filesAlreadyOnTheDeviceAndUnmatchedRowsAreNotWaitedFor() {
        val mixed = listOf(song("a"), song("b", localUri = "content://b"))
        assertEquals(Phase.DONE, ListDownload.of(mixed, saved = mapOf("a" to "x"), active = emptyMap()).phase)
        assertEquals(Phase.NONE, ListDownload.of(listOf(song("b", localUri = "content://b")), emptyMap(), emptyMap()).phase)
    }

    @Test
    fun aSavedSongCountsEvenWhenItsRowIsTheFile() {
        val rows = listOf(song("a", localUri = "content://a"), song("b", localUri = "content://b"))
        val state = ListDownload.of(rows, saved = mapOf("a" to "x", "b" to "x"), active = emptyMap())
        assertEquals(Phase.DONE, state.phase)
    }
}
