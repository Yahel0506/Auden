package com.music.bitchord.playback

import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(UnstableApi::class)
@RunWith(AndroidJUnit4::class)
class StableSessionAutoProgressTest {

    @Test
    fun carHidesOnlyLoopWrapsAndKeepsTheFacadeAtTheLivePosition() {
        val reported = mutableListOf<Pair<Int, Long>>()
        lateinit var delegate: JumpingDelegate
        lateinit var facade: StableSessionPlayer
        var loopActive = true

        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            delegate = JumpingDelegate(Looper.getMainLooper())
            facade = StableSessionPlayer(
                delegate,
                Looper.getMainLooper(),
                reportOwnJumps = { old, new, reason ->
                    !(loopActive && reason == Player.DISCONTINUITY_REASON_INTERNAL && new.positionMs < old.positionMs)
                },
            )
            facade.addListener(object : Player.Listener {
                override fun onPositionDiscontinuity(
                    oldPosition: Player.PositionInfo,
                    newPosition: Player.PositionInfo,
                    reason: Int,
                ) {
                    reported += reason to newPosition.positionMs
                }
            })
        }

        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            delegate.jumpWithin(60_000L, 1_000L, Player.DISCONTINUITY_REASON_INTERNAL)
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        assertFalse(reported.any { it.first == Player.DISCONTINUITY_REASON_INTERNAL && it.second == 1_000L })
        var livePosition = 0L
        InstrumentationRegistry.getInstrumentation().runOnMainSync { livePosition = facade.currentPosition }
        assertEquals(1_000L, livePosition)

        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            loopActive = false
            delegate.jumpWithin(60_000L, 2_000L, Player.DISCONTINUITY_REASON_INTERNAL)
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        assertTrue("a party or receiver seek stays visible", reported.any { it.first == Player.DISCONTINUITY_REASON_INTERNAL && it.second == 2_000L })

        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            loopActive = true
            delegate.jumpWithin(60_000L, 0L, Player.DISCONTINUITY_REASON_AUTO_TRANSITION)
        }
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        assertTrue(reported.any { it.first == Player.DISCONTINUITY_REASON_AUTO_TRANSITION && it.second == 0L })
    }

    private class JumpingDelegate(looper: Looper) : SimpleBasePlayer(looper) {
        private val item = MediaItem.Builder()
            .setMediaId("track")
            .setMediaMetadata(MediaMetadata.Builder().setTitle("Track").build())
            .build()
        private var positionMs = 60_000L
        private var pendingJump: Pair<Int, Long>? = null

        fun jumpWithin(fromMs: Long, toMs: Long, reason: Int) {
            positionMs = fromMs
            pendingJump = reason to toMs
            positionMs = toMs
            invalidateState()
        }

        override fun getState(): State = State.Builder()
            .apply {
                pendingJump?.let { (reason, position) -> setPositionDiscontinuity(reason, position) }
                pendingJump = null
            }
            .setAvailableCommands(Player.Commands.Builder().addAllCommands().build())
            .setPlaybackState(Player.STATE_READY)
            .setPlaylist(
                listOf(MediaItemData.Builder(item.mediaId).setMediaItem(item).setMediaMetadata(item.mediaMetadata).build()),
            )
            .setCurrentMediaItemIndex(0)
            .setContentPositionMs(positionMs)
            .build()

        override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> = Futures.immediateVoidFuture()
    }
}
