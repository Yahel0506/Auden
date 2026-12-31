package dev.auden.toppicks

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.music.bitchord.R
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.TopPickKind
import com.music.bitchord.data.model.isMatchMissing
import com.music.bitchord.data.model.isMatchPending
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.download.DownloadState
import com.music.bitchord.download.DownloadStore
import com.music.bitchord.download.Downloads
import com.music.bitchord.download.PlaylistSync
import com.music.bitchord.download.SavedCollection
import com.music.bitchord.download.SavedTrack
import dev.auden.home.GeneratedMixes
import dev.auden.library.LocalPlaylists
import dev.auden.profile.Profiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * Keeps each downloaded Top pick the same as today's list: once a day its new songs are downloaded and those that
 * left are removed, under the rules of [planTopPickSync]. The Wi-Fi only rule holds, and in the Local profile or
 * offline nothing is fetched or removed.
 */
object TopPickSync {
    private const val PERIODIC_WORK = "top_pick_sync"
    private const val ONE_OFF_WORK = "top_pick_sync_now"

    /** Often enough that a day's edition arrives the day it is made, whenever the Wi-Fi turns up. */
    private const val PERIOD_HOURS = 6L
    private const val LIBRARY_LOAD_MILLIS = 30_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = Mutex()

    fun isPick(id: String?): Boolean = id?.startsWith(GeneratedMixes.PAGE_PREFIX) == true

    private fun records(): List<SavedCollection> = Downloads.collections.value.values.filter { isPick(it.id) }

    /** Schedules the daily job while there is a pick to follow; WorkManager is not touched otherwise. */
    fun init(app: Application) {
        scope.launch {
            var scheduled = false
            Downloads.collections.map { all -> all.keys.any(::isPick) }.distinctUntilChanged()
                .combine(AppSettings.wifiOnlyDownloads) { any, wifiOnly -> any to wifiOnly }
                .collect { (any, wifiOnly) ->
                    if (any) {
                        schedule(app, wifiOnly)
                        scheduled = true
                    } else if (scheduled && TopPickStore.state.brought.isEmpty()) {
                        cancel(app)
                        scheduled = false
                    }
                }
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                if (records().isNotEmpty() || TopPickStore.state.brought.isNotEmpty()) checkNow(app)
            }
        })
    }

    private fun constraints(wifiOnly: Boolean) = Constraints.Builder()
        .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .setRequiresBatteryNotLow(true)
        .setRequiresStorageNotLow(true)
        .build()

    private fun schedule(context: Context, wifiOnly: Boolean) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            PERIODIC_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<TopPickSyncWorker>(PERIOD_HOURS, TimeUnit.HOURS)
                .setConstraints(constraints(wifiOnly)).build(),
        )
    }

    private fun checkNow(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            ONE_OFF_WORK,
            ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<TopPickSyncWorker>()
                .setConstraints(constraints(AppSettings.wifiOnlyDownloads.value)).build(),
        )
    }

    internal fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK)
    }

    // ---- What the listener asks ----------------------------------------------------------------------------

    /**
     * The download button of a Top pick's page: keeps the list as it is shown now and queues what is missing, then
     * follows it day by day. Asked again, it also fetches what was stopped or deleted before.
     */
    fun subscribe(context: Context, pageId: String) {
        val app = context.applicationContext
        scope.launch {
            val mix = GeneratedMixes.get(pageId) ?: return@launch
            if (Profiles.sourcesBlocked || mix.songs.isEmpty()) return@launch
            keep(app, mix, got = emptySet())
            val missing = fetchable(mix.songs).filter { it.videoId !in Downloads.saved.value }
            TopPickStore.bring(missing.filterNot(::inFlight).map { it.videoId })
            Downloads.markRequested(pageId, missing.map { it.videoId })
            missing.forEach { Downloads.enqueueForSync(app, it, topPickTitle(app, mix.kind, mix.title)) }
        }
    }

    /** The listener stopped the download: what was called off waits for them, not for the next run. */
    fun stop(pageId: String, ids: List<String>) {
        TopPickStore.update(pageId) { it.copy(got = it.got + ids) }
        ids.forEach(Downloads::cancel)
    }

    /** Removes the pick's download: it is followed no longer, and what only it held is deleted. */
    suspend fun unsubscribe(context: Context, pageId: String) {
        val record = Downloads.collections.value[pageId]
        Downloads.forgetCollection(pageId)
        TopPickStore.drop(pageId)
        if (record == null) return
        // Its downloads still waiting are called off, unless something else wants them.
        val held = heldLists() ?: return
        val wanted = held.flatMapTo(HashSet()) { it }
        record.videoIds.filter { it in TopPickStore.state.brought && it !in wanted && inFlight(it) }.forEach(Downloads::cancel)
        removeUnneeded(context, held)
    }

    // ---- The daily run -------------------------------------------------------------------------------------

    internal suspend fun sync(context: Context) {
        if (!running.tryLock()) return
        try {
            // In Local or offline the lists are made of what is here: nothing is learnt from them.
            if (Profiles.sourcesBlocked || !AppSettings.downloadsAllowedNow || !storageWritable(context)) return
            for (id in records().map { it.id }) syncPick(context, id)
            // What had to wait, a song that was playing, goes once nothing holds it.
            if (records().isEmpty()) {
                removeUnneeded(context, heldLists() ?: return)
                if (TopPickStore.state.brought.none { it in Downloads.saved.value }) cancel(context)
            }
        } finally {
            running.unlock()
        }
    }

    private suspend fun syncPick(context: Context, id: String) {
        val record = Downloads.collections.value[id] ?: return
        val pick = TopPickStore.state.picks[id] ?: return
        if (Profiles.sourcesBlocked || !AppSettings.downloadsAllowedNow) return
        val today = LocalDate.now().toString()
        // Once a day: with today's already here, only what is missing and what had to wait is looked at.
        val mix = if (pick.day == today) null else GeneratedMixes.todays(context, id)
        val fresh = if (pick.day == today) record.videoIds else mix?.songs?.map { it.videoId }
        val held = heldLists(except = id) ?: return
        fun plan() = planTopPickSync(
            previous = record.videoIds,
            fresh = fresh,
            otherLists = held,
            liked = likedKeys(),
            brought = TopPickStore.state.brought,
            saved = Downloads.saved.value,
            got = TopPickStore.state.picks[id]?.got.orEmpty(),
            playing = PlayingNow.ids(),
            connected = !Profiles.sourcesBlocked,
        )
        val first = plan()
        if (id !in Downloads.collections.value) return
        if (mix != null && mix.songs.isNotEmpty()) keep(context, mix, first.got)
        val songs = mix?.songs ?: record.tracks.map { it.toSong() }
        val wanted = first.download.toHashSet()
        val missing = fetchable(songs).filter { it.videoId in wanted }
        TopPickStore.bring(missing.filterNot(::inFlight).map { it.videoId })
        val handled = Downloads.downloadNow(context, missing, record.title)
        // Removed by the listener while it downloaded: what arrived goes with it.
        if (id !in Downloads.collections.value) {
            removeUnneeded(context, heldLists() ?: return)
            return
        }
        TopPickStore.update(id) { it.copy(got = it.got + handled) }
        // Read again: favourites, the player and the other lists may have changed while it downloaded.
        delete(context, plan().remove)
    }

    /** Writes [mix] as the edition the pick's download is of. */
    private fun keep(context: Context, mix: GeneratedMixes.Mix, got: Set<String>) {
        val id = mix.pageId
        TopPickStore.put(
            id,
            TopPickStore.Pick(mix.kind, mix.title, mix.subtitle, mix.images, mix.day.take(10), got),
        )
        Downloads.putCollection(
            SavedCollection(
                id = id,
                title = topPickTitle(context, mix.kind, mix.title),
                subtitle = mix.subtitle,
                thumbnailUrl = mix.songs.firstNotNullOfOrNull { it.thumbnailUrl },
                playlist = true,
                videoIds = mix.songs.map { it.videoId }.distinct(),
                tracks = mix.songs.distinctBy { it.videoId }.map {
                    SavedTrack(it.videoId, it.title, it.artist, it.thumbnailUrl, it.durationText, it.artistId, it.albumId, it.albumName)
                },
            ),
        )
    }

    // ---- What holds a file -----------------------------------------------------------------------------------

    /** The songs of every downloaded list but [except]; null when the library cannot be read, and nothing may go. */
    private suspend fun heldLists(except: String? = null): List<List<String>>? {
        withTimeoutOrNull(LIBRARY_LOAD_MILLIS) { LocalPlaylists.awaitLoaded() } ?: return null
        if (!OfflinePlaylists.isReadable) return null
        return Downloads.collections.value.values.filter { it.id != except }.map { record ->
            record.videoIds + PlaylistSync.devicePlaylistOf(record)?.songs.orEmpty().map { it.videoId }
        }
    }

    private fun likedKeys(): Set<String> {
        val liked = OfflinePlaylists.playlists.value.firstOrNull { it.isLiked }?.songs.orEmpty()
        return OfflinePlaylists.liked.value + liked.map { it.videoId }
    }

    private suspend fun removeUnneeded(context: Context, held: List<List<String>>) = delete(
        context,
        unneededDownloads(TopPickStore.state.brought, Downloads.saved.value, held, likedKeys(), PlayingNow.ids()),
    )

    private suspend fun delete(context: Context, ids: List<String>) {
        for (id in ids) {
            // Looked at again at the last moment: the song may have been started, or asked for.
            if (id in PlayingNow.ids() || id !in TopPickStore.state.brought) continue
            val saved = Downloads.saved.value
            val file = saved[id] ?: continue
            if (file in PlayingNow.ids()) continue
            val others = saved.filterValues { it == file }.keys - id
            Downloads.delete(context, id)
            others.forEach(Downloads::forgetMissing)
        }
    }

    private fun fetchable(songs: List<Song>): List<Song> = PlaylistSync.downloadable(songs).distinctBy { it.videoId }
        .filterNot { it.isMatchPending || it.isMatchMissing || dev.auden.library.links.LocalLinks.has(it) }

    private fun inFlight(song: Song) = inFlight(song.videoId)

    private fun inFlight(id: String) =
        Downloads.active.value[id].let { it is DownloadState.Queued || it is DownloadState.Running }

    private fun storageWritable(context: Context): Boolean =
        !AppSettings.exportDownloads.value || !DownloadStore.needsLegacyPermission() ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
}

/** The daily half of [TopPickSync]. */
class TopPickSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        TopPickSync.sync(applicationContext)
        // Never a retry: what could not be done is due again at the next run.
        return Result.success()
    }
}

/** A track of a downloaded edition as a row; a file of the device's own is known by its address. */
internal fun SavedTrack.toSong() = Song(
    videoId = videoId, title = title, artist = artist, thumbnailUrl = thumbnailUrl, durationText = durationText,
    artistId = artistId, albumId = albumId, albumName = albumName,
    localUri = videoId.takeIf { it.startsWith("content://") || it.startsWith("file://") },
)

/** A Top pick's name, as its card says it. */
fun topPickTitle(context: Context, kind: TopPickKind, title: String): String = when (kind) {
    TopPickKind.IN_LOOP -> context.getString(R.string.mix_in_loop)
    TopPickKind.GENRE_MIX -> context.getString(R.string.mix_genre, title)
    TopPickKind.NEW_FOR_YOU -> context.getString(R.string.mix_new)
    TopPickKind.REDISCOVER -> context.getString(R.string.mix_rediscover)
    TopPickKind.LIKES_MIX -> context.getString(R.string.mix_likes)
    TopPickKind.DEEP_CUTS -> context.getString(R.string.mix_deep_cuts, title)
    TopPickKind.ONE_YEAR_AGO -> context.getString(R.string.mix_one_year_ago)
    else -> context.getString(R.string.mix_because, title)
}
