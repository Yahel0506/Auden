package com.music.bitchord.playback

import com.music.bitchord.data.model.Song

/** Keeps car track metadata for the active YouTube account and profile. */
internal class AutoSongCache(private val currentIdentity: () -> String) {
    private var identity: String? = null
    private val songsById = mutableMapOf<String, Song>()

    @Synchronized
    operator fun get(videoId: String): Song? {
        followIdentity(currentIdentity())
        return songsById[videoId]
    }

    @Synchronized
    fun putAll(requestIdentity: String, songs: Iterable<Song>) {
        val activeIdentity = currentIdentity()
        followIdentity(activeIdentity)
        // A fetch can complete after the listener has switched profiles.
        if (requestIdentity != activeIdentity) return
        songs.forEach { songsById[it.videoId] = it }
    }

    private fun followIdentity(activeIdentity: String) {
        if (identity != activeIdentity) {
            songsById.clear()
            identity = activeIdentity
        }
    }
}
