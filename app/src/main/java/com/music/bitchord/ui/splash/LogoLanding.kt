package com.music.bitchord.ui.splash

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.exp

/**
 * The launch splash handing its logo over to the clip on the first page of the setup.
 *
 * The splash's video ends on the bare logo, and the setup's intro stands for half a second on the same drawing at
 * [SCALE] of the size: so the logo goes from one to the other, and the intro runs on from there ([INTRO_FROM_MS]).
 * On the way it is neither video but a cut-out of that drawing ([LogoFlight]), which also takes the ink and the page from the ones the
 * first video has to the ones the second has. One decoder is let go of before the other is asked for.
 *
 * What the splash (above) and the setup (under it) tell each other while that happens; only ever for one launch.
 */
internal object LogoLanding {
    /** The splash will bring its logo over, so the clip is to be ready for it. */
    var isExpected by mutableStateOf(false)

    /** Where the setup's clip lies, in the window's root. Null while there is none to land on. */
    var clip by mutableStateOf<Rect?>(null)

    /** The splash's own video is over and its decoder free: the clip can have it. */
    var isClipWanted by mutableStateOf(false)

    /** The clip has the frame the logo lands on. */
    var isClipReady by mutableStateOf(false)

    /** The logo is over that frame, so the clip can show it. */
    var hasLanded by mutableStateOf(false)

    fun reset() {
        isExpected = false
        clip = null
        isClipWanted = false
        isClipReady = false
        hasLanded = false
    }

    /** Within the stretch the intro's logo stands still (1.4 to 1.93 s), near the end of it: it moves on as it is let go. */
    const val INTRO_FROM_MS = 1_840L

    /** Measured by laying one video's logo over the other's: the second against the first, and how far off the middle. */
    private const val SCALE = 0.5901f
    private const val OFF_X = 0.05f / 1080f
    private const val OFF_Y = 0.33f / 1080f

    /**
     * Where the whole square of the video the logo comes from would lie: over [from] at 0, and at 1 where its logo is
     * the one of a clip that lies at [to].
     */
    fun squareAt(progress: Float, from: Rect, to: Rect): Rect {
        val middle = to.center + Offset(OFF_X, OFF_Y) * to.width
        val side = from.width + (to.width * SCALE - from.width) * progress
        val at = from.center + (middle - from.center) * progress
        return Rect(at - Offset(side / 2f, side / 2f), Size(side, side))
    }

    /** How far the logo has got [seconds] after it left: the app's spring, critically damped at a stiffness of 300. */
    fun flown(seconds: Float): Float {
        val way = 1f - (1f + OMEGA * seconds) * exp(-OMEGA * seconds)
        return if (way > 0.9998f) 1f else way
    }

    private const val OMEGA = 17.3205f

    /** The logo's colour in one video turns into the one it has in the other. */
    fun inkAt(progress: Float, dark: Boolean): Color =
        if (dark) lerp(Color.White, Color(0xFFF8F8F8), progress) else lerp(Color(0xFF00000A), Color(0xFF13161F), progress)

    /** The part of the video's square the cut-outs are of, about its middle. */
    const val CUT_SHARE = 480f / 1080f
}
