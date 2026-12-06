package com.music.bitchord.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.model.TopPickKind
import com.music.bitchord.ui.player.CanvasArtworkPlayer

/**
 * What a cover's loop reads instead of the wall clock, when something is filming it: the cover's whole cycle as a
 * 0→1 value, set by whoever is recording. Null in the app proper, where [loopPhase] keeps its own time.
 */
val LocalCoverClock = staticCompositionLocalOf<State<Float>?> { null }

/** Where a generated list's finished cover video comes from. Installed by the app, which owns the encoder. */
interface MixCoverVideos {
    /**
     * The file URL of this cover's video, or null while there is none; asking for it also gets one made, once the
     * app is idle. Reading it again after it exists is what hands it over.
     */
    @Composable
    fun urlFor(kind: TopPickKind, images: List<String>, label: String): String?
}

private object NoMixCoverVideos : MixCoverVideos {
    @Composable
    override fun urlFor(kind: TopPickKind, images: List<String>, label: String): String? = null
}

private var installedVideos: MixCoverVideos = NoMixCoverVideos

fun installMixCoverVideos(videos: MixCoverVideos) {
    installedVideos = videos
}

val LocalMixCoverVideos = staticCompositionLocalOf { installedVideos }

/** One cover's whole cycle, in ms: how long its video is. Zero for a cover that holds still. */
fun mixCoverPeriodMs(kind: TopPickKind): Int = when (kind) {
    TopPickKind.ONE_YEAR_AGO -> 0
    TopPickKind.IN_LOOP -> 40_000
    TopPickKind.LIKES_MIX -> 12_600
    TopPickKind.DEEP_CUTS, TopPickKind.ARTIST_AND_SIMILAR, TopPickKind.FEATURED_ARTIST -> 22_000
    TopPickKind.NEW_FOR_YOU -> 70_000
    else -> 30_000
}

/**
 * A generated list's cover on its card: the finished video where there is one, played as it is — no scene being
 * drawn, no lens re-run, and no pause for a scroll, since a video costs the same moving as still — and until
 * there is one, the cover held still on its first frame.
 */
@Composable
internal fun MixCoverCard(kind: TopPickKind, images: List<String>, label: String, modifier: Modifier = Modifier) {
    val url = if (mixCoverPeriodMs(kind) > 0 && LocalArtworkImages.current) {
        LocalMixCoverVideos.current.urlFor(kind, images, label)
    } else null
    // One tree whether or not there is a video yet, so the still is the same layer through the swap and is never
    // rebuilt when the file lands; the video comes in over it and the still then fades out under it.
    val canvas = remember(url) { url?.let { CanvasArtwork(url = it) } }
    var rendered by remember(url) { mutableStateOf(false) }
    val stillAlpha by animateFloatAsState(if (rendered) 0f else 1f, tween(260), label = "mixStill")
    Box(modifier.background(Color.Black)) {
        if (stillAlpha > 0.01f) {
            MixCoverArt(
                kind, images, Modifier.fillMaxSize().graphicsLayer { alpha = stillAlpha },
                label = label, motion = false, shade = false,
            )
        }
        if (canvas != null) {
            CanvasArtworkPlayer(
                canvas = canvas,
                isPlaying = true,
                modifier = Modifier.fillMaxSize(),
                onRenderedChanged = { rendered = it },
                revealInstantly = true,
                // Only held while Home isn't being looked at; a scroll is no reason to stop a video.
                pausedForTransition = !LocalArtworkMotion.current,
            )
        }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.62f))))
    }
}
