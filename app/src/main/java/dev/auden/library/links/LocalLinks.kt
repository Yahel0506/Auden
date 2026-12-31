package dev.auden.library.links

import com.music.bitchord.data.local.withoutLeftOut
import android.content.Context
import com.music.bitchord.data.model.Song
import com.music.bitchord.download.Downloads
import dev.auden.library.db.AudenDb
import dev.auden.library.db.IdentSource
import dev.auden.library.db.IdentStatus
import dev.auden.library.db.TrackEntity
import dev.auden.library.db.TrackOrigin
import com.music.bitchord.download.SavedSongMetadata
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/** One file on the device that is a given song. */
data class LocalCopy(
    val uri: String,
    /** Absolute path, where the platform gave one. */
    val path: String?,
    val title: String,
    val artist: String,
    val album: String?,
    val durationText: String?,
    val sizeBytes: Long?,
    /** Kept in the app's own storage, which no other app can see. */
    val inAppStorage: Boolean,
    /** Downloaded by Auden itself, as opposed to a file the listener already had. */
    val downloadedByApp: Boolean,
    /**
     * The id the app's download is saved under, when it is another version of the song asked about (the single of an
     * album track): what deleting it has to name. Null when the download is the song's own, or the file is not one.
     */
    val ownerVideoId: String? = null,
) {
    val format: String? get() = (path ?: uri).substringAfterLast('.', "").takeIf { it.length in 2..5 && it.all(Char::isLetterOrDigit) }?.uppercase()
}

/**
 * Ties streamed songs to the files that already are them.
 *
 * A song in a playlist, a search or a feed carries a YouTube id and nothing
 * about the device. This finds, by metadata ([LocalMatchIndex]), any file in
 * the local library that is the same recording, so that song can be marked as
 * downloaded and played from the file. Nothing is written to disk: the links
 * are derived from the library index and recomputed when it changes, so moving
 * or deleting a file simply unlinks it.
 *
 * When more than one file matches — or a file and the app's own download —
 * every play picks one of them at random, and [copiesOf] lists them all.
 */
object LocalLinks {
    @Volatile private var index: LocalMatchIndex? = null
    private val cache = ConcurrentHashMap<String, List<LocalCopy>>()

    /**
     * Files that were found gone while the library index still listed them. Skipped by [copiesOf]
     * until the process ends, so one deleted outside the app cannot keep being picked for playback.
     */
    private val gone = ConcurrentHashMap.newKeySet<String>()

    /** [uri] is known not to exist any more: stop offering it, now. */
    fun markGone(uri: String) {
        if (!gone.add(uri)) return
        cache.clear()
        generation.incrementAndGet()
        _revision.value += 1
    }
    private val _revision = MutableStateFlow(0)

    /** Pairs the listener unlinked. Loaded on first use (see [init]); empty and unsaved until then. */
    @Volatile private var unlinked = UnlinkedPairs(null)

    /** Opens the persisted vetoes. Cheap and idempotent: call it before anything asks for a link. */
    @Synchronized fun init(context: Context) {
        if (unlinkedFile != null) return
        unlinkedFile = File(context.applicationContext.filesDir, UNLINKED_FILE)
        unlinked = UnlinkedPairs(unlinkedFile)
    }
    private var unlinkedFile: File? = null

    /** The listener said [videoId] and the file at [uri] are not the same recording. */
    fun isUnlinked(videoId: String?, uri: String?): Boolean = unlinked.contains(videoId, uri)

    /** What it takes to put an [unlink] back. */
    class UnlinkUndo internal constructor(
        internal val videoId: String,
        internal val uri: String,
        internal val original: TrackEntity?,
        internal val createdId: Long?,
    )

    /** The streamed id a file in the library is currently identified as, if any. */
    suspend fun linkedVideoId(context: Context, uri: String): String? = withContext(Dispatchers.IO) {
        AudenDb.get(context).tracks().byLocalUri(uri)?.videoId?.takeIf { !it.startsWith("content:") && !isUnlinked(it, uri) }
    }

    /**
     * Undoes the relation between the streamed song [videoId] and the file at [uri], for good: the pair is vetoed,
     * so neither the metadata matcher, the identifier nor the indexer relates them again.
     *
     * The file becomes a local-only song and the streamed song stays as it was, with its likes, playlists and
     * history: when one library row held both, the row stays the streamed song's and the file moves to a row of its
     * own. Returns what [relink] needs to put it back.
     */
    suspend fun unlink(context: Context, videoId: String, uri: String): UnlinkUndo = withContext(Dispatchers.IO) {
        init(context)
        val tracks = AudenDb.get(context).tracks()
        unlinked.add(videoId, uri)
        var original: TrackEntity? = null
        var created: Long? = null
        val row = tracks.byLocalUri(uri)
        if (row != null && row.videoId == videoId) {
            original = row
            if (row.origin == TrackOrigin.LOCAL) {
                tracks.update(
                    row.copy(
                        videoId = null, identStatus = IdentStatus.REJECTED, identSource = null,
                        suggestedVideoId = null, suggestedTitle = null, suggestedArtist = null,
                        identifiedAt = System.currentTimeMillis(),
                    ),
                )
            } else {
                // One row is both the streamed song and the file: the streamed song keeps the row.
                created = tracks.insert(
                    row.copy(
                        id = 0, videoId = null, origin = TrackOrigin.LOCAL, identStatus = IdentStatus.REJECTED,
                        identSource = null, suggestedVideoId = null, suggestedTitle = null, suggestedArtist = null,
                        thumbnailUrl = row.thumbnailUrl?.takeIf { it.startsWith("content:") },
                    ),
                )
                tracks.detachFiles(listOf(row.id))
            }
        }
        rebuild(context)
        UnlinkUndo(videoId, uri, original, created)
    }

    /** Puts an [unlink] back: the veto is lifted and the rows are as they were. */
    suspend fun relink(context: Context, undo: UnlinkUndo) = withContext(Dispatchers.IO) {
        init(context)
        val tracks = AudenDb.get(context).tracks()
        unlinked.remove(undo.videoId, undo.uri)
        undo.createdId?.let { tracks.delete(listOf(it)) }
        undo.original?.let { tracks.update(it) }
        rebuild(context)
    }

    /** Bumps whenever the library index is rebuilt, so lists can re-check their rows. */
    val revision: StateFlow<Int> = _revision.asStateFlow()

    suspend fun rebuild(context: Context) = withContext(Dispatchers.IO) {
        init(context)
        val tracks = AudenDb.get(context).tracks().all().withoutLeftOut(com.music.bitchord.data.local.LocalLeftOut.uris(context))
        index = LocalMatchIndex(tracks)
        android.util.Log.i("LocalLinks", "indexed ${index?.size} local tracks for matching")
        cache.clear()
        generation.incrementAndGet()
        _revision.value += 1
    }

    /** Every copy on the device of [song], the app's own download included. */
    fun copiesOf(song: Song): List<LocalCopy> = copiesOf(song, blocking = false)

    /** [blocking]: build the same-audio index here if it is not ready (only for the off-main snapshot worker). */
    private fun copiesOf(song: Song, blocking: Boolean): List<LocalCopy> {
        if (song.videoId.isBlank() && song.localUri == null) return emptyList()
        val own = ownDownload(song)
        // Another version of the song, downloaded: the same audio under an id of its own.
        val sameAudio = if (own == null) ownDownloadsOfSameAudio(song, blocking) else emptyList()
        val found = cache.getOrPut(song.videoId) {
            index?.matches(song, unlinked::contains).orEmpty().map { track ->
                LocalCopy(
                    uri = track.localUri!!,
                    path = track.path,
                    title = track.title,
                    artist = track.artist,
                    album = track.album,
                    durationText = track.durationText,
                    sizeBytes = track.sizeBytes,
                    inAppStorage = false,
                    downloadedByApp = false,
                )
            }
        }
        // The indexer also sees files the app downloaded into shared storage; those are `own`, not a second copy.
        val appOwned = listOfNotNull(own) + sameAudio
        val others = found.filter { copy -> appOwned.none { it.uri == copy.uri || (copy.path != null && it.path == copy.path) } }
        val all = (appOwned + others).filterNot { it.uri in gone }
        // A song that is itself a file on the device is one of its own copies, even
        // if the index has not met it yet — this is what is playing, or listed, or held.
        val self = song.localUri?.takeIf { (it.startsWith("content:") || it.startsWith("file:")) && all.none { c -> c.uri == it } }
            ?.let { uri ->
                LocalCopy(
                    uri = uri,
                    path = song.localPath,
                    title = song.title,
                    artist = song.artist,
                    album = song.albumName,
                    durationText = song.durationText,
                    sizeBytes = null,
                    inAppStorage = uri.startsWith("file:") && listOf("/Android/data/", "/data/user/", "/data/data/").any(uri::contains),
                    downloadedByApp = false,
                )
            }
        return all + listOfNotNull(self?.takeUnless { it.uri in gone })
    }

    /**
     * Whether [song] is on the device. Safe for rows: reads an immutable snapshot (one map hit), never normalises or
     * scans. A song the snapshot has not met reads false and is queued for the background worker, which publishes
     * the answer and bumps [revision]; when the library or downloads change, the worker recomputes every song it has
     * met and swaps the snapshot in one go, so rows keep the previous answers meanwhile.
     */
    fun has(song: Song): Boolean {
        val key = song.videoId.ifBlank { song.localUri ?: return false }
        // A song that is itself a file on the device needs no lookup.
        val uri = song.localUri
        if (uri != null && (uri.startsWith("content:") || uri.startsWith("file:")) && uri !in gone) return true
        val snap = snapshot
        if (snap.stamp.isStale()) kickWorker()
        val known = snap.has[key]
        if (known != null) return known
        if (askedFor.size > MAX_KNOWN) askedFor.clear()
        if (askedFor.putIfAbsent(key, song) == null) {
            pending.add(key)
            kickWorker()
        }
        return false
    }

    /** The ids among [songs] that are on the device, off one snapshot: for lists that ask about every row. */
    fun idsOnDevice(songs: List<Song>): Set<String> {
        val out = HashSet<String>()
        for (s in songs) if (has(s)) out.add(s.videoId)
        return out
    }

    private class Stamp(val gen: Int, val saved: Any?, val metadata: Any?) {
        fun isStale() = gen != generation.get() || saved !== Downloads.saved.value || metadata !== Downloads.savedMetadata.value
    }

    private class Snapshot(val stamp: Stamp, val has: Map<String, Boolean>)

    private val generation = java.util.concurrent.atomic.AtomicInteger()
    @Volatile private var snapshot = Snapshot(Stamp(-1, null, null), emptyMap())
    private val askedFor = ConcurrentHashMap<String, Song>()
    private val pending = ConcurrentHashMap.newKeySet<String>()
    private val wake = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    private const val MAX_KNOWN = 20_000

    private fun kickWorker() { wake.trySend(Unit) }

    /** Recomputes off the main thread what changed, then publishes the new snapshot atomically. */
    internal fun refreshSnapshot() {
        val current = snapshot
        val stamp = Stamp(generation.get(), Downloads.saved.value, Downloads.savedMetadata.value)
        val full = current.stamp.gen != stamp.gen || current.stamp.saved !== stamp.saved || current.stamp.metadata !== stamp.metadata
        val keys = if (full) askedFor.keys.toList() else pending.toList()
        if (keys.isEmpty() && !full) return
        val next = HashMap<String, Boolean>(if (full) keys.size * 2 else current.has.size + keys.size)
        if (!full) next.putAll(current.has)
        for (k in keys) {
            pending.remove(k)
            val song = askedFor[k] ?: continue
            next[k] = copiesOf(song, blocking = true).isNotEmpty()
        }
        snapshot = Snapshot(stamp, next)
        _revision.value += 1
        // The downloads or library moved on while this ran: go round again.
        if (stamp.isStale() || pending.isNotEmpty()) kickWorker()
    }

    /**
     * The app's own downloads that are [song] under another id, the same audio: what a download of [song] would fetch again.
     * Empty when the song is itself downloaded.
     */
    fun ownAudioOf(song: Song): List<LocalCopy> = if (ownDownload(song) != null) emptyList() else ownDownloadsOfSameAudio(song)

    @Volatile private var sameAudioIndex: SameAudioIndex? = null
    @Volatile private var sameAudioBuilding: Map<String, SavedSongMetadata>? = null
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.Default)

    init {
        scope.launch {
            for (ignored in wake) {
                try { refreshSnapshot() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) {}
            }
        }
    }

    /**
     * The index of the downloads for [metadata], or null while it is being built off the main thread
     * (the rows are re-checked when it lands, through [revision]); rows ask from the main thread and must not wait.
     */
    private fun sameAudioIndexFor(metadata: Map<String, SavedSongMetadata>, blocking: Boolean = false): SameAudioIndex? {
        sameAudioIndex?.takeIf { it.source === metadata }?.let { return it }
        if (metadata.isEmpty()) return SameAudioIndex(metadata)
        if (blocking) return SameAudioIndex(metadata).also { sameAudioIndex = it }
        synchronized(this) {
            if (sameAudioBuilding === metadata) return null
            sameAudioBuilding = metadata
        }
        scope.launch {
            android.os.Trace.beginSection("LocalLinks.sameAudioIndex")
            val built = try { SameAudioIndex(metadata) } finally { android.os.Trace.endSection() }
            // A newer set of downloads may have arrived while this was built: that one is built next.
            if (Downloads.savedMetadata.value === metadata) {
                sameAudioIndex = built
                _revision.value += 1
            } else {
                synchronized(this@LocalLinks) { if (sameAudioBuilding === metadata) sameAudioBuilding = null }
            }
        }
        return null
    }

    private fun ownDownloadsOfSameAudio(song: Song, blocking: Boolean = false): List<LocalCopy> {
        val ids = sameAudioIndexFor(Downloads.savedMetadata.value, blocking)?.idsFor(song) ?: return emptyList()
        return ids.mapNotNull { id ->
            ownDownload(song.copy(videoId = id))
                ?.takeUnless { unlinked.contains(song.videoId, it.uri) }
                ?.copy(ownerVideoId = id)
        }
    }

    /** The file to play for [song]: one of its copies, chosen at random each time when there are several. */
    fun pickUri(song: Song): String? {
        // A song that is itself a file on the device plays that file. Looking for "another copy" of it by metadata is
        // for a streamed song; here it sent a file the listener picked to a download with a similar name.
        val self = (song.localUri ?: song.videoId).takeIf { it.startsWith("content://") || it.startsWith("file://") }
        if (self != null && self !in gone && !Downloads.isMissingLocalFile(self)) return self
        return pickCopy(song)
    }

    private fun pickCopy(song: Song): String? =
        copiesOf(song).filterNot { Downloads.isMissingLocalFile(it.uri) }.randomOrNull(Random.Default)?.uri

    private fun ownDownload(song: Song): LocalCopy? {
        val uri = Downloads.saved.value[song.videoId]?.takeUnless(Downloads::isMissingLocalFile) ?: return null
        val meta = Downloads.savedMetadata.value[song.videoId]
        val inApp = uri.startsWith("file:") &&
            (uri.contains("/Android/data/") || uri.contains("/data/user/") || uri.contains("/data/data/"))
        return LocalCopy(
            uri = uri,
            path = if (uri.startsWith("file:")) uri.removePrefix("file://") else null,
            title = meta?.title ?: song.title,
            artist = meta?.artist ?: song.artist,
            album = meta?.albumName ?: song.albumName,
            durationText = meta?.durationText ?: song.durationText,
            sizeBytes = null,
            inAppStorage = inApp,
            downloadedByApp = true,
        )
    }

    private const val UNLINKED_FILE = "unlinked_pairs.txt"
}

/**
 * The downloads in [source], keyed by normalised title once, so a row's lookup is a map hit and never normalises
 * every download. The answer per song is kept until the downloads change (a new map is a new index).
 */
internal class SameAudioIndex(
    val source: Map<String, SavedSongMetadata>,
    private val normalize: (String) -> String = dev.auden.library.SongIdentity::titleKey,
) {
    private val byTitle: Map<String, List<SavedSongMetadata>> = source.values.groupBy { normalize(it.title) }
    private val ids = ConcurrentHashMap<String, List<String>>()

    fun idsFor(song: Song): List<String> = ids.getOrPut(song.videoId) {
        val title = normalize(song.title)
        if (title.isEmpty()) emptyList()
        else byTitle[title].orEmpty().filter { SameAudio.of(song, it) }.map { it.videoId }
    }
}
