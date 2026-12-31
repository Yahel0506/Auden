package dev.auden.profile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProfilePrefsTest {
    private fun streamingAfter(old: Map<String, Any>) =
        ProfilePrefs.decode(MusicProfile.STREAMING, old + ProfilePrefs.migrate(old)!!)

    @Test
    fun `a new install is streaming with the defaults`() {
        val written = ProfilePrefs.migrate(emptyMap<String, Any>())!!
        assertEquals(MusicProfile.STREAMING, ProfilePrefs.active(written))
        assertEquals(ProfileSettings(), ProfilePrefs.decode(MusicProfile.STREAMING, written))
        assertEquals(ProfileSettings.defaults(MusicProfile.LOCAL), ProfilePrefs.decode(MusicProfile.LOCAL, written))
    }

    @Test
    fun `the old choices carry over`() {
        val s = streamingAfter(
            mapOf(
                "offline_defaults_set" to true, "offline_lyrics" to false, "offline_top_picks" to true,
                "offline_dj" to true, "home_local_weight" to 70, "offline_streaming" to true,
            ),
        )
        assertEquals(LyricsLookup.ON_REQUEST, s.lyrics)
        assertTrue(s.recommendAvailableOnly)
        assertEquals(DjPhrases.DOWNLOADED, s.djPhrases)
        assertEquals(70, s.homeLocalWeight)
    }

    @Test
    fun `old options left at their defaults stay at the defaults`() {
        val s = streamingAfter(mapOf("offline_defaults_set" to true, "offline_lyrics" to true, "offline_dj" to false))
        assertEquals(ProfileSettings(), s)
    }

    @Test
    fun `options from before the defaults were set are not carried`() {
        val s = streamingAfter(mapOf("offline_dj" to true, "offline_lyrics" to false, "home_local_weight" to 0))
        assertEquals(ProfileSettings(homeLocalWeight = 0), s)
    }

    @Test
    fun `offline mode's switch is left alone`() {
        val written = ProfilePrefs.migrate(mapOf("offline_forced" to true))!!
        assertTrue("offline_forced" !in written && "offline_forced" !in ProfilePrefs.OBSOLETE)
    }

    @Test
    fun `it runs once`() {
        val written = ProfilePrefs.migrate(mapOf("home_local_weight" to 20))!!
        assertNull(ProfilePrefs.migrate(written))
    }

    @Test
    fun `each profile keeps its own`() {
        val local = ProfileSettings(onlineArtwork = false, lyrics = LyricsLookup.NEVER, unavailable = Unavailable.HIDE)
        val values = ProfilePrefs.encode(MusicProfile.STREAMING, ProfileSettings()) + ProfilePrefs.encode(MusicProfile.LOCAL, local)
        assertEquals(local, ProfilePrefs.decode(MusicProfile.LOCAL, values))
        assertEquals(ProfileSettings(), ProfilePrefs.decode(MusicProfile.STREAMING, values))
    }

    @Test
    fun `garbage reads as the default`() {
        val values = mapOf<String, Any>(
            "music_profile" to "PARTY", "profile_local_lyrics" to "SOMETIMES", "profile_local_dj_phrases" to 4,
            "profile_local_home_local_weight" to 900, "profile_local_online_artwork" to "yes",
        )
        assertEquals(MusicProfile.STREAMING, ProfilePrefs.active(values))
        val local = ProfilePrefs.decode(MusicProfile.LOCAL, values)
        assertEquals(LyricsLookup.AUTO, local.lyrics)
        assertEquals(DjPhrases.DOWNLOADED, local.djPhrases)
        assertEquals(100, local.homeLocalWeight)
        assertTrue(local.onlineArtwork)
    }
}
