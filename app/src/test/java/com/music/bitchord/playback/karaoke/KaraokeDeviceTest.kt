package com.music.bitchord.playback.karaoke

import org.junit.Assert.assertEquals
import org.junit.Test

class KaraokeDeviceTest {
    /** Asking to try again forgets a TooSlow verdict, so the phone is timed once more. */
    @Test fun clearingTheVerdictLetsAPhoneBeTimedAgain() {
        assertEquals(KaraokeDevice.Verdict.TooSlow, KaraokeDevice.record(7.8, 20_000))
        KaraokeDevice.clearVerdict()
        assertEquals(KaraokeDevice.Verdict.Unknown, KaraokeDevice.verdict.value)
        assertEquals(KaraokeDevice.Verdict.Capable, KaraokeDevice.record(7.8, 2_000))
    }
}
