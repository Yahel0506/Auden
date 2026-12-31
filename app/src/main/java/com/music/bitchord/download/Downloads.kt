package com.music.bitchord.download

import android.os.SystemClock
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.YtMusicRepository
import androidx.work.BackoffPolicy
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.lyrics.LyricsArtifact
import com.music.bitchord.data.lyrics.LyricsRepository
import com.music.bitchord.data.lyrics.LyricsSerializer
import com.music.bitchord.data.lyrics.toEnhancedLrc
import com.music.bitchord.data.lyrics.toLrc
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.isMatchMissing
import com.music.bitchord.data.model.isMatchPending
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.lyrics.LyricsArtifactFormat
import dev.auden.library.lyrics.LyricsFavorites
import dev.auden.library.lyrics.LyricsFetcher
import dev.auden.library.lyrics.LyricsStore
import dev.auden.toppicks.TopPickStore
import dev.auden.toppicks.TopPickSync
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.DownloadQuality
import com.music.bitchord.data.sources.SourceRegistry
import com.music.bitchord.data.sources.SourceResolver
import com.music.bitchord.data.sources.SourceStream
import com.music.bitchord.data.sources.StreamFormat
import com.music.bitchord.data.sources.TrackMatcher
import com.music.bitchord.playback.AudioCache
import kotlin.coroutines.ContinuationInterceptor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.OutputStream
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Where a track is between "not on this device" and "on it". */
sealed interface DownloadState {

    /** Accepted, waiting for the one in front of it. */
    data object Queued : DownloadState

    /** [fraction] is 0f until the length is known, which is the first thing asked for. */
    data class Running(val fraction: Float) : DownloadState

    data class Failed(val reason: String) : DownloadState
}

/** The lifecycle state of a track's lyrics file. */
enum class LyricsDownloadState {
    NOT_REQUESTED,
    DOWNLOADING,
    SAVED,
    FAILED,
    UNAVAILABLE,
}

/** A queued download item: either a full audio track or lyrics enrichment only. */
data class PendingDownload(
    val song: Song,
    val lyricsOnly: Boolean = false,
    val from: String? = null,
    /** Retries already spent on it; see [Downloads.scheduleRetry]. */
    val attempt: Int = 0,
)

/**
 * The download queue, and the record of what came out of it.
 *
 * Downloads both the audio stream and the synchronized lyrics. The lyric lookup
 * is initiated concurrently with the audio transfer, eliminating idle latency
 * while ensuring both the audio file and its matching sidecar are ready together.
 */
object Downloads {

    private const val TAG = "BitChord"
    private const val KEY_SAVED = "downloaded_tracks"
    private const val KEY_PAUSED = "downloads_paused"
    private const val KEY_SAVED_METADATA = "downloaded_tracks_metadata"
    private const val KEY_SAVED_COLLECTIONS = "downloaded_collections"
    private const val RECOVERY_WORK = "download-recovery"
    private const val RECOVERY_PERIODIC_WORK = "download-recovery-periodic"

    private const val LYRICS_LOOKUP_MS = 15_000L
    /** Past this, stop holding out for word-synced lyrics and keep the best already found. */
    private const val LYRICS_SETTLE_MS = 12_000L

    private lateinit var prefs: SharedPreferences
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = MapSerializer(String.serializer(), String.serializer())
    private val metadataSerializer = MapSerializer(String.serializer(), SavedSongMetadata.serializer())
    private val collectionSerializer = MapSerializer(String.serializer(), SavedCollection.serializer())

    private val _active = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val active: StateFlow<Map<String, DownloadState>> = _active.asStateFlow()

    /**
     * Ids asked for as part of a release's own download tap, by the browseId
     * that was tapped.
     *
     * [active] is one flat map for the whole app — a track queued from one
     * release is still the same row if it happens to sit in another release
     * too, and correctly so. But that means a release page can't tell "one of
     * my tracks is queued" apart from "one of my tracks is queued *because I
     * was asked for*" just by scanning [active] for its own ids: two releases
     * that happen to share a track would both read as downloading the moment
     * either one is. This is what lets a release's header ask the narrower
     * question instead — never pruned explicitly, since a stale id here is
     * harmless once it drops out of [active].
     */
    private val _requested = MutableStateFlow<Map<String, Set<String>>>(emptyMap())
    val requested: StateFlow<Map<String, Set<String>>> = _requested.asStateFlow()

    /** Record that [videoIds] were asked for as [browseId]'s own release. */
    fun markRequested(browseId: String, videoIds: Collection<String>) {
        if (videoIds.isEmpty()) return
        _requested.update { it + (browseId to (it[browseId].orEmpty() + videoIds)) }
    }

    private val _saved = MutableStateFlow<Map<String, String>>(emptyMap())
    val saved: StateFlow<Map<String, String>> = _saved.asStateFlow()

    private val _savedMetadata = MutableStateFlow<Map<String, SavedSongMetadata>>(emptyMap())
    val savedMetadata: StateFlow<Map<String, SavedSongMetadata>> = _savedMetadata.asStateFlow()

    private val _lyricsActive = MutableStateFlow<Set<String>>(emptySet())
    val lyricsActive: StateFlow<Set<String>> = _lyricsActive.asStateFlow()

    private val _collections = MutableStateFlow<Map<String, SavedCollection>>(emptyMap())
    val collections: StateFlow<Map<String, SavedCollection>> = _collections.asStateFlow()

    /** Waiting, in the order asked for. Guarded by [lock]. */
    private val pending = LinkedHashMap<String, PendingDownload>()

    private val lock = Any()

    /** Tracks whose last try failed for a reason worth another, waiting out their back-off. Guarded by [lock]. */
    private val retrying = HashSet<String>()
    private val retryScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    private val _paused = MutableStateFlow(false)

    /** Whether the queue has been told to stop starting new tracks. Tracks already running finish. */
    val paused: StateFlow<Boolean> = _paused.asStateFlow()

    /**
     * The tracks taken off the queue and not yet finished, to the job fetching
     * each — null in the gap between a worker claiming a track and its job
     * existing.
     *
     * A map rather than the single slot this used to be, because several
     * downloads run at once now. That plurality is the only reason it is here:
     * [cancel] has to find *this* track's job among several, and a worker
     * claiming the next track must not be able to step on another worker's.
     * Guarded by [lock].
     */
    private val running = LinkedHashMap<String, Job?>()

    /**
     * Where the decision to accept a download is made.
     *
     * Deliberately not the caller's thread, which is the UI thread for every
     * tap. Accepting a track asks the saved record whether the file is still
     * there, and that question is a `stat()` for a file URI or a MediaStore
     * round trip for a content URI — per track, in a loop of forty when an
     * album is downloaded. Doing that between the tap and the frame that
     * acknowledges it is what made a batch feel like a freeze.
     */
    private val enqueueScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Exposed so a regression test can prove enqueue never moves work back to Main. */
    internal val enqueueDispatcher: CoroutineDispatcher
        get() = enqueueScope.coroutineContext[ContinuationInterceptor] as CoroutineDispatcher

    fun init(context: Context) {
        appContext = context.applicationContext
        prefs = context.getSharedPreferences("bitchord_settings", Context.MODE_PRIVATE)
        _paused.value = prefs.getBoolean(KEY_PAUSED, false)
        QueueStore.init(context)
        _saved.value = runCatching {
            json.decodeFromString(serializer, prefs.getString(KEY_SAVED, null) ?: "{}")
        }.getOrDefault(emptyMap())
        _savedMetadata.value = runCatching {
            json.decodeFromString(metadataSerializer, prefs.getString(KEY_SAVED_METADATA, null) ?: "{}")
        }.getOrDefault(emptyMap())
        _collections.value = runCatching {
            json.decodeFromString(collectionSerializer, prefs.getString(KEY_SAVED_COLLECTIONS, null) ?: "{}")
        }.getOrDefault(emptyMap())
    }

    internal fun hasPersistedJobs(): Boolean = QueueStore.all().isNotEmpty()

    /** Set by [DownloadService] for its lifetime. */
    @Volatile
    internal var serviceAlive = false

    /** When this process last asked for the service; 0 when that ask failed. */
    @Volatile
    private var serviceStartRequestedAtMs = 0L

    /**
     * Whether this process is already draining the queue, or has just asked to.
     *
     * The recovery worker exists for a queue that outlived its process. Every
     * enqueue also schedules it (so a death right after a tap is recoverable),
     * and without this it would promote itself with its own notification and
     * start the service a second time on every ordinary download.
     */
    internal fun serviceDrainingHere(now: Long = SystemClock.elapsedRealtime()): Boolean =
        shouldSkipRecovery(serviceAlive, serviceStartRequestedAtMs, now)

    /** The service is going away: nothing in this process drains the queue now. */
    internal fun onServiceGone() {
        serviceAlive = false
        serviceStartRequestedAtMs = 0L
    }

    private var appContext: Context? = null

    /**
     * Nothing left to recover: stop the 15-minute safety net, or it would wake the app for the rest of
     * the install after the first download. The journal itself is [QueueStore].
     */
    private fun cancelRecoveryIfIdle() {
        if (QueueStore.all().isNotEmpty()) return
        appContext?.let { context ->
            runCatching { WorkManager.getInstance(context).cancelUniqueWork(RECOVERY_PERIODIC_WORK) }
        }
    }

    private fun scheduleRecovery(context: Context) {
        runCatching {
            val work = WorkManager.getInstance(context)
            work.enqueueUniqueWork(
                RECOVERY_WORK,
                // REPLACE resets a stale backoff left by a previous process.
                // KEEP would let a background start that Android refused keep
                // the work delayed after the app is visible and able to start
                // the download service again.
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<DownloadRecoveryWorker>()
                    // Recovery starts a foreground service. Expedited work is
                    // allowed to do that on Android 12+; ordinary background
                    // work is not. If the expedited quota is exhausted, the
                    // OS falls back rather than dropping the job.
                    .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                    .setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.SECONDS)
                    .build(),
            )
            work.enqueueUniquePeriodicWork(
                RECOVERY_PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<DownloadRecoveryWorker>(15, TimeUnit.MINUTES).build(),
            )
        }.onFailure { Log.w(TAG, "could not schedule download recovery: ${it.message}") }
    }

    // ---- Asking -------------------------------------------------------------

    fun enqueue(context: Context, song: Song, from: String? = null) {
        // Returns before anything is decided, so a tap can never wait on the
        // disk. Everything that decides is below, on [enqueueScope]; the queue
        // itself is still mutated under [lock], so two fast taps for one track
        // still resolve to one download.
        val app = context.applicationContext
        enqueueScope.launch {
            // Asked for by the listener: not a Top pick's, so its sync never deletes it.
            TopPickStore.claim(listOf(song.videoId), _saved.value)
            enqueueNow(app, song, from)
        }
    }

    /** [enqueue] for a Top pick's own download, which its sync may remove again. */
    fun enqueueForSync(context: Context, song: Song, from: String?) {
        val app = context.applicationContext
        enqueueScope.launch { enqueueNow(app, song, from) }
    }

    private fun enqueueNow(app: Context, song: Song, from: String?) {
        val id = song.videoId
        // A track already on disk is never re-queued: re-tapping Download is a
        // no-op, not a second file with a second format or a second row.
        if (alreadyDownloaded(_saved.value, id) { DownloadStore.exists(app, it.toUri()) }) return
        // Nor is a song whose audio is already here under another version's id (the single of an album track): asked
        // for again it would be the same file twice.
        if (dev.auden.library.links.LocalLinks.ownAudioOf(song).isNotEmpty()) return
        // A copy straight out of the song cache spends no data, so the Wi-Fi
        // rule has nothing to say about it.
        if (!AppSettings.downloadsAllowedNow && !servableFromCache(id)) {
            // Distinct from the duplicate-tap no-op below: nothing is in flight
            // here to leave alone, and a refusal nobody is told about reads as a
            // dead button. A download already queued or running started on a
            // connection that allowed it and is none of this check's business.
            val inFlight = _active.value[id]
            if (inFlight !is DownloadState.Queued && inFlight !is DownloadState.Running) {
                DownloadSession.queued(song, from)
                fail(id, WIFI_ONLY_REFUSAL)
            }
            return
        }
        synchronized(lock) {
            if (id in pending || id in running) return
            pending[id] = PendingDownload(song, lyricsOnly = false, from = from)
        }
        QueueStore.put(song, from)
        _active.update { it + (id to DownloadState.Queued) }
        DownloadSession.queued(song, from)
        startService(app, id)
    }

    /**
     * Puts back what was waiting when the process last died. Called once at start-up; a queue that was
     * paused stays paused.
     */
    fun restoreQueue(context: Context) {
        val jobs = QueueStore.all()
        if (jobs.isEmpty() || !AppSettings.downloadsAllowedNow) return
        jobs.forEach { job ->
            val song = job.toSong()
            synchronized(lock) {
                if (song.videoId in pending || song.videoId in running) return@forEach
                pending[song.videoId] = PendingDownload(song, lyricsOnly = false, from = job.from, attempt = job.attempt)
            }
            _active.update { it + (song.videoId to DownloadState.Queued) }
            DownloadSession.queued(song, job.from)
        }
        startService(context, jobs.first().videoId)
    }

    /** Stops starting new tracks, or starts again. Tracks already running are left to finish. */
    fun setPaused(context: Context, value: Boolean) {
        _paused.value = value
        if (::prefs.isInitialized) prefs.edit().putBoolean(KEY_PAUSED, value).apply()
        if (!value) {
            val any = synchronized(lock) { pending.keys.firstOrNull() }
            if (any != null) startService(context, any)
        }
    }

    fun enqueueLyrics(context: Context, song: Song) {
        val id = song.videoId
        if (!AppSettings.downloadsAllowedNow) {
            fail(id, WIFI_ONLY_REFUSAL)
            return
        }
        synchronized(lock) {
            if (id in pending || id in running) return
            pending[id] = PendingDownload(song, lyricsOnly = true)
        }
        _lyricsActive.update { it + id }
        startService(context, id)
    }

    private fun startService(context: Context, id: String) {
        val app = context.applicationContext
        // Marked before the recovery work is enqueued, so the worker it starts sees this process already
        // starting the service (see [serviceDrainingHere]) instead of racing onCreate with a second,
        // "Resuming downloads" foreground notification on every tap.
        serviceStartRequestedAtMs = SystemClock.elapsedRealtime()
        scheduleRecovery(app)
        runCatching {
            ContextCompat.startForegroundService(app, Intent(app, DownloadService::class.java))
        }.onFailure {
            serviceStartRequestedAtMs = 0L
            Log.w(TAG, "could not start the download service: ${it.message}")
            synchronized(lock) { pending.remove(id) }
            QueueStore.remove(id)
            cancelRecoveryIfIdle()
            _lyricsActive.value = _lyricsActive.value - id
            fail(id, "Downloads can't start right now")
        }
    }

    /**
     * Tracks asked for from the Cached songs folder, which are saved from the
     * cache's own complete copy when it holds one — see [AudioCache.completeCopyOf].
     *
     * Kept apart from every other download on purpose. Anywhere else the
     * listener is asking for the Download quality setting, which can be a
     * lossless file a source holds; from the folder they are asking for the
     * song they already have, and taking that copy is instant and works
     * offline. Any download still falls back to the cache when the network
     * route fails — see [prepare].
     */
    private val fromCache = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    /** Marks [videoIds] as wanted from the song cache; see [fromCache]. Call before [enqueue]. */
    fun preferCachedCopy(videoIds: Collection<String>) {
        fromCache += videoIds
    }

    /**
     * Whether [videoId] was asked for from the cache and the cache can serve
     * it whole — a download that needs no network at all. Reads the cache's
     * index and the first bytes of one file.
     */
    fun servableFromCache(videoId: String): Boolean =
        videoId in fromCache && AudioCache.completeCopyOf(videoId)?.let(::cachedRoute) != null

    /**
     * Drop [videoId] from the queue, or stop it if it is one of the ones
     * running.
     *
     * Dropping it from [running] is what makes this safe in the gap between a
     * track being dequeued and its job existing: a cancel landing in that
     * window finds no job to stop, but [onRunning] then finds the id it was
     * told to run is no longer wanted, and stops it on arrival.
     */
    fun cancel(videoId: String) {
        QueueStore.remove(videoId)
        val job = synchronized(lock) {
            pending.remove(videoId)
            retrying.remove(videoId)
            if (videoId !in running) return@synchronized null
            running.remove(videoId)
        }
        job?.cancel()
        clear(videoId)
        _lyricsActive.update { it - videoId }
        DownloadSession.forget(videoId)
    }

    /**
     * Fetch [songs] here and now, for a caller with no window to start
     * [DownloadService] from: Android refuses a background job that, so
     * [PlaylistSync] does the work inside the job itself instead.
     *
     * Claims the tracks in [running] rather than queueing them in [pending], so
     * the service can't pick up a track only to have it die with this job. They
     * still show in the manager, and [cancel] still stops them.
     *
     * Holds its caller until every track has settled, and cancelling the caller
     * abandons what is unfinished without trace.
     *
     * @return the ids nobody needs to come back to: saved, called off by the
     *   listener, or already in flight from a tap. A track that failed, or was
     *   never reached, is not among them.
     */
    internal suspend fun downloadNow(context: Context, songs: List<Song>, from: String?): Set<String> {
        val handled = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
        val claimed = synchronized(lock) {
            songs.filter { song ->
                val id = song.videoId
                if (id in pending || id in running) {
                    handled += id
                    false
                } else if (dev.auden.library.links.LocalLinks.ownAudioOf(song).isNotEmpty()) {
                    // Its audio is here already, under another version's id: nothing to fetch.
                    handled += id
                    false
                } else {
                    running[id] = null
                    true
                }
            }
        }
        claimed.forEach { song ->
            _active.update { it + (song.videoId to DownloadState.Queued) }
            DownloadSession.queued(song, from)
        }
        val slots = Semaphore(BATCH_WORKERS)
        try {
            coroutineScope {
                claimed.forEach { song ->
                    launch {
                        slots.withPermit {
                            val id = song.videoId
                            if (synchronized(lock) { id !in running }) {
                                handled += id
                                return@withPermit
                            }
                            if (!AppSettings.downloadsAllowedNow) return@withPermit
                            val job = launch { run(context, song) }
                            onRunning(id, job)
                            job.join()
                            val calledOff = synchronized(lock) { id !in running }
                            if (calledOff || id in _saved.value) handled += id
                        }
                    }
                }
            }
        } finally {
            claimed.forEach { song ->
                val id = song.videoId
                onIdle(id)
                // A failure stays up to be read; a track this batch never got
                // to the end of has nothing to report.
                val state = _active.value[id]
                if (state is DownloadState.Queued || state is DownloadState.Running) {
                    clear(id)
                    DownloadSession.forget(id)
                }
            }
        }
        return handled
    }

    // ---- The record ---------------------------------------------------------

    suspend fun savedUri(context: Context, videoId: String): Uri? = withContext(Dispatchers.IO) {
        val recorded = _saved.value[videoId] ?: return@withContext null
        val uri = recorded.toUri()
        if (DownloadStore.exists(context, uri)) return@withContext uri
        Log.d(TAG, "$videoId was downloaded but the file is gone; forgetting it")
        forget(videoId)
        null
    }

    /**
     * True when [uriString] names a `file://` path that is not there.
     *
     * Deliberately answers only for `file://`, and deliberately cheaply: this is
     * called from [Song.toMediaItem], which runs on the main thread once per
     * item for a whole queue. A `stat` is a few microseconds and safe at that
     * rate; the `openFileDescriptor` a `content://` uri would need is a binder
     * round trip, and three hundred of those while building a queue is a frame
     * budget gone. Stale `content://` records are left to
     * [PlaybackService.recoverFrom], which catches every scheme at the moment a
     * read actually fails and costs nothing until then.
     *
     * False for anything unparseable, which keeps "I could not tell" out of the
     * "the file is missing" answer — the caller drops a uri on a true here.
     */
    fun isMissingLocalFile(uriString: String): Boolean {
        if (!uriString.startsWith("file://")) return false
        val path = runCatching { uriString.toUri().path }.getOrNull() ?: return false
        return !File(path).exists()
    }

    /**
     * As [savedUri], but synchronous and without a [Context] parameter — for
     * [Song.toMediaItem], which builds a [MediaItem] on whatever thread that
     * happens to run on and has neither a suspend context nor a [Context] in
     * hand to reach [DownloadStore.exists] with.
     *
     * Without this, a record surviving the file it names — deleted by a file
     * manager, or a folder wiped out from under the app — sent the player a
     * `file://` uri to a path that is simply not there. Nothing downstream
     * checks that either: [AudioCache.playbackFactory] hands `file://` and
     * `content://` uris straight to [androidx.media3.datasource.FileDataSource],
     * which fails with `ERROR_CODE_IO_FILE_NOT_FOUND` — retried a handful of
     * times and then given up on, so the track just refuses to play, with
     * nothing to say why.
     *
     * Prunes the record on the way past, the same as [savedUri]: a claim that
     * has just been shown to be false is not worth keeping to be shown false
     * again on the next play.
     */
    fun verifiedSavedUri(videoId: String): String? {
        val recorded = _saved.value[videoId] ?: return null
        if (!isMissingLocalFile(recorded)) return recorded
        Log.d(TAG, "$videoId was downloaded but the file is gone; forgetting it")
        forget(videoId)
        return null
    }

    /**
     * Forgets every download whose file is no longer there — deleted with a file manager, or a folder cleared
     * out from under the app — so nothing keeps showing it as downloaded or refuses to fetch it again.
     * One check per file, however many ids point at it. Returns how many files were found gone.
     */
    suspend fun pruneMissing(context: Context): Int = withContext(Dispatchers.IO) {
        val uris = (_saved.value.values + _savedMetadata.value.values.map { it.uri }).toSet()
        var gone = 0
        for (uriString in uris) {
            if (DownloadStore.exists(context, uriString.toUri())) continue
            gone++
            Log.d(TAG, "a downloaded file is gone; forgetting it")
            // The library index and the song links still list a copy until the next scan; this is the
            // one place that knows for certain it is gone, so playback must not be sent to it again.
            dev.auden.library.links.LocalLinks.markGone(uriString)
            record(
                saved = { map -> map.filterValues { it != uriString } },
                meta = { map -> map.filterValues { it.uri != uriString } },
            )
        }
        // A release whose every file is gone is no longer downloaded: its record would otherwise keep
        // the album page saying so. One with a track still waiting or running is left alone.
        val remaining = _saved.value.keys
        val emptied = _collections.value.filterValues { release ->
            // A Top pick stays followed with nothing here yet: its sync fills it.
            !TopPickSync.isPick(release.id) && release.videoIds.none { id ->
                id in remaining || _active.value[id].let { it is DownloadState.Queued || it is DownloadState.Running }
            }
        }.keys
        emptied.forEach(::forgetCollection)
        gone
    }

    /** Delete the file saved for [videoId] and forget it. */
    suspend fun delete(context: Context, videoId: String): Boolean = withContext(Dispatchers.IO) {
        val uri = _saved.value[videoId]?.toUri() ?: return@withContext false
        val deleted = DownloadStore.delete(context, uri)
        _savedMetadata.value[videoId]?.lyricsUri?.toUri()?.let { sidecarUri ->
            LyricsSidecarStore.delete(context, sidecarUri)
        }
        forget(videoId)
        deleted
    }

    /**
     * Points every record of the file at [oldUri] to [newUri] after it has been moved, and its
     * lyrics sidecar to [newLyricsUri] when that moved too.
     */
    internal fun relocate(oldUri: String, newUri: String, newLyricsUri: String? = null) {
        record(
            saved = { map -> map.mapValues { (_, uri) -> if (uri == oldUri) newUri else uri } },
            meta = { map ->
                map.mapValues { (_, m) ->
                    if (m.uri != oldUri) m else m.copy(uri = newUri, lyricsUri = newLyricsUri ?: m.lyricsUri)
                }
            },
        )
    }

    /** Where a track already on disk belongs under the current layout, extension included. */
    internal fun expectedName(meta: SavedSongMetadata, extension: String): String {
        val song = Song(
            videoId = meta.videoId, title = meta.title, artist = meta.artist,
            thumbnailUrl = meta.thumbnailUrl, durationText = meta.durationText, albumName = meta.albumName,
        )
        val release = _collections.value.values.firstOrNull { !it.playlist && meta.videoId in it.videoIds }
        return nameFor(song, extension, release?.id)
    }

    private fun forget(videoId: String) {
        com.music.bitchord.data.LocalCovers.forget(videoId)
        TopPickStore.forget(videoId)
        record(saved = { it - videoId }, meta = { it - videoId })
    }

    /**
     * Drop the record for [videoId] because a read of the file it names has
     * just failed.
     *
     * The public counterpart to [forget], for [PlaybackService.recoverFrom] —
     * the one caller that does not need to check anything first, because the
     * player has already done better than a check: it opened the file and got
     * `ENOENT`. That covers the `content://` records [isMissingLocalFile]
     * deliberately declines to answer for, which is the whole reason this is
     * reachable from outside.
     *
     * Named for what it asserts rather than what it does, so a caller that has
     * *not* established the file is missing has no business calling it.
     */
    fun forgetMissing(videoId: String) {
        if (videoId !in _saved.value) return
        Log.d(TAG, "$videoId could not be opened; forgetting the download")
        forget(videoId)
    }

    // ---- Releases -----------------------------------------------------------

    fun rememberCollection(target: DownloadTarget, songs: List<Song>) {
        if (songs.isEmpty()) return
        val ids = songs.map { it.videoId }.distinct()
        TopPickStore.claim(ids, _saved.value)
        recordCollections { current ->
            val existing = current[target.id]
            val record = SavedCollection(
                id = target.id,
                title = target.title,
                subtitle = target.subtitle,
                // Once the remote cover has been cached, do not replace it with
                // the YouTube URL when the same collection is downloaded again.
                thumbnailUrl = existing?.thumbnailUrl?.takeIf(::isLocalArtwork)
                    ?: target.thumbnailUrl
                    ?: existing?.thumbnailUrl,
                playlist = target.playlist,
                // A release fetched in pages can be downloaded twice from two
                // different depths of the same page, so the two asks are merged
                // rather than the second replacing the first — but the new order
                // leads, since it is the one just seen on screen.
                videoIds = (ids + (existing?.videoIds ?: emptyList())).distinct(),
            )
            current + (target.id to record)
        }
    }

    /**
     * Keeps [songs] as the official track list of album [id], in their order, for its page to show whole (see
     * [SavedCollection.tracks]). Only an album that is recorded, and only a real list: rows still waiting on a match
     * or found to have none are not tracks of anything yet.
     */
    fun rememberTracklist(id: String, songs: List<Song>) {
        val tracks = songs
            .filterNot { it.isMatchPending || it.isMatchMissing }
            .distinctBy { it.videoId }
            .map { SavedTrack(it.videoId, it.title, it.artist, it.thumbnailUrl, it.durationText, it.artistId, it.albumId, it.albumName) }
        if (tracks.isEmpty()) return
        recordCollections { current ->
            val existing = current[id] ?: return@recordCollections current
            if (existing.playlist || existing.tracks == tracks) current else current + (id to existing.copy(tracks = tracks))
        }
    }

    /** The id album page [browseId] is recorded under, which may or may not carry the `VL` the page's does. */
    fun collectionIdFor(browseId: String): String? {
        val bare = browseId.removePrefix("VL")
        return _collections.value.keys.firstOrNull { it.removePrefix("VL") == bare }
    }

    /** Replace a collection's remote artwork URL with its durable local copy. */
    fun rememberCollectionArtwork(id: String, thumbnailUrl: String) {
        recordCollections { current ->
            val existing = current[id] ?: return@recordCollections current
            if (existing.thumbnailUrl == thumbnailUrl) current
            else current + (id to existing.copy(thumbnailUrl = thumbnailUrl))
        }
    }

    private fun isLocalArtwork(url: String): Boolean =
        url.startsWith("file:") || url.startsWith("content:")

    /** Writes [record] as it is, replacing whatever was recorded under its id: a Top pick's edition of the day. */
    fun putCollection(record: SavedCollection) {
        recordCollections { it + (record.id to record) }
    }

    /** Drop a release from the record without touching the files under it. */
    fun forgetCollection(id: String) {
        if (id !in _collections.value) return
        recordCollections { it - id }
    }

    /** Delete every downloaded file and drop every record of one: the "remove all downloads" of Storage. */
    suspend fun deleteAll(context: Context): Int {
        var removed = 0
        _saved.value.keys.toList().forEach { videoId -> if (delete(context, videoId)) removed++ }
        _collections.value.keys.toList().forEach(::forgetCollection)
        TopPickStore.clear()
        return removed
    }

    /**
     * Delete every file downloaded for release [id] and drop the record of it.
     *
     * The counterpart to [forgetCollection]: that one is for a record whose
     * files are already gone, this one is what actually takes them off the
     * device — the "delete download" a whole album or playlist card offers,
     * where a single track only ever offers [delete].
     *
     * A file another downloaded release also lists stays, since deleting it
     * would take it out of that release as well.
     */
    suspend fun deleteCollection(context: Context, id: String): Boolean {
        // A Top pick's removes only what nothing else holds, and ends its daily sync.
        if (TopPickSync.isPick(id)) {
            TopPickSync.unsubscribe(context, id)
            return true
        }
        var any = false
        tracksOnlyIn(id, _collections.value, _saved.value)
            .forEach { videoId -> if (delete(context, videoId)) any = true }
        forgetCollection(id)
        return any
    }

    /**
     * The tracks of release [id] whose file no other release lists.
     *
     * Compared by file as well as by id, because one file answers to two ids
     * when a music video was swapped for its catalogue track — see [remember].
     */
    internal fun tracksOnlyIn(
        id: String,
        collections: Map<String, SavedCollection>,
        saved: Map<String, String>,
    ): List<String> {
        val record = collections[id] ?: return emptyList()
        val others = collections.values.filter { it.id != id }.flatMapTo(HashSet()) { it.videoIds }
        val otherFiles = others.mapNotNullTo(HashSet()) { saved[it] }
        return record.videoIds.filter { it !in others && saved[it] !in otherFiles }
    }

    /**
     * How one downloaded playlist is addressed as a page of its own.
     *
     * Under `local:` deliberately: that prefix is how the rest of the app asks
     * "is this already on the device?", and it is what keeps the download button
     * off such a page's header and out of its menu. What it must not be taken
     * for is one of the two device *folders* — `local:downloads` and `local:all`
     * open the tabbed Songs / Artists / Albums view, and this opens a plain
     * track listing — so it gets a segment of its own rather than an id in the
     * same namespace.
     *
     * Built for playlists, which is why the word is in the prefix: a playlist's
     * tracks are off forty different releases and no tag on any of them names
     * it, so it is the one that needs a page. A downloaded album opens through
     * it as well, from its card on the Library's On Device shelf — the record
     * is the same either way — though the Albums tab still groups one up on
     * its own.
     */
    const val PLAYLIST_PREFIX = "local:playlist:"

    fun pageIdFor(id: String): String = PLAYLIST_PREFIX + id

    fun recordIdOf(browseId: String): String? =
        browseId.removePrefix(PLAYLIST_PREFIX).takeIf { it != browseId && it.isNotEmpty() && !it.startsWith("sp_local_") }

    /**
     * The playlists and albums downloaded whole, in name order, without their
     * tracks.
     *
     * What the Library page's On Device shelf draws a card from. Unlike
     * [collectionsAmong] there is no track list here to prune against — that
     * page never reads the folder — so this prunes against [onDisk] instead,
     * which drops a playlist once the last file recorded for it has been deleted
     * *through this app* and keeps the rest. That is the same claim [saved] makes
     * everywhere else, and opening the card is what settles it either way.
     *
     * It is also what keeps a playlist off the shelf between the tap that queues
     * it and the first track landing: [rememberCollection] writes the record at
     * the tap, and a playlist with nothing downloaded yet is not on the device.
     *
     * [onDisk] is a parameter for the same reason [collectionsAmong] takes its
     * songs: the rule is worth stating on a known folder rather than only on
     * whatever this process happens to have recorded.
     */
    fun savedReleases(onDisk: Map<String, String> = _saved.value): List<SavedCollection> {
        if (_collections.value.isEmpty()) return emptyList()
        return _collections.value.values
            .filter { record -> record.videoIds.any { it in onDisk } }
            .sortedBy { it.title.lowercase(Locale.ROOT) }
    }

    fun collectionsAmong(songs: List<Song>): List<DownloadedCollection> {
        if (songs.isEmpty() || _collections.value.isEmpty()) return emptyList()
        val byId = songs.associateBy { it.videoId }
        val byUri = songs.mapNotNull { song -> song.localUri?.let { it to song } }.toMap()
        val uris = _saved.value
        return _collections.value.values
            .mapNotNull { record ->
                val tracks = record.videoIds
                    .mapNotNull { id -> byId[id] ?: uris[id]?.let(byUri::get) }
                    .distinctBy { it.localUri ?: it.videoId }
                if (tracks.isEmpty()) {
                    null
                } else {
                    DownloadedCollection(
                        id = record.id,
                        title = record.title,
                        subtitle = record.subtitle,
                        thumbnailUrl = record.thumbnailUrl ?: tracks.firstNotNullOfOrNull { it.thumbnailUrl },
                        playlist = record.playlist,
                        songs = tracks,
                    )
                }
            }
            .sortedBy { it.title.lowercase(Locale.ROOT) }
    }

    private fun recordCollections(update: (Map<String, SavedCollection>) -> Map<String, SavedCollection>) {
        synchronized(collectionLock) {
            val map = update(_collections.value)
            _collections.value = map
            if (::prefs.isInitialized) {
                prefs.edit()
                    .putString(KEY_SAVED_COLLECTIONS, json.encodeToString(collectionSerializer, map))
                    .apply()
            }
        }
    }

    private val collectionLock = Any()

    /**
     * Record one file under every id it could be asked about.
     *
     * [asked] is the row the user tapped and [fetched] is what was actually
     * downloaded, and for a music video those are two different tracks. Filing
     * it under both is what lets the same song, found later through search,
     * still know it is already on the device. A stale id costs nothing: the
     * verification in [savedUri] prunes whichever one stops resolving.
     */
    private fun remember(
        asked: Song,
        fetched: Song,
        uri: Uri,
        downloadFormat: String? = null,
        lyrics: LyricsResult? = null,
        artworkUri: String? = null,
    ) {
        val ids = setOf(asked.videoId, fetched.videoId)
        // MediaStore supplies this for exported downloads, but app-private and
        // legacy file:// downloads never pass through that index. Keep the
        // creation time in our own record so "Date added" remains stable if a
        // file is subsequently retagged or otherwise modified. An adopted file
        // predating this field falls back to its last-modified time.
        val fileModifiedMillis = uri.takeIf { it.scheme == "file" }
            ?.path
            ?.let(::File)
            ?.lastModified()
            ?.takeIf { it > 0 }
        val existingAdded = ids.firstNotNullOfOrNull { _savedMetadata.value[it]?.dateAddedSeconds }
        val dateAddedSeconds = resolvedDownloadDates(existingAdded, fileModifiedMillis).first
            ?: System.currentTimeMillis() / 1_000
        // HLS packages cannot carry MP4 tags. Point the app's own metadata at
        // the cover saved beside their playlist so Downloads remains fully
        // offline even though another player cannot open that package.
        val savedArtwork = uri.takeIf { it.scheme == "file" && it.lastPathSegment == "playlist.m3u8" }
            ?.path?.let(::File)?.parentFile
            ?.listFiles()?.firstOrNull { it.nameWithoutExtension == "cover" }
            ?.let(Uri::fromFile)?.toString()
        // Either row may be the one that knew the release: a music video is
        // swapped for the catalogue track before this, and it is the catalogue
        // row that usually carries the album — but a search hit tapped directly
        // is both, and an album page's rows are neither.
        val album = fetched.albumName?.takeIf { it.isNotBlank() }
            ?: asked.albumName?.takeIf { it.isNotBlank() }
        val prevAsked = _savedMetadata.value[asked.videoId]
        val prevFetched = _savedMetadata.value[fetched.videoId]

        val metaAsked = SavedSongMetadata(
            videoId = asked.videoId,
            title = asked.title,
            artist = asked.artist,
            thumbnailUrl = savedArtwork ?: artworkUri ?: asked.thumbnailUrl,
            durationText = asked.durationText,
            albumName = album,
            uri = uri.toString(),
            downloadFormat = downloadFormat ?: prevAsked?.downloadFormat,
            lyricsUri = lyrics?.uri ?: prevAsked?.lyricsUri,
            lyricsSource = lyrics?.source ?: prevAsked?.lyricsSource,
            lyricsFormat = lyrics?.format ?: prevAsked?.lyricsFormat,
            lyricsState = lyrics?.state ?: prevAsked?.lyricsState ?: LyricsDownloadState.NOT_REQUESTED,
            dateAddedSeconds = dateAddedSeconds,
        )
        val metaFetched = SavedSongMetadata(
            videoId = fetched.videoId,
            title = fetched.title,
            artist = fetched.artist,
            thumbnailUrl = savedArtwork ?: artworkUri ?: fetched.thumbnailUrl,
            durationText = fetched.durationText,
            albumName = album,
            uri = uri.toString(),
            downloadFormat = downloadFormat ?: prevFetched?.downloadFormat,
            lyricsUri = lyrics?.uri ?: prevFetched?.lyricsUri,
            lyricsSource = lyrics?.source ?: prevFetched?.lyricsSource,
            lyricsFormat = lyrics?.format ?: prevFetched?.lyricsFormat,
            lyricsState = lyrics?.state ?: prevFetched?.lyricsState ?: LyricsDownloadState.NOT_REQUESTED,
            dateAddedSeconds = dateAddedSeconds,
        )
        record(
            saved = { it + ids.associateWith { id -> uri.toString() } },
            meta = {
                it + mapOf(asked.videoId to metaAsked, fetched.videoId to metaFetched)
            },
        )
    }

    private fun updateLyricsMetadata(videoId: String, lyrics: LyricsResult) {
        record(
            saved = { it },
            meta = { map ->
                val existing = map[videoId] ?: return@record map
                map + (
                    videoId to existing.copy(
                        lyricsUri = lyrics.uri,
                        lyricsSource = lyrics.source,
                        lyricsFormat = lyrics.format,
                        lyricsState = lyrics.state,
                    )
                )
            },
        )
    }

    private fun updateLyricsState(videoId: String, state: LyricsDownloadState) {
        record(
            saved = { it },
            meta = { map ->
                val existing = map[videoId] ?: return@record map
                map + (videoId to existing.copy(lyricsState = state))
            },
        )
    }

    /**
     * Apply [saved] and [meta] to the two records and write the result down.
     *
     * Takes transforms rather than finished maps because several downloads
     * finish at once now, and "read the map, add my track, store it back" run
     * from two threads loses one of the two tracks — silently, and permanently,
     * since this is the only record that a file was written. Both flows are
     * updated compare-and-set, and the persist is serialised so the copy that
     * reaches disk is never older than one already written.
     */
    private fun record(
        saved: (Map<String, String>) -> Map<String, String>,
        meta: (Map<String, SavedSongMetadata>) -> Map<String, SavedSongMetadata>,
    ) {
        val savedMap = _saved.updateAndGet(saved)
        val metaMap = _savedMetadata.updateAndGet(meta)
        if (!::prefs.isInitialized) return
        synchronized(recordLock) {
            prefs.edit()
                .putString(KEY_SAVED, json.encodeToString(serializer, savedMap))
                .putString(KEY_SAVED_METADATA, json.encodeToString(metadataSerializer, metaMap))
                .apply()
        }
    }

    private val recordLock = Any()

    /** Returns all downloaded songs whose files still exist on disk. */
    suspend fun getDownloadedSongs(context: Context): List<Song> = withContext(Dispatchers.IO) {
        val metaMap = _savedMetadata.value
        val result = mutableListOf<Song>()
        val seenUris = mutableSetOf<String>()
        val migratedAddedByUri = mutableMapOf<String, Long>()
        val migratedFormatByUri = mutableMapOf<String, String>()

        for ((_, meta) in metaMap) {
            // A downloaded music video and the catalogue track it resolved to
            // are deliberately recorded as two ids for one file. Verify and
            // materialise that file once, not once per alias.
            if (!seenUris.add(meta.uri)) continue
            val uri = meta.uri.toUri()
            if (DownloadStore.exists(context, uri)) {
                val fileModifiedMillis = uri.takeIf { it.scheme == "file" }
                    ?.path
                    ?.let(::File)
                    ?.lastModified()
                    ?.takeIf { it > 0 }
                val (dateAddedSeconds, dateModifiedSeconds) = resolvedDownloadDates(
                    persistedAddedSeconds = meta.dateAddedSeconds,
                    fileModifiedMillis = fileModifiedMillis,
                )
                if (meta.dateAddedSeconds == null && dateAddedSeconds != null) {
                    migratedAddedByUri[meta.uri] = dateAddedSeconds
                }
                val downloadFormat = meta.downloadFormat
                    ?: legacyYoutubeDownloadBadge(context, uri)?.also {
                        migratedFormatByUri[meta.uri] = it
                    }
                result.add(
                    Song(
                        videoId = meta.videoId,
                        title = meta.title,
                        artist = meta.artist,
                        thumbnailUrl = meta.thumbnailUrl,
                        durationText = meta.durationText,
                        albumName = meta.albumName,
                        localUri = meta.uri,
                        downloadFormat = downloadFormat,
                        localLyricsUri = meta.lyricsUri,
                        localLyricsSource = meta.lyricsSource,
                        localLyricsFormat = meta.lyricsFormat,
                        localDateAddedSeconds = dateAddedSeconds,
                        localDateModifiedSeconds = dateModifiedSeconds,
                    )
                )
            } else {
                // Clear every id for the shared file. Leaving its second alias
                // behind would make a later menu claim the missing download
                // still exists.
                metaMap.filterValues { it.uri == meta.uri }.keys.forEach(::forget)
            }
        }
        if (migratedAddedByUri.isNotEmpty() || migratedFormatByUri.isNotEmpty()) {
            record(
                saved = { it },
                meta = { current ->
                    current.mapValues { (_, saved) ->
                        saved.copy(
                            dateAddedSeconds = saved.dateAddedSeconds
                                ?: migratedAddedByUri[saved.uri],
                            downloadFormat = saved.downloadFormat
                                ?: migratedFormatByUri[saved.uri],
                        )
                    }
                },
            )
        }
        result
    }

    /** When [song] was downloaded, in seconds; null when it is not a download (or its record has no date yet). */
    fun dateAddedSeconds(song: Song): Long? = _savedMetadata.value[song.videoId]?.dateAddedSeconds

    fun savedLyricsUri(videoId: String): String? = _savedMetadata.value[videoId]?.lyricsUri

    fun savedLyricsSource(videoId: String): String? = _savedMetadata.value[videoId]?.lyricsSource

    fun savedLyricsFormat(videoId: String): String? = _savedMetadata.value[videoId]?.lyricsFormat

    fun savedLyricsState(videoId: String): LyricsDownloadState =
        _savedMetadata.value[videoId]?.lyricsState ?: LyricsDownloadState.NOT_REQUESTED

    fun hasLyrics(videoId: String): Boolean = savedLyricsUri(videoId) != null

    /**
     * Returns the available files for one downloaded collection, in its saved
     * running order.
     *
     * Opening one downloaded playlist used to call [getDownloadedSongs] and
     * then build every saved collection merely to discard all but this one.
     * That makes the cost of opening a ten-track playlist proportional to the
     * listener's entire Downloads folder, including a ContentResolver open for
     * every recorded id.  The collection record already says exactly which
     * files can belong here, so only those files need to be verified.
     */
    /**
     * What the page of collection [collectionId] shows: the files that are here and, for an album that kept its track
     * list, every other track of it in the album's order, as rows with no file — which offline are locked, and online
     * play from the stream. Nothing when no file is here, so a page whose downloads are all gone still says so.
     */
    suspend fun collectionPage(context: Context, collectionId: String): List<Song> {
        val here = getCollectionSongs(context, collectionId)
        if (here.isEmpty()) return here
        val tracks = _collections.value[collectionId]?.tracks.orEmpty()
        return CollectionTracklist.merge(here, tracks)
    }

    suspend fun getCollectionSongs(context: Context, collectionId: String): List<Song> =
        withContext(Dispatchers.IO) {
            val record = _collections.value[collectionId] ?: return@withContext emptyList()
            val metadata = _savedMetadata.value
            val saved = _saved.value
            val metadataByUri = metadata.values.associateBy { it.uri }
            val seenUris = HashSet<String>()

            // Which files to look at is settled in order and costs nothing; the disk checks, each of which can be
            // a provider round trip for a content:// file, then run side by side and are read back in that order.
            val candidates = record.videoIds.mapNotNull { videoId ->
                val uriString = saved[videoId] ?: metadata[videoId]?.uri ?: return@mapNotNull null
                if (!seenUris.add(uriString)) return@mapNotNull null
                videoId to uriString
            }
            val gate = Semaphore(COLLECTION_PROBE_PARALLELISM)
            val probes = coroutineScope {
                candidates.map { (videoId, uriString) ->
                    async {
                        gate.withPermit {
                            val uri = uriString.toUri()
                            val present = DownloadStore.exists(context, uri)
                            val meta = metadata[videoId] ?: metadataByUri[uriString]
                            val badge = if (present && meta != null && meta.downloadFormat == null) {
                                cachedLegacyBadge(context, uri)
                            } else {
                                null
                            }
                            CollectionProbe(present, badge)
                        }
                    }
                }.awaitAll()
            }

            candidates.mapIndexedNotNull { index, (videoId, uriString) ->
                if (!probes[index].present) {
                    // Both a video id and its catalogue replacement can name
                    // this file. Prune every alias now that the one disk check
                    // has established that the shared file is gone.
                    saved.filterValues { it == uriString }.keys.forEach(::forget)
                    return@mapIndexedNotNull null
                }
                val uri = uriString.toUri()
                val meta = metadata[videoId] ?: metadataByUri[uriString] ?: return@mapIndexedNotNull null
                val fileModifiedMillis = uri.takeIf { it.scheme == "file" }
                    ?.path
                    ?.let(::File)
                    ?.lastModified()
                    ?.takeIf { it > 0 }
                val (dateAddedSeconds, dateModifiedSeconds) = resolvedDownloadDates(
                    persistedAddedSeconds = meta.dateAddedSeconds,
                    fileModifiedMillis = fileModifiedMillis,
                )
                Song(
                    videoId = videoId,
                    title = meta.title,
                    artist = meta.artist,
                    thumbnailUrl = meta.thumbnailUrl,
                    durationText = meta.durationText,
                    albumName = meta.albumName,
                    localUri = uriString,
                    downloadFormat = meta.downloadFormat ?: probes[index].legacyBadge,
                    localLyricsUri = meta.lyricsUri,
                    localLyricsSource = meta.lyricsSource,
                    localLyricsFormat = meta.lyricsFormat,
                    localDateAddedSeconds = dateAddedSeconds,
                    localDateModifiedSeconds = dateModifiedSeconds,
                )
            }
        }

    private class CollectionProbe(val present: Boolean, val legacyBadge: String?)

    private const val COLLECTION_PROBE_PARALLELISM = 8

    /** [legacyYoutubeDownloadBadge] per file, asked of the file once: it opens a media retriever per old .webm. */
    private val legacyBadges = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun cachedLegacyBadge(context: Context, uri: Uri): String? {
        val key = uri.toString()
        legacyBadges[key]?.let { return it.ifEmpty { null } }
        val badge = legacyYoutubeDownloadBadge(context, uri)
        legacyBadges[key] = badge.orEmpty()
        return badge
    }

    /**
     * The offline package directories the records point at.
     *
     * A saved uri for an HLS or DASH download is `…/offline-hls/<name>/playlist.m3u8`,
     * and its `<name>` is what must survive reclamation. Extracted from the
     * record rather than from the manifests, because the record is the only
     * thing that says a package is still wanted.
     */
    internal fun referencedPackageNames(saved: Map<String, String> = _saved.value): Set<String> {
        val names = HashSet<String>()
        for (uri in saved.values) {
            if (!uri.endsWith("/playlist.m3u8")) continue
            val name = uri.substringBeforeLast('/').substringAfterLast('/')
            if (name.isNotEmpty()) names += name
        }
        return names
    }

    /**
     * Delete packages nothing points at; see [DownloadStore.orphanedPackages].
     *
     * Touches the filesystem, so it is called from a background thread at
     * startup rather than from [init], which runs on the main thread.
     */
    internal suspend fun reclaimOrphanedPackages(context: Context) = withContext(Dispatchers.IO) {
        runCatching { DownloadStore.reclaimOrphanedPackages(context, referencedPackageNames()) }
            .onFailure { Log.w(TAG, "could not reclaim orphaned download packages: ${it.message}") }
        Unit
    }

    /** Artwork sidecars the track and collection records still name. */
    internal fun referencedArtworkNames(
        metadata: Map<String, SavedSongMetadata> = _savedMetadata.value,
        collections: Map<String, SavedCollection> = _collections.value,
    ): Set<String> = (metadata.values.mapNotNull { it.thumbnailUrl } +
        collections.values.mapNotNull { it.thumbnailUrl })
        .asSequence()
        .filter { it.startsWith("file:") }
        .map { it.substringAfterLast('/') }
        .filter { it.isNotBlank() }
        .toSet()

    internal suspend fun reclaimOrphanedArtwork(context: Context) = withContext(Dispatchers.IO) {
        runCatching { MediaTagger.reclaimOrphanedArtwork(context, referencedArtworkNames()) }
            .onFailure { Log.w(TAG, "could not reclaim orphaned artwork: ${it.message}") }
        Unit
    }

    private fun String.toUri(): Uri = Uri.parse(this)

    // ---- Driven by DownloadService -----------------------------------------

    internal fun takeNext(): PendingDownload? = synchronized(lock) {
        // Paused, or as many running as the listener allows: nothing new starts.
        if (_paused.value || running.size >= AppSettings.downloadConcurrency.value) return null
        val entry = pending.entries.firstOrNull() ?: return null
        pending.remove(entry.key)
        running[entry.key] = null
        entry.value
    }

    internal fun onRunning(videoId: String, job: Job) {
        val cancelled = synchronized(lock) {
            if (videoId !in running) return@synchronized true
            running[videoId] = job
            false
        }
        if (cancelled) job.cancel()
    }

    /** [videoId] is finished, one way or another, and no longer holds a worker. */
    internal fun onIdle(videoId: String) {
        synchronized(lock) { running.remove(videoId) }
    }

    /** Whether anything is still queued or in flight — see [DownloadService]'s workers. */
    internal fun busy(): Boolean = synchronized(lock) { pending.isNotEmpty() || running.isNotEmpty() || retrying.isNotEmpty() }

    /**
     * The service is gone, so nothing is running any more.
     *
     * Distinct from [onIdle], which is one worker reporting one finished track.
     * This is the whole drain going away at once — every claim in [running] is
     * void, and leaving one behind would have [enqueue] refuse that track
     * forever as already in flight.
     *
     * A track with a durable job is put back in the queue rather than declared
     * failed: a service can be destroyed by the system while the process stays
     * alive, and until the platform takes the process too the next start must
     * be able to drain that work. Its row stays queued and recovery is
     * scheduled; discarding the journal here would make a normal shutdown
     * indistinguishable from a completed download. Work without a durable job
     * (see [downloadNow]) has nowhere to be restored from and is reported as
     * interrupted as before.
     */
    internal fun onStopped(context: Context) {
        val journal = QueueStore.all()
        val (recoverable, abandoned) = synchronized(lock) {
            val ids = LinkedHashSet(pending.keys)
            ids += running.keys
            val tasks = pending.values.associateBy { it.song.videoId }
            pending.clear()
            running.clear()
            // Only what the journal knows is worth resuming; in its order, so the restarted drain picks up
            // where this one stopped.
            val durable = journal.filter { it.videoId in ids }
            durable.forEach { job ->
                pending[job.videoId] = tasks[job.videoId]
                    ?: PendingDownload(job.toSong(), lyricsOnly = false, from = job.from, attempt = job.attempt)
            }
            durable to (ids - durable.map { it.videoId }.toSet())
        }
        if (recoverable.isNotEmpty()) {
            recoverable.forEach { job ->
                _active.update { it + (job.videoId to DownloadState.Queued) }
                DownloadSession.queued(job.toSong(), job.from)
            }
            scheduleRecovery(context.applicationContext)
            Log.d(TAG, "kept ${recoverable.size} interrupted download(s) for recovery")
        }
        abandoned.forEach { fail(it, "Download stopped — tap to retry") }
    }

    /**
     * Fetch one track or its lyrics, start to finish.
     */
    internal suspend fun run(context: Context, task: PendingDownload) = withContext(Dispatchers.IO) {
        val song = task.song
        val lyricsOnly = task.lyricsOnly
        val from = task.from
        if (lyricsOnly) {
            runLyricsOnly(context, song)
            return@withContext
        }
        val id = song.videoId
        // Set before the lookup, not after it. Resolving where a lossless track
        // comes from is the long part of a download, and leaving the row on
        // "Queued" for all of it reads as a queue that has stopped rather than
        // one that is working.
        _active.update { it + (id to DownloadState.Running(0f)) }
        DownloadSession.running(id, 0f)

        try {
            val plan = prepare(context, song, from)
            // The manager is showing the row that was tapped, which for a music
            // video is the wrong title and the wrong cover for the file actually
            // being written. Corrected here rather than left to disagree with
            // the notification and with the Downloads page afterwards.
            DownloadSession.retitle(id, plan.track)
            transfer(context, song, plan, from)
            QueueStore.remove(id)
            // A release asked for whole gets its playlist file once its last track has landed.
            from?.let { CollectionPlaylists.updateWhenSettled(context, it) }
        } catch (e: CancellationException) {
            clear(id)
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "download failed for $id: ${e.message}", e)
            if (e.isWorthRetrying() && task.attempt < MAX_RETRIES) {
                scheduleRetry(task)
            } else {
                QueueStore.remove(id)
                fail(id, e.friendly())
            }
        }
    }

    /**
     * A failure that another try might not repeat: the connection dropped, a server hiccuped. Not the
     * ones that carry their own explanation (the device won't store that format) or a refusal.
     */
    private fun Exception.isWorthRetrying() =
        this !is IllegalStateException && this !is IllegalArgumentException && this !is SecurityException

    /**
     * Puts [task] back on the queue after a wait that grows with each failure — 5, 15, then 45 seconds —
     * so a connection that has gone for a moment is not hammered, and one that is back is used.
     */
    private fun scheduleRetry(task: PendingDownload) {
        val id = task.song.videoId
        val next = task.attempt + 1
        var wait = RETRY_BASE_MS
        repeat(task.attempt) { wait *= 3 }
        synchronized(lock) { retrying += id }
        QueueStore.put(task.song, task.from, next)
        // Shown as waiting, not failed: it is going to try again by itself.
        _active.update { it + (id to DownloadState.Queued) }
        DownloadSession.queued(task.song, task.from)
        Log.d(TAG, "$id will be tried again in ${wait / 1000}s (attempt $next of $MAX_RETRIES)")
        retryScope.launch {
            delay(wait)
            synchronized(lock) {
                // Cancelled while it waited.
                if (!retrying.remove(id)) return@launch
                pending[id] = task.copy(attempt = next)
            }
        }
    }

    internal suspend fun run(context: Context, song: Song) = run(context, PendingDownload(song))

    /**
     * Everything that has to be known before a byte can be asked for, and
     * nothing that touches the destination.
     *
     * Split out of [run] so it *can* be done ahead of time. Nothing does yet —
     * [DownloadService] still calls it inline, and the overlap that used to be
     * the point of the split is bought by running four workers instead. Kept
     * apart anyway, because the split is what makes the expensive half
     * separately measurable and separately cancellable.
     *
     * On a lossless queue this is the expensive half by a wide margin: a module
     * search fans out across a whole index and then a stream endpoint is
     * opened, tens of seconds against the few the transfer itself takes on a
     * fast connection. Run between transfers, as it used to be, that time was
     * simply the connection standing idle once per track, which is what a long
     * queue spent most of its life doing.
     *
     * Nothing here writes to [_active] or to [DownloadSession]. It may be
     * running for a track that is still queued — or for one that gets cancelled
     * before its turn — and a preparation is not a download.
     */
    internal suspend fun prepare(context: Context, song: Song, from: String? = null): Prepared = withContext(Dispatchers.IO) {
        // Downloads preserve the exact item the listener picked. Catalogue
        // matching is a manual playback action and must not silently change a
        // download or its filename.
        val track = song
        // Read once, here, for the whole of this track. Both routes below
        // and the re-resolve inside [Downloader.fetch] have to agree on
        // which rung they are fetching, and re-reading the setting per call
        // would let a change made mid-download splice two renditions into
        // one file.
        val quality = AppSettings.downloadQuality.value

        // Asked before the lookup rather than after it, unlike the check on the
        // route's own filename below. A file already sitting in Music under a
        // lossless extension is the answer to the whole question, and spending
        // a twenty-second module search to arrive at a name we could have
        // guessed is the difference between re-running a 300-track queue in
        // seconds and re-running it in hours. Only the extensions that can only
        // be lossless are worth guessing at: an `.m4a` may be this app's ALAC
        // or its AAC, and adopting the wrong one would quietly answer a request
        // for lossless with a transcode.
        //
        // Asked on every rung, not just Lossless: High keeps an addon's FLAC
        // when nothing lossy beats YouTube (see [SourceResolver.forDownload]),
        // and a FLAC already on disk is the song whatever the setting.
        LOSSLESS_EXTENSIONS.firstNotNullOfOrNull { extension ->
            DownloadStore.existing(context, nameFor(track, extension, from))
        }?.takeIf { uri -> isOwnedDownload(song.videoId, uri.toString(), _saved.value) }?.let { uri ->
            return@withContext Prepared(song.videoId, track, route = null, alreadyAt = uri)
        }

        // Asked for from the Cached songs folder: the copy already on disk is
        // the answer, if it is whole. See [fromCache].
        if (fromCache.remove(song.videoId)) {
            AudioCache.completeCopyOf(song.videoId)?.let(::cachedRoute)?.let { route ->
                Log.d(TAG, "downloading ${song.videoId} from the song cache as .${route.extension}")
                return@withContext Prepared(song.videoId, track, route = route, alreadyAt = null)
            }
        }
        DownloadTestRoute.routeFor(context, track)?.let { route ->
            return@withContext Prepared(song.videoId, track, route = route, alreadyAt = null)
        }
        val route = try {
            routeFor(context, track, quality)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // No connection, or nothing would resolve. A complete copy in the
            // song cache is still the song, and better saved than refused.
            AudioCache.completeCopyOf(song.videoId)?.let(::cachedRoute)
                ?.also { Log.w(TAG, "${song.videoId} could not be fetched (${e.message}); saving the cached copy") }
                ?: throw e
        }
        Log.d(TAG, "downloading ${song.videoId} as .${route.extension} (${route.describe}, ${quality.label})")
        Prepared(song.videoId, track, route = route, alreadyAt = null)
    }

    /**
     * What [prepare] worked out, ready for a transfer to be run against it.
     *
     * [videoId] rides along so a look-ahead can be checked against the track
     * actually taken off the queue: the two diverge whenever something is
     * cancelled while its route is being resolved, and a plan applied to the
     * wrong track would write one song's bytes under another's name.
     */
    internal class Prepared(
        val videoId: String,
        /** The catalogue track behind the row, which may not be the row. */
        val track: Song,
        /** Null when [alreadyAt] answered the question instead. */
        val route: Route?,
        /** A file already in Music that is this download, if there is one. */
        val alreadyAt: Uri?,
    )

    /**
     * Fetch the bytes [plan] points at and publish them.
     *
     * Owns the destination from end to end: every exit out of here either
     * commits or aborts, so a caller is free to call it a second time with a
     * freshly resolved plan without the first attempt leaving anything behind.
     */
    /**
     * How many bytes apart the mid-transfer storage check runs: frequent enough that a doomed album fails
     * after megabytes rather than gigabytes, rare enough that a `StatFs` per write chunk is not the cost.
     */
    private const val SPACE_RECHECK_BYTES = 8L * 1024 * 1024

    private suspend fun transfer(context: Context, song: Song, plan: Prepared, from: String? = null) {
        val id = song.videoId
        val track = plan.track

        // Already there from a previous run the record lost track of — adopt it
        // rather than writing a second copy beside it.
        plan.alreadyAt?.let { uri ->
            remember(song, track, uri)
            DownloadSession.done(id)
            clear(id)
            return
        }
        val route = plan.route ?: error("Nothing to download")

        var pending: DownloadStore.Pending? = null
        var lyrics: Deferred<LyricsTag.Embeddable?>? = null
        var lyricsArtifact: Deferred<LyricsArtifact?>? = null
        var artwork: Deferred<MediaTagger.Artwork?>? = null
        try {
            coroutineScope {
                // Started before the transfer rather than after it, so four lyric
                // services are being raced while the bytes are already moving. Done
                // after the commit instead, every download would pay the slowest of
                // them in dead time — and it is a *suspending* wait, so it would sit
                // in the one stretch of this function that has no way back: past the
                // commit, [pending] is null and a cancellation there would abandon a
                // finished file that nothing has recorded yet. Awaited below while
                // there is still a pending destination to abort.
                //
                // [LyricsTag.forTrack] is contracted not to throw for anything but
                // cancellation, and that contract is load-bearing here: this is a
                // plain child of the scope, so a failure inside it would cancel the
                // download it was only meant to decorate.
                // HLS has no tag container, but its private offline package has
                // sidecars for exactly the same lyrics and full-resolution cover.
                if (route.taggable && (route.offlineHls != null || MediaTagger.carriesTags(route.extension))) {
                    lyrics = async { LyricsTag.forTrack(context, track, song.videoId) }
                    lyricsArtifact = async { fetchLyrics(context, song, track) }
                    artwork = async { MediaTagger.artworkFor(context, track) }
                }

                val name = nameFor(track, route.extension, from)
                val alreadyThere = DownloadStore.existing(context, name)
                if (alreadyThere != null && isOwnedDownload(id, alreadyThere.toString(), _saved.value)) {
                    // Only this song's own earlier file may be adopted. Two
                    // different recordings can sanitise to the same name.
                    Log.d(TAG, "$name is already in Music; adopting it")
                    val artifact = lyricsArtifact?.await()
                    storeLyricsVariants(context, song, track, artifact)
                    val lyricsResult = saveLyricsSidecar(context, name, artifact)
                    remember(song, track, alreadyThere, route.downloadFormat, lyricsResult)
                    DownloadSession.done(id)
                    clear(id)
                    return@coroutineScope
                }

                val manifest = route.offlineHls
                if (manifest != null) {
                    val onSegment: (Long, Long) -> Unit = { written, total ->
                        val fraction = written.toFloat() / total
                        _active.update { it + (id to DownloadState.Running(fraction)) }
                        DownloadSession.running(id, fraction)
                    }
                    val savedUri = if (manifest.dash) {
                        OfflineDash.save(
                            context = context,
                            id = id,
                            url = manifest.url,
                            headers = manifest.headers,
                            onProgress = onSegment,
                            lyrics = lyrics?.await(),
                            artwork = artwork?.await(),
                        )
                    } else {
                        OfflineHls.save(
                            context = context,
                            id = id,
                            url = manifest.url,
                            headers = manifest.headers,
                            onProgress = onSegment,
                            lyrics = lyrics?.await(),
                            artwork = artwork?.await(),
                        )
                    }
                    val artifact = lyricsArtifact?.await()
                    storeLyricsVariants(context, song, track, artifact)
                    val lyricsResult = saveLyricsSidecar(context, name, artifact)
                    remember(song, track, savedUri, route.downloadFormat, lyricsResult)
                    DownloadSession.done(id)
                    clear(id)
                    Log.d(TAG, "saved offline ${if (manifest.dash) "DASH" else "HLS"} package for $name")
                    return@coroutineScope
                }

                // Reservation and allocation happen together, so two workers
                // finishing the same artist/title cannot choose one name.
                val destination = DownloadStore.reserveAndBegin(context, name, route.mimeType)
                pending = destination
                destination.openStream().use { sink ->
                    var checkedAt = 0L
                    route.write(sink) { written, total ->
                        val fraction = written.toFloat() / total
                        _active.update { it + (id to DownloadState.Running(fraction)) }
                        DownloadSession.running(id, fraction)
                        // The length is known here, so the remainder is exact
                        // rather than estimated: this is the one place a doomed
                        // transfer can be stopped with a real number to report.
                        if (written - checkedAt >= SPACE_RECHECK_BYTES) {
                            checkedAt = written
                            DownloadStore.requireTransferSpace(
                                context,
                                (total - written).takeIf { it > 0 },
                            )
                        }
                    }
                }
                val words = lyrics?.await()
                val cover = artwork?.await()
                val artifact = lyricsArtifact?.await()
                storeLyricsVariants(context, song, track, artifact)
                val lyricsResult = saveLyricsSidecar(context, name, artifact)

                // Publish only after metadata is part of the file. This keeps
                // concurrent album workers from exposing untagged tracks.
                MediaTagger.embed(context, destination.tagUri, track, route.extension, words, cover, tagExtrasFor(track, from))
                val artworkUri = MediaTagger.persistArtwork(context, track.thumbnailUrl, cover)
                val savedUri = destination.commit()
                pending = null
                writeFolderCover(context, name, cover)
                remember(song, track, savedUri, route.downloadFormat, lyricsResult, artworkUri)
                com.music.bitchord.data.LocalCovers.downloaded(track, artworkUri)
                DownloadSession.done(id)
                clear(id)
                Log.d(TAG, "saved $name")
            }
        } catch (e: Throwable) {
            pending?.abort()
            throw e
        } finally {
            lyrics?.cancel()
            lyricsArtifact?.cancel()
            artwork?.cancel()
        }
    }

    /**
     * The path a track is saved under, below the download folder.
     *
     * An album asked for whole supplies what a single track can't know: the
     * album's own title and the track's place in it, which is what puts the
     * file in the album's folder under its number. A playlist does not — its
     * tracks come from many albums, so each keeps its own.
     */
    internal fun nameFor(song: Song, extension: String, from: String?): String =
        DownloadStore.fileNameFor(song, extension, layoutInfo(song, from))

    private fun layoutInfo(song: Song, from: String?): DownloadLayout.Info {
        val base = DownloadStore.infoOf(song)
        val record = from?.let { _collections.value[it] }?.takeUnless { it.playlist }
        return if (record == null) base else base.copy(
            album = record.title.ifBlank { base.album },
            track = record.videoIds.indexOf(song.videoId).takeIf { it >= 0 }?.plus(1) ?: base.track,
        )
    }

    /** What goes into the file's own tags beyond title, artist and album, so it reads right in any player. */
    private fun tagExtrasFor(song: Song, from: String?): TagExtras {
        val info = layoutInfo(song, from)
        val record = from?.let { _collections.value[it] }?.takeUnless { it.playlist }
        return TagExtras(
            albumArtist = info.albumArtist,
            track = info.track,
            trackTotal = record?.videoIds?.size,
            comment = "https://music.youtube.com/watch?v=${song.videoId}".takeIf { !song.videoId.startsWith("content:") },
        )
    }

    /**
     * Writes [artifact] into what is on disk for an app download: the `.lrc` beside it and the tags inside it.
     * Called when the listener switches which stored variant a song uses, so other players show the same
     * lyrics Auden does. Files that are not the app's own downloads are left exactly as they are.
     */
    suspend fun applyLyricsToFiles(context: Context, song: Song, artifact: LyricsArtifact) = withContext(Dispatchers.IO) {
        val audioUri = savedUri(context, song.videoId) ?: return@withContext
        val name = DownloadStore.relativeName(context, audioUri) ?: return@withContext
        val extension = name.substringAfterLast('.', "m4a")
        val result = saveLyricsSidecar(context, name, artifact)
        runCatching {
            val embeddable = LyricsTag.Embeddable(
                plain = artifact.lines.toLrc(),
                enhanced = artifact.lines.toEnhancedLrc().takeIf { it.isNotBlank() },
            )
            MediaTagger.embed(context, audioUri, song, extension, embeddable)
        }.onFailure { Log.w(TAG, "could not embed lyrics tag in $name: ${it.message}") }
        if (result?.state == LyricsDownloadState.SAVED) updateLyricsMetadata(song.videoId, result)
    }

    private suspend fun runLyricsOnly(context: Context, song: Song) = withContext(Dispatchers.IO) {
        val id = song.videoId
        _lyricsActive.update { it + id }
        try {
            val audioUri = savedUri(context, id)
            if (audioUri == null) {
                updateLyricsState(id, LyricsDownloadState.FAILED)
                return@withContext
            }

            val track = runCatching { YtMusicRepository.resolveAudio(song) }.getOrDefault(song)
            val artifact = fetchLyrics(context, song, track)

            if (artifact == null) {
                updateLyricsState(id, LyricsDownloadState.UNAVAILABLE)
                return@withContext
            }

            writeLyrics(context, id, audioUri, track, artifact)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "lyrics-only download failed for $id: ${e.message}", e)
            updateLyricsState(id, LyricsDownloadState.FAILED)
        } finally {
            _lyricsActive.update { it - id }
        }
    }

    /**
     * Replaces the lyrics of a track that is already downloaded with [artifact]: the sidecar beside it
     * and the tag inside it. For lookups made elsewhere, such as a playlist's lyrics search.
     */
    suspend fun replaceLyrics(context: Context, song: Song, artifact: LyricsArtifact) = withContext(Dispatchers.IO) {
        val audioUri = savedUri(context, song.videoId) ?: return@withContext
        runCatching { writeLyrics(context, song.videoId, audioUri, song, artifact) }
            .onFailure { Log.w(TAG, "could not replace lyrics for ${song.videoId}: ${it.message}") }
    }

    private suspend fun writeLyrics(context: Context, id: String, audioUri: Uri, track: Song, artifact: LyricsArtifact) {
        // The path below the download folder, so the lyrics land beside their track.
        val displayName = DownloadStore.relativeName(context, audioUri)
            ?: DownloadStore.fileNameFor(track, "m4a")
        val extension = displayName.substringAfterLast('.', "m4a")

        val lyricsResult = saveLyricsSidecar(context, displayName, artifact)
        runCatching {
            val embeddable = LyricsTag.Embeddable(
                plain = artifact.lines.toLrc(),
                enhanced = artifact.lines.toEnhancedLrc().takeIf { it.isNotBlank() },
            )
            MediaTagger.embed(context, audioUri, track, extension, embeddable)
        }.onFailure {
            Log.w(TAG, "could not embed lyrics tag in $displayName: ${it.message}")
        }
        if (lyricsResult?.state == LyricsDownloadState.SAVED) {
            updateLyricsMetadata(id, lyricsResult)
        } else {
            updateLyricsState(id, lyricsResult?.state ?: LyricsDownloadState.FAILED)
        }
    }

    private val lyricsScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    /**
     * Keeps the lyrics that came with a download as a stored variant, so they can be managed and switched
     * later, and fetches the extra providers the listener asked to keep. The first lyrics for a song become
     * the chosen ones; later downloads never override a choice already made.
     */
    private suspend fun storeLyricsVariants(context: Context, asked: Song, fetched: Song, artifact: LyricsArtifact?) {
        artifact ?: return
        val keys = setOf(asked.videoId, fetched.videoId)
        for (key in keys) {
            val chosen = LyricsStore.activeProvider(context, key)
            LyricsStore.save(context, key, artifact, makeActive = chosen == null)
        }
        val extras = AppSettings.lyricsDownloadExtras.value - artifact.source
        if (extras.isEmpty() || !dev.auden.profile.Profiles.lyricsAllowed) return
        // After the download, not during it: a slow provider must never hold a track back.
        lyricsScope.launch {
            extras.forEach { provider ->
                LyricsFetcher.fetch(fetched, provider)?.let { extra -> keys.forEach { LyricsStore.save(context, it, extra) } }
            }
        }
    }

    private suspend fun fetchLyrics(context: Context, asked: Song, track: Song): LyricsArtifact? {
        val sources = if (AppSettings.syncedLyrics.value) {
            AppSettings.lyricsSources.value
        } else {
            emptySet()
        }
        if (sources.isEmpty() || !dev.auden.profile.Profiles.lyricsAllowed) return null

        val durationMs = track.durationMillis().takeIf { it > 0L }
            ?: TrackMatcher.secondsOf(track.durationText ?: asked.durationText)?.times(1000L)
            ?: 0L
        if (durationMs <= 0L) {
            Log.d(TAG, "no duration for ${track.videoId}; skipping lyrics")
            return null
        }

        // The song's favourite provider first, on time of its own, so a slow one leaves the usual lookup all of its.
        val result = LyricsFavorites.lyrics(
            context, asked.videoId, track.title, track.artist, durationMs, track.albumName, asked = true,
        ) ?: withTimeoutOrNull(LYRICS_LOOKUP_MS) {
            try {
                LyricsRepository.lyrics(
                    videoId = asked.videoId,
                    title = track.title,
                    artist = track.artist,
                    durationMs = durationMs,
                    album = track.albumName,
                    sources = sources,
                    order = AppSettings.lyricsSourceOrder.value,
                    prioritizeSyllableSync = AppSettings.prioritizeSyllableSync.value,
                    settleAfterMs = LYRICS_SETTLE_MS,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "lyrics lookup failed for ${track.videoId}: ${e.message}")
                null
            }
        } ?: return null

        val artifact = result.artifact ?: return null
        if (artifact.lines.none { it.text.isNotBlank() }) return null
        if (artifact.content.length > LyricsSerializer.MAX_LYRICS_CHARS) {
            Log.w(TAG, "lyrics for ${track.videoId} exceed ${LyricsSerializer.MAX_LYRICS_CHARS} chars; skipping")
            return null
        }
        return artifact
    }

    /** `cover.jpg` in the track's folder, once per folder, for players that read it instead of the tags. */
    private fun writeFolderCover(context: Context, audioName: String, cover: MediaTagger.Artwork?) {
        if (cover == null || cover.bytes.isEmpty() || !AppSettings.exportDownloads.value) return
        val folder = DownloadLayout.folderOf(audioName)
        // A flat layout has no album folder to hold a cover; one cover for everything would be wrong.
        if (folder.isEmpty()) return
        LibraryFolder.write(context, "$folder/cover.jpg", cover.mime, cover.bytes, replace = false)
    }

    private fun saveLyricsSidecar(
        context: Context,
        audioName: String,
        artifact: LyricsArtifact?,
    ): LyricsResult? {
        if (artifact == null) return null
        val sidecarName = LyricsSidecarStore.fileNameFor(audioName, artifact)
        val sidecarUri = runCatching {
            LyricsSidecarStore.write(context, sidecarName, artifact)
        }.onFailure {
            Log.w(TAG, "could not write lyrics sidecar $sidecarName: ${it.message}")
        }.getOrNull() ?: return LyricsResult(LyricsDownloadState.FAILED)

        // And beside the audio, in the folder the listener opened for it, where other players look.
        if (AppSettings.exportDownloads.value) {
            LibraryFolder.write(
                context,
                sidecarName,
                if (artifact.format == LyricsArtifactFormat.TTML) "application/ttml+xml" else "application/octet-stream",
                artifact.content.toByteArray(Charsets.UTF_8),
            )
        }

        return LyricsResult(
            state = LyricsDownloadState.SAVED,
            uri = sidecarUri.toString(),
            source = artifact.source.name,
            format = artifact.format.name,
        )
    }

    private class LyricsResult(
        val state: LyricsDownloadState,
        val uri: String? = null,
        val source: String? = null,
        val format: String? = null,
    )

    // ---- Routing ------------------------------------------------------------

    /**
     * One resolved download: what to call the file, what to tell the store it
     * is, and how to fill it.
     *
     * Exists so [run] has one linear body rather than two nearly-identical
     * ones. Everything after the bytes are chosen — the duplicate check, the
     * pending row, the commit, the tagging, the abort on failure — is the same
     * work whichever server the audio came from, and the two routes differ only
     * in these four answers.
     */
    internal class Route(
        val extension: String,
        val mimeType: String,
        val describe: String,
        /** Short premium-rendition badge shown only in BitChord's Downloads list. */
        val downloadFormat: String? = null,
        val taggable: Boolean = true,
        val offlineHls: Manifest? = null,
        val write: suspend (OutputStream, (written: Long, total: Long) -> Unit) -> Unit,
    )

    /**
     * A stream that arrived as an index rather than as audio, and which of the
     * two index formats it is. Both are saved into the same offline package —
     * see [OfflineDash] — so [dash] only decides who does the parsing.
     */
    internal class Manifest(
        val url: String,
        val headers: Map<String, String>,
        val dash: Boolean = false,
    )

    /**
     * Where this download's bytes are coming from.
     *
     * A row picked from a source — the Addons search, or anything queued from
     * one — is fetched from that source first, as the row it is. Everything
     * else, and a row whose source has nothing, is matched by title across the
     * configured sources, and YouTube is what happens when none of them can
     * serve it — see [SourceResolver.forDownload] for what "can" means, which
     * is narrower here than it is for playback.
     *
     * Never YouTube for a source row, though. Its id is not a video id, so the
     * resolve could only fail — and before this, that failure was what saved
     * the playback cache's copy in its place, whatever that happened to be.
     *
     * @param quality read once by the caller and passed down, so that a setting
     *   changed while this track is in the queue applies to the next one rather
     *   than to the middle of this one. [Downloader.fetch] resolves again after
     *   a mid-download refusal and has to ask for the same rung it started on.
     */
    private suspend fun routeFor(context: Context, track: Song, quality: DownloadQuality): Route {
        val row = SourceRegistry.parseTrackKey(track.videoId)
        row?.let { (configId, trackId) ->
            fromRow(track, configId, trackId, quality)?.let { kept ->
                sourceRoute(context, track, kept)?.let { return it }
            }
        }
        fromSources(track, quality)?.let { kept ->
            sourceRoute(context, track, kept)?.let { return it }
        }
        if (row != null) {
            val name = SourceRegistry.config(row.first)?.displayName ?: "its source"
            error("Couldn't download this song from $name — check that it's still connected")
        }
        // MediaStore.Audio refuses audio/webm on affected Android versions.
        // Keep Opus for app-private downloads, but pin exported downloads to
        // AAC-in-MP4 for both the initial resolve and any mid-transfer retry.
        val requireM4a = AppSettings.exportDownloads.value
        val stream = StreamResolver.resolveForDownload(track.videoId, quality.maxKbps, requireM4a)
        return Route(
            extension = stream.downloadExtension,
            mimeType = stream.downloadMimeType,
            describe = "${stream.kbps}kbps ${stream.mimeType}",
            downloadFormat = youtubeDownloadBadge(stream.downloadExtension, stream.kbps),
            write = { sink, onProgress ->
                Downloader.fetch(track.videoId, stream, quality.maxKbps, requireM4a, sink, onProgress)
            },
        )
    }

    /**
     * A source's stream, with what [Downloader.probe] found at the end of it.
     *
     * The two travel together because the probe is what names the file. Read
     * off the source's own label instead, a manifest was written into
     * something called `.flac` — which is what a `.mpd` did until [OfflineDash]
     * existed, and what the reference addon's extensionless HLS still did.
     */
    private class Kept(val stream: SourceStream, val probe: Downloader.Probe)

    /** How to write [kept], or null when it can't be filed where downloads go. */
    private fun sourceRoute(context: Context, track: Song, kept: Kept): Route? {
        val stream = kept.stream
        return when (val probe = kept.probe) {
            is Downloader.Probe.File -> Route(
                extension = probe.container.extension,
                mimeType = probe.container.mimeType,
                describe = stream.format.summary,
                downloadFormat = stream.format.downloadBadge(),
                write = { sink, onProgress ->
                    Downloader.fetchDirect(stream.url, stream.headers, sink, onProgress)
                },
            )
            is Downloader.Probe.Manifest -> {
                val dash = probe.dash
                val assembled = DownloadStore.storable(stream.format.codec)
                    ?.takeIf { it.extension in ManifestFile.EXTENSIONS }
                when {
                    // A manifest's segments are joined back into one ordinary
                    // file — see [ManifestFile] — exported or not, so a lossless
                    // download is a `.flac` wherever it lands. Exports used to
                    // decline manifests instead, which meant YouTube: Tidal
                    // serves every lossless tier as a manifest, so an exporting
                    // user heard FLAC and saved 131kbps AAC.
                    assembled != null -> Route(
                        extension = assembled.extension,
                        mimeType = assembled.mimeType,
                        describe = "${stream.format.summary} (assembled from ${if (dash) "DASH" else "HLS"})",
                        downloadFormat = stream.format.downloadBadge(),
                        write = { sink, onProgress ->
                            ManifestFile.write(
                                context.cacheDir, stream.url, stream.headers, dash,
                                assembled.extension, sink, onProgress,
                            )
                        },
                    )
                    // Only a codec the assembler can't file gets this far, and
                    // [keepable] has already kept it out of an export.
                    AppSettings.exportDownloads.value -> {
                        Log.d(TAG, "can't export a ${stream.format.summary} manifest for ${track.videoId}")
                        null
                    }
                    // DASH is saved *as* HLS — see [OfflineDash] for why — so
                    // both kinds land as the same package and are named for
                    // what was written rather than for what was fetched.
                    else -> Route(
                        extension = "m3u8",
                        mimeType = "application/vnd.apple.mpegurl",
                        describe = stream.format.summary,
                        downloadFormat = offlinePackageBadge(dash),
                        offlineHls = Manifest(stream.url, stream.headers, dash = dash),
                        write = { sink, onProgress ->
                            Downloader.fetchDirect(stream.url, stream.headers, sink, onProgress)
                        },
                    )
                }
            }
        }
    }

    /**
     * A route that copies [copy] out of the song cache instead of fetching
     * anything, or null when it cannot be filed where downloads go: exported
     * downloads are pinned away from WebM for the same MediaStore reason
     * [routeFor] gives.
     */
    private fun cachedRoute(copy: AudioCache.CompleteCopy): Route? {
        if (copy.extension == "webm" && AppSettings.exportDownloads.value) return null
        return Route(
            extension = copy.extension,
            mimeType = copy.mimeType,
            describe = "song cache, ${copy.length} bytes",
            downloadFormat = if (copy.extension == "flac") "FLAC" else null,
            write = { sink, onProgress -> AudioCache.copyOut(copy, sink, onProgress) },
        )
    }

    /**
     * The stream to keep for [track] from a configured source, with how to file
     * it — or null, which is not a failure, just YouTube's turn.
     *
     * Usually a bit-exact one; not always. [SourceResolver.forDownload] falls
     * back to the best lossy copy any enabled source holds when nothing has the
     * recording losslessly, and only gives up on the sources entirely when what
     * they offer would not beat YouTube's own AAC. Which of those happened is
     * the resolver's business — from here it is a URL and a codec either way.
     *
     * Bounded, because a module search waits on every backend it has (see
     * `ModuleSource.SEARCH_PATIENT_MS`) and does that once per query the matcher
     * offers. The bound is handed *to* the resolver rather than wrapped round
     * it: wrapped, running out of time threw away every answer already in hand
     * along with the slow one, and a JioSaavn 320 found in the first second
     * went to YouTube's Opus because an addon was still thinking.
     *
     * Whether a candidate can become a file at all is [keepable]'s question,
     * and the resolver asks it of every candidate before one may win — see
     * [SourceResolver.forDownload]'s `keep`.
     *
     * @param quality pinned by [run] for the whole of this track. Passed on to
     *   the resolver rather than left to it, so that the twenty seconds this may
     *   spend searching cannot be a window in which the setting changes and the
     *   two halves of one decision disagree.
     */
    private suspend fun fromSources(track: Song, quality: DownloadQuality): Kept? {
        val target = TrackMatcher.targetOf(track)
        val probes = java.util.concurrent.ConcurrentHashMap<String, Downloader.Probe>()
        // The resolver keeps to [SOURCE_LOOKUP_MS] on its own. This outer bound
        // is only the backstop for a request that ignores cancellation, and
        // landing on it is worth a line in the log, because it means the
        // inner one didn't hold.
        var timedOut = true
        val stream = withTimeoutOrNull(SOURCE_LOOKUP_MS + LOOKUP_BACKSTOP_MS) {
            try {
                SourceResolver.forDownload(
                    target,
                    SourceResolver.requestForDownload(quality),
                    keep = { candidate ->
                        keepable(candidate, target.durationSec)
                            ?.also { probes[it.stream.url] = it.probe }
                            ?.stream
                    },
                    budgetMs = SOURCE_LOOKUP_MS,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "source lookup failed for ${track.videoId}: ${e.message}")
                null
            }.also { timedOut = false }
        }
        if (timedOut) {
            Log.w(TAG, "source lookup for ${track.videoId} overran its own budget; downloading it from YouTube")
        }
        stream ?: return null
        return probes[stream.url]?.let { Kept(stream, it) }
    }

    /**
     * [track] from the source it is a row of, as itself — see
     * [SourceResolver.forDownloadOfRow] — or null to match it elsewhere.
     */
    private suspend fun fromRow(track: Song, configId: String, trackId: String, quality: DownloadQuality): Kept? {
        val stream = try {
            SourceResolver.forDownloadOfRow(
                configId,
                trackId,
                track.sourceQuality,
                SourceResolver.requestForDownload(quality),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "row lookup failed for ${track.videoId}: ${e.message}")
            null
        }
        if (stream == null) {
            Log.d(TAG, "${track.videoId}: its own source has nothing to download; matching it elsewhere")
            return null
        }
        return keepable(stream, TrackMatcher.targetOf(track).durationSec)
    }

    /**
     * [stream] as something a download can keep, described by its bytes — or
     * null when it can't be kept.
     *
     * Three things come out of the probe that the source's label couldn't be
     * trusted with:
     *
     *  - **The container.** An addon's `aac` or `mp3` used to have no file
     *    type to land in at all, so it went to YouTube — while JioSaavn, which
     *    always says `mp4`, never did. That asymmetry was the whole of "with an
     *    addon connected it still downloads JioSaavn or Opus".
     *  - **Whether it is a manifest.** Labels lie about this one in particular;
     *    see [Downloader.probe].
     *  - **A codec and bitrate where the source stated neither.** Playback
     *    accepts an undescribed stream and lets the decoder work it out. A
     *    download has to name the file and judge it against YouTube first, so
     *    the codec comes from the bytes and the bitrate from the file's length
     *    over the track's — marked inferred, as an addon's tier-derived 320 is.
     */
    private suspend fun keepable(stream: SourceStream, durationSec: Int?): Kept? {
        val probe = Downloader.probe(stream.url, stream.headers, stream.format.codec)
        if (probe == null) {
            Log.d(TAG, "${stream.format.summary}: not a file a download can keep; passing")
            return null
        }
        val export = AppSettings.exportDownloads.value
        return when (probe) {
            is Downloader.Probe.Manifest -> {
                val assembles = DownloadStore.storable(stream.format.codec)?.extension in ManifestFile.EXTENSIONS
                if (export && !assembles) {
                    Log.d(TAG, "${stream.format.summary}: a manifest an export can't file; passing")
                    return null
                }
                Kept(stream, probe)
            }
            is Downloader.Probe.File -> {
                val container = probe.container
                // MediaStore.Audio refuses audio/webm on affected Android
                // versions — the same reason YouTube's route pins exports to AAC.
                if (export && container == Downloader.Container.WEBM) {
                    Log.d(TAG, "${stream.format.summary}: WebM can't be exported; passing")
                    return null
                }
                val described = stream.format.copy(
                    codec = container.codec ?: stream.format.codec ?: container.extension,
                )
                val measured = estimatedKbps(probe.totalBytes, stream.durationSec ?: durationSec)
                    ?.takeIf { described.kbps == null && described.isLossless != true }
                val format = if (measured != null) {
                    described.copy(kbps = measured, kbpsInferred = true)
                } else {
                    described
                }
                Kept(stream.copy(format = format), probe)
            }
        }
    }

    /** A file's average bitrate from its size and running time, when both are known. */
    internal fun estimatedKbps(totalBytes: Long?, durationSec: Int?): Int? {
        if (totalBytes == null || durationSec == null || durationSec <= 0) return null
        return (totalBytes * 8 / 1000 / durationSec).toInt().takeIf { it > 0 }
    }

    private fun clear(videoId: String) {
        QueueStore.remove(videoId)
        cancelRecoveryIfIdle()
        _active.update { it - videoId }
    }

    private fun fail(videoId: String, reason: String) {
        QueueStore.remove(videoId)
        cancelRecoveryIfIdle()
        _active.update { it + (videoId to DownloadState.Failed(reason)) }
        DownloadSession.failed(videoId, reason)
    }

    private fun Exception.friendly(): String = storageFailureMessage(this) ?: when {
        (this is IllegalStateException || this is IllegalArgumentException) &&
            !message.isNullOrBlank() -> message!!
        else -> "Download failed — check your connection"
    }

    /**
     * How long the source lookup may hold a download up before it goes to
     * YouTube regardless.
     *
     * **This has to clear `ModuleSource.SEARCH_PATIENT_MS`, and for a long time
     * it didn't.** It was 20s against a patient window of 25s, which made the
     * arithmetic decide the outcome: [SourceResolver.forDownload] asks every
     * source with `waitForAll = true`, that flag buys each module the full 25s
     * patient window, and this timeout fired five seconds before the window it
     * was waiting on could even close. Every track whose modules were not
     * unusually quick came back null — not "no source has it", but "nobody was
     * asked for long enough" — and null here means YouTube. So a Lossless
     * setting reliably produced YouTube's AAC, and it looked like a bulk-only
     * fault because it *was* one: a single download runs with the engines to
     * itself and lands inside 20s, while four workers sharing three interpreter
     * engines per module (`QuickJsExecutor.ENGINES_PER_MODULE`) do not.
     *
     * Sized off what it actually bounds, therefore, rather than off the playback
     * timeout it used to be matched to. One patient search is 25s, the matcher
     * offers up to three queries (`TrackMatcher.queries` — the third only for a
     * kana title, in the other script), and [streamBest] may then open up to
     * `STREAM_ATTEMPTS` stream endpoints on the winner. Eighty-five seconds
     * covers a slow-but-working index; it is still finite, because the
     * alternative is the queue stalled per track on modules that simply do not
     * have the recording.
     *
     * The comparison with playback is no longer the right one and is worth
     * stating plainly: `PlaybackService.SUBSTITUTE_TIMEOUT_MS` is short because
     * a listener is staring at a paused player. Nothing is waiting here, the
     * answer becomes a permanent file, and re-fetching it later costs the whole
     * download again.
     *
     * It bounds the lossy half of that lookup too, which is why
     * [SourceResolver.forDownload] runs both halves at once rather than in
     * turn: a fast source queued behind a slow one would spend this budget
     * waiting for a module and never be asked.
     *
     * The resolver keeps to it itself (`budgetMs`), deciding on whatever has
     * answered when it runs out — see [fromSources] for why that matters.
     */
    private const val SOURCE_LOOKUP_MS = 85_000L

    /** How far past [SOURCE_LOOKUP_MS] the outer backstop in [fromSources] waits. */
    private const val LOOKUP_BACKSTOP_MS = 15_000L

    /**
     * The extensions a file in Music can carry that say, on their own, that a
     * lossless request has already been answered.
     *
     * `m4a` is deliberately absent even though an ALAC download is filed as
     * one: an `.m4a` in this folder is just as likely to be the AAC a
     * download at the High rung wrote, and there is nothing in the name to
     * separate them. Guessing wrong there would answer a request for lossless
     * with a transcode and never fetch the real thing.
     */
    private val LOSSLESS_EXTENSIONS = listOf("flac", "wav")

    /**
     * Why a download didn't start, when the reason is a setting rather than a
     * fault.
     *
     * Names the switch, because a refusal that only says no leaves the user
     * looking for a network problem that isn't there. Shared with the callers
     * that show it as a toast so the two cannot drift apart.
     */
    private const val MAX_RETRIES = 3
    private const val RETRY_BASE_MS = 5_000L

    internal const val WIFI_ONLY_REFUSAL = "Downloads are set to Wi-Fi only"

    /** As `DownloadService.WORKERS`, whose reasoning is the same here. */
    private const val BATCH_WORKERS = 4

    /** Dropped when the sheet is reopened; a failure is worth showing once. */
    fun dismissFailure(videoId: String) {
        if (_active.value[videoId] is DownloadState.Failed) clear(videoId)
    }
}

/**
 * The badge of the stored offline package, not of the manifest it was fetched as.
 *
 * DASH is rewritten into the same `playlist.m3u8` + fMP4 package as HLS (see
 * [OfflineDash]), so calling that row "DASH" describes the origin rather than
 * the bytes on disk and contradicts what the app can actually open.
 */
internal fun offlinePackageBadge(dash: Boolean): String {
    @Suppress("UNUSED_PARAMETER")
    val sourceWasDash = dash
    return "HLS"
}

/** True when the id has a saved record whose file still exists. */
internal fun alreadyDownloaded(saved: Map<String, String>, id: String, exists: (String) -> Boolean): Boolean =
    saved[id]?.let(exists) == true

/**
 * True only when [uri] is the file already recorded for [videoId]. A file with
 * the same sanitised artist/title but no record for this id belongs to a
 * different recording until proven otherwise.
 */
internal fun isOwnedDownload(videoId: String, uri: String, saved: Map<String, String>): Boolean =
    saved[videoId] == uri

@kotlinx.serialization.Serializable
data class SavedSongMetadata(
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String? = null,
    val durationText: String? = null,
    val albumName: String? = null,
    val uri: String,
    val downloadFormat: String? = null,
    val lyricsUri: String? = null,
    val lyricsSource: String? = null,
    val lyricsFormat: String? = null,
    val lyricsState: LyricsDownloadState = LyricsDownloadState.NOT_REQUESTED,
    /** Stable creation time for downloads that MediaStore does not index. */
    val dateAddedSeconds: Long? = null,
)

/**
 * Dates for a downloaded file-backed row.
 *
 * Old metadata has no persisted creation time, so the file timestamp is the
 * only honest migration value. From then on the persisted value stays fixed,
 * while modified time continues to follow the file on disk.
 */
internal fun resolvedDownloadDates(
    persistedAddedSeconds: Long?,
    fileModifiedMillis: Long?,
): Pair<Long?, Long?> {
    val modifiedSeconds = fileModifiedMillis?.takeIf { it > 0 }?.div(1_000)
    return (persistedAddedSeconds ?: modifiedSeconds) to modifiedSeconds
}

/** Premium source labels used in BitChord's Downloads list. */
private fun StreamFormat.downloadBadge(): String? = when {
    isDolbyAtmos -> "DOLBY"
    codec.equals("flac", ignoreCase = true) || codec.equals("x-flac", ignoreCase = true) -> "FLAC"
    else -> null
}

/**
 * YouTube does not expose a named quality tier once the resolved file has been
 * saved, so retain the concrete codec/container choice and bitrate alongside
 * the download. This is display metadata only: the bytes are still the exact
 * WebM/Opus or MP4/AAC rendition returned by YouTube.
 */
internal fun youtubeDownloadBadge(extension: String, kbps: Int): String? {
    if (kbps <= 0) return null
    val codec = if (extension.equals("m4a", ignoreCase = true)) "AAC" else "OPUS"
    return "$codec · $kbps kbps"
}

/** Recover display metadata for private YouTube downloads made before it was persisted. */
private fun legacyYoutubeDownloadBadge(context: Context, uri: Uri): String? {
    android.os.Trace.beginSection("Downloads.legacyYoutubeDownloadBadge")
    try { return legacyYoutubeDownloadBadgeImpl(context, uri) } finally { android.os.Trace.endSection() }
}

private fun legacyYoutubeDownloadBadgeImpl(context: Context, uri: Uri): String? {
    if (!uri.lastPathSegment.orEmpty().substringBefore('?').endsWith(".webm", ignoreCase = true)) {
        return null
    }
    val bitsPerSecond = runCatching {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()
        } finally {
            retriever.release()
        }
    }.getOrNull() ?: return null
    val kbps = ((bitsPerSecond + 500L) / 1_000L).toInt()
    return youtubeDownloadBadge("webm", kbps)
}

/**
 * What a batch download was asked for as a whole.
 *
 * Built by whichever surface the tap came from — a release page's own download
 * button, a shelf card's menu — because that surface is the only thing that
 * knows the answer, and by the time the tracks reach the queue they are forty
 * unrelated rows. Null everywhere a single track is downloaded on its own,
 * which is the honest answer there: one song off an album is not the album.
 */
data class DownloadTarget(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val thumbnailUrl: String? = null,
    val playlist: Boolean = false,
)

@kotlinx.serialization.Serializable
data class SavedCollection(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val thumbnailUrl: String? = null,
    val playlist: Boolean = false,
    val videoIds: List<String> = emptyList(),
    /**
     * An album's official track list, in the album's own order, kept with the record so the page can show every track
     * of the album — the ones not downloaded too, locked while there is no connection — rather than only the files
     * that are here. Empty for a playlist, and for an album downloaded before this was kept until its page is read.
     */
    val tracks: List<SavedTrack> = emptyList(),
)

/** A track of an album as the album lists it: enough to draw its row without the album's page. */
@kotlinx.serialization.Serializable
data class SavedTrack(
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String? = null,
    val durationText: String? = null,
    val artistId: String? = null,
    val albumId: String? = null,
    val albumName: String? = null,
)

data class DownloadedCollection(
    val id: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String?,
    val playlist: Boolean,
    val songs: List<Song>,
)


/**
 * Whether [this], or anything it was caused by, is the filesystem saying the
 * destination is full.
 *
 * Worth telling apart from every other download failure: a full device is not a
 * connection problem, and reporting it as one sends the listener to check their
 * Wi-Fi while the answer is a storage setting. The message text is the only
 * signal that survives the layers between `write` and here — `IOException` does
 * not carry the errno — so the cause chain is walked looking for the forms
 * Linux and Android actually produce.
 */
internal fun Throwable.isOutOfSpace(): Boolean {
    var cause: Throwable? = this
    val seen = HashSet<Throwable>()
    while (cause != null && seen.add(cause)) {
        val message = cause.message?.lowercase(Locale.ROOT).orEmpty()
        if (message.contains("enospc") ||
            message.contains("no space left") ||
            message.contains("not enough space")
        ) {
            return true
        }
        cause = cause.cause
    }
    return false
}

/** What to tell the listener about [failure], or null when it is not a storage fault. */
internal fun storageFailureMessage(failure: Throwable): String? =
    if (failure.isOutOfSpace()) "Not enough free storage to finish this download" else null

/** How long after asking for the service a recovery run still treats it as starting. */
internal const val SERVICE_START_GRACE_MS = 15_000L

/**
 * Whether a recovery run should stand down: the service is alive in this
 * process, or this process asked for it within [SERVICE_START_GRACE_MS] (its
 * onCreate may simply not have run yet). A failed ask clears the timestamp,
 * so a refused start never suppresses recovery.
 */
internal fun shouldSkipRecovery(serviceAlive: Boolean, requestedAtMs: Long, nowMs: Long): Boolean =
    serviceAlive || (requestedAtMs > 0L && nowMs - requestedAtMs in 0 until SERVICE_START_GRACE_MS)
