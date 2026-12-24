package dev.auden.sync

import android.content.Context
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.spotify.LocalPlaylist
import com.music.bitchord.data.stats.LinkedListening
import com.music.bitchord.data.stats.ListeningStats
import com.music.bitchord.playback.isShareable
import dev.auden.library.FollowedArtists
import dev.auden.library.LocalPlaylists
import dev.auden.library.PlaylistNotes
import dev.auden.library.db.FollowedArtistEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The phone's stores as the engine sees them. */
internal class PhoneLibrary(private val context: Context) : SyncLibrary {

    override suspend fun read(plays: Boolean): LibrarySnapshot {
        check(AppSettings.isReady) { "Settings not read yet" }
        check(PlaylistNotes.isReady) { "Notes not read yet" }
        check(OfflinePlaylists.isReadable) { "Liked songs not readable" }
        check(LocalPlaylists.isInitialised) { "Library not opened yet" }
        LocalPlaylists.awaitLoaded()
        val notes = PlaylistNotes.notes.value
        val lists = LocalPlaylists.playlists.value.mapTo(ArrayList()) { it.asLibraryList(notes[it.id]) }
        val liked = OfflinePlaylists.playlists.value.firstOrNull { it.isLiked }?.songs.orEmpty()
        lists.add(
            LibraryList(LIKED, "", 0L, null, "PLAYLIST", null, notes[LIKED], liked.map { librarySong(it, 0L) }),
        )
        val artists = FollowedArtists.all(context).map {
            LibraryArtist(it.id, it.name, it.thumb, it.originService, it.originId, it.addedAt)
        }
        val months = if (!plays) {
            null
        } else {
            ListeningStats.exportAll().filterNot(::isSilent).associate { it.month to portableShare(it) }
        }
        return LibrarySnapshot(lists, artists, AppSettings.pinnedPlaylists.value, months)
    }

    override suspend fun apply(changes: LibraryChanges) {
        val own = changes.lists.filter { it.id != LIKED }
        val removed = changes.removedLists
        if (own.isNotEmpty() || removed.isNotEmpty()) {
            LocalPlaylists.applySync { current -> changedPlaylists(current, removed, own) }
        }
        changes.lists.firstOrNull { it.id == LIKED }?.let { change ->
            if (change.add.isNotEmpty() || change.removeKeys.isNotEmpty() || change.reorder) {
                val written = OfflinePlaylists.applySync { songs ->
                    val list = LibraryList(LIKED, "", 0L, null, "PLAYLIST", null, null, songs.map { librarySong(it, 0L) })
                    val next = changeList(change, list)?.songs.orEmpty().map { it.toSong() }
                    if (next.size == songs.size && next.indices.all { next[it] === songs[it] }) songs else next
                }
                check(written) { "Liked songs not written" }
            }
        }
        val notes = LinkedHashMap<String, String>()
        removed.forEach { notes[it] = "" }
        changes.lists.forEach { change -> if (change.setNote) notes[change.id] = change.note.orEmpty() }
        if (notes.isNotEmpty()) check(PlaylistNotes.applySync(notes)) { "Notes not written" }
        if (changes.unpin.isNotEmpty() || changes.pin.isNotEmpty()) {
            val written = AppSettings.changePinnedPlaylists {
                changePins(it, changes.unpin, changes.pin, AppSettings.MAX_PINNED_PLAYLISTS)
            }
            check(written) { "Pins not written" }
        }
        if (changes.artists.isNotEmpty()) {
            FollowedArtists.applySync(
                context,
                follow = changes.artists.values.filterNotNull().map {
                    FollowedArtistEntity(it.id, it.name, it.thumb, it.originService, it.originId, it.addedAt)
                },
                unfollow = changes.artists.filterValues { it == null }.keys.toList(),
            )
        }
        if (changes.linked.isNotEmpty()) {
            withContext(Dispatchers.IO) {
                changes.linked.forEach { LinkedListening.put(it.device, it.month, it.bucket) }
            }
            ListeningStats.peersChanged()
        }
    }

    /** [current] with the changes in it; a list nothing happens to stays the same object. */
    private fun changedPlaylists(current: List<LocalPlaylist>, removed: Set<String>, changes: List<ListChange>): List<LocalPlaylist> {
        val byId = changes.associateByTo(HashMap()) { it.id }
        val out = ArrayList<LocalPlaylist>(current.size + changes.size)
        for (playlist in current) {
            if (playlist.id in removed) continue
            val change = byId.remove(playlist.id)
            out.add(if (change == null) playlist else changed(playlist, change))
        }
        // Those not here: made, unless the listener removed them while this ran.
        for (change in changes) {
            if (change.id in byId && change.create) out.add(changed(null, change))
        }
        return out
    }

    private fun changed(before: LocalPlaylist?, change: ListChange): LocalPlaylist {
        val list = changeList(change, before?.asLibraryList(null))!!
        // A list holds a song once: two copies of one list made into one may bring the same file twice.
        val kept = list.songs.map { it to it.toSong() }.distinctBy { it.second.videoId }
        val songs = kept.map { it.second }
        val had = before?.songs?.mapTo(HashSet()) { it.videoId }.orEmpty()
        // Each song keeps the date it had; one that came in takes the date it was given, when there is one.
        val dates = HashMap<String, Long>()
        kept.forEach { (song, own) ->
            val id = own.videoId
            val at = if (id in had) before?.songsAddedAt?.get(id) ?: 0L else song.addedAt
            if (at > 0) dates[id] = at
        }
        val next = LocalPlaylist(
            id = change.id,
            title = list.title,
            songs = songs,
            sourceId = list.sourceId,
            coverUrl = list.coverUrl,
            kind = list.kind,
            addedAt = list.createdAt,
            updatedAt = maxOf(change.t, list.createdAt, before?.updatedAt ?: 0L),
            songsAddedAt = dates,
        )
        // Unchanged in all but its date: nothing to write.
        return if (before != null && next.copy(updatedAt = before.updatedAt) == before) before else next
    }

    private fun LocalPlaylist.asLibraryList(note: String?) = LibraryList(
        id, title, addedAt, sourceId, kind, coverUrl, note,
        songs.map { librarySong(it, songsAddedAt[it.videoId] ?: 0L) },
    )

    private fun librarySong(song: Song, addedAt: Long): LibrarySong {
        val videoId = song.videoId.takeIf { song.isShareable() }
        val spotifyId = song.spotifyId?.takeIf { it.isNotBlank() }
        val key = videoId?.let { "v:$it" } ?: spotifyId?.let { "s:$it" }
        val data = key?.let {
            SongData(
                videoId = videoId,
                spotifyId = spotifyId,
                isrc = null,
                title = song.title,
                artist = song.artist,
                artistId = song.artistId,
                album = song.albumName,
                albumId = song.albumId,
                thumbnailUrl = webArt(song.thumbnailUrl),
                durationMs = durationMsOf(song.durationText),
                isVideo = song.isVideo,
            )
        }
        return LibrarySong(key, data, addedAt, song)
    }

    /** The song as the library had it, or a new row for one that came from another device. */
    private fun LibrarySong.toSong(): Song = ref as? Song ?: data!!.let {
        Song(
            videoId = it.videoId!!,
            title = it.title,
            artist = it.artist,
            thumbnailUrl = it.thumbnailUrl,
            durationText = durationTextOf(it.durationMs),
            artistId = it.artistId,
            albumId = it.albumId,
            albumName = it.album,
            isVideo = it.isVideo,
            spotifyId = it.spotifyId,
        )
    }
}
