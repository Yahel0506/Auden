package com.music.bitchord.playback.karaoke

import android.content.Context
import android.media.MediaDataSource
import android.net.Uri
import android.util.Log
import com.music.bitchord.playback.AudioCache
import com.music.bitchord.playback.smart.AudioDecoder
import com.music.bitchord.playback.smart.AutomixEngine
import com.music.bitchord.playback.smart.LocalAudioSource
import com.music.bitchord.playback.smart.MelSpectrogram
import com.music.bitchord.playback.karaoke.TrackMasks.Result
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * [TrackMasks] for the playing track and the next one, their stems worked out on one
 * background thread while Karaoke is on.
 *
 * Read from the very copy the player is reading: the cached rendition its URI resolves to,
 * or the local file. Automix may measure a lighter sibling rendition, but a mask is only any
 * use lined up sample for sample with the audio it is applied to, and another encode (let
 * alone another cut) is not that. Only bytes already on disk are read; a window the player
 * hasn't downloaded yet waits for it.
 */
class KaraokeMasks(context: Context) {
    data class Item(val id: String, val uri: Uri, val durationSeconds: Double)

    private val resolver = context.applicationContext.contentResolver
    private val separator = StemSeparator(
        modelPath = ::modelPath,
        // On a Galaxy S25 one thread ran a segment at 1.8x real time, two at 3x, and four were no faster than two; a
        // Galaxy S24 needed more than two, so the count follows the phone's big and mid cores.
        threads = KaraokeDevice.separationThreads(),
        xnnpack = { java.io.File(context.applicationContext.filesDir, "karaoke-xnnpack").exists() },
    )
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private var order: List<Pair<String, TrackMasks>> = emptyList()
    private var job: Job? = null

    /**
     * The downloaded model, once ONNX Runtime's downloaded library is loaded; throws while either is missing, which the
     * separator answers with no stems. Never starts a download: Karaoke's controller does, when the listener enables it.
     */
    private fun modelPath(): String {
        AutomixEngine.ensureOnnxLoaded()
        return AutomixEngine.karaokeModelPath() ?: error("Karaoke's model is not downloaded")
    }

    /** True while the stem model is not on the phone yet. */
    /** The model has run a segment since it was opened: its next run is the steady speed. */
    @Volatile private var warm = false

    @Volatile var awaitingModel = false
        private set

    /** Masks for [current] and [next], current worked first; any other track's are let go. */
    @Synchronized
    fun follow(current: Item?, next: Item?): Pair<TrackMasks?, TrackMasks?> {
        val held = order.toMap()
        order = listOfNotNull(current, next).distinctBy { it.id }.map { item ->
            item.id to (held[item.id] ?: TrackMasks { index -> window(item, index) })
        }
        if (job?.isActive != true) job = scope.launch {
            while (isActive) {
                val tracks = synchronized(this@KaraokeMasks) { order.map { it.second } }
                if (tracks.isEmpty()) break
                if (tracks.none { it.step() }) delay(IDLE_MS)
            }
        }
        val byId = order.toMap()
        return current?.let { byId[it.id] } to next?.let { byId[it.id] }
    }

    /** Karaoke is off: stop working and let every mask go, and the model with its memory. */
    @Synchronized
    fun stop() {
        job?.cancel()
        job = null
        order = emptyList()
        // On the same single thread, so after any segment still running.
        scope.launch { separator.close(); warm = false }
    }

    private fun window(item: Item, index: Int): Result {
        val start = index * TrackMasks.STEP_SECONDS
        if (item.durationSeconds > 0 && start >= item.durationSeconds) return Result.PastEnd
        if (AutomixEngine.karaokeState.value != AutomixEngine.State.Ready) {
            awaitingModel = true
            return Result.NotYet
        }
        awaitingModel = false
        val copy = copyOf(item.uri) ?: return Result.NotYet
        val began = System.currentTimeMillis()
        val end = start + WINDOW_SECONDS
        val decoded = copy.open()?.use { AudioDecoder.decodeRegionStereo(it, start, end) }
            // A whole copy that won't decode here: past its end, unless it's the first window.
            ?: return if (!copy.complete) Result.NotYet else if (index > 0) Result.PastEnd else Result.Failed
        val (pcm, realStart) = decoded
        val decodedAt = System.currentTimeMillis()
        val left = MelSpectrogram.resample(pcm.left, pcm.sampleRate, TrackMasks.MODEL_RATE) ?: return Result.Failed
        val right = MelSpectrogram.resample(pcm.right, pcm.sampleRate, TrackMasks.MODEL_RATE) ?: return Result.Failed
        Log.d(TAG, "decode ${decodedAt - began} ms, resample ${System.currentTimeMillis() - decodedAt} ms at ${pcm.sampleRate}")
        val wanted = ((minOf(end, item.durationSeconds.takeIf { it > 0 } ?: end) - realStart) *
            TrackMasks.MODEL_RATE).toInt()
        // Short of what was asked for with more still to download: the rest isn't on disk yet.
        if (!copy.complete && left.size < wanted * 0.98) return Result.NotYet
        val samples = minOf(left.size, StemSeparator.SEGMENT_SAMPLES)
        if (samples == 0) return if (index > 0) Result.PastEnd else Result.Failed
        val separatingAt = System.currentTimeMillis()
        val wasWarm = warm
        val result = separator.separate(left.copyOf(samples), right.copyOf(samples))
            ?: return Result.Failed.also { Log.w(TAG, "No stems for ${item.id} window $index") }
        warm = true
        // The first full window decides whether this phone can keep up (KaraokeDevice): each
        // takes the playhead TrackMasks.STEP_SECONDS further, and costs its decode as well as
        // the model. One that can't loses the model, and the service turns Karaoke off.
        // The first run of an opened model also pays its one-time setup, so only a warm window is timed.
        // And only a whole copy: a stream still being fetched makes the decode wait on the network, which says nothing
        // of the phone. The line says where the window's time went.
        val finishedAt = System.currentTimeMillis()
        val detail = "(decode ${decodedAt - began} ms, resample+copy ${separatingAt - decodedAt} ms, " +
            "stems ${result.millis} ms in ${finishedAt - separatingAt} ms, ${pcm.sampleRate} Hz, complete ${copy.complete})"
        if (wasWarm && copy.complete && samples >= StemSeparator.SEGMENT_SAMPLES * 0.9 &&
            KaraokeDevice.record(TrackMasks.STEP_SECONDS, finishedAt - began, detail) ==
            KaraokeDevice.Verdict.TooSlow
        ) {
            // The model stays: a retry (the listener tapping the greyed button) times it again without a download.
            return Result.Failed
        }
        return Result.Ready(TrackMasks.Window(realStart, result.stems))
    }

    private class Copy(val complete: Boolean, val open: () -> MediaDataSource?)

    private fun copyOf(uri: Uri): Copy? {
        if (LocalAudioSource.isLocal(uri)) return Copy(complete = true) { LocalAudioSource.open(resolver, uri) }
        val key = AudioCache.cacheKeyOf(uri)
        val rendition = AudioCache.renditionsOf(uri).firstOrNull { it.key == key } ?: return null
        return Copy(rendition.isComplete) { AudioCache.renditionDataSource(uri, rendition) }
    }

    companion object {
        private const val TAG = "KaraokeMasks"
        private const val IDLE_MS = 250L
        private const val WINDOW_SECONDS = StemSeparator.SEGMENT_SECONDS
    }
}
