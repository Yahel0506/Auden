package com.music.bitchord.ui.player

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap

/** An animated cover's frame, and where in its clip it was taken. */
@Immutable
internal class CanvasStill(val url: String, val image: ImageBitmap, val positionMs: Long)

/**
 * The last frame seen of each of the latest animated covers, kept outside the player so it outlives the player closing
 * and the app leaving the screen. It stands in for its clip whenever that has nothing to show, so an animated cover
 * that has been seen once never gives way to the plain one.
 */
internal object CanvasStills {
    private var kept by mutableStateOf<List<CanvasStill>>(emptyList())

    /** The clip whose still is the very frame it is on, rather than one it has played on from. */
    private var freshUrl by mutableStateOf<String?>(null)

    /** The clips that have shown a frame since the app started, whether or not their still is one of those kept. */
    private var seen by mutableStateOf<Set<String>>(emptySet())

    fun of(url: String?): CanvasStill? = if (url == null) null else kept.firstOrNull { it.url == url }

    fun keep(still: CanvasStill) {
        kept = (listOf(still) + kept.filter { it.url != still.url }).take(KEPT)
        freshUrl = still.url
    }

    fun fresh(url: String?): Boolean = url != null && freshUrl == url

    fun playedOn() {
        freshUrl = null
    }

    fun markSeen(url: String) {
        if (url !in seen) seen = seen + url
    }

    fun wasSeen(url: String?): Boolean = url != null && url in seen

    /** Each is a frame the size of the player: the song on, and the one either side of it. */
    private const val KEPT = 3
}

/**
 * A clip taking over from the cover drawn over it, at [fade] of the way, is two moves and not one: the clip comes up whole
 * behind a cover that still hides it, and only then does the cover leave. Two pictures crossing at half strength each
 * would let what is behind them both through.
 */
fun clipUnderCover(fade: Float): Float = ease(fade / CLIP_WHOLE_AT)

/** The cover's side of [clipUnderCover]. */
fun coverOverClip(fade: Float): Float = 1f - ease((fade - CLIP_WHOLE_AT) / (1f - CLIP_WHOLE_AT))

private const val CLIP_WHOLE_AT = 0.25f

private fun ease(x: Float): Float = x.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
