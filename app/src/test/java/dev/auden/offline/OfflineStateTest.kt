package dev.auden.offline

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class OfflineStateTest {
    private class Rig(scope: TestScope) {
        val network = MutableStateFlow(true)
        val forced = MutableStateFlow(false)
        var reachable = true
        var probes = 0
        val state = OfflineState(
            scope = scope.backgroundScope,
            networkUp = network,
            forced = forced,
            probe = { probes++; reachable },
            failuresToGoOffline = 2,
            recheckOkMs = 60_000,
            backoffStartMs = 2_000,
            backoffMaxMs = 30_000,
        )
    }

    @Test
    fun onlineWhenTheNetworkIsUpAndReachable() = runTest {
        val rig = Rig(this)
        runCurrent()
        assertFalse(rig.state.offline.value)
        assertEquals(OfflineReason.ONLINE, rig.state.reason.value)
    }

    @Test
    fun noNetworkIsOfflineAtOnceAndComesBackOnItsOwn() = runTest {
        val rig = Rig(this)
        runCurrent()
        rig.network.value = false
        runCurrent()
        assertEquals(OfflineReason.NO_NETWORK, rig.state.reason.value)
        assertTrue(rig.state.offline.value)
        rig.network.value = true
        runCurrent()
        // The returned network is probed at once and believed only when the probe gets through.
        assertFalse(rig.state.offline.value)
    }

    @Test
    fun aNetworkThatReturnsButCannotReachTheInternetStaysOffline() = runTest {
        val rig = Rig(this)
        runCurrent()
        rig.network.value = false
        runCurrent()
        rig.reachable = false
        rig.network.value = true
        runCurrent()
        assertEquals(OfflineReason.UNREACHABLE, rig.state.reason.value)
        assertTrue(rig.state.offline.value)
    }

    @Test
    fun anUnreachableInternetNeedsTwoFailedProbesAndThenRecovers() = runTest {
        val rig = Rig(this)
        runCurrent()
        rig.reachable = false
        advanceTimeBy(60_001) // the scheduled recheck fails once
        runCurrent()
        assertFalse("one failure is not enough", rig.state.offline.value)
        advanceTimeBy(2_001) // backoff, second failure
        runCurrent()
        assertEquals(OfflineReason.UNREACHABLE, rig.state.reason.value)
        rig.reachable = true
        advanceTimeBy(4_001) // doubled backoff, then it gets through
        runCurrent()
        assertFalse(rig.state.offline.value)
    }

    @Test
    fun backoffGrowsToItsCeiling() = runTest {
        val rig = Rig(this)
        runCurrent()
        rig.reachable = false
        advanceTimeBy(60_001)
        runCurrent()
        val before = rig.probes
        // 2 + 4 + 8 + 16 s of backoff, then 30 s apart: far fewer probes than one per two seconds.
        advanceTimeBy(120_000)
        runCurrent()
        val during = rig.probes - before
        assertTrue("probes while backing off: $during", during in 4..8)
    }

    @Test
    fun theManualSwitchForcesOfflineWithAConnectionAndLeavesItBack() = runTest {
        val rig = Rig(this)
        runCurrent()
        rig.forced.value = true
        runCurrent()
        assertEquals(OfflineReason.MANUAL, rig.state.reason.value)
        assertTrue(rig.state.offline.value)
        val probesWhileForced = rig.probes
        advanceTimeBy(300_000)
        runCurrent()
        // Forced or not, whether the internet really answers keeps being watched: it locks the switches and shows the banner.
        assertTrue("probing goes on while forced", rig.probes > probesWhileForced)
        rig.forced.value = false
        runCurrent()
        assertFalse(rig.state.offline.value)
    }

    @Test
    fun manualOutranksNoNetworkAndSurvivesItsReturn() = runTest {
        val rig = Rig(this)
        runCurrent()
        rig.forced.value = true
        rig.network.value = false
        runCurrent()
        assertEquals(OfflineReason.MANUAL, rig.state.reason.value)
        rig.network.value = true
        runCurrent()
        assertTrue("still offline: it was chosen", rig.state.offline.value)
    }

    @Test
    fun recheckProbesAtOnce() = runTest {
        val rig = Rig(this)
        runCurrent()
        val before = rig.probes
        rig.state.recheck()
        runCurrent()
        assertEquals(before + 1, rig.probes)
    }
}
