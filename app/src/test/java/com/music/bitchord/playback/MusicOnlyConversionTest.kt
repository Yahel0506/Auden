package com.music.bitchord.playback

import com.music.bitchord.data.model.PlaybackSourceType
import com.music.bitchord.data.model.QueueTier
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicOnlyConversionTest {

    private val video = Song(
        videoId = "video",
        title = "Song (Official Video)",
        artist = "Artist",
        thumbnailUrl = null,
        isVideo = true,
        queueTier = QueueTier.USER_QUEUE,
        queueEntryId = "entry",
        radioName = "Radio",
        playbackSource = "Playlist",
        playbackSourceType = PlaybackSourceType.BROWSE,
        playbackSourceId = "PL1",
    )
    private val audio = Song(videoId = "audio", title = "Song", artist = "Artist", thumbnailUrl = null)

    @Test
    fun `the first YouTube audio answer wins and cancels the slower addon`() = runTest {
        var addonCancelled = false

        val found = MusicOnlyPlayback.resolveFastestAudio(
            videoId = video.videoId,
            addon = {
                try {
                    delay(100)
                    audio.copy(videoId = "addon-audio")
                } finally {
                    addonCancelled = true
                }
            },
            youtube = {
                delay(10)
                audio.copy(videoId = "youtube-audio")
            },
        )

        assertEquals("youtube-audio", found?.videoId)
        assertTrue(addonCancelled)
    }

    @Test
    fun `the first addon audio answer wins and cancels YouTube`() = runTest {
        var youtubeCancelled = false

        val found = MusicOnlyPlayback.resolveFastestAudio(
            videoId = video.videoId,
            addon = {
                delay(10)
                audio.copy(videoId = "addon-audio")
            },
            youtube = {
                try {
                    delay(100)
                    audio.copy(videoId = "youtube-audio")
                } finally {
                    youtubeCancelled = true
                }
            },
        )

        assertEquals("addon-audio", found?.videoId)
        assertTrue(youtubeCancelled)
    }

    @Test
    fun `an unusable first answer waits for the other provider`() = runTest {
        val found = MusicOnlyPlayback.resolveFastestAudio(
            videoId = video.videoId,
            addon = {
                delay(10)
                audio.copy(videoId = "addon-audio")
            },
            youtube = { video },
        )

        assertEquals("addon-audio", found?.videoId)
    }

    @Test
    fun `an audio row with the video id is not a usable answer`() = runTest {
        val found = MusicOnlyPlayback.resolveFastestAudio(
            videoId = video.videoId,
            addon = {
                delay(10)
                audio.copy(videoId = "addon-audio")
            },
            youtube = { audio.copy(videoId = video.videoId) },
        )

        assertEquals("addon-audio", found?.videoId)
    }

    @Test
    fun convertedRowIsAnOrdinaryAudioRow() {
        val converted = audio.copy(isVideoOrigin = true).asMusicOnlyOf(video)

        // Both flags off is what lets Automix and the source upgrade take it.
        assertFalse(converted.isVideo)
        assertFalse(converted.isVideoOrigin)
        assertEquals("audio", converted.videoId)
        assertEquals("Song", converted.title)
    }

    @Test
    fun convertedRowKeepsTheVideosPlaceInTheQueue() {
        val converted = audio.asMusicOnlyOf(video)

        assertEquals(QueueTier.USER_QUEUE, converted.queueTier)
        assertEquals("entry", converted.queueEntryId)
        assertEquals("Radio", converted.radioName)
        assertEquals("Playlist", converted.playbackSource)
        assertEquals(PlaybackSourceType.BROWSE, converted.playbackSourceType)
        assertEquals("PL1", converted.playbackSourceId)
    }
}
