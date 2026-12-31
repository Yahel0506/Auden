package com.music.bitchord.data.stats

import com.music.bitchord.data.model.Song
import dev.auden.metadata.SongEdit
import dev.auden.metadata.SongEdits
import dev.auden.metadata.with
import java.util.Locale

/**
 * The artist and album charts counted under the names the listener gave their songs, so that the same song does not
 * read one artist in its row and another in the totals.
 *
 * For the screens that show a summary only. What is stored keeps what was heard, and so does the summary anything
 * that looks music up reads.
 */
fun ReplaySummary.underEditedNames(): ReplaySummary = underEditedNames(
    editOf = { SongEdits.of(it.videoId) },
    artistImage = ArtistFacts::imageFor,
    artistPage = ArtistFacts::browseIdFor,
)

internal fun ReplaySummary.underEditedNames(
    editOf: (Song) -> SongEdit?,
    artistImage: (String) -> String? = { null },
    artistPage: (String) -> String? = { null },
): ReplaySummary {
    val artistRows = Chart(artists)
    val albumRows = Chart(albums)
    var moved = false
    for (ranked in songs) {
        val edit = editOf(ranked.song) ?: continue
        if (edit.artist == null && edit.album == null) continue
        val before = ranked.song
        val after = before.with(edit)

        val oldArtist = leadOf(before.artist)
        val newArtist = leadOf(after.artist)
        if (newArtist != oldArtist) {
            moved = true
            artistRows.take(oldArtist, ranked)
            artistRows.give(newArtist, ranked) {
                RankedEntry(newArtist, null, artistImage(newArtist) ?: after.thumbnailUrl, artistPage(newArtist), 0, 0)
            }
        }

        val oldAlbum = before.albumName?.trim().orEmpty()
        val newAlbum = after.albumName?.trim().orEmpty()
        if (newAlbum != oldAlbum || after.artist != before.artist) {
            moved = true
            albumRows.take(oldAlbum, ranked, before.albumId, before.artist)
            albumRows.give(newAlbum, ranked, artist = after.artist) {
                // The release's page only while it is still the same release.
                val page = before.albumId.takeIf { newAlbum == oldAlbum }
                RankedEntry(newAlbum, after.artist, after.thumbnailUrl, page, 0, 0)
            }
        }
    }
    if (!moved) return this
    val newArtists = artistRows.ranked()
    val newAlbums = albumRows.ranked()
    return copy(
        artists = newArtists,
        albums = newAlbums,
        distinctArtists = newArtists.size,
        distinctAlbums = newAlbums.size,
    )
}

private fun leadOf(credit: String): String = ListeningStats.primaryArtist(credit) ?: credit.trim()

/** Chart rows that listening can be moved between, found by name. */
private class Chart(entries: List<RankedEntry>) {
    private val rows = entries.toMutableList()

    /** Of the rows called [name], the one for release [page], else the one credited to [artist], else the first. */
    private fun find(name: String, page: String?, artist: String?): Int {
        val key = name.lowercase(Locale.ROOT)
        val named = rows.indices.filter { rows[it].title.trim().lowercase(Locale.ROOT) == key }
        return named.firstOrNull { page != null && rows[it].browseId == page }
            ?: named.firstOrNull { artist != null && rows[it].subtitle.equals(artist, ignoreCase = true) }
            ?: named.firstOrNull()
            ?: -1
    }

    /** Takes one song's listening out of its row, and the row with it once nothing is left. */
    fun take(name: String, song: RankedSong, page: String? = null, artist: String? = null) {
        if (name.isEmpty()) return
        val at = find(name, page, artist)
        if (at < 0) return
        val row = rows[at]
        val ms = row.ms - song.ms
        val plays = row.plays - song.plays
        if (ms <= 0) rows.removeAt(at) else rows[at] = row.copy(ms = ms, plays = plays.coerceAtLeast(0))
    }

    fun give(name: String, song: RankedSong, artist: String? = null, new: () -> RankedEntry) {
        if (name.isEmpty()) return
        val at = find(name, null, artist)
        val row = if (at < 0) new() else rows[at]
        val added = row.copy(ms = row.ms + song.ms, plays = row.plays + song.plays)
        if (at < 0) rows += added else rows[at] = added
    }

    fun ranked(): List<RankedEntry> =
        rows.sortedWith(compareByDescending<RankedEntry> { it.ms }.thenByDescending { it.plays })
}
