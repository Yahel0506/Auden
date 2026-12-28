package com.music.bitchord.data.canvas

import android.content.Context
import android.net.Uri
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.Http
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.download.Downloads
import com.music.bitchord.download.offlinePackageDirName
import dev.auden.offline.OfflineMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** The two kinds of moving picture a song can have, chosen apart: Spotify's Canvas, and the animated cover. */
enum class ClipKind { VIDEO, COVER }

/** A clip kept on the phone: [file] is its playlist or its video, in the folder [key]. */
@Serializable
internal data class SavedClip(
    val key: String,
    val file: String,
    val url: String,
    val source: CanvasSource,
)

/** What is known of one song and one [ClipKind]. */
@Serializable
internal data class ClipSlot(
    /** Asked for and not settled yet. */
    val wanted: Boolean = false,
    val clip: SavedClip? = null,
    /** Looked for, and the song has none. */
    val none: Boolean = false,
    val failures: Int = 0,
)

/** A downloaded song's clips. The names are kept to find them for another version of the song, and for its album. */
@Serializable
internal data class SongClips(
    val title: String,
    val artist: String,
    val album: String? = null,
    val video: ClipSlot = ClipSlot(),
    val cover: ClipSlot = ClipSlot(),
) {
    fun slot(kind: ClipKind) = if (kind == ClipKind.VIDEO) video else cover
    fun with(kind: ClipKind, slot: ClipSlot) = if (kind == ClipKind.VIDEO) copy(video = slot) else copy(cover = slot)

    /**
     * The clip to show, of the [kinds] turned on, the preferred first. [settledOnly]: only when it is the answer a lookup
     * would give, so that a saved clip never takes the place of a preferred one nobody has looked for.
     */
    fun choose(kinds: List<ClipKind>, settledOnly: Boolean): SavedClip? {
        for (kind in kinds) {
            val slot = slot(kind)
            slot.clip?.let { return it }
            if (settledOnly && !slot.none) return null
        }
        return null
    }
}

/**
 * Spotify Canvas and animated covers kept with the songs that are downloaded, so they play without a connection.
 *
 * Each kind has its switch ([AppSettings.downloadCanvas], [AppSettings.downloadAnimatedCovers]). With it on, a song that
 * finishes downloading has its clip looked for and saved; the songs already there are asked about when it is turned on
 * ([wantForSaved]). The work is a [ClipWorker], under the same Wi-Fi rule as the songs, so it goes on by itself where it
 * was left. A song's clips go with its download.
 *
 * An album's songs share one cover, so clips are kept by address, once, and removed when no song has them.
 */
object CanvasDownloads {
    private const val TAG = "CanvasDownloads"
    private const val WORK = "canvas-downloads"

    /** How many times a clip that was found is tried before the song goes without it. */
    private const val MAX_FAILURES = 4

    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = MapSerializer(String.serializer(), SongClips.serializer())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val draining = Mutex()
    private val writing = Any()
    private lateinit var root: File
    private lateinit var record: File

    private val _songs = MutableStateFlow<Map<String, SongClips>>(emptyMap())
    internal val songs: StateFlow<Map<String, SongClips>> = _songs.asStateFlow()

    /** After the downloads' own record and the settings are in. */
    fun init(context: Context) {
        val app = context.applicationContext
        root = File(app.filesDir, "canvas")
        record = File(app.filesDir, "canvas-downloads.json")
        val known = runCatching { json.decodeFromString(serializer, record.readText()) }.getOrDefault(emptyMap())
        _songs.value = known.filterKeys { it in Downloads.saved.value }
        scope.launch {
            if (_songs.value.size != known.size) write()
            sweep()
            if (pending() > 0) schedule(app)
            var before = Downloads.saved.value.keys
            Downloads.saved.collect { saved ->
                val gone = before - saved.keys
                val come = saved.keys - before
                before = saved.keys
                if (gone.isNotEmpty()) forget(gone)
                val kinds = wantedKinds()
                if (come.isNotEmpty() && kinds.isNotEmpty()) want(app, come, kinds)
            }
        }
        scope.launch { AppSettings.wifiOnlyDownloads.drop(1).collect { if (pending() > 0) schedule(app, again = true) } }
        // Connecting Spotify is what the Canvas asked for without it were waiting on.
        scope.launch { AppSettings.spotifySpdcToken.drop(1).collect { if (pending() > 0) schedule(app) } }
    }

    private fun wantedKinds(): Set<ClipKind> = buildSet {
        if (AppSettings.downloadCanvas.value) add(ClipKind.VIDEO)
        if (AppSettings.downloadAnimatedCovers.value) add(ClipKind.COVER)
    }

    /** How many downloaded songs there are to ask about when [kind] is turned on: those without an answer for it. */
    fun missing(kind: ClipKind): Int =
        Downloads.savedMetadata.value.keys.count { id -> _songs.value[id]?.slot(kind)?.let { it.clip == null && !it.none } != false }

    /** [kind], for every song that is already downloaded. */
    fun wantForSaved(context: Context, kind: ClipKind) = want(context, Downloads.savedMetadata.value.keys, setOf(kind))

    /** [kind] was turned off: what has not come yet is not asked for any more. What is saved stays with its song. */
    fun stopWanting(kind: ClipKind) = update { all ->
        all.mapValues { (_, song) -> song.with(kind, song.slot(kind).copy(wanted = false)) }
    }

    private fun want(context: Context, ids: Collection<String>, kinds: Set<ClipKind>) {
        val known = Downloads.savedMetadata.value
        update { all ->
            all + ids.mapNotNull { id ->
                val meta = known[id] ?: return@mapNotNull null
                var song = all[id]?.copy(album = all[id]?.album ?: meta.albumName) ?: SongClips(meta.title, meta.artist, meta.albumName)
                kinds.forEach { kind ->
                    if (song.slot(kind).clip == null) song = song.with(kind, ClipSlot(wanted = true))
                }
                id to song
            }
        }
        if (pending() > 0) schedule(context)
    }

    /** How many songs still have a clip to come. */
    internal fun pending(songs: Map<String, SongClips> = _songs.value): Int =
        songs.values.count { song -> ClipKind.entries.any { song.slot(it).wanted && it.canBeAsked } }

    /** Spotify answers nothing at all without the listener's session: its clips stay asked for until there is one. */
    private val ClipKind.canBeAsked: Boolean
        get() = this == ClipKind.COVER || AppSettings.spotifySpdcToken.value.isNotBlank()

    // ---- Playing --------------------------------------------------------------------------------------------

    /** The kinds the listener shows, the preferred one first: the order [CanvasRepository] asks in. */
    private fun shownKinds(): List<ClipKind> {
        val video = ClipKind.VIDEO.takeIf { AppSettings.backgroundVideo.value }
        val cover = ClipKind.COVER.takeIf { AppSettings.animatedCanvas.value }
        return if (AppSettings.prioritizeSpotifyCanvas.value) listOfNotNull(video, cover) else listOfNotNull(cover, video)
    }

    /** The saved clip of [song], or of the same song saved as another version of it. See [SongClips.choose]. */
    fun saved(song: Song, settledOnly: Boolean): CanvasArtwork? {
        val all = _songs.value
        if (all.isEmpty()) return null
        val clips = all[song.videoId] ?: run {
            val title = song.title.normalizeForMatch()
            val artists = splitArtists(song.artist)
            all.values.firstOrNull { it.title.normalizeForMatch() == title && splitArtists(it.artist) == artists }
        } ?: return null
        return clips.choose(shownKinds(), settledOnly)?.artwork(clips)
    }

    /** The cover saved with any song of the album. */
    fun savedForAlbum(album: String, artist: String): CanvasArtwork? {
        val name = album.normalizeForMatch()
        val credits = splitArtists(artist).toSet()
        if (name.isEmpty() || ClipKind.COVER !in shownKinds()) return null
        return _songs.value.values.firstNotNullOfOrNull { song ->
            val same = song.album?.normalizeForMatch() == name && splitArtists(song.artist).any { it in credits }
            song.cover.clip?.takeIf { same }?.artwork(song)
        }
    }

    private fun SavedClip.artwork(song: SongClips): CanvasArtwork? {
        val local = File(File(root, key), file)
        if (!local.isFile) return null
        return CanvasArtwork(
            url = Uri.fromFile(local).toString(),
            fallbackUrl = url,
            title = song.title,
            artist = song.artist,
            album = song.album,
            source = source,
        )
    }

    // ---- Fetching -------------------------------------------------------------------------------------------

    private fun schedule(context: Context, again: Boolean = false) {
        val network = if (AppSettings.wifiOnlyDownloads.value) NetworkType.UNMETERED else NetworkType.CONNECTED
        runCatching {
            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK,
                // A worker that is running takes what was just added; one waiting on Wi-Fi keeps waiting.
                if (again) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<ClipWorker>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .build(),
            )
        }.onFailure { Log.w(TAG, "could not schedule: ${it.message}") }
    }

    /** Fetches what is wanted, one clip at a time. False when something is left for another try. */
    internal suspend fun drain(): Boolean = draining.withLock {
        val passed = HashSet<Pair<String, ClipKind>>()
        while (true) {
            currentCoroutineContext().ensureActive()
            if (!::root.isInitialized || OfflineMode.remoteBlocked) return@withLock pending() == 0
            val (id, kind) = next(passed) ?: break
            passed += id to kind
            fetch(id, kind)
        }
        pending() == 0
    }

    private fun next(passed: Set<Pair<String, ClipKind>>): Pair<String, ClipKind>? {
        _songs.value.forEach { (id, song) ->
            ClipKind.entries.forEach { kind -> if (song.slot(kind).wanted && kind.canBeAsked && (id to kind) !in passed) return id to kind }
        }
        return null
    }

    private suspend fun fetch(id: String, kind: ClipKind) {
        val song = _songs.value[id] ?: return
        val found = CanvasRepository.find(song.title, song.artist, song.album, kind)
        if (found == null) {
            // Nobody answering because there is no way out is not the song having none.
            if (OfflineMode.remoteBlocked) return
            // Nor is a Spotify session that did not open.
            if (kind == ClipKind.VIDEO && SpotifyToken.accessToken() == null) return
            settle(id, kind) { ClipSlot(none = true) }
            return
        }
        // The rendition the phone's player shows; the square one where there is no other.
        val address = found.portraitUrl ?: found.url
        val saved = try {
            save(address)
        } catch (e: IOException) {
            Log.d(TAG, "$kind of '${song.title}' not saved: ${e.message}")
            if (!OfflineMode.remoteBlocked) {
                settle(id, kind) { slot ->
                    if (slot.failures + 1 >= MAX_FAILURES) ClipSlot(none = true) else slot.copy(failures = slot.failures + 1)
                }
            }
            return
        }
        settle(id, kind) { ClipSlot(clip = SavedClip(saved.first, saved.second, address, found.source)) }
        // Deleted while its clip came: nothing of it stays.
        if (_songs.value[id] == null) sweep()
    }

    private fun settle(id: String, kind: ClipKind, slot: (ClipSlot) -> ClipSlot) = update { all ->
        val song = all[id] ?: return@update all
        all + (id to song.with(kind, slot(song.slot(kind))))
    }

    /** The clip at [address] in its own folder, whole or not at all: the folder's name and the file to play in it. */
    private suspend fun save(address: String): Pair<String, String> = withContext(Dispatchers.IO) {
        val key = offlinePackageDirName(address)
        val home = File(root, key)
        listOf(PLAYLIST, VIDEO).firstOrNull { File(home, it).isFile }?.let { return@withContext key to it }
        val work = File(root, "$key.part")
        work.deleteRecursively()
        if (!work.mkdirs()) throw IOException("no folder for the clip")
        try {
            val name = if (address.substringBefore('?').endsWith(".m3u8", ignoreCase = true)) {
                savePlaylist(address, work)
                PLAYLIST
            } else {
                fetchTo(address, File(work, VIDEO))
                VIDEO
            }
            home.deleteRecursively()
            if (!work.renameTo(home)) throw IOException("the clip could not be put in its place")
            key to name
        } finally {
            work.deleteRecursively()
        }
    }

    private suspend fun savePlaylist(address: String, into: File) {
        var url = address
        var text = fetchText(url)
        HlsClip.choose(HlsClip.variants(text))?.let { variant ->
            url = resolve(url, variant.uri)
            text = fetchText(url)
        }
        if (!HlsClip.isPlaylist(text) || HlsClip.isEncrypted(text)) throw IOException("not a playlist that can be saved")
        val files = HlsClip.files(text)
        if (files.isEmpty()) throw IOException("empty playlist")
        val names = files.withIndex().associate { (i, remote) -> remote to "part-$i.mp4" }
        names.forEach { (remote, local) ->
            currentCoroutineContext().ensureActive()
            fetchTo(resolve(url, remote), File(into, local))
        }
        File(into, PLAYLIST).writeText(HlsClip.localized(text, names))
    }

    private fun resolve(base: String, reference: String): String =
        base.toHttpUrlOrNull()?.resolve(reference)?.toString() ?: throw IOException("bad address in the playlist")

    private fun fetchText(url: String): String = Http.client.newCall(Request.Builder().url(url).build()).execute().use {
        if (!it.isSuccessful) throw IOException("HTTP ${it.code}")
        it.body?.string() ?: throw IOException("empty answer")
    }

    private fun fetchTo(url: String, file: File) {
        if (file.parentFile!!.usableSpace < MIN_FREE_BYTES) throw IOException("no space left for clips")
        Http.client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val body = response.body ?: throw IOException("empty answer")
            file.outputStream().use { body.byteStream().copyTo(it) }
        }
    }

    // ---- The record -----------------------------------------------------------------------------------------

    private fun forget(ids: Set<String>) {
        update { it - ids }
        sweep()
    }

    /** Removes the clips no song has any more. */
    private fun sweep() {
        val used = _songs.value.values.flatMapTo(HashSet()) { listOfNotNull(it.video.clip?.key, it.cover.clip?.key) }
        root.listFiles()?.forEach { if (it.name !in used && !it.name.endsWith(".part")) it.deleteRecursively() }
    }

    private fun update(change: (Map<String, SongClips>) -> Map<String, SongClips>) {
        synchronized(writing) {
            val next = change(_songs.value)
            if (next == _songs.value) return
            _songs.value = next
            write()
        }
    }

    private fun write() = synchronized(writing) {
        runCatching {
            val part = File(record.path + ".part")
            part.writeText(json.encodeToString(serializer, _songs.value))
            if (!part.renameTo(record)) throw IOException("record not replaced")
        }.onFailure { Log.w(TAG, "record not written: ${it.message}") }
    }

    private const val PLAYLIST = "clip.m3u8"
    private const val VIDEO = "clip.mp4"
    private const val MIN_FREE_BYTES = 200L * 1024 * 1024
}

/** Runs [CanvasDownloads.drain] when there is the network for it. */
class ClipWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = if (CanvasDownloads.drain()) Result.success() else Result.retry()
}
