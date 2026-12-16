package com.music.bitchord.playback.karaoke

import com.music.bitchord.playback.smart.AutomixEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** What Karaoke is doing, for whatever control the UI puts on it; see [KaraokeController.status]. */
sealed interface KaraokeStatus {
    /** This phone cannot run Karaoke, so there is nothing to offer. */
    data class Unavailable(val reason: Reason) : KaraokeStatus

    enum class Reason {
        /** Too little memory or too few cores. */
        Device,

        /** No engine for this phone's processor. */
        Processor,

        /** Timed on its first song and too slow to keep up with playback. */
        TooSlow,
    }

    /** The model (and ONNX Runtime, when Automix has not brought it) is not on the phone: [bytes] to fetch once enabled. */
    data class NeedsDownload(val bytes: Long) : KaraokeStatus

    data class Downloading(val done: Long, val total: Long) : KaraokeStatus {
        val fraction: Float get() = if (total <= 0) 0f else (done.toFloat() / total).coerceIn(0f, 1f)
    }

    /** Everything is here; with Karaoke on, the cut is live on the playing song. */
    data object Ready : KaraokeStatus

    /** Karaoke is on and its stems for the playing place are not worked out yet. */
    data object Processing : KaraokeStatus

    data class Failed(val reason: String) : KaraokeStatus
}

/** What the playback service saw of the cut, once a tick; see [KaraokeController.reportPlayback]. */
data class KaraokePlayback(
    /** The stems for the place the sink is at are in hand. */
    val masksReady: Boolean = false,
    /** The stems could not be worked out for this song. */
    val failed: Boolean = false,
    /** Audio is playing but never passed through the cut: an output that bypasses the chain. */
    val bypassed: Boolean = false,
)

/** The status from its inputs, pure so it can be tested. */
internal fun karaokeStatusOf(
    mayRun: Boolean,
    tooSlow: Boolean,
    engineSupported: Boolean,
    download: AutomixEngine.State,
    bytesToFetch: Long,
    enabled: Boolean,
    playback: KaraokePlayback,
): KaraokeStatus = when {
    !mayRun -> KaraokeStatus.Unavailable(KaraokeStatus.Reason.Device)
    tooSlow -> KaraokeStatus.Unavailable(KaraokeStatus.Reason.TooSlow)
    !engineSupported -> KaraokeStatus.Unavailable(KaraokeStatus.Reason.Processor)
    download is AutomixEngine.State.Downloading -> KaraokeStatus.Downloading(download.done, download.total)
    download is AutomixEngine.State.Failed -> KaraokeStatus.Failed(download.reason)
    download is AutomixEngine.State.Missing -> KaraokeStatus.NeedsDownload(bytesToFetch)
    !enabled -> KaraokeStatus.Ready
    playback.failed -> KaraokeStatus.Failed("Karaoke could not separate this song")
    playback.bypassed -> KaraokeStatus.Failed("Karaoke is not available on this audio output")
    playback.masksReady -> KaraokeStatus.Ready
    else -> KaraokeStatus.Processing
}

/**
 * [karaokeStatusOf] over its inputs as flows. Whether the phone may run it and whether an engine exists settle at
 * startup, possibly after this is first collected, so they are flows too: read as plain values they left the status
 * stuck on Unavailable and the Karaoke button never showed.
 */
internal fun karaokeStatusFlow(
    mayRun: Flow<Boolean>,
    verdict: Flow<KaraokeDevice.Verdict>,
    engineSupported: Flow<Boolean>,
    download: Flow<AutomixEngine.State>,
    bytesToFetch: () -> Long,
    enabled: Flow<Boolean>,
    playback: Flow<KaraokePlayback>,
): Flow<KaraokeStatus> = combine(
    combine(mayRun, verdict, engineSupported) { may, v, supported -> Triple(may, v, supported) },
    download,
    enabled,
    playback,
) { (may, v, supported), state, on, seen ->
    karaokeStatusOf(
        mayRun = may,
        tooSlow = v == KaraokeDevice.Verdict.TooSlow,
        engineSupported = supported,
        download = state,
        bytesToFetch = bytesToFetch(),
        enabled = on,
        playback = seen,
    )
}
