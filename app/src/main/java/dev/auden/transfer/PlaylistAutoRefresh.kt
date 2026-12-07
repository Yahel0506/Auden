package dev.auden.transfer

import android.content.Context
import android.util.Log
import com.music.bitchord.data.settings.AppSettings
import dev.auden.library.PlaylistMerge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * "Keep updated": the playlists the listener marked are read from their source each time the app is opened, and what
 * changed there since the last sync is merged into the library copy — the same merge "Update from its source" makes by
 * hand ([PlaylistMerge.Mode.MERGE], which keeps the listener's own edits), only without being asked. A playlist whose
 * source has not changed is not written at all.
 *
 * Quiet: nothing is shown, and a source that cannot be read right now (offline, signed out, gone private) is simply left
 * for the next open. A marked playlist that no longer exists, or never had a source, is forgotten.
 */
object PlaylistAutoRefresh {
    private const val TAG = "PlaylistAutoRefresh"

    /** Coming back to the app within this long of the last check is not an open worth reading the sources again for. */
    private const val MIN_INTERVAL_MS = 15L * 60 * 1000

    /** Between one source and the next: a long list of them must not be a burst of requests. */
    private const val PAUSE_MS = 1_500L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val running = Mutex()

    @Volatile private var lastRunAt = 0L

    /** Checks every marked playlist, unless that was done less than [MIN_INTERVAL_MS] ago. */
    suspend fun runIfDue(context: Context) {
        if (System.currentTimeMillis() - lastRunAt < MIN_INTERVAL_MS) return
        runAll(context)
    }

    suspend fun runAll(context: Context) {
        if (AppSettings.autoRefreshPlaylists.value.isEmpty()) return
        if (dev.auden.offline.OfflineMode.remoteBlocked) return
        if (!running.tryLock()) return
        try {
            lastRunAt = System.currentTimeMillis()
            val ids = AppSettings.autoRefreshPlaylists.value.toList()
            ids.forEachIndexed { index, id ->
                check(context, id)
                if (index < ids.lastIndex) delay(PAUSE_MS)
            }
        } finally {
            running.unlock()
        }
    }

    /** Checks one playlist now, in the background: what turning "Keep updated" on does. */
    fun runNow(context: Context, playlistId: String) {
        val app = context.applicationContext
        scope.launch { check(app, playlistId) }
    }

    private suspend fun check(context: Context, playlistId: String) {
        val refresher = PlaylistRefresher.get(context.applicationContext)
        val preview = refresher.preview(playlistId)
        val reason = (preview.exceptionOrNull() as? RefreshException)?.reason
        if (reason == RefreshError.NotFound || reason == RefreshError.NoOrigin) {
            if (playlistId in AppSettings.autoRefreshPlaylists.value) AppSettings.toggleAutoRefreshPlaylist(playlistId)
            return
        }
        val p = preview.getOrElse {
            Log.d(TAG, "$playlistId not read: ${reason ?: it.message}")
            return
        }
        // Nothing new at the source: nothing to write. A first read with nothing to change still records where the
        // source stands, so what the listener removes afterwards stays removed.
        if (!p.mergeChanges && !p.firstRefresh) return
        refresher.refresh(playlistId, PlaylistMerge.Mode.MERGE)
            .onSuccess { Log.d(TAG, "${p.originTitle ?: playlistId}: +${it.counts.added} -${it.counts.removed}") }
            .onFailure { Log.d(TAG, "$playlistId not updated: ${(it as? RefreshException)?.reason ?: it.message}") }
    }
}
