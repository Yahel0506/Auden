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
        assertFalse(a.djDownloaded || a.recommendOnlyHere)
        assertFalse(a.hideUnavailable)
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
        assertTrue(a.recommendOnlyHere && a.hideUnavailable)
        // Without the downloaded voice, downloaded lines would be a DJ with nothing to say.
        assertFalse(a.djDownloaded)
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
    fun `streaming dims by default and local hides, and either can choose`() {
        assertEquals(Unavailable.DIM, ProfileSettings.defaults(MusicProfile.STREAMING).unavailable)
        assertEquals(Unavailable.HIDE, ProfileSettings.defaults(MusicProfile.LOCAL).unavailable)
        for (profile in MusicProfile.entries) {
            assertEquals(DjPhrases.AI, ProfileSettings.defaults(profile).djPhrases)
            assertFalse(answers(profile, settings = ProfileSettings(unavailable = Unavailable.DIM)).hideUnavailable)
        }
    }

    @Test
    fun `covers and details off stops every lookup of the profile`() {
        val off = ProfileSettings(onlineArtwork = false)
        for (profile in MusicProfile.entries) assertFalse(answers(profile, settings = off).artworkOnline)
        // The sources' own pages are not lookups: Streaming still uses them.
        assertTrue(answers(MusicProfile.STREAMING, settings = off).homeUsesSources)
    }

    @Test
    fun `with details off only the sources' own things are looked up, and only in streaming`() {
        val off = ProfileSettings(onlineArtwork = false)
        val streaming = answers(MusicProfile.STREAMING, settings = off)
        assertFalse(streaming.allowsDetails(deviceMusic = true))
        assertTrue(streaming.allowsDetails(deviceMusic = false))
        val local = answers(MusicProfile.LOCAL, settings = off)
        assertFalse(local.allowsDetails(deviceMusic = true) || local.allowsDetails(deviceMusic = false))
        val offline = answers(MusicProfile.STREAMING, offline = true)
        assertFalse(offline.allowsDetails(deviceMusic = true) || offline.allowsDetails(deviceMusic = false))
        assertTrue(answers(MusicProfile.LOCAL).allowsDetails(deviceMusic = true))
    }

    @Test
    fun `sources turned off in one place are left out there, not dimmed`() {
        val dim = ProfileSettings(unavailable = Unavailable.DIM, sourcesInLibrary = false)
        assertTrue(answers(MusicProfile.STREAMING, settings = dim).hidesHere)
        assertFalse(answers(MusicProfile.STREAMING, settings = dim, offline = true).hidesHere)
        assertFalse(answers(MusicProfile.LOCAL, settings = dim).hidesHere)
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
