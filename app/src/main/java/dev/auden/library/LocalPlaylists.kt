package dev.auden.library

import android.content.Context
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.spotify.LocalPlaylist
import androidx.room.withTransaction
import dev.auden.library.db.AudenDb
import dev.auden.library.db.PlaylistEntity
import dev.auden.library.db.PlaylistEntryEntity
import dev.auden.library.db.PlaylistOriginEntity
import dev.auden.library.db.TrackEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Playlists that live on this device, in [AudenDb].
 *
 * The in-memory [playlists] flow is the source of truth for the UI and is
 * updated first; the database write follows, serialised so edits land in the
 * order they were made. The old preferences-backed store is read once, into
 * the database, by [LegacyMigration].
 */
object LocalPlaylists {
    /** Same prefix the Spotify import always used, so existing page routing keeps working. */
    const val ID_PREFIX = "sp_local_"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val writeLock = Mutex()
    private val _playlists = MutableStateFlow<List<LocalPlaylist>>(emptyList())
    val playlists: StateFlow<List<LocalPlaylist>> = _playlists.asStateFlow()

    @Volatile private var db: AudenDb? = null

    private val firstLoad = kotlinx.coroutines.CompletableDeferred<Unit>()

    /** Returns once the playlists have been read from the database the first time (see [init]). */
    suspend fun awaitLoaded() = firstLoad.await()

    /** False until [init]: what [playlists] holds then is no library at all. */
    val isInitialised: Boolean get() = db != null

    /**
     * Told, with the playlist's id, whenever songs are added to one that already existed: by hand, or
     * by a sync of its Spotify or YouTube Music original. The download side listens, so a playlist
     * downloaded whole takes its new songs without being asked.
     */
    @Volatile var onSongsAdded: ((String) -> Unit)? = null

    /** Loads the playlists; safe to call again. */
    fun init(context: Context) {
        val database = AudenDb.get(context)
        db = database
        CustomPlaylistCovers.init(context)
        scope.launch { reload(database) }
        LibraryCovers.repairAsync(context)
    }

    suspend fun reload(database: AudenDb? = db) {
        if (database == null) return
        val rows = database.playlistWrites().all()
        _playlists.value = rows.map {
            val songs = database.playlists().tracksOf(it.id).map(TrackEntity::toSong)
            val added = database.playlists().addedAtOf(it.id)
            val dates = songs.zip(added).filter { (_, at) -> at > 0 }.associate { (song, at) -> song.videoId to at }
            LocalPlaylist(it.id, it.title, songs, it.sourceId, it.coverUrl, it.kind, it.createdAt, it.updatedAt, dates)
        }
        firstLoad.complete(Unit)
    }

    fun get(id: String): LocalPlaylist? {
        val clean = id.removePrefix("local:playlist:").removePrefix("VL")
        return _playlists.value.firstOrNull { it.id == clean }
    }

    /**
     * [origin], for a copy of a remote list ([sourceId] set): what to record about the source with it, written
     * together with the playlist's own row.
     */
    fun create(
        title: String,
        songs: List<Song> = emptyList(),
        sourceId: String? = null,
        coverUrl: String? = null,
        origin: ImportedOrigin? = null,
        /** [LibraryKind.PLAYLIST] or [LibraryKind.ALBUM]; read off [sourceId] when not said. */
        kind: String = LibraryKind.of(sourceId),
        /** When each song went in, for a copy of a list that kept them (see [duplicate]); the rest are added now. */
        songsAddedAt: Map<String, Long> = emptyMap(),
    ): LocalPlaylist {
        val now = System.currentTimeMillis()
        val distinct = songs.distinctBy { it.videoId }
        val dates = distinct.associate { it.videoId to (songsAddedAt[it.videoId] ?: now) }
        val playlist = LocalPlaylist(ID_PREFIX + now, title, distinct, sourceId, coverUrl, kind, now, now, dates)
        _playlists.value = listOf(playlist) + _playlists.value
        persist(playlist, insert = true, origin = origin?.takeIf { sourceId != null })
        return playlist
    }

    /** The device copy of the cloud page [sourceId], if one was saved. */
    fun bySource(sourceId: String): LocalPlaylist? = _playlists.value.firstOrNull { it.sourceId == sourceId }

    /** What was recorded about where [id] came from; null for a playlist made here or one copied before origins were kept. */
    suspend fun originOf(id: String): PlaylistOriginEntity? = db?.origins()?.origin(id.removePrefix("local:playlist:"))

    /**
     * Copies of a service's own liked songs (YouTube Music's `LM`, Spotify's Liked Songs) saved as playlists
     * before likes were Auden's. Never deleted on their own: they are offered to be turned into likes.
     */
    fun likesListCopies(): List<LocalPlaylist> = _playlists.value.filter { PlaylistOrigin.of(it.sourceId)?.isLikesList == true }

    /**
     * Keeps a list brought in from elsewhere (a pasted link, a cloud page) as a library copy of [sourceId].
     *
     * Saving the same source twice does not make a second copy. The one there is topped up with the songs it does
     * not have yet — only added, never taken out, in the order given, after its own — and its cover follows
     * [coverUrl] unless the listener chose one. This is for callers that hold songs but no listing of the source
     * to compare against (a link names no ids); bringing a copy up to date from its source, removals included, is
     * [dev.auden.transfer.PlaylistRefresher]'s job, which is why [origin] is recorded with a new copy only: moving
     * the snapshot here would forget what the source has since removed.
     */
    fun saveFromSource(
        sourceId: String,
        title: String,
        songs: List<Song>,
        coverUrl: String? = null,
        origin: ImportedOrigin? = null,
    ): SaveResult {
        val existing = bySource(sourceId)
        if (existing == null) {
            return SaveResult(create(title, songs, sourceId, coverUrl, origin), added = songs.distinctBy { it.videoId }.size, created = true)
        }
        val have = existing.songs.mapTo(HashSet()) { it.videoId }
        val fresh = songs.filter { have.add(it.videoId) }
        // A cover the listener chose outlives every save; only the page's own cover follows the page.
        val newCover = if (CustomPlaylistCovers.isCustom(existing.coverUrl)) existing.coverUrl
        else coverUrl?.takeIf { it.isNotBlank() } ?: existing.coverUrl
        if (fresh.isNotEmpty() || newCover != existing.coverUrl) {
            replace(existing.copy(songs = existing.songs + fresh, coverUrl = newCover))
        }
        return SaveResult(get(existing.id) ?: existing, added = fresh.size, created = false)
    }

    data class SaveResult(val playlist: LocalPlaylist, val added: Int, val created: Boolean, val removed: Int = 0)

    /**
     * A refresh from the playlist's source, written as one: [update] is handed the playlist as it is at this
     * moment (not as it was when the source was read, so an edit made meanwhile is merged rather than lost) and
     * returns its new songs and what to record about the source; both are stored together, in one transaction.
     * Returns the playlist as written, once it is on disk; null when there is no such playlist (or [update] gave
     * nothing back). The songs are only rewritten when they changed; the origin always is.
     */
    suspend fun applyFromOrigin(id: String, update: (LocalPlaylist) -> Pair<List<Song>, ImportedOrigin>?): LocalPlaylist? {
        val clean = id.removePrefix("local:playlist:").removePrefix("VL")
        var before: LocalPlaylist? = null
        var written: LocalPlaylist? = null
        var origin: ImportedOrigin? = null
        _playlists.update { list ->
            before = null
            written = null
            val current = list.firstOrNull { it.id == clean } ?: return@update list
            val (songs, recorded) = update(current) ?: return@update list
            val next = current.copy(songs = songs, updatedAt = System.currentTimeMillis()).datedAgainst(current)
            before = current
            written = next
            origin = recorded
            if (songs == current.songs) list else list.map { if (it.id == clean) next else it }
        }
        val result = written ?: return null
        val previous = before ?: return null
        persist(result, insert = false, origin = origin, entries = result.songs != previous.songs)?.join()
        val had = previous.songs.mapTo(HashSet()) { it.videoId }
        if (result.songs.any { it.videoId !in had }) onSongsAdded?.invoke(result.id)
        return result
    }

    /** Adds [songs] that are not already there; returns how many went in. */
    fun add(id: String, songs: List<Song>): Int {
        val playlist = get(id) ?: return 0
        val have = playlist.songs.mapTo(HashSet()) { it.videoId }
        val fresh = songs.filter { have.add(it.videoId) }
        if (fresh.isEmpty()) return 0
        replace(playlist.copy(songs = playlist.songs + fresh))
        return fresh.size
    }

    fun remove(id: String, videoId: String) {
        val playlist = get(id) ?: return
        replace(playlist.copy(songs = playlist.songs.filterNot { it.videoId == videoId }))
    }

    /** Takes out every entry that is [song], by id or by metadata; returns how many went. */
    fun removeMatching(id: String, song: Song): Int {
        val playlist = get(id) ?: return 0
        val kept = playlist.songs.filterNot { SongIdentity.same(it, song) }
        val removed = playlist.songs.size - kept.size
        if (removed > 0) replace(playlist.copy(songs = kept))
        return removed
    }

    fun move(id: String, from: Int, to: Int) {
        val playlist = get(id) ?: return
        if (from !in playlist.songs.indices || to !in playlist.songs.indices || from == to) return
        val songs = playlist.songs.toMutableList()
        songs.add(to, songs.removeAt(from))
        replace(playlist.copy(songs = songs))
    }

    fun rename(id: String, title: String) {
        val playlist = get(id) ?: return
        val now = System.currentTimeMillis()
        _playlists.value = _playlists.value.map { if (it.id == playlist.id) it.copy(title = title, updatedAt = now) else it }
        val database = db ?: return
        scope.launch { writeLock.withLock { database.playlistWrites().rename(playlist.id, title, now) } }
    }

    /**
     * Gives the playlist the cover at [coverUrl] — a picture saved by [CustomPlaylistCovers] — or, with
     * null, takes its cover off, which leaves it the automatic one made of its songs' covers.
     */
    fun setCover(id: String, coverUrl: String?) {
        val playlist = get(id) ?: return
        if (playlist.coverUrl == coverUrl) return
        if (coverUrl == null) CustomPlaylistCovers.delete(playlist.id)
        replace(playlist.copy(coverUrl = coverUrl))
    }

    /** Puts the playlist in exactly [songs]' order (the reorder page's result). */
    fun setOrder(id: String, songs: List<Song>) {
        val playlist = get(id) ?: return
        replace(playlist.copy(songs = songs))
    }

    /** A Spotify track was matched to a different song: every library playlist that held the old match takes the new one. */
    fun replaceSpotifyMatch(spotifyId: String, replacement: Song) {
        _playlists.value.filter { p -> p.songs.any { it.spotifyId == spotifyId } }.forEach { p ->
            // The match changed, not when the song went in: the new one takes the old one's date.
            val dates = p.songsAddedAt + p.songs.filter { it.spotifyId == spotifyId }
                .mapNotNull { old -> p.songsAddedAt[old.videoId]?.let { replacement.videoId to it } }
            replace(p.copy(songs = p.songs.map { if (it.spotifyId == spotifyId) replacement.copy(spotifyId = spotifyId) else it }, songsAddedAt = dates))
        }
    }

    /** The playlist as the account-playlist menus see it, so they can manage it too. */
    fun asUserPlaylist(id: String): com.music.bitchord.data.model.UserPlaylist? {
        val playlist = get(id) ?: return null
        return com.music.bitchord.data.model.UserPlaylist(
            playlistId = playlist.id,
            title = playlist.title,
            subtitle = "",
            thumbnailUrl = playlist.coverUrl?.takeIf(CustomPlaylistCovers::usable)
                ?: playlist.songs.firstOrNull { !it.thumbnailUrl.isNullOrBlank() }?.thumbnailUrl,
            pageId = playlist.browseId,
        )
    }

    fun duplicate(id: String, title: String): LocalPlaylist? {
        val playlist = get(id) ?: return null
        return create(title, playlist.songs, songsAddedAt = playlist.songsAddedAt)
    }

    fun delete(id: String) {
        val playlist = get(id) ?: return
        _playlists.value = _playlists.value.filterNot { it.id == playlist.id }
        CustomPlaylistCovers.delete(playlist.id)
        val database = db ?: return
        scope.launch { writeLock.withLock { database.playlists().delete(playlist.id) } }
    }

    /**
     * A linked device's changes, as one: [change] is handed the lists as they are at this moment and returns them
     * with those changes, leaving every list it does not touch the same object. It may be called again if the
     * lists change under it. Returns once what differs is on disk, and throws when it could not be written.
     */
    suspend fun applySync(change: (List<LocalPlaylist>) -> List<LocalPlaylist>) {
        val database = checkNotNull(db) { "Library not opened yet" }
        awaitLoaded()
        var before = emptyList<LocalPlaylist>()
        var after = emptyList<LocalPlaylist>()
        // On the main thread, where the screens edit: none of their changes lands between the read and the write.
        withContext(Dispatchers.Main.immediate) {
            _playlists.update { list ->
                before = list
                val next = change(list)
                // A list that is new goes where a reload would put it: newest first.
                val ids = list.mapTo(HashSet()) { it.id }
                after = if (next.any { it.id !in ids }) next.sortedByDescending { it.addedAt } else next
                after
            }
        }
        val old = before.associateBy { it.id }
        val kept = after.mapTo(HashSet()) { it.id }
        val removed = before.filter { it.id !in kept }
        val touched = after.filter { old[it.id] !== it }
        if (removed.isEmpty() && touched.isEmpty()) return
        writeLock.withLock {
            database.withTransaction {
                removed.forEach { database.playlists().delete(it.id) }
                for (list in touched) {
                    // As it is now, should the listener have edited or deleted it since.
                    val current = _playlists.value.firstOrNull { it.id == list.id } ?: continue
                    write(database, current, songsChanged = current.songs != old[list.id]?.songs)
                }
            }
        }
        removed.forEach { CustomPlaylistCovers.delete(it.id) }
        for (list in touched) {
            val previous = old[list.id] ?: continue
            if (previous.coverUrl != list.coverUrl && CustomPlaylistCovers.isCustom(previous.coverUrl)) {
                CustomPlaylistCovers.delete(list.id)
            }
            val had = previous.songs.mapTo(HashSet()) { it.videoId }
            if (list.songs.any { it.videoId !in had }) onSongsAdded?.invoke(list.id)
        }
    }

    /** The whole row and, when they changed, the songs; a song already in the list keeps its library row. */
    private suspend fun write(database: AudenDb, playlist: LocalPlaylist, songsChanged: Boolean) {
        val row = database.playlists().byId(playlist.id)
        database.playlists().upsert(
            PlaylistEntity(
                playlist.id, playlist.title, playlist.addedAt, playlist.updatedAt, pinned = row?.pinned ?: false,
                sourceId = playlist.sourceId, coverUrl = playlist.coverUrl, kind = playlist.kind,
            ),
        )
        if (!songsChanged && row != null) return
        val rows = database.playlists().tracksOf(playlist.id)
        val byUri = rows.filter { it.localUri != null }.associate { it.localUri!! to it.id }
        val byVideoId = rows.filter { it.videoId != null }.associate { it.videoId!! to it.id }
        val bySpotifyId = rows.filter { it.videoId == null && it.spotifyId != null }.associate { it.spotifyId!! to it.id }
        database.playlistWrites().clearEntries(playlist.id)
        database.playlists().insertEntries(
            playlist.songs.mapIndexed { index, song ->
                PlaylistEntryEntity(
                    playlistId = playlist.id,
                    trackId = byVideoId[song.videoId]
                        ?: song.localUri?.let { byUri[it] }
                        ?: song.spotifyId?.let { bySpotifyId[it] }
                        ?: database.tracks().upsertByVideoId(song.toTrack()),
                    position = index,
                    addedAt = playlist.songsAddedAt[song.videoId] ?: 0L,
                )
            },
        )
    }

    private fun replace(updated: LocalPlaylist) {
        val before = _playlists.value.firstOrNull { it.id == updated.id }
        val stamped = updated.copy(updatedAt = System.currentTimeMillis()).datedAgainst(before)
        _playlists.value = _playlists.value.map { if (it.id == updated.id) stamped else it }
        persist(stamped, insert = false)
        if (before != null) {
            val had = before.songs.mapTo(HashSet()) { it.videoId }
            if (updated.songs.any { it.videoId !in had }) onSongsAdded?.invoke(updated.id)
        }
    }

    /** [entries] false: the songs are as stored already, only the row (and [origin]) is written. */
    private fun persist(playlist: LocalPlaylist, insert: Boolean, origin: ImportedOrigin? = null, entries: Boolean = true): Job? {
        val database = db ?: return null
        return scope.launch {
            writeLock.withLock {
                val now = System.currentTimeMillis()
                // The date the list carries, so that reading it back changes nothing about it.
                val made = playlist.addedAt.takeIf { it > 0 } ?: now
                if (insert) database.playlists().upsert(PlaylistEntity(playlist.id, playlist.title, made, now, sourceId = playlist.sourceId, coverUrl = playlist.coverUrl, kind = playlist.kind))
                else database.playlists().byId(playlist.id)?.let { database.playlists().upsert(it.copy(updatedAt = now, coverUrl = playlist.coverUrl)) }
                val originRow = origin?.let {
                    PlaylistOriginEntity(playlist.id, it.snapshot?.let(PlaylistSnapshot::encode), it.syncedAt, it.originTitle)
                }
                // A new copy's: right after its playlist's row, which the foreign key needs to be there first. Never
                // worth failing the songs' write over, so outside their transaction.
                if (originRow != null && insert) runCatching { database.origins().putOrigin(originRow) }
                database.withTransaction {
                    // A refresh's: with the songs it describes, so the snapshot and the songs never disagree.
                    if (originRow != null && !insert) database.origins().putOrigin(originRow)
                    if (!entries) return@withTransaction
                    database.playlistWrites().clearEntries(playlist.id)
                    database.playlists().insertEntries(
                        playlist.songs.mapIndexed { index, song ->
                            PlaylistEntryEntity(
                                playlistId = playlist.id,
                                trackId = database.tracks().upsertByVideoId(song.toTrack()),
                                position = index,
                                addedAt = playlist.songsAddedAt[song.videoId] ?: 0L,
                            )
                        },
                    )
                }
            }
        }
    }
}

/**
 * This playlist with [LocalPlaylist.songsAddedAt] for exactly its songs: each one [before] already had keeps the
 * date it had there (unknown stays unknown), and each one it did not is added at [now], unless this playlist
 * already gives it one (a song swapped for another keeps the date of the one it replaced). Every write of the songs
 * goes through this, so a reorder, a removal or a refresh never moves a song's date, and an addition is dated once.
 */
internal fun LocalPlaylist.datedAgainst(before: LocalPlaylist?, now: Long = System.currentTimeMillis()): LocalPlaylist {
    val had = before?.songs?.mapTo(HashSet()) { it.videoId }.orEmpty()
    val dates = songs.associate { song ->
        song.videoId to if (song.videoId in had) before?.songsAddedAt?.get(song.videoId) ?: 0L
        else songsAddedAt[song.videoId] ?: now
    }.filterValues { it > 0 }
    return copy(songsAddedAt = dates)
}

internal fun TrackEntity.toSong() = Song(
    videoId = videoId ?: localUri.orEmpty(),
    title = title,
    artist = artist,
    thumbnailUrl = thumbnailUrl,
    durationText = durationText,
    artistId = artistId,
    albumId = albumId,
    albumName = album,
    isVideo = isVideo,
    localUri = localUri,
    localPath = path,
    localGenre = genre,
    trackNumber = trackNumber,
    spotifyId = spotifyId,
    localDateModifiedSeconds = modifiedAt,
)
