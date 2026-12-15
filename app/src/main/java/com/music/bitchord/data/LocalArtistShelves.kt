package com.music.bitchord.data

import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.Song
import dev.auden.library.SongIdentity

/**
 * The shelves of an artist's page made from the music kept on the phone: the albums, and the singles and EPs, of the songs
 * that are there. What an artist's page from YouTube Music carries below its songs, for the page of an artist that is read
 * with no connection.
 */
object LocalArtistShelves {
    private const val EP_MAX_TRACKS = 6
    private const val EP_MAX_SECONDS = 30 * 60

    /** Whether a release of [songs] under [name] is a single or an EP rather than an album. */
    internal fun isSingleOrEp(name: String, songs: List<Song>): Boolean {
        val lower = name.lowercase()
        if (lower.endsWith("- single") || lower.endsWith("- ep") || lower.endsWith("(single)") || lower.endsWith("(ep)")) return true
        if (songs.size == 1) return true
        if (songs.size > EP_MAX_TRACKS) return false
        val seconds = songs.map { SongIdentity.seconds(it.durationText) }
        return seconds.all { it != null } && seconds.sumOf { it!! } <= EP_MAX_SECONDS
    }

    fun of(folderId: String, artist: String, songs: List<Song>, albumsTitle: String, singlesTitle: String): List<HomeShelf> {
        val byAlbum = songs.filter { !it.albumName.isNullOrBlank() }.groupBy { it.albumName!!.trim().lowercase() }.values
        val cards = byAlbum.map { group ->
            val name = group.first().albumName!!.trim()
            isSingleOrEp(name, group) to ShelfItem(
                title = name,
                subtitle = artist,
                thumbnailUrl = group.firstNotNullOfOrNull { it.thumbnailUrl },
                videoId = null,
                browseId = LocalGroups.albumPageId(folderId, name),
            )
        }.sortedBy { it.second.title.lowercase() }
        val albums = cards.filter { !it.first }.map { it.second }
        val singles = cards.filter { it.first }.map { it.second }
        return buildList {
            if (albums.isNotEmpty()) add(HomeShelf(title = albumsTitle, items = albums))
            if (singles.isNotEmpty()) add(HomeShelf(title = singlesTitle, items = singles))
        }
    }
}
