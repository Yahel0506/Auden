package com.music.bitchord.playback.karaoke

import com.music.bitchord.playback.smart.AutomixEngine.State
import org.junit.Test
import org.junit.Assert.assertEquals

class KaraokeStatusTest {
    private fun status(
        mayRun: Boolean = true,
        tooSlow: Boolean = false,
        supported: Boolean = true,
        download: State = State.Ready,
        enabled: Boolean = true,
        playback: KaraokePlayback = KaraokePlayback(),
    ) = karaokeStatusOf(mayRun, tooSlow, supported, download, 123L, enabled, playback)

    @Test fun aPhoneThatCannotRunItIsUnavailableWhatEverElseIsTrue() {
        assertEquals(KaraokeStatus.Unavailable(KaraokeStatus.Reason.Device), status(mayRun = false, download = State.Missing))
        assertEquals(KaraokeStatus.Unavailable(KaraokeStatus.Reason.TooSlow), status(tooSlow = true))
        assertEquals(KaraokeStatus.Unavailable(KaraokeStatus.Reason.Processor), status(supported = false))
    }

    @Test fun theDownloadComesBeforeTheCut() {
        assertEquals(KaraokeStatus.NeedsDownload(123L), status(download = State.Missing, enabled = false))
        val downloading = status(download = State.Downloading(25, 100)) as KaraokeStatus.Downloading
        assertEquals(0.25f, downloading.fraction, 0.0001f)
        assertEquals(KaraokeStatus.Failed("offline"), status(download = State.Failed("offline")))
    }

    @Test fun readyUntilItIsOnAndThenProcessingUntilTheMasksArrive() {
        assertEquals(KaraokeStatus.Ready, status(enabled = false))
        assertEquals(KaraokeStatus.Processing, status())
        assertEquals(KaraokeStatus.Ready, status(playback = KaraokePlayback(masksReady = true)))
    }

    @Test fun aFailedSeparationShowsUntilTheFlagIsCleared() {
        val failed = KaraokePlayback(failed = true)
        assertEquals(KaraokeStatus.Failed("Karaoke could not separate this song"), status(playback = failed))
        assertEquals(KaraokeStatus.Processing, status(playback = failed.copy(failed = false)))
    }

    @Test fun aSongThatCannotBeSeparatedOrAnOutputThatBypassesTheChainFails() {
        assertEquals(KaraokeStatus.Failed("Karaoke could not separate this song"), status(playback = KaraokePlayback(failed = true)))
        assertEquals(
            KaraokeStatus.Failed("Karaoke is not available on this audio output"),
            status(playback = KaraokePlayback(bypassed = true)),
        )
    }
}
