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

class KaraokeThreadsTest {
    @Test fun smallPhonesKeepTwoAndBigOnesUpToFourOfTheirFastCores() {
        assertEquals(2, KaraokeDevice.threadsFor(6, listOf(2_000_000L, 2_000_000, 2_000_000, 2_000_000, 1_800_000, 1_800_000)))
        // Exynos 2400 style: 1 + 2 + 3 fast/mid, 4 little.
        val s24 = listOf(3_200_000L, 2_900_000, 2_900_000, 2_600_000, 2_600_000, 2_600_000, 1_800_000, 1_800_000, 1_800_000, 1_800_000)
        assertEquals(4, KaraokeDevice.threadsFor(10, s24))
        assertEquals(2, KaraokeDevice.threadsFor(8, listOf(3_000_000L, 3_000_000) + List(6) { 1_000_000L }))
        assertEquals(4, KaraokeDevice.threadsFor(8, emptyList()))
    }
}
