package dev.auden.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfileAnswersTest {
    private fun answers(
        profile: MusicProfile,
        offline: Boolean = false,
        settings: ProfileSettings = ProfileSettings.defaults(profile),
    ) = profileAnswers(profile, settings, offline)

    @Test
    fun `streaming online uses everything`() {
        val a = answers(MusicProfile.STREAMING)
        assertTrue(a.usesSources && a.mayUseInternet)
        assertFalse(a.sourcesBlocked)
        assertTrue(a.homeUsesSources && a.searchUsesSources && a.libraryUsesSources)
        assertTrue(a.artworkOnline && a.lyricsAuto && a.lyricsAllowed && a.reportsListens)
        assertFalse(a.djDownloaded || a.recommendOnlyHere || a.hideUnavailable)
    }

    @Test
    fun `offline is zero internet and blocks sources`() {
        val a = answers(MusicProfile.STREAMING, offline = true)
        assertTrue(a.usesSources)
        assertTrue(a.sourcesBlocked)
        assertFalse(a.mayUseInternet || a.artworkOnline || a.lyricsAuto || a.lyricsAllowed)
        assertFalse(a.homeUsesSources || a.searchUsesSources || a.libraryUsesSources)
        assertTrue(a.djDownloaded)
        // A listen made offline is still queued.
        assertTrue(a.reportsListens)
    }

    @Test
    fun `local blocks sources and keeps the internet`() {
        val a = answers(MusicProfile.LOCAL)
        assertTrue(a.sourcesBlocked && a.mayUseInternet)
        assertFalse(a.usesSources)
        assertTrue(a.artworkOnline && a.lyricsAuto && a.reportsListens)
        assertTrue(a.djDownloaded && a.recommendOnlyHere)
        assertEquals(100, a.homeLocalWeight)
    }

    @Test
    fun `local never uses sources whatever is stored`() {
        val stored = ProfileSettings(sourcesInHome = true, homeLocalWeight = 10, recommendAvailableOnly = false, djPhrases = DjPhrases.AI)
        val a = answers(MusicProfile.LOCAL, settings = stored)
        assertFalse(a.homeUsesSources || a.searchUsesSources || a.libraryUsesSources)
        assertEquals(100, a.homeLocalWeight)
        assertTrue(a.recommendOnlyHere)
        assertFalse(a.djDownloaded)
    }

    @Test
    fun `each source switch blocks its own surface`() {
        val a = answers(MusicProfile.STREAMING, settings = ProfileSettings(sourcesInSearch = false))
        assertFalse(a.searchUsesSources)
        assertTrue(a.homeUsesSources && a.libraryUsesSources)
        assertFalse(a.sourcesBlocked)
    }

    @Test
    fun `recommend available only matters offline`() {
        val only = ProfileSettings(recommendAvailableOnly = true)
        assertFalse(answers(MusicProfile.STREAMING, settings = only).recommendOnlyHere)
        assertTrue(answers(MusicProfile.STREAMING, offline = true, settings = only).recommendOnlyHere)
        assertFalse(answers(MusicProfile.STREAMING, offline = true).recommendOnlyHere)
    }

    @Test
    fun `lyrics on request are asked for but not looked up alone`() {
        val a = answers(MusicProfile.STREAMING, settings = ProfileSettings(lyrics = LyricsLookup.ON_REQUEST))
        assertFalse(a.lyricsAuto)
        assertTrue(a.lyricsAllowed)
        val never = answers(MusicProfile.STREAMING, settings = ProfileSettings(lyrics = LyricsLookup.NEVER))
        assertFalse(never.lyricsAuto || never.lyricsAllowed)
    }

    @Test
    fun `switches off stay off`() {
        val a = answers(
            MusicProfile.LOCAL,
            settings = ProfileSettings(onlineArtwork = false, statsOnline = false, unavailable = Unavailable.HIDE),
        )
        assertFalse(a.artworkOnline || a.reportsListens)
        assertTrue(a.hideUnavailable)
    }
}
