package dev.auden.profile

import com.music.bitchord.data.sources.SourceConfig
import com.music.bitchord.data.sources.SourceKind
import com.music.bitchord.data.sources.SourceRegistry
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicSourceTest {
    @Test
    fun `a source that is on and set up counts`() {
        assertTrue(SourceRegistry.anyMusicSource(listOf(SourceConfig(kind = SourceKind.YOUTUBE))))
        assertTrue(SourceRegistry.anyMusicSource(listOf(SourceConfig(kind = SourceKind.ADDON, baseUrl = "https://a.example"))))
    }

    @Test
    fun `none, one switched off or one not set up does not`() {
        assertFalse(SourceRegistry.anyMusicSource(emptyList()))
        assertFalse(SourceRegistry.anyMusicSource(listOf(SourceConfig(kind = SourceKind.YOUTUBE, enabled = false))))
        assertFalse(SourceRegistry.anyMusicSource(listOf(SourceConfig(kind = SourceKind.ADDON))))
    }

    @Test
    fun `a list not read yet says nothing`() = runBlocking {
        val youtube = SourceConfig(kind = SourceKind.YOUTUBE)
        val off = SourceConfig(kind = SourceKind.ADDON)
        val said = SourceRegistry.knownMusicSource(flowOf(emptyList(), listOf(youtube), emptyList(), listOf(off))).toList()
        assertEquals(listOf(true, false), said)
    }

    @Test
    fun `with no source the app is local and waits for one`() {
        assertEquals(SourceStep(MusicProfile.LOCAL, waiting = true, ask = false), onMusicSource(false, MusicProfile.STREAMING, false))
    }

    @Test
    fun `the first source is asked about once`() {
        assertEquals(SourceStep(MusicProfile.LOCAL, waiting = true, ask = true), onMusicSource(true, MusicProfile.LOCAL, waiting = true))
        // Answered: nothing is waited for, so it is not asked again.
        assertEquals(SourceStep(MusicProfile.LOCAL, waiting = false, ask = false), onMusicSource(true, MusicProfile.LOCAL, waiting = false))
    }

    @Test
    fun `someone who chose local is not asked`() {
        assertFalse(onMusicSource(true, MusicProfile.LOCAL, waiting = false).ask)
        assertEquals(SourceStep(MusicProfile.STREAMING, waiting = false, ask = false), onMusicSource(true, MusicProfile.STREAMING, waiting = true))
    }
}
