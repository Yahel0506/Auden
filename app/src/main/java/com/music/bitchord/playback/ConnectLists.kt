package com.music.bitchord.playback

import com.music.bitchord.data.connect.ConnectSource
import com.music.bitchord.data.spotify.LocalPlaylist
import dev.auden.library.LocalPlaylists

/**
 * The library's lists as they are named between devices, so that one playing on another device is the one this library
 * already has (docs/AUDEN_CONNECT.md, "Which list is playing").
 *
 * A synced list has the same id everywhere but for the prefix: `sp_local_X` here, `local:playlist:X` on the computer. The
 * computer's is the one that travels, as the versions of it that translate nothing understand it.
 */
internal object ConnectLists {
    private const val PAGE = "local:playlist:"
    private const val LIKED_PAGE = "local:offline:liked"
    private const val LIKED_WIRE = "${PAGE}liked"
    private const val SPOTIFY = "spotify:"
    private const val SPOTIFY_PLAYLIST = "spotify:playlist:"

    /** A page of the library as another device is told of it; null for one only this phone has (a folder, the downloads). */
    fun toWire(page: String): String? = when {
        page == LIKED_PAGE -> LIKED_WIRE
        page.startsWith(PAGE) -> {
            val id = page.removePrefix(PAGE)
            if (id.startsWith(LocalPlaylists.ID_PREFIX)) PAGE + id.removePrefix(LocalPlaylists.ID_PREFIX) else id
        }
        else -> null
    }

    /** Whether [id] names a list of a library, in either device's form. */
    fun isLibraryId(id: String): Boolean = id.startsWith("local:")

    /** [source] as the list of [lists] it is, by its own page and name; null when this library has no such list. */
    fun find(source: ConnectSource, lists: List<LocalPlaylist>): Found? {
        val id = source.id
        if (id == LIKED_WIRE || id == LIKED_PAGE) return Found(LIKED_PAGE, null)
        val own = id?.removePrefix(PAGE)
        val list = own?.let { name -> lists.firstOrNull { it.id == name || it.id == LocalPlaylists.ID_PREFIX + name } }
            ?: source.src?.let { bySource(it, lists) }
            ?: id?.takeUnless(::isLibraryId)?.let { bySource(serviceId(it), lists) }
            ?: return null
        return Found(list.browseId, list.title)
    }

    /** [title] null: the list has a name of its own on each device. */
    data class Found(val page: String, val title: String?)

    private fun bySource(source: String, lists: List<LocalPlaylist>): LocalPlaylist? {
        val plain = source.removePrefix("VL")
        return lists.firstOrNull { it.sourceId?.removePrefix("VL") == plain }
    }

    /** The computer names a Spotify playlist `spotify:<id>`; the library, `spotify:playlist:<id>`. */
    private fun serviceId(id: String): String =
        if (id.startsWith(SPOTIFY) && ':' !in id.removePrefix(SPOTIFY)) SPOTIFY_PLAYLIST + id.removePrefix(SPOTIFY) else id
}
