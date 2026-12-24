package com.music.bitchord.data

import android.content.Context
import android.content.SharedPreferences
import com.music.bitchord.data.model.Song
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * A playlist of files on this device, made in the Local Music folder's
 * Playlists tab — the offline player's own playlists, which never touch the
 * account. [LIKED_ID] is always there and always first.
 *
 * Tracks are held by [Song.localUri], the one thing about a file that the
 * folder, the player and a download all agree on. A track's row is kept whole
 * so the page can be drawn without listing the device first; whether the file
 * is still there is asked when the page is read (see
 * [LocalMediaRepository.present]), not by rewriting the record.
 */
data class OfflinePlaylist(
    val id: String,
    val title: String,
    /** In the order they were added; the newest like first for [LIKED_ID]. */
    val songs: List<Song>,
    /** When each song went in, in ms, by its uri; missing when unknown (added before this was kept). Not for [LIKED_ID]. */
    val songsAddedAt: Map<String, Long> = emptyMap(),
) {
    val browseId: String get() = OfflinePlaylists.PREFIX + id
    val isLiked: Boolean get() = id == OfflinePlaylists.LIKED_ID
}

/**
 * The store behind [OfflinePlaylist]: in memory as a [StateFlow], on disk as
 * one JSON document written off the main thread.
 *
 * Writes are conflated — ten likes in a row are ten state updates and at most
 * a couple of disk writes, each of the newest state — so nothing here ever
 * waits on the disk.
 */
object OfflinePlaylists {
    /**
     * Under `local:` like every other page whose tracks are on the device —
     * which keeps the download button off it — in a segment of its own.
     */
    const val PREFIX = "local:offline:"
    const val LIKED_ID = "liked"

    private const val PREF_NAME = "bitchord_offline_playlists"
    private const val KEY_PLAYLISTS = "playlists_json"

    private lateinit var prefs: SharedPreferences
    private val lock = Any()
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** The stored document could not be read: what is in memory is not what the listener has. */
    @Volatile private var unreadable = false

    /** False until [init], and when the store could not be read: an empty Liked then means nothing. */
    val isReadable: Boolean get() = this::prefs.isInitialized && !unreadable

    /**
     * A linked device's changes to Liked: [change] is handed its songs as they are now and returns the new ones, or
     * the same list for none. Returns whether the store is on disk.
     */
    fun applySync(change: (List<Song>) -> List<Song>): Boolean {
        if (!isReadable) return false
        mutate { list ->
            val liked = list.firstOrNull { it.isLiked } ?: OfflinePlaylist(LIKED_ID, likedTitle, emptyList())
            val songs = change(liked.songs)
            if (songs === liked.songs) list else listOf(liked.copy(songs = songs.map { it.stored() })) + list.filterNot { it.isLiked }
        }
        return flush()
    }

    /** Set by [init] to the app's own wording for the built-in playlist. */
    private var likedTitle = "Liked songs"

    private val _playlists = MutableStateFlow(listOf(OfflinePlaylist(LIKED_ID, likedTitle, emptyList())))
    val playlists: StateFlow<List<OfflinePlaylist>> = _playlists.asStateFlow()

    private val _liked = MutableStateFlow<Set<String>>(emptySet())

    /**
     * What is in [LIKED_ID], for a heart to be drawn without a scan: a file by its [Song.localUri], a stream (liked
     * without an account, or kept here after signing out) by its video id.
     */
    val liked: StateFlow<Set<String>> = _liked.asStateFlow()

    private const val KEY_HIDDEN = "hidden_account_likes"
    private val _hidden = MutableStateFlow<Set<String>>(emptySet())

    /**
     * Songs the account likes that the listener un-liked while their likes stay on this device only: hidden from
     * the merged view, never sent to the account (the account's own list is left as it is).
     */
    val hiddenAccountLikes: StateFlow<Set<String>> = _hidden.asStateFlow()

    fun hideAccountLike(videoId: String) = setHidden(_hidden.value + videoId)

    fun showAccountLike(videoId: String) {
        if (videoId in _hidden.value) setHidden(_hidden.value - videoId)
    }

    private fun setHidden(ids: Set<String>) {
        _hidden.value = ids
        if (this::prefs.isInitialized) prefs.edit().putStringSet(KEY_HIDDEN, ids).apply()
    }

    /** The streamed songs liked on this device, newest first: what an account may be offered when one is signed in. */
    fun likedStreams(): List<Song> =
        _playlists.value.firstOrNull { it.isLiked }?.songs.orEmpty().filter { it.localUri == null }

    /** A song's key in the liked set: the file for a file, the video id for a stream. */
    fun likeKey(song: Song): String = song.localUri ?: song.videoId

    fun init(context: Context, likedTitle: String) {
        if (this::prefs.isInitialized) return
        this.likedTitle = likedTitle
        prefs = context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        _hidden.value = prefs.getStringSet(KEY_HIDDEN, emptySet()).orEmpty().toSet()
        publish(load())
        // Everything after what was just read, however soon it comes: a like
        // made before this collector is up is still the newest state when it is.
        val loaded = _playlists.value
        io.launch {
            playlists.filter { it !== loaded }.conflate().collect { persist(it) }
        }
    }

    fun isOfflinePlaylist(browseId: String?): Boolean = browseId?.startsWith(PREFIX) == true

    fun isLikedPage(browseId: String?): Boolean = browseId == PREFIX + LIKED_ID

    fun get(browseId: String?): OfflinePlaylist? {
        val id = browseId?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX) ?: return null
        return _playlists.value.firstOrNull { it.id == id }
    }

    fun isLiked(song: Song): Boolean = likeKey(song) in _liked.value

    /**
     * When the playlist [browseId] names was made, in ms, read back from its id ([create] makes it from the clock);
     * null for Liked, which was never made, and for anything else.
     */
    fun createdAt(browseId: String?): Long? {
        val id = browseId?.takeIf { it.startsWith(PREFIX) }?.removePrefix(PREFIX) ?: return null
        if (id == LIKED_ID || !id.startsWith("p")) return null
        return id.drop(1).toLongOrNull(36)?.takeIf { it > 0 }
    }

    /** Likes or unlikes a song kept on the device — a file, or a stream; returns whether it is liked now. */
    fun toggleLike(song: Song): Boolean {
        val key = likeKey(song)
        var nowLiked = false
        mutate { list ->
            nowLiked = key !in _liked.value
            list.map { playlist ->
                if (!playlist.isLiked) return@map playlist
                val rest = playlist.songs.filterNot { likeKey(it) == key }
                playlist.copy(songs = if (nowLiked) listOf(song.stored()) + rest else rest)
            }
        }
        return nowLiked
    }

    /**
     * Adds [songs] to Liked after every like already there, in the order given — an imported list keeps its own
     * order, under the likes made here — leaving out any already liked (by key, or by video id: a downloaded file
     * liked here is the same song as its stream) and repeats.
     * One state change for the whole batch, so one write of the store rather than one per song. Returns how many
     * went in.
     */
    fun appendLikes(songs: List<Song>): Int {
        var added = 0
        mutate { list ->
            val liked = list.firstOrNull { it.isLiked } ?: OfflinePlaylist(LIKED_ID, likedTitle, emptyList())
            val known = HashSet<String>()
            liked.songs.forEach { known.add(likeKey(it)); if (it.videoId.isNotBlank()) known.add(it.videoId) }
            val fresh = songs.filter { song ->
                val key = likeKey(song)
                if (song.videoId.isBlank() || key in known || song.videoId in known) return@filter false
                known.add(key)
                known.add(song.videoId)
                true
            }.map { it.stored() }
            added = fresh.size
            if (fresh.isEmpty()) list
            else listOf(liked.copy(songs = liked.songs + fresh)) + list.filterNot { it.isLiked }
        }
        return added
    }

    private const val KEY_ACCOUNT_LIKES_IMPORTED = "account_likes_imported"

    /** Whether the account's Liked Music has been brought into Liked, whole (see `AccountLikesMigration`). */
    fun accountLikesImported(): Boolean =
        this::prefs.isInitialized && prefs.getBoolean(KEY_ACCOUNT_LIKES_IMPORTED, false)

    /**
     * Writes the store to disk now, and waits for it — with the account likes marked imported in the same write,
     * when [markAccountLikesImported]. One file, one commit: the mark can never be on disk without the likes it
     * stands for. Returns whether the write went through.
     */
    fun flush(markAccountLikesImported: Boolean = false): Boolean {
        if (!this::prefs.isInitialized) return false
        while (true) {
            // Encoded outside the lock, so a heart tapped meanwhile is not kept waiting; written only if still current.
            val list = _playlists.value
            val text = encode(list)
            synchronized(lock) {
                if (list === _playlists.value) {
                    return runCatching {
                        val editor = prefs.edit().putString(KEY_PLAYLISTS, text)
                        if (markAccountLikesImported) editor.putBoolean(KEY_ACCOUNT_LIKES_IMPORTED, true)
                        editor.commit()
                    }.getOrDefault(false)
                }
            }
        }
    }

    /** A new, empty playlist — or one holding [songs], when it was made to take them. */
    fun create(title: String, songs: List<Song> = emptyList()): OfflinePlaylist {
        val now = System.currentTimeMillis()
        val kept = songs.filter { it.localUri != null }.distinctBy { it.localUri }.map { it.stored() }
        val playlist = OfflinePlaylist(
            id = "p" + now.toString(36),
            title = title.trim(),
            songs = kept,
            songsAddedAt = kept.associate { it.localUri!! to now },
        )
        mutate { it + playlist }
        return playlist
    }

    class AddResult(val added: Int, val alreadyThere: Int)

    /**
     * Adds [songs] to every playlist in [ids], each at most once per playlist.
     * [AddResult.added] counts the playlists that took at least one of them.
     */
    fun add(ids: Collection<String>, songs: List<Song>): AddResult {
        val incoming = songs.filter { it.localUri != null }.distinctBy { it.localUri }
        var added = 0
        var alreadyThere = 0
        val now = System.currentTimeMillis()
        mutate { list ->
            list.map { playlist ->
                if (playlist.id !in ids) return@map playlist
                val known = playlist.songs.mapTo(HashSet()) { it.localUri }
                val fresh = incoming.filter { known.add(it.localUri) }.map { it.stored() }
                if (fresh.isEmpty()) {
                    alreadyThere++
                    return@map playlist
                }
                added++
                // Liked keeps its newest first, as a like from the menu does.
                if (playlist.isLiked) playlist.copy(songs = fresh + playlist.songs)
                else playlist.copy(
                    songs = playlist.songs + fresh,
                    songsAddedAt = playlist.songsAddedAt + fresh.associate { it.localUri!! to now },
                )
            }
        }
        return AddResult(added, alreadyThere)
    }

    fun remove(browseId: String, song: Song) {
        val id = browseId.removePrefix(PREFIX)
        val key = song.localUri ?: return
        mutate { list ->
            list.map {
                if (it.id == id) it.copy(songs = it.songs.filterNot { s -> s.localUri == key }, songsAddedAt = it.songsAddedAt - key)
                else it
            }
        }
    }

    /** Liked is the app's, not the user's: it can't be renamed or deleted. */
    fun rename(browseId: String, title: String) {
        val id = browseId.removePrefix(PREFIX)
        if (id == LIKED_ID || title.isBlank()) return
        mutate { list -> list.map { if (it.id == id) it.copy(title = title.trim()) else it } }
    }

    fun delete(browseId: String) {
        val id = browseId.removePrefix(PREFIX)
        if (id == LIKED_ID) return
        mutate { list -> list.filterNot { it.id == id } }
    }

    /**
     * The whole store, for a backup: the playlists (Liked first, the likes in it) and the hidden account likes.
     * Taken from memory, not off the disk, so a like made a moment ago is in it even if its write is pending.
     */
    fun exportPrefs(): Map<String, Any?> {
        if (!this::prefs.isInitialized) return emptyMap()
        return synchronized(lock) {
            prefs.all + mapOf(KEY_PLAYLISTS to encode(_playlists.value), KEY_HIDDEN to _hidden.value)
        }
    }

    /**
     * Replaces the store with what a backup carried, on disk and in memory. A replace, as the settings
     * are: keys the backup does not have are cleared.
     */
    fun importPrefs(values: Map<String, Any?>) {
        if (!this::prefs.isInitialized) return
        synchronized(lock) {
            prefs.edit().apply {
                clear()
                values.forEach { (key, value) ->
                    when (value) {
                        is Boolean -> putBoolean(key, value)
                        is Int -> putInt(key, value)
                        is Long -> putLong(key, value)
                        is Float -> putFloat(key, value)
                        is String -> putString(key, value)
                        is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
                        else -> Unit
                    }
                }
            }.commit()
            _hidden.value = prefs.getStringSet(KEY_HIDDEN, emptySet()).orEmpty().toSet()
            publish(load())
        }
    }

    private inline fun mutate(change: (List<OfflinePlaylist>) -> List<OfflinePlaylist>) {
        synchronized(lock) { publish(change(_playlists.value)) }
    }

    /** Sets the list and the liked set together, Liked pinned first. */
    private fun publish(list: List<OfflinePlaylist>) {
        val liked = list.firstOrNull { it.isLiked } ?: OfflinePlaylist(LIKED_ID, likedTitle, emptyList())
        val ordered = listOf(liked.copy(title = likedTitle)) + list.filterNot { it.isLiked }
        _playlists.value = ordered
        _liked.value = liked.songs.mapTo(HashSet()) { likeKey(it) }
    }

    /**
     * Only what playing and drawing a row needs. The queue fields a song picks
     * up on its way through the player are left behind: they describe where it
     * was played from last, not the file.
     */
    private fun Song.stored(): Song = Song(
        videoId = videoId,
        title = title,
        artist = artist,
        thumbnailUrl = thumbnailUrl,
        durationText = durationText,
        artistId = artistId,
        albumId = albumId,
        albumName = albumName,
        localUri = localUri,
        localPath = localPath,
        localDateAddedSeconds = localDateAddedSeconds,
        localDateModifiedSeconds = localDateModifiedSeconds,
        trackNumber = trackNumber,
    )

    private fun load(): List<OfflinePlaylist> {
        unreadable = false
        val raw = prefs.getString(KEY_PLAYLISTS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).map { i ->
                val obj = array.getJSONObject(i)
                val songs = obj.getJSONArray("songs")
                val dates = obj.optJSONObject("addedAt")
                OfflinePlaylist(
                    id = obj.getString("id"),
                    title = obj.optString("title"),
                    songs = (0 until songs.length()).mapNotNull { songFrom(songs.getJSONObject(it)) },
                    songsAddedAt = dates?.keys()?.asSequence()?.associateWith { dates.getLong(it) }.orEmpty(),
                )
            }
        }.getOrElse {
            unreadable = true
            DebugLog.w("BitChord", "Offline playlists unreadable: ${it.message}")
            emptyList()
        }
    }

    private fun persist(list: List<OfflinePlaylist>) {
        // Only while [list] is still the newest, checked again under the lock as it is handed to the preferences:
        // a write of an older state can then never land after a [flush] of a newer one. A newer state is on its
        // way to this collector anyway. Encoded outside the lock, which a heart on the main thread also takes.
        if (list !== _playlists.value) return
        runCatching {
            val text = encode(list)
            synchronized(lock) {
                if (list === _playlists.value) prefs.edit().putString(KEY_PLAYLISTS, text).apply()
            }
        }.onFailure { DebugLog.w("BitChord", "Offline playlists not saved: ${it.message}") }
    }

    private fun encode(list: List<OfflinePlaylist>): String {
        val array = JSONArray()
        list.forEach { playlist ->
            val songs = JSONArray()
            playlist.songs.forEach { songs.put(it.toJson()) }
            array.put(
                JSONObject()
                    .put("id", playlist.id)
                    .put("title", playlist.title)
                    .put("songs", songs)
                    .put("addedAt", JSONObject(playlist.songsAddedAt)),
            )
        }
        return array.toString()
    }

    private fun Song.toJson(): JSONObject = JSONObject().apply {
        put("videoId", videoId)
        put("title", title)
        put("artist", artist)
        putOpt("thumbnailUrl", thumbnailUrl)
        putOpt("durationText", durationText)
        putOpt("artistId", artistId)
        putOpt("albumId", albumId)
        putOpt("albumName", albumName)
        putOpt("localUri", localUri)
        putOpt("localPath", localPath)
        localDateAddedSeconds?.let { put("added", it) }
        localDateModifiedSeconds?.let { put("modified", it) }
        trackNumber?.let { put("track", it) }
    }

    private fun songFrom(obj: JSONObject): Song? {
        fun JSONObject.text(key: String): String? = if (isNull(key)) null else optString(key).takeIf { it.isNotEmpty() }
        // A file is held by its uri; a stream, liked without an account, by its video id.
        val uri = obj.text("localUri")
        val videoId = obj.text("videoId") ?: uri ?: return null
        return Song(
            videoId = videoId,
            title = obj.optString("title"),
            artist = obj.optString("artist"),
            thumbnailUrl = obj.text("thumbnailUrl"),
            durationText = obj.text("durationText"),
            artistId = obj.text("artistId"),
            albumId = obj.text("albumId"),
            albumName = obj.text("albumName"),
            localUri = uri,
            localPath = obj.text("localPath"),
            localDateAddedSeconds = if (obj.has("added")) obj.getLong("added") else null,
            localDateModifiedSeconds = if (obj.has("modified")) obj.getLong("modified") else null,
            trackNumber = if (obj.has("track")) obj.getInt("track") else null,
        )
    }
}

/**
 * As the Playlists tab lists it and its page opens — the same [LocalGroup]
 * an album out of the folder is. Liked keeps its heart rather than borrowing
 * the sleeve of whatever was liked last.
 */
fun OfflinePlaylist.toGroup(): LocalGroup = LocalGroup(
    browseId = browseId,
    title = title,
    subtitle = "",
    thumbnailUrl = if (isLiked) null else songs.firstNotNullOfOrNull { it.thumbnailUrl },
    type = com.music.bitchord.data.model.BrowseType.PLAYLIST,
    songs = songs,
)
