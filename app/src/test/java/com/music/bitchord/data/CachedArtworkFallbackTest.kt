package com.music.bitchord.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CachedArtworkFallbackTest {
    @Test
    fun aGoogleCoverIsTriedAtEveryOtherSize() {
        val url = "https://lh3.googleusercontent.com/abc=w120-h120-l90-rj"
        val alternatives = CachedArtworkFallback.alternatives(url)
        assertTrue(alternatives.any { it.contains("w544-h544") })
        assertTrue(alternatives.any { it.contains("w1200-h1200") })
        assertFalse(url in alternatives)
    }

    @Test
    fun aYouTubeThumbnailIsTriedAtEveryOtherRendition() {
        val url = "https://i.ytimg.com/vi/abcdefghijk/mqdefault.jpg"
        val alternatives = CachedArtworkFallback.alternatives(url)
        assertTrue(alternatives.contains("https://i.ytimg.com/vi/abcdefghijk/hqdefault.jpg"))
        assertTrue(alternatives.contains("https://i.ytimg.com/vi/abcdefghijk/maxresdefault.jpg"))
        assertFalse(url in alternatives)
    }
}
