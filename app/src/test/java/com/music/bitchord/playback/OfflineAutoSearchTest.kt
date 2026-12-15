package com.music.bitchord.playback

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineAutoSearchTest {
    @Test
    fun `matches query words at word starts and avoids interior fragments`() {
        assertTrue(offlineQueryMatches("one way", "One Way", "Daft Punk"))
        assertTrue(offlineQueryMatches("punk", "One More Time", "Daft Punk"))
        assertFalse(offlineQueryMatches("one", "Someone Like You", "Adele"))
    }

    @Test
    fun `matches accented names with unaccented or accented queries`() {
        assertTrue(offlineQueryMatches("beyonce", "Déjà Vu", "Beyoncé"))
        assertTrue(offlineQueryMatches("déjà", "Deja Vu", "Beyonce"))
    }

    @Test
    fun `matches scripts that do not use spaces between words`() {
        assertTrue(offlineQueryMatches("東京", "東京事変", "椎名林檎"))
        assertTrue(offlineQueryMatches("สวัสดี", "สวัสดีครับ", "ศิลปิน"))
    }

    @Test
    fun `ranks exact title above artist and prefix matches`() {
        assertTrue(offlineMatchScore("hello", "Hello", "Adele") > offlineMatchScore("hello", "Hello World", "Someone"))
        assertTrue(offlineMatchScore("hello", "Hello World", "Someone") > offlineMatchScore("hello", "World", "Hello Band"))
    }
}
