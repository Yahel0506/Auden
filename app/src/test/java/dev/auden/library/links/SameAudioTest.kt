package dev.auden.library.links

import com.music.bitchord.data.model.Song
import com.music.bitchord.download.SavedSongMetadata
import org.junit.Assert.assertEquals
import org.junit.Test

class SameAudioTest {
    private fun single(title: String = "Aquí Te Espero", duration: String? = "2:31") = SavedSongMetadata(
        videoId = "single-id", title = title, artist = "Iván Cornejo", durationText = duration,
        albumName = "Aquí Te Espero", uri = "file:///single.m4a",
    )

    private fun albumVersion(title: String = "Aquí Te Espero", duration: String? = "2:31", id: String = "album-id") = Song(
        videoId = id, title = title, artist = "Iván Cornejo", thumbnailUrl = null, durationText = duration, albumName = "MIRADA",
    )

    @Test
    fun theAlbumVersionOfADownloadedSingleIsTheSameAudio() {
        assertEquals(true, SameAudio.of(albumVersion(), single()))
        // The runtime may differ by a second between releases.
        assertEquals(true, SameAudio.of(albumVersion(duration = "2:32"), single()))
    }

    @Test
    fun anotherRecordingOfTheSameTitleIsNot() {
        assertEquals(false, SameAudio.of(albumVersion(duration = "3:40"), single()))
        assertEquals(false, SameAudio.of(albumVersion(title = "Aquí Te Espero (Live)"), single()))
        assertEquals(false, SameAudio.of(albumVersion(title = "Aquí Te Espero (Sped Up)"), single()))
    }

    @Test
    fun withoutBothRuntimesNothingIsAssumed() {
        assertEquals(false, SameAudio.of(albumVersion(duration = null), single()))
        assertEquals(false, SameAudio.of(albumVersion(), single(duration = null)))
    }

    @Test
    fun aSongIsNotAnotherVersionOfItself() {
        assertEquals(false, SameAudio.of(albumVersion(id = "single-id"), single()))
    }
}
