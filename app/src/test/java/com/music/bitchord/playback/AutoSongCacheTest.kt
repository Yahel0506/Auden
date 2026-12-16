package com.music.bitchord.playback

import com.music.bitchord.data.model.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AutoSongCacheTest {
    @Test
    fun `changing profiles clears track metadata for the same video id`() {
        var identity = "account:profile-a"
        val cache = AutoSongCache { identity }
        val first = song("Profile A")
        val second = song("Profile B")

        cache.putAll(identity, listOf(first))
        assertEquals(first, cache["shared-id"])

        identity = "account:profile-b"
        assertNull(cache["shared-id"])
        cache.putAll(identity, listOf(second))
        assertEquals(second, cache["shared-id"])

        identity = "signed-out"
        assertNull(cache["shared-id"])
    }

    @Test
    fun `a fetch that finishes after switching profiles cannot populate the new cache`() {
        var identity = "profile-a"
        val cache = AutoSongCache { identity }
        val originalRequestIdentity = identity

        identity = "profile-b"
        val current = song("Current profile")
        cache.putAll(identity, listOf(current))
        cache.putAll(originalRequestIdentity, listOf(song("Old profile")))

        assertEquals(current, cache["shared-id"])
    }

    private fun song(title: String) =
        Song(videoId = "shared-id", title = title, artist = "Artist", thumbnailUrl = null)
}
