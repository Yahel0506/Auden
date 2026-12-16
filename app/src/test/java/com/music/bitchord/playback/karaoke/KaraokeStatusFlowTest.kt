package com.music.bitchord.playback.karaoke

import com.music.bitchord.playback.smart.AutomixEngine.State
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class KaraokeStatusFlowTest {
    /** The status is collected before the device and engine settle at startup; it must follow them, not stay Unavailable. */
    @Test fun aStatusReadBeforeTheDeviceSettlesFollowsItWhenItDoes() = runBlocking {
        val mayRun = MutableStateFlow(false)
        val supported = MutableStateFlow(false)
        val flow = karaokeStatusFlow(
            mayRun = mayRun,
            verdict = MutableStateFlow(KaraokeDevice.Verdict.Unknown),
            engineSupported = supported,
            download = MutableStateFlow(State.Missing),
            bytesToFetch = { 5L },
            enabled = MutableStateFlow(false),
            playback = MutableStateFlow(KaraokePlayback()),
        )
        assertEquals(KaraokeStatus.Unavailable(KaraokeStatus.Reason.Device), flow.first())
        mayRun.value = true
        assertEquals(KaraokeStatus.Unavailable(KaraokeStatus.Reason.Processor), flow.first())
        supported.value = true
        assertEquals(KaraokeStatus.NeedsDownload(5L), flow.first())
    }

    /** A phone timed too slow keeps its reason, so the lyrics view can say so instead of dropping the button. */
    @Test fun aSlowVerdictIsUnavailableForTheReasonTooSlow() = runBlocking {
        val verdict = MutableStateFlow(KaraokeDevice.Verdict.Capable)
        val flow = karaokeStatusFlow(
            mayRun = MutableStateFlow(true),
            verdict = verdict,
            engineSupported = MutableStateFlow(true),
            download = MutableStateFlow(State.Ready),
            bytesToFetch = { 0L },
            enabled = MutableStateFlow(false),
            playback = MutableStateFlow(KaraokePlayback()),
        )
        assertEquals(KaraokeStatus.Ready, flow.first())
        verdict.value = KaraokeDevice.Verdict.TooSlow
        assertEquals(KaraokeStatus.Unavailable(KaraokeStatus.Reason.TooSlow), flow.first())
    }
}
