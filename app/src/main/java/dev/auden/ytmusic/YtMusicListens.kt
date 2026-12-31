package dev.auden.ytmusic

import android.content.Context
import android.content.SharedPreferences
import com.music.bitchord.data.TrackLog
import com.music.bitchord.data.innertube.Innertube
import com.music.bitchord.data.innertube.StreamResolver
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex

/**
 * What Auden records as listened to, told to the YouTube Music account too, for whoever turned that on in YouTube
 * Music's options (off as it comes: nothing is sent to an account on its own).
 *
 * It is fed by [com.music.bitchord.data.stats.ListeningRecorder], so both keep the same listening: the time actually
 * heard, on this phone or on a speaker it drives. One listen is the three pings a real client sends — playback, `atr`
 * some seconds in, then the time heard as it grows and once more at the end — tied by one nonce.
 *
 * With no connection the listens are kept, and sent with the next one that goes through. YouTube Music dates each by
 * when it is told of it; there is no way to give it an earlier day.
 *
 * Nothing here can hold playback up or stop it.
 */
object YtMusicListens {
    private const val TAG = "YtMusicListens"

    /** The time heard is told each time this much more of it has gone by. */
    private const val REPORT_EVERY_SECONDS = 30L

    /** A song starting is when the connection is busiest: one failed try is not the end of it. */
    private const val OPEN_ATTEMPTS = 3
    private const val OPEN_RETRY_MS = 2_000L

    /** Less than this heard with no connection isn't worth keeping: it is a song that was skipped. */
    private const val MIN_KEPT_SECONDS = 30L

    /** A YouTube video id, and not a file's address or another source's own id. */
    private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")

    /** One song being listened to. [ticks] says there is more heard to look at, and closes with the listen. */
    private class Listen(@Volatile var videoId: String) {
        @Volatile var heardMs = 0L
        val ticks = Channel<Unit>(Channel.CONFLATED)
        val seconds get() = heardMs / 1000
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sendingKept = Mutex()
    private var prefs: SharedPreferences? = null
    private var current: Listen? = null

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("ytmusic_listens", Context.MODE_PRIVATE)
    }

    /** [stepMs] more of [videoId] heard. */
    @Synchronized
    fun onHeard(videoId: String, stepMs: Long) {
        if (!AppSettings.ytMusicListens.value || !dev.auden.profile.Profiles.reportsListens ||
            Innertube.cookie == null || !VIDEO_ID.matches(videoId)
        ) {
            onEnded()
            return
        }
        val listen = current?.takeIf { it.videoId == videoId } ?: run {
            onEnded()
            Listen(videoId).also { current = it; scope.launch(TrackLog.about(videoId)) { follow(it) } }
        }
        listen.heardMs += stepMs
        listen.ticks.trySend(Unit)
    }

    /** The song became its other version, video or audio, part way through: the same listen goes on under [to]. */
    @Synchronized
    fun onVersionSwapped(from: String, to: String) {
        current?.takeIf { it.videoId == from }?.videoId = to
    }

    /** The song is over, or another took its place. A pause is neither. */
    @Synchronized
    fun onEnded() {
        current?.ticks?.close()
        current = null
    }

    /** Turned off, or signed out: what was kept to send is nobody's now. */
    fun forgetKept() {
        prefs?.edit()?.remove(KEY_KEPT)?.apply()
    }

    private suspend fun follow(listen: Listen) {
        val cpn = Innertube.newCpn()
        val tracking = try {
            open(listen.videoId, cpn)
        } catch (e: NoConnection) {
            for (tick in listen.ticks) Unit
            keep(listen)
            return
        } ?: return
        var told = 0L
        var atrSent = false
        for (tick in listen.ticks) {
            if (!atrSent && listen.seconds >= tracking.atrAfterSeconds) {
                atrSent = true
                tracking.atrUrl?.let { url -> ping("atr") { Innertube.pingAtr(url, cpn) } }
            }
            val url = tracking.watchtimeUrl
            if (url != null && listen.seconds - told >= REPORT_EVERY_SECONDS) {
                told = listen.seconds
                ping("time heard") { Innertube.pingWatchtime(url, cpn, told) }
            }
        }
        tracking.watchtimeUrl?.let { url -> ping("time heard") { Innertube.pingWatchtime(url, cpn, listen.seconds, final = true) } }
        sendKept()
    }

    /** Puts the listen in the account's history. Null when YouTube Music has no history for this song. */
    private suspend fun open(videoId: String, cpn: String): Innertube.PlaybackTracking? {
        repeat(OPEN_ATTEMPTS) { attempt ->
            if (AppSettings.meteredConnection.value == null) throw NoConnection()
            try {
                val timestamp = StreamResolver.signatureTimestamp(videoId)
                if (timestamp != null) {
                    val tracking = Innertube.playbackTracking(videoId, timestamp) ?: return null
                    Innertube.pingPlayback(tracking.playbackUrl, cpn)
                    return tracking
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                TrackLog.w(TAG, "listen of $videoId not registered (${attempt + 1}/$OPEN_ATTEMPTS): ${e.message}")
            }
            if (attempt < OPEN_ATTEMPTS - 1) delay(OPEN_RETRY_MS)
        }
        throw NoConnection()
    }

    private suspend fun ping(what: String, send: suspend () -> Int) {
        try {
            send()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            TrackLog.w(TAG, "$what not told: ${e.message}")
        }
    }

    private class NoConnection : Exception()

    // ---- Kept until there is a connection -------------------------------------------------------------------

    private const val KEY_KEPT = "kept"

    @Synchronized
    private fun kept(): List<KeptListen> = KeptListen.decode(prefs?.getString(KEY_KEPT, null))

    @Synchronized
    private fun setKept(listens: List<KeptListen>) {
        prefs?.edit()?.putString(KEY_KEPT, KeptListen.encode(listens))?.apply()
    }

    @Synchronized
    private fun keep(listen: Listen) {
        if (listen.seconds < MIN_KEPT_SECONDS || !AppSettings.ytMusicListens.value) return
        setKept(kept() + KeptListen(listen.videoId, listen.seconds))
    }

    private suspend fun sendKept() {
        if (!sendingKept.tryLock()) return
        try {
            while (true) {
                val next = kept().firstOrNull() ?: return
                val cpn = Innertube.newCpn()
                val tracking = try {
                    open(next.videoId, cpn)
                } catch (e: NoConnection) {
                    return
                }
                tracking?.watchtimeUrl?.let { url ->
                    ping("time heard") { Innertube.pingWatchtime(url, cpn, next.seconds, final = true) }
                }
                setKept(kept().drop(1))
                delay(OPEN_RETRY_MS)
            }
        } finally {
            sendingKept.unlock()
        }
    }
}

/** A listen that waits for a connection: [seconds] of [videoId]. */
internal data class KeptListen(val videoId: String, val seconds: Long) {
    companion object {
        /** The oldest go first when there are more. */
        private const val MOST = 200

        fun encode(listens: List<KeptListen>): String = listens.takeLast(MOST).joinToString(",") { "${it.videoId}:${it.seconds}" }

        fun decode(text: String?): List<KeptListen> = text.orEmpty().split(',').mapNotNull { entry ->
            val seconds = entry.substringAfterLast(':', "").toLongOrNull() ?: return@mapNotNull null
            KeptListen(entry.substringBeforeLast(':'), seconds)
        }
    }
}
