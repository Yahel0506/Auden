package com.music.bitchord.playback

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class QueueDismissalsTest {

    private var saved: String? = null

    private fun song(id: String, title: String = id, artist: String = "a") = Song(id, title, artist, null)

    @Before
    fun fresh() {
        saved = null
        QueueDismissals.attach(null) { saved = it }
    }

    @Test
    fun aRemovedSongIsNotOfferedAgain() {
        QueueDismissals.add(listOf(song("1", "Tití Me Preguntó", "Bad Bunny")))
        val offered = listOf(
            song("1", "Tití Me Preguntó", "Bad Bunny"),
            // The video upload of the same recording.
            song("2", "Tití Me Preguntó (Official Video)", "Bad Bunny"),
            song("3", "Otra"),
        )
        assertEquals(listOf("3"), QueueDismissals.without(offered).map { it.videoId })
    }

    @Test
    fun undoAndANewQueueBringItBack() {
        QueueDismissals.add(listOf(song("1"), song("2")))
        QueueDismissals.restore(listOf(song("1")))
        assertEquals(listOf("2"), QueueDismissals.all().map { it.videoId })
        QueueDismissals.clear()
        assertEquals(emptyList<Song>(), QueueDismissals.all())
    }

    @Test
    fun itOutlivesTheProcess() {
        QueueDismissals.add(listOf(song("1", "Uno, dos", "a & b")))
        QueueDismissals.attach(saved) {}
        assertEquals(listOf(song("1", "Uno, dos", "a & b")), QueueDismissals.all())
    }
}
