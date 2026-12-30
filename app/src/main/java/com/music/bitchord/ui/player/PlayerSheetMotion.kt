package com.music.bitchord.ui.player

import com.music.bitchord.ui.components.MorphStill
import android.view.Window
import android.view.WindowManager
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.TargetBasedAnimation
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SheetState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.WindowInfo
import com.music.bitchord.ui.components.MiniPlayerPull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

/**
 * The spring every open and close runs on: critically damped, so it never
 * bounces, with about 0.45s of response — the way Apple Music's player sheet
 * moves. Unlike a timed ease it has no fast end: it leaves briskly and then
 * spends most of its time settling, slower and slower, into place, which is
 * where the eye is following the artwork home.
 */
private const val SLIDE_STIFFNESS = 195f

/** Close enough to stop, in pixels — rather than a spring's whole long tail. */
private const val SLIDE_SETTLED_PX = 0.5f

/** How old the sheet's last movement can be and still count as its speed. */
private const val SHEET_VELOCITY_FRESH_MS = 80f

/** How long a sheet waits to be laid out before an open starts regardless. */
private const val LAYOUT_WAIT_MS = 300L

/** The longest a close waits for the artwork to be ready to fly. */
private const val FLIGHT_WAIT_MS = 200L

/** The longest it waits for the still of the page: a few frames, as nothing moves meanwhile. */
private const val STILL_WAIT_MS = 60L

/**
 * How long after the sheet appears its window gets its exit animation back —
 * long enough that the enter animation it was taken away from has had its
 * chance to start, and not, then, play.
 */
private const val WINDOW_ENTER_MS = 600L

/**
 * Where the player sheet stands while the app moves it, rather than M3.
 *
 * M3's sheet can only be told to show or hide, on its own curve, and has no
 * way to be told where to stand. That covers neither the pull up from the
 * mini player, which has to follow the finger, nor an open and close slow
 * enough to watch the artwork travel. So for all three the sheet is left open
 * and [held] says where its content really is: how far below fully open, in
 * pixels. The content makes up the difference itself ([contentOffsetPx]), and
 * the [PlayerDock] reads [position], so the artwork flies the same way however
 * the player is being moved.
 *
 * Opened with [open] from a tap, pulled with [drag] / [release], closed with
 * [close] — which the sheet itself is routed through too, for a drag released
 * low, a back press or a tap on the scrim (see the sheet's `confirmValueChange`).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Stable
class PlayerSheetMotion(
    private val scope: CoroutineScope,
    private val dock: PlayerDock,
    private val shown: () -> Boolean,
    private val setShown: (Boolean) -> Unit,
) : MiniPlayerPull {
    /** NaN while the sheet stands where M3 put it. */
    var held by mutableFloatStateOf(Float.NaN)
        private set

    /** Whether the app, not the sheet, is placing the player. */
    val holding: Boolean get() = !held.isNaN()

    /**
     * The mini player is being pulled but has not begun to turn into the player: the player is up, laid out and ready,
     * and not drawn (the bar is still moving, and the player's artwork would stand where it was).
     */
    var waiting by mutableStateOf(false)
        private set

    /**
     * Where a close started, for a close that starts from wherever a finger left the sheet: the player stands
     * there and morphs into the mini player from that place. NaN for an open or a pull from the mini player,
     * which morph from the bar with the player standing fully open.
     */
    private var closeFrom by mutableFloatStateOf(Float.NaN)

    /** [held] for the artwork, while a finger's speed has the card ahead of it: see [PlayerDock.artFraction]. */
    private var artHeld by mutableFloatStateOf(Float.NaN)

    /** Where the player stood as the morph began: see [PlayerDock.morphBase]. */
    fun morphBase(): Float = closeFrom.takeUnless { it.isNaN() } ?: 0f

    /** See [PlayerDock.rising]. */
    var rising by mutableStateOf(false)
        private set

    fun artFraction(): Float? = artHeld.takeUnless { it.isNaN() }?.let { fractionAt(it).coerceIn(0f, 1f) }

    /** The morph's own fraction: 1 open, 0 on the mini player. 1 while a finger slides the sheet itself. */
    fun morphFraction(): Float = rawMorphFraction().coerceIn(0f, 1f)

    /** The same, with the spring's overshoot past either end kept — for the glass, which bounces with it. */
    fun rawMorphFraction(): Float {
        val at = held
        if (at.isNaN()) return 1f
        if (waiting) return 0f
        return fractionAt(at)
    }

    private fun fractionAt(at: Float): Float {
        val travel = travel().takeIf { it > 0f } ?: return 1f
        val from = closeFrom
        return if (from.isNaN()) {
            1f - at / travel
        } else {
            val span = (travel - from).takeIf { it > 1f } ?: return 0f
            1f - (at - from) / span
        }
    }

    /** Where the player's content stands during the morph, below fully open; null when the sheet places it. */
    fun morphPlacement(): Float? = morphPlacement(morphFraction())

    /** The same, at [fraction] of the morph. */
    fun morphPlacement(fraction: Float): Float? {
        if (held.isNaN()) return null
        val base = closeFrom.takeUnless { it.isNaN() } ?: 0f
        // The player rides the morph's top edge, as Apple Music's does: its header comes down with the card
        // into the bar, and goes up with it out of the bar.
        val barTop = miniTop?.invoke() ?: return base
        return base + (1f - fraction) * (barTop - base)
    }

    /** The mini player's top on screen, from the host: where the card's top edge starts and ends. */
    var miniTop: (() -> Float?)? = null

    /** The sheet, while it is up. Set by the host. */
    var sheet: SheetState? = null

    /** The sheet's window, while it is up — see [attachWindow]. */
    private var window: Window? = null
    private var windowAnimations = 0
    private var windowRestore: Job? = null

    // When the current pull started and how far the finger has taken it — for
    // a flick whose own release speed came through as nothing: a short, fast
    // swipe can lift with no speed on its last event at all.
    private var pullStartNanos = 0L
    private var pullStartAt = 0f

    // How fast the sheet itself was moving under the finger, for a drag on the
    // player released low: M3 asks to hide without saying how fast, and a close
    // from rest hung for a moment before it got going.
    private var sheetSampleAt = Float.NaN
    private var sheetSampleNanos = 0L
    private var sheetVelocity = 0f

    /** Set by the host once the sheet has been laid out at all. */
    var laidOut by mutableStateOf(false)

    /**
     * The window, for its height before the sheet has ever been measured.
     * Held rather than its height read off it: read in composition, that
     * height subscribed the app's whole root to window resizes.
     */
    var windowInfo: WindowInfo? = null

    /** How fast a release has to be, in pixels a second, to be a flick. */
    var flingVelocity = 0f

    private var settle: Job? = null

    /**
     * Whether the player is already on its way down. A second close — back
     * pressed twice, say — restarted the slide from a standstill where it
     * stood, a visible stall halfway home.
     */
    private var closing by mutableStateOf(false)

    /** On its way down, about to be, or pulled off its place by a finger: see [PlayerDock.leaving]. */
    val leaving: Boolean by derivedStateOf {
        closing || (!holding && (sheetOffset().takeUnless { it.isNaN() } ?: 0f) > SLIDE_SETTLED_PX && laidOut)
    }

    private fun travel(): Float =
        dock.sheetTravel.takeIf { it > 0f } ?: (windowInfo?.containerSize?.height ?: 0).toFloat()

    private fun sheetOffset(): Float = try {
        sheet?.requireOffset() ?: Float.NaN
    } catch (_: IllegalStateException) {
        Float.NaN
    }

    /** How far below fully open the player is: what [PlayerDock] is told. */
    fun position(): Float = if (holding) held else sheetOffset()

    /**
     * What the sheet's content adds to the sheet's own offset to stand at
     * [held]. In whole pixels on both sides, so the two land exactly where
     * [position] says — and nothing at all when the sheet is in charge.
     */
    fun contentOffsetPx(): Int {
        val target = held
        val sheetAt = sheetOffset().takeUnless { it.isNaN() } ?: 0f
        if (target.isNaN()) {
            // Read every frame the sheet moves, which is what this is placed
            // on — so the sheet's speed comes for the price of a subtraction.
            sampleSheet(sheetAt)
            return 0
        }
        // The morph: the player stands still (fully open, or where a finger let go of it) and the mini
        // player's surface grows into it, or shrinks out of it, round its artwork and credits.
        val placement = morphPlacement() ?: target
        return placement.toInt() - sheetAt.toInt()
    }

    private fun sampleSheet(at: Float) {
        val now = System.nanoTime()
        if (!sheetSampleAt.isNaN()) {
            val seconds = (now - sheetSampleNanos) / 1e9f
            if (seconds > 0f) {
                val instant = (at - sheetSampleAt) / seconds
                sheetVelocity = sheetVelocity * 0.4f + instant * 0.6f
            }
        }
        sheetSampleAt = at
        sheetSampleNanos = now
    }

    /** The sheet's speed, if it was still moving a moment ago. */
    private fun recentSheetVelocity(): Float =
        if ((System.nanoTime() - sheetSampleNanos) / 1e6f < SHEET_VELOCITY_FRESH_MS) sheetVelocity else 0f

    /** A tap on the mini player. */
    fun open() {
        if (shown()) {
            // Tapped while still on its way down: back up from where it is.
            if (closing && holding) {
                settle?.cancel()
                reopening()
                // Back the way it came: as an open, from where it stands in the morph.
                val art = artFraction()
                held = travel() * (1f - morphFraction())
                if (art != null) artHeld = travel() * (1f - art)
                closeFrom = Float.NaN
                val from = held
                settle = scope.launch {
                    slide(from = from, to = 0f)
                    held = Float.NaN
                }
            }
            return
        }
        settle?.cancel()
        closing = false
        closeFrom = Float.NaN
        artHeld = Float.NaN
        rising = true
        MorphStill.take()
        val travel = travel()
        held = travel
        // Raised already open: [held] is what slides it up.
        setShown(true)
        settle = scope.launch {
            // The sheet's window takes a frame or two to exist. Started before
            // then, the first stretch of the slide would happen to nothing.
            withTimeoutOrNull(LAYOUT_WAIT_MS) { snapshotFlow { laidOut }.first { it } }
            // The page's still, taken meanwhile: coming in once the card was growing, it showed as a blink.
            withTimeoutOrNull(STILL_WAIT_MS) { snapshotFlow { MorphStill.ready }.first { it } }
            slide(from = travel, to = 0f)
            held = Float.NaN
        }
    }

    /**
     * The sheet's window, from the host as it appears.
     *
     * That window slides and fades itself in and out, and nothing in the app
     * can see it doing so: the player's artwork, placed to the pixel over the
     * mini player's cover, came in from below and left with a copy of itself
     * slipping down out of the cover. So its animations are off for the way in
     * and for every close this makes — and back on in between, so a player
     * closed by anything else (opening an album from it, say) still fades as
     * it always has.
     */
    fun attachWindow(window: Window?) {
        this.window = window ?: return
        // The player draws its own dim (or none): the window must not dim what is behind it as well. A system dim
        // behind the sheet's window is applied to the whole page and re-animated whenever the window's attributes
        // change, which showed as the page going darker for a frame or two as a released player started to close.
        window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        window.setDimAmount(0f)
        windowAnimations = window.attributes.windowAnimations
        window.setWindowAnimations(0)
        windowRestore?.cancel()
        windowRestore = scope.launch {
            delay(WINDOW_ENTER_MS)
            window.setWindowAnimations(windowAnimations)
        }
    }

    /**
     * Off as a close starts, not as it ends: the change reaches the window
     * manager a little after it is asked for, and asked for on the frame the
     * sheet goes, the exit animation had already been chosen.
     */
    private fun quietWindow() {
        windowRestore?.cancel()
        window?.setWindowAnimations(0)
    }

    /**
     * The sheet's window covers the whole app until it is dismissed, and a close
     * is slow enough to watch: left touchable, it swallowed every tap and scroll
     * meant for the page the player was sliding off of. So from the moment a
     * close starts it lets touches fall through to the app beneath.
     */
    private fun passTouchesThrough(pass: Boolean) {
        val window = window ?: return
        if (pass) {
            window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
        }
    }

    /** A close caught before it finished: the player is staying up after all. */
    private fun reopening() {
        closing = false
        passTouchesThrough(false)
        window?.setWindowAnimations(windowAnimations)
    }

    /** From the sheet: whatever asked for it to hide, this is how it goes. */
    fun close() {
        if (!shown() || closing) return
        closing = true
        MorphStill.take()
        // From where it stands open; one turned back half-way goes down as it came up.
        if (!holding) rising = false
        quietWindow()
        passTouchesThrough(true)
        settle?.cancel()
        val from = position().takeUnless { it.isNaN() } ?: run {
            dismissQuietly()
            return
        }
        val velocity = if (holding) 0f else recentSheetVelocity()
        // Let go of by a finger (or closed at rest): it morphs into the mini player from where it stands.
        // Already held by the app — a pull from the mini player let go low — it carries on as it was.
        if (!holding) closeFrom = from
        held = from
        settle = scope.launch {
            // A motion cover's frame, if there is one to wait for: a couple of frames, spent where the player is
            // rather than on the way.
            withTimeoutOrNull(FLIGHT_WAIT_MS) {
                withFrameNanos { }
                snapshotFlow { dock.flightReady() }.first { it }
            }
            // The page, for the card to show blurred. Asked for as the close began.
            withTimeoutOrNull(STILL_WAIT_MS) { snapshotFlow { MorphStill.ready }.first { it } }
            slide(from = from, to = travel(), velocity = velocity.coerceAtLeast(0f))
            dismissQuietly()
        }
    }

    override fun begin() {
        // Only from a closed player: one on its way down is caught by the drag itself.
        if (holding || shown()) return
        settle?.cancel()
        closing = false
        closeFrom = Float.NaN
        artHeld = Float.NaN
        rising = true
        MorphStill.take()
        waiting = true
        held = travel()
        pullStartAt = held
        pullStartNanos = System.nanoTime()
        setShown(true)
    }

    override fun drag(delta: Float) {
        if (!holding) begin()
        if (!holding) return
        settle?.cancel()
        artHeld = Float.NaN
        // Measured again as it starts: the sheet may not have been laid out when it was raised.
        val from = if (waiting) travel() else held
        held = (from + delta).coerceIn(0f, travel())
        // Pulled all the way back down, the bar is a bar again.
        waiting = !closing && held >= travel() - SLIDE_SETTLED_PX
    }

    override fun release(velocity: Float) {
        if (!holding) return
        settle?.cancel()
        if (waiting) {
            if (velocity > -flingVelocity) {
                closing = true
                dismissQuietly()
                return
            }
            held = travel()
            pullStartAt = held
            pullStartNanos = System.nanoTime()
            waiting = false
            settle = scope.launch {
                withTimeoutOrNull(LAYOUT_WAIT_MS) { snapshotFlow { laidOut }.first { it } }
                slide(from = held, to = 0f, velocity = velocity)
                held = Float.NaN
            }
            return
        }
        val travel = travel()
        // The finger's speed as it lifted, or across the whole pull if that
        // was faster — see [pullStartNanos].
        val seconds = (System.nanoTime() - pullStartNanos) / 1e9f
        val average = if (seconds > 0f) (held - pullStartAt) / seconds else 0f
        val speed = if (abs(average) > abs(velocity)) average else velocity
        val flick = abs(speed) >= flingVelocity
        // A flick decides on its own, either way; otherwise it is where the
        // finger left it.
        val open = if (flick) speed < 0f else held < travel / 2f
        if (!open) {
            closing = true
            quietWindow()
            passTouchesThrough(true)
        } else if (closing) {
            // Caught by the mini player on its way down and pulled back up.
            reopening()
        }
        val from = held
        settle = scope.launch {
            // The finger's own speed goes into the spring, so the player
            // carries on as it was moving and then settles — a flick fast,
            // a slow pull gently.
            slide(from = from, to = if (open) 0f else travel, velocity = speed)
            if (open) held = Float.NaN else dismissQuietly()
        }
    }

    /** From the host, once the sheet has left composition. */
    fun onSheetGone() {
        MorphStill.drop()
        closing = false
        waiting = false
        sheetSampleAt = Float.NaN
        sheetVelocity = 0f
        settle?.cancel()
        windowRestore?.cancel()
        held = Float.NaN
        artHeld = Float.NaN
        closeFrom = Float.NaN
        laidOut = false
        sheet = null
        window = null
    }

    private suspend fun slide(from: Float, to: Float, velocity: Float = 0f) {
        val travel = travel()
        fun springFrom(start: Float, speed: Float) = TargetBasedAnimation(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = if (to > from) CLOSE_STIFFNESS else OPEN_STIFFNESS,
                visibilityThreshold = SLIDE_SETTLED_PX,
            ),
            typeConverter = Float.VectorConverter,
            initialValue = start,
            targetValue = to,
            initialVelocity = speed,
        )
        val spring = springFrom(from, velocity)
        // The card carries the finger's speed. The artwork sets off from rest and trails it, but on a short lead: left to
        // itself, a quick flick had it come away from the player altogether.
        val lead = (travel - morphBase()) * ART_LEAD
        val behind = artHeld.takeUnless { it.isNaN() }?.let { slack(from - it, lead) } ?: 0f
        val art = if (velocity != 0f || behind != 0f) springFrom(from - behind, 0f) else null
        // The system's animation scale, which `animate` would have applied: 0 is no animation at all.
        val scale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
        // On a clock of its own, that no single frame moves by more than [LONGEST_STEP_NANOS]. The first frames of a
        // close are the heaviest, and by the wall clock the one after a stall jumped a third of the way home: the
        // player and the page, each in its own window, then stood that far apart for as long as one lagged the other.
        var played = 0L
        var last = withFrameNanos { it }
        while (scale > 0f && !(spring.isFinishedFromNanos(played) && art?.isFinishedFromNanos(played) != false)) {
            withFrameNanos { now ->
                played += ((now - last).coerceIn(0L, LONGEST_STEP_NANOS) / scale).toLong()
                last = now
                held = spring.getValueFromNanos(played).coerceIn(0f, travel)
                if (art != null) artHeld = (held - trail(held - art.getValueFromNanos(played), lead)).coerceIn(0f, travel)
            }
        }
        held = to.coerceIn(0f, travel)
        artHeld = Float.NaN
    }

    companion object {
        /** Apple Music's player, measured frame by frame: ω ≈ 18 rad/s, critically damped. */
        private const val OPEN_STIFFNESS = 324f

        /** A touch quicker than it opens: ω ≈ 20.5 rad/s. */
        private const val CLOSE_STIFFNESS = 420f

        /** The furthest the artwork is ever from the card's own progress, as a share of the way. */
        private const val ART_LEAD = 0.05f

        /** [gap] drawn in so that it never reaches [lead], whichever way it is; [slack] is its inverse. */
        internal fun trail(gap: Float, lead: Float): Float = if (lead <= 0f) 0f else gap * lead / (lead + abs(gap))

        internal fun slack(trail: Float, lead: Float): Float {
            if (lead <= 0f) return 0f
            val within = trail.coerceIn(-0.95f * lead, 0.95f * lead)
            return within * lead / (lead - abs(within))
        }

        /** A frame and a half at 60 Hz. */
        private const val LONGEST_STEP_NANOS = 25_000_000L
    }

    /** Gone — with the window's own exit animation already off (see [quietWindow]). */
    private fun dismissQuietly() {
        quietWindow()
        setShown(false)
    }
}
