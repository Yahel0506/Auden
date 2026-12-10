package com.music.bitchord

import com.music.bitchord.data.LocalCovers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LocalCoversTest {
    @Test
    fun everyRenditionOfAYouTubeThumbnailIsTheSameCover() {
        val a = LocalCovers.keyOf("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg?sqp=abc&rs=def")
        val b = LocalCovers.keyOf("https://i.ytimg.com/vi/dQw4w9WgXcQ/maxresdefault.jpg")
        assertEquals("yt:dQw4w9WgXcQ", a)
        assertEquals(a, b)
    }

    @Test
    fun aGoogleHostedCoverIsTheSameAtEverySize() {
        assertEquals(
            LocalCovers.keyOf("https://lh3.googleusercontent.com/abc=w120-h120-l90-rj"),
            LocalCovers.keyOf("https://lh3.googleusercontent.com/abc=w544-h544-l90-rj"),
        )
    }

    @Test
    fun whatIsNotAWebAddressHasNoKey() {
        assertNull(LocalCovers.keyOf("file:///data/cover.jpg"))
        assertNull(LocalCovers.keyOf("content://media/external/audio/albumart/4"))
    }
}
