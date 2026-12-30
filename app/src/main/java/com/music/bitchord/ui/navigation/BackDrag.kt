package com.music.bitchord.ui.navigation

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing

/** The pace of a screen stacked on another: it starts fast and settles, as the platform's own push does. */
internal val StackPushEasing: Easing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)

/**
 * How far the finger of a back gesture has gone over the page, from 0 to 1 of its width: from the left edge, or from the
 * right one for a gesture that comes from there.
 */
internal class BackDrag(private val pageWidth: Float, private val windowWidth: Float) {
    private var start = Float.NaN
    private var lastX = Float.NaN
    private var lastProgress = 0f

    /** The last answer: where the page was left when the finger was lifted. */
    var share = 0f
        private set

    fun move(touchX: Float, progress: Float, fromLeft: Boolean): Float {
        val isFalling = touchX == lastX && progress < lastProgress
        lastX = touchX
        lastProgress = progress
        // A gesture with no finger in it, a key's or a test's, has only its progress.
        if (touchX.isNaN() || pageWidth <= 0f || windowWidth <= 0f) {
            share = progress.coerceIn(0f, 1f)
            return share
        }
        val reach = (if (fromLeft) touchX else windowWidth - touchX).coerceAtLeast(0f)
        if (start.isNaN()) start = reach
        // The gesture is only known once the finger has gone some way: the page catches up with it over the next stretch.
        val since = (reach - start).coerceAtLeast(0f)
        val caught = (since / (CATCH_UP * windowWidth)).coerceAtMost(1f)
        var now = (since + minOf(start, reach) * caught) / pageWidth
        // Let go of early, the finger stays where it was and it is the system that brings the progress back to nothing.
        if (isFalling) now = minOf(now, progress / LET_GO + SLACK)
        share = now.coerceIn(0f, 1f)
        return share
    }

    private companion object {
        /** In window widths. */
        const val CATCH_UP = 0.12f

        /** How far under the finger's own place the progress has to be to tell it is on its way back, and not just late. */
        const val LET_GO = 0.85f
        const val SLACK = 0.04f
    }
}
