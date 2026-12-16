package com.music.bitchord.playback.karaoke

import com.music.bitchord.data.lyrics.LyricLine
import com.music.bitchord.data.lyrics.canSing
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.playback.smart.AutomixEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/**
 * What the UI uses to run Karaoke, with no screen of its own yet.
 *
 * Karaoke needs a model of its own and ONNX Runtime, and neither is in the APK: they are fetched by [AutomixEngine]
 * (the runtime is the one Automix downloads, shared; the model is pinned by URL, size and SHA-256), and only once the
 * listener calls [enable]. [status] says where that has got to, so a button can offer the download, show its progress
 * and then show the cut at work.
 *
 * Karaoke is a choice for one song: the playback service calls [onTrackChanged] and a different song switches it off.
 * A song without word-timed lyrics ([canSing] false) plays as it is, at level 1, though Karaoke stays on.
 */
object KaraokeController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Karaoke is on; off at every launch. */
    val enabled: StateFlow<Boolean> get() = AppSettings.karaokeEnabled

    /** The vocal level, 0 as much out as the stems find to 1 as recorded; kept between launches. */
    val vocalLevel: StateFlow<Float> get() = AppSettings.karaokeVocalLevel

    private val playing = MutableStateFlow<String?>(null)
    private val singable = MutableStateFlow<String?>(null)
    private val playback = MutableStateFlow(KaraokePlayback())

    /** The song Karaoke was switched on for, null while it is off. */
    @Volatile private var songId: String? = null

    /** Whether the playing song has word-timed lyrics, the only kind Karaoke cuts. */
    val canSing: StateFlow<Boolean> = combine(playing, singable) { id, found -> id != null && id == found }
        .stateIn(scope, SharingStarted.Eagerly, false)

    val status: StateFlow<KaraokeStatus> = combine(
        KaraokeDevice.unsupported,
        KaraokeDevice.verdict,
        AutomixEngine.karaokeState,
        AppSettings.karaokeEnabled,
        playback,
    ) { _, verdict, download, on, seen ->
        karaokeStatusOf(
            mayRun = KaraokeDevice.mayRun,
            tooSlow = verdict == KaraokeDevice.Verdict.TooSlow,
            engineSupported = AutomixEngine.supported,
            download = download,
            bytesToFetch = AutomixEngine.karaokeBytesToFetch(),
            enabled = on,
            playback = seen,
        )
    }.stateIn(scope, SharingStarted.Eagerly, KaraokeStatus.Unavailable(KaraokeStatus.Reason.Device))

    /**
     * Turns Karaoke on for the playing song, and starts the download of what it lacks. Returns false, leaving it off,
     * on a phone that cannot run it.
     */
    fun enable(): Boolean {
        if (status.value is KaraokeStatus.Unavailable) return false
        songId = playing.value
        playback.value = KaraokePlayback()
        AppSettings.karaokeEnabled.value = true
        if (AutomixEngine.karaokeState.value !is AutomixEngine.State.Ready) AutomixEngine.downloadKaraoke()
        return true
    }

    /** Turns Karaoke off; a download under way is stopped, keeping what it has so enabling again resumes. */
    fun disable() {
        AppSettings.karaokeEnabled.value = false
        songId = null
        playback.value = KaraokePlayback()
        AutomixEngine.cancelKaraoke()
    }

    fun setEnabled(on: Boolean): Boolean = if (on) enable() else true.also { disable() }

    fun setVocalLevel(level: Float) = AppSettings.setKaraokeVocalLevel(level)

    /**
     * Set by the playback service while it runs: clears the playing song's separation failure and works its stems out
     * again.
     */
    @Volatile internal var separationRetry: (() -> Unit)? = null

    /** Tries again after a failure: the download if it failed, and the playing song's separation if that did. */
    fun retry() {
        if (!AppSettings.karaokeEnabled.value) return
        if (AutomixEngine.karaokeState.value is AutomixEngine.State.Failed) AutomixEngine.downloadKaraoke()
        if (playback.value.failed) {
            separationRetry?.invoke()
            playback.value = playback.value.copy(failed = false)
        }
    }

    /** The lyrics view found [lines] for [mediaId] (null: none). */
    fun onLyrics(mediaId: String, lines: List<LyricLine>?) {
        if (lines != null && lines.canSing) singable.value = mediaId
        else if (singable.value == mediaId) singable.value = null
    }

    /** The playing song, from the playback service; a song other than the one Karaoke was enabled for turns it off. */
    fun onTrackChanged(mediaId: String?) {
        playing.value = mediaId
        if (!AppSettings.karaokeEnabled.value) return
        if (songId == null) songId = mediaId else if (mediaId != songId) disable()
    }

    /** Called by the playback service each tick while Karaoke is on. */
    fun reportPlayback(seen: KaraokePlayback) {
        playback.value = seen
    }

    /** The level the cut should use for the playing song: the original exactly for one it cannot sing. */
    fun effectiveVocalLevel(): Float = if (canSing.value) vocalLevel.value else 1f
}
