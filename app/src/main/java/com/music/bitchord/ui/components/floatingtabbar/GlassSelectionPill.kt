/*
 * The selection pill's motion — the travel spring, the held lift, the
 * acceleration squash and the glass-to-flat hand-off, with their constants —
 * is ported from liquid_glass_easy's LiquidGlassAnimatedNavBar and
 * LiquidGlassLensMotion (pub.dev/packages/liquid_glass_easy, 4.3.4).
 * Copyright (c) 2025 Ahmed Gamil, MIT License.
 *
 * The rendering is BitChord's own, on the vendored backdrop library: the lens
 * refracts the tab bar's exported glass and its recorded tab row rather than a
 * screen capture.
 */
package com.music.bitchord.ui.components.floatingtabbar

import com.music.bitchord.ui.components.SquirclePillShape
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.LocalAppBackdrop
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.components.backdrop.effects.lens
import com.music.bitchord.ui.components.backdrop.highlight.Highlight
import com.music.bitchord.ui.components.backdrop.shadow.Shadow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sign

/** How much taller than the bar the pill stands while it is lifted. */
internal val PILL_GROW_HEIGHT = 7.dp

/**
 * The selection pill's physics, owned by the tab bar and handed to whichever
 * pill is drawing it.
 *
 * A tap lifts the pill at once — it inflates past the bar on two
 * under-damped springs, one per axis, so it overshoots its raised size and
 * rebounds — and it stays up for the whole journey. The travel is its own
 * spring. Only once the pill has landed ([HANDOVER_START] of the way there) is
 * the lift released, so it deflates where it stands, dipping a little under
 * its resting size and coming back. A drag is the same lift held open by a
 * finger.
 *
 * Along the way the pill's drawn position is sampled every frame and
 * differentiated twice: it stretches wide and flat as it launches, squashes
 * narrow and tall as it brakes, and is undeformed at constant speed. A travel
 * keeps one sense of that deformation for the whole trip, keyed to where it is
 * going; a finger keeps the raw force.
 *
 * The glass is a third, much faster spring, so the pill reads as glass almost
 * as soon as it is touched, and sheds it ([glassPresence]) from the landing
 * while the size is still settling. Once nothing is left to see, [isFlat]
 * flips and the plain pill takes over — two identical pictures, so there is
 * nothing to cross-fade.
 *
 * Positions are in tab steps: `0` is the first tab, `1` the second.
 */
@Stable
internal class GlassPillMotion(
    private val scope: CoroutineScope,
    initialIndex: Int,
) {
    /** Where the pill is drawn, in tab steps. */
    var position by mutableFloatStateOf(initialIndex.toFloat())
        private set

    /** The width lift, `0` at rest and `1` at the raised size; overshoots both. */
    var liftX by mutableFloatStateOf(0f)
        private set

    /** The height lift; see [liftX]. */
    var liftY by mutableFloatStateOf(0f)
        private set

    /** How much of the material is on, `0`..`1`. */
    var material by mutableFloatStateOf(0f)
        private set

    /** Acceleration squash: width scales by `1 + this`, height by `1 - this`. */
    var deviation by mutableFloatStateOf(0f)
        private set

    /** How much of the pill still reads as glass, `1` lifted to `0` flat. */
    var glassPresence by mutableFloatStateOf(0f)
        private set

    /**
     * True when there is nothing left in the pill but a flat fill at rest size,
     * where the plain pill draws exactly the same picture.
     */
    var isFlat by mutableStateOf(true)
        private set

    /** The tab the pill is headed for. */
    var index: Int = initialIndex
        private set

    /** One tab step in dp, which the squash model samples the pill's travel in. */
    var stepDp: Float = 0f

    /** "Reduce animation": every move lands at once, with no lift. */
    var reduceMotion: Boolean = false

    private var travelPos = initialIndex.toDouble()
    private var travelVel = 0.0
    private var travelTarget = travelPos
    private var travelFrom = travelPos
    private var travelActive = false

    private var lifted = false
    private var liftXPos = 0.0
    private var liftXVel = 0.0
    private var liftYPos = 0.0
    private var liftYVel = 0.0
    private var liftPos = 0.0
    private var liftVel = 0.0

    private var dragging = false

    /** A finger is down on the bar and the pill is answering it: heading for it, or lifted under it. */
    private var touching = false

    /** The finger has gone on to drag: from here [startDrag], [dragTo] and [release] have it. */
    private var gestureDrag = false

    /** The pill is still on its way to the finger. */
    private var approaching = false
    private var approachVel = 0.0

    /** The finger came up before the pill got to it: it lands where it was heading. */
    private var landOnArrival = false

    /** Whether a finger is carrying the pill: the bar grows and lights up under it. */
    var held by mutableStateOf(false)
        private set
    private var dragTarget = 0.0
    private var dragFollow = 0.0

    private var travelSign = 0.0
    private var travelSignEased = 0.0
    private var handover = 1.0
    private var squash = 0.0
    private val squashModel = PillSquashModel()

    private var running = false

    /** A tab was chosen: travel there, lifted. Re-choosing the current tab is a no-op. */
    fun animateTo(next: Int) {
        if (next == index) return
        if (reduceMotion) {
            snapTo(next)
            return
        }
        index = next
        travelActive = true
        lifted = true
        // Retarget from wherever the pill is; the spring keeps its velocity.
        travelFrom = travelPos
        travelTarget = next.toDouble()
        travelSign = signOfTravel(travelTarget - travelFrom)
        isFlat = false
        start()
    }

    /** Place the pill on [target] at rest, with no travel and no lift. */
    fun snapTo(target: Int) {
        index = target
        travelPos = target.toDouble()
        travelTarget = travelPos
        travelFrom = travelPos
        travelVel = 0.0
        travelActive = false
        dragging = false
        touching = false
        gestureDrag = false
        approaching = false
        landOnArrival = false
        held = false
        lifted = false
        liftXPos = 0.0; liftXVel = 0.0
        liftYPos = 0.0; liftYVel = 0.0
        liftPos = 0.0; liftVel = 0.0
        handover = 1.0
        squash = 0.0
        squashModel.stop()
        travelSign = 0.0
        travelSignEased = 0.0
        publish()
        isFlat = true
    }

    /**
     * A finger is down on the bar over [cell]. Always, wherever the pill is: it lifts and goes to the finger, fast, on a
     * critically damped spring — only lifts, when the finger is on the tab it already stands on. Let go without moving
     * ([touchUp]) it lands there; moved on ([startDrag]), it follows the finger from there.
     */
    fun touchDown(cell: Int) {
        if (reduceMotion) return
        val from = if (dragging) dragFollow else travelPos
        touching = true
        gestureDrag = false
        landOnArrival = false
        index = cell
        approachVel = if (travelActive) travelVel else 0.0
        dragging = true
        dragFollow = from
        dragTarget = cell.toDouble()
        travelActive = false
        travelVel = 0.0
        approaching = abs(dragTarget - dragFollow) > ARRIVE_EPS
        travelSign = if (approaching) signOfTravel(dragTarget - dragFollow) else 0.0
        // Lifted for the whole way, as a tap's travel is, and the bar with it.
        lifted = !reduceMotion
        held = true
        isFlat = false
        start()
    }

    /** The finger came up without having moved: the pill comes down where it is (or lands there once it arrives). */
    fun touchUp() {
        if (!touching || gestureDrag) return
        touching = false
        if (approaching) {
            landOnArrival = true
            return
        }
        land()
    }

    /** The touch was taken from the bar (a pull on the player, say): the pill goes back to [selected]. */
    fun cancelTouch(selected: Int) {
        if (!touching || gestureDrag) return
        touching = false
        approaching = false
        landOnArrival = false
        release(selected)
    }

    private fun land() {
        approaching = false
        landOnArrival = false
        dragging = false
        held = false
        lifted = false
        travelActive = true
        travelPos = dragFollow
        travelVel = 0.0
        travelFrom = dragFollow
        travelTarget = index.toDouble()
        travelSign = 0.0
    }

    /** A finger has picked the pill up where it stands. */
    fun startDrag() {
        // Already answering the touch: the drag carries on from wherever the pill has got to.
        if (touching && dragging) {
            gestureDrag = true
            return
        }
        dragging = true
        held = true
        travelActive = false
        lifted = !reduceMotion
        // The hand takes the deformation back off the travel.
        travelSign = 0.0
        dragFollow = travelPos
        dragTarget = travelPos
        travelVel = 0.0
        isFlat = false
        start()
    }

    /** The finger is over [position] tab steps. */
    fun dragTo(position: Float) {
        if (dragging) dragTarget = position.toDouble()
    }

    /**
     * The finger let go and the pill is to settle on [next]. It stays lifted
     * through the snap and comes down on landing, exactly as a tap's does.
     */
    fun release(next: Int) {
        if (!dragging) return
        val from = dragFollow
        dragging = false
        touching = false
        gestureDrag = false
        approaching = false
        landOnArrival = false
        held = false
        index = next
        if (reduceMotion) {
            snapTo(next)
            return
        }
        travelActive = true
        travelPos = from
        travelVel = 0.0
        travelFrom = from
        travelTarget = next.toDouble()
        travelSign = signOfTravel(travelTarget - travelFrom)
        start()
    }

    private fun start() {
        if (running) return
        running = true
        scope.launch {
            var last = -1L
            try {
                while (true) {
                    val now = withFrameNanos { it }
                    val dt = if (last < 0) 0.0 else (now - last) / 1e9
                    last = now
                    if (!tick(dt, now / 1e9)) break
                }
            } finally {
                running = false
            }
        }
    }

    /** One frame of everything. False once all of it has settled. */
    private fun tick(dt: Double, now: Double): Boolean {
        // 1) Travel.
        var travelSettled = true
        if (travelActive) {
            val r = springStep(travelPos, travelVel, travelTarget, dt, TRAVEL_STIFFNESS, TRAVEL_DAMPING)
            travelPos = r.first
            travelVel = r.second
            travelSettled = abs(travelPos - travelTarget) < 0.003 && abs(travelVel) < 0.05
            if (travelSettled) {
                travelPos = travelTarget
                travelVel = 0.0
            }
        }

        // 2) Under a finger: on its way to it, flat and fast, and then chasing it smoothly.
        if (dragging) {
            if (approaching) {
                val r = springStep(dragFollow, approachVel, dragTarget, dt, APPROACH_STIFFNESS, APPROACH_DAMPING)
                dragFollow = r.first
                approachVel = r.second
                if (abs(dragFollow - dragTarget) < ARRIVE_EPS) {
                    approaching = false
                    approachVel = 0.0
                    travelSign = 0.0
                    // There: under the finger, or coming down if it has already let go.
                    if (landOnArrival) land()
                }
            } else {
                dragFollow += if (reduceMotion) {
                    dragTarget - dragFollow
                } else {
                    (dragTarget - dragFollow) * (1 - exp(-dt / FOLLOW_TAU))
                }
            }
        }

        // 3) The lift, held for the journey and released on landing.
        if (!dragging && (travelSettled || travelProgress() >= HANDOVER_START)) {
            lifted = false
        }
        val liftTarget = if (lifted) 1.0 else 0.0
        stepLift(liftXPos, liftXVel, liftTarget, dt, LIFT_STIFFNESS, LIFT_DAMPING_X).let {
            liftXPos = it.first; liftXVel = it.second
        }
        stepLift(liftYPos, liftYVel, liftTarget, dt, LIFT_STIFFNESS, LIFT_DAMPING_Y).let {
            liftYPos = it.first; liftYVel = it.second
        }
        stepLift(liftPos, liftVel, liftTarget, dt, MATERIAL_STIFFNESS, MATERIAL_DAMPING).let {
            liftPos = it.first; liftVel = it.second
        }
        val liftSettled = !lifted && liftXPos == 0.0 && liftYPos == 0.0 && liftPos == 0.0

        // 4) The deflation outlives the spring that carried the pill there.
        if (travelActive && travelSettled && liftSettled && !dragging) {
            travelActive = false
        }

        // 5) Sample the pill where it is drawn this frame.
        val frac = if (dragging) dragFollow else travelPos
        if (stepDp > 0f) {
            if (!squashModel.isTracking) squashModel.start()
            squash = squashModel.track(frac * stepDp, now, dt)
            if (travelSignEased == 0.0) {
                travelSignEased = travelSign
            } else if (travelSignEased != travelSign) {
                travelSignEased += (travelSign - travelSignEased) * (1 - exp(-dt / SIGN_TAU))
                if (abs(travelSign - travelSignEased) < 0.01) travelSignEased = travelSign
            }
            // Keep the force's magnitude and take its sign from the direction
            // of travel, so a trip deforms one way the whole way.
            val key = travelSignEased
            if (key != 0.0) squash = squash * (1 - abs(key)) - key * abs(squash)
        }

        // 6) The hand-off rides the same landing as the deflation.
        val handoverTarget = if (lifted) 0.0 else 1.0
        val tau = if (handoverTarget > handover) HANDOVER_TAU else GLASS_RETURN_TAU
        handover += (handoverTarget - handover) * (1 - exp(-dt / tau))
        if (abs(handoverTarget - handover) < 0.002) handover = handoverTarget

        val settled = !travelActive && !dragging && liftSettled &&
            abs(squash) < 0.0005 && handover >= 1.0
        if (settled) {
            squashModel.stop()
            squash = 0.0
            travelSign = 0.0
            travelSignEased = 0.0
        }
        publish()
        isFlat = settled
        return !settled
    }

    private fun publish() {
        position = (if (dragging) dragFollow else travelPos).toFloat()
        liftX = liftXPos.toFloat()
        liftY = liftYPos.toFloat()
        material = liftPos.coerceIn(0.0, 1.0).toFloat()
        deviation = squash.toFloat()
        glassPresence = (1 - handover).coerceIn(0.0, 1.0).toFloat()
    }

    private fun travelProgress(): Double {
        val span = abs(travelTarget - travelFrom)
        if (span < 1e-6) return 1.0
        return (1 - abs(travelTarget - travelPos) / span).coerceIn(0.0, 1.0)
    }

    private fun signOfTravel(span: Double): Double = if (abs(span) < 1e-6) 0.0 else sign(span)

    /** The size the pill is drawn at this frame, between [rest] and [lifted]. */
    fun liveSize(rest: Size, lifted: Size): Size {
        val w = rest.width + (lifted.width - rest.width) * liftX
        val h = rest.height + (lifted.height - rest.height) * liftY
        return Size(w * (1 + deviation), h * (1 - deviation))
    }

    private companion object {
        const val TRAVEL_STIFFNESS = 280.0
        const val TRAVEL_DAMPING = 31.4

        /** Damping ratio 0.51 across, 0.6 down, so the lift overshoots and settles like rubber. */
        const val LIFT_STIFFNESS = 250.0
        const val LIFT_DAMPING_X = 16.0
        const val LIFT_DAMPING_Y = 19.0

        /** Critically damped and four times as stiff: the glass is on long before the size settles. */
        const val MATERIAL_STIFFNESS = 1000.0
        const val MATERIAL_DAMPING = 63.3

        /** The pill's way to a finger: critically damped, and over in about a fifth of a second. */
        const val APPROACH_STIFFNESS = 520.0
        const val APPROACH_DAMPING = 45.6

        /** How near the finger, in tab steps, the pill counts as there. */
        const val ARRIVE_EPS = 0.12

        const val HANDOVER_START = 0.92
        const val HANDOVER_TAU = 0.09
        const val GLASS_RETURN_TAU = 0.05
        const val FOLLOW_TAU = 0.05
        const val SIGN_TAU = 0.25

        /** Semi-implicit Euler in 1/240 s substeps, so a long frame cannot blow it up. */
        fun springStep(
            x: Double,
            vel: Double,
            target: Double,
            dt: Double,
            stiffness: Double,
            damping: Double,
        ): Pair<Double, Double> {
            var t = dt
            var px = x
            var pv = vel
            while (t > 0) {
                val step = if (t > 1 / 240.0) 1 / 240.0 else t
                val accel = -stiffness * (px - target) - damping * pv
                pv += accel * step
                px += pv * step
                t -= step
            }
            return px to pv
        }

        /** A spring step snapped to its target once it has nothing left to say. */
        fun stepLift(
            x: Double,
            vel: Double,
            target: Double,
            dt: Double,
            stiffness: Double,
            damping: Double,
        ): Pair<Double, Double> {
            val r = springStep(x, vel, target, dt, stiffness, damping)
            return if (abs(r.first - target) < 0.0008 && abs(r.second) < 0.01) target to 0.0 else r
        }
    }
}

/**
 * Acceleration to deformation: the pill's position over a short window,
 * differentiated twice and averaged, scaled and clamped, then eased so a
 * single noisy frame cannot flick it. Tuned in dp/s².
 */
private class PillSquashModel {
    private val history = ArrayList<Pair<Double, Double>>()
    var isTracking = false
        private set
    private var value = 0.0

    fun start() {
        history.clear()
        value = 0.0
        isTracking = true
    }

    fun stop() {
        isTracking = false
        history.clear()
        value = 0.0
    }

    fun track(x: Double, now: Double, dt: Double): Double {
        if (!isTracking) return value
        history.add(x to now)
        val cutoff = now - SAMPLE_WINDOW
        history.removeAll { it.second < cutoff }
        val raw = (averageAcceleration() * SENSITIVITY).coerceIn(-MAX_DEFORMATION, MAX_DEFORMATION)
        val ease = (dt / RESPONSE_TIME).coerceIn(0.0, 1.0)
        value += (raw - value) * ease
        return value
    }

    private fun averageAcceleration(): Double {
        if (history.size < 3) return 0.0
        val velocities = ArrayList<Pair<Double, Double>>(history.size)
        for (i in 1 until history.size) {
            val dt = history[i].second - history[i - 1].second
            if (dt <= 0) continue
            velocities.add(
                (history[i].first - history[i - 1].first) / dt to
                    (history[i].second + history[i - 1].second) / 2,
            )
        }
        if (velocities.size < 2) return 0.0
        var total = 0.0
        var count = 0
        for (i in 1 until velocities.size) {
            val dt = velocities[i].second - velocities[i - 1].second
            if (dt <= 0) continue
            total += (velocities[i].first - velocities[i - 1].first) / dt
            count++
        }
        return if (count == 0) 0.0 else total / count
    }

    private companion object {
        const val SAMPLE_WINDOW = 0.22
        const val SENSITIVITY = 0.0001

        /** ±17 %: the pill travels inside the bar, and more would climb out of it. */
        const val MAX_DEFORMATION = 0.17
        const val RESPONSE_TIME = 0.12
    }
}

/**
 * Places a pill-sized child centred on [center] at [size], inside a parent it
 * matches the size of — so the pill can move and grow past that parent's
 * edges without ever changing its measured size. Both read on layout, not
 * composition, so a frame of motion is a relayout and nothing more.
 */
internal fun Modifier.pillPlacement(center: () -> Offset, size: () -> Size): Modifier =
    layout { measurable, constraints ->
        val s = size()
        val w = s.width.roundToInt().coerceAtLeast(1)
        val h = s.height.roundToInt().coerceAtLeast(1)
        val placeable = measurable.measure(Constraints.fixed(w, h))
        layout(constraints.minWidth, constraints.minHeight) {
            val c = center()
            placeable.place((c.x - w / 2f).roundToInt(), (c.y - h / 2f).roundToInt())
        }
    }

/** The flat pill: a fill and nothing else. */
@Composable
internal fun FlatSelectionPill(
    color: Color,
    modifier: Modifier,
) {
    val shape = remember { SquirclePillShape() }
    Box(modifier.background(color, shape))
}

/**
 * The lifted pill: a lens over the tab bar that refracts the bar's own glass
 * and its tab row, drawn above both and free to stand past the bar's edges.
 *
 * Clear while it is lifted — the selection fill fades out as the material
 * comes on and back in as it goes — with a rim and a contact shadow that are
 * the first things shed on landing, and refraction that eases out behind them.
 * At the end of that it is drawing the bar, the fill and the tabs with no lens,
 * which is exactly what [FlatSelectionPill] under the tabs draws.
 *
 */
@Composable
internal fun GlassSelectionPill(
    motion: GlassPillMotion,
    fillColor: Color,
    barGlass: LayerBackdrop,
    tabRow: LayerBackdrop,
    /** The colour every tab takes inside the drop, as if it were the selected one. */
    accent: Color,
    modifier: Modifier,
) {
    val page = LocalAppBackdrop.current
    val shape = remember { SquirclePillShape() }
    val opacity by AppSettings.glassOpacity.collectAsStateWithLifecycle()
    val backdrop = remember(page, barGlass, tabRow, fillColor, accent) {
        SelectionPillBackdrop(page, barGlass, tabRow, accent, lift = { motion.glassPresence }) {
            fillColor.copy(alpha = fillColor.alpha * (1f - motion.material))
        }
    }
    Box(
        modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    lens(
                        refractionHeight = LENS_HEIGHT.toPx() * motion.glassPresence,
                        refractionAmount = LENS_AMOUNT.toPx() * motion.material *
                            com.music.bitchord.ui.components.glassRefractionScale(opacity),
                        chromaticAberration = true,
                        // The surroundings carried in at the rim: the bar's edge, running just inside the drop,
                        // is bent inward from it instead of being folded away.
                        inward = false,
                        chromaticStrength = 0.4f,
                    )
                }
            },
            highlight = {
                val alpha = motion.material * rimOf(motion.glassPresence)
                // The bar's own rim, with the same strength and tint: light along the top and bottom, a fine black
                // line at the ends, which fade away together as the drop lands.
                if (alpha > 0f) com.music.bitchord.ui.components.NAV_GLASS_RIM.copy(alpha = alpha) else null
            },
            shadow = {
                val alpha = motion.material * rimOf(motion.glassPresence)
                if (alpha > 0f) PILL_SHADOW.copy(alpha = alpha) else null
            },
        ),
    )
}

/** The rim and its shadow are gone by the time the hand-off is 55% through. */
private fun rimOf(presence: Float): Float = ((presence - 0.45f) / 0.55f).coerceIn(0f, 1f)

/** The drop's edge: a wider and stronger bend than the bar's, the clear centre left as it is. */
/** How far the bar's edge, as the drop sees it, is pressed in from where it really is. */
private val BAR_EDGE_DENT = 8.dp

/** How much of the bar's glass is laid over itself again inside the drop. */
private const val BAR_GLASS_BOOST = 0.4f

/** The light the bar's edge casts inward inside the drop, per hairline stroke: the soft rim that fades off its inside. */
private const val BAR_EDGE_LIGHT = 0.0055f

private val LENS_HEIGHT = 22.dp
private val LENS_AMOUNT = 12.dp

private val PILL_SHADOW = Shadow(
    radius = 12.dp,
    offset = DpOffset(0.dp, 2.dp),
    color = Color.Black.copy(alpha = 0.3f),
)

/**
 * What the pill refracts, bottom to top: the page, the bar's glass, the
 * selection fill, and the tab row. The fill sits under the tabs here for the
 * same reason the flat pill does — over them it would grey the glyphs.
 */
private class SelectionPillBackdrop(
    private val page: Backdrop,
    private val bar: LayerBackdrop,
    private val tabs: Backdrop,
    private val accent: Color,
    /** How lifted the drop is, 0 at rest to 1: the bar's edge is pressed in only as far as the drop is up. */
    private val lift: () -> Float,
    private val fill: () -> Color,
) : Backdrop {

    override val isCoordinatesDependent: Boolean = true

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        with(page) { drawBackdrop(density, coordinates, layerBlock) }
        // The bar's glass was recorded as a plain rectangle; only its own rounded shape is glass. Outside that, under
        // the drop, is the page — not the bar's tint.
        val barShape = barShapeIn(coordinates)
        if (barShape != null) {
            clipPath(barShape) {
                with(bar) { drawBackdrop(density, coordinates, layerBlock) }
                // The bar's glass laid over itself once more, lightly: what the drop shows of the bar is a little more
                // solid than the bar is, as far as the drop is lifted.
                val boost = BAR_GLASS_BOOST * lift()
                if (boost > 0f) {
                    with(bar) {
                        drawBackdrop(density, coordinates) {
                            layerBlock?.invoke(this)
                            alpha = boost
                        }
                    }
                }
            }
        } else {
            with(bar) { drawBackdrop(density, coordinates, layerBlock) }
        }
        drawBarEdge(coordinates)
        val color = fill()
        if (color.alpha > 0f) {
            // Past every edge: the recorded area includes the lens's padding.
            drawRect(
                color = color,
                topLeft = Offset(-size.width, -size.height),
                size = Size(size.width * 3, size.height * 3),
            )
        }
        // Every tab in the accent, as if it were the selected one: the row's glyphs keep their shapes and take its colour.
        val paint = androidx.compose.ui.graphics.Paint().apply {
            colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(accent, androidx.compose.ui.graphics.BlendMode.SrcIn)
        }
        drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(-size.width, -size.height, size.width * 2, size.height * 2), paint)
            with(tabs) { drawBackdrop(density, coordinates, layerBlock) }
            canvas.restore()
        }
    }

    /**
     * The bar's own edge — its rim — drawn where the bar is under the drop, so the lens
     * carries it with everything else. The bar's glass is recorded without them (the bar draws them around itself),
     * and a drop that only saw the glass would see no edge to bend.
     */
    private fun DrawScope.drawBarEdge(coordinates: LayoutCoordinates?) {
        val drop = coordinates ?: return
        val glass = bar.layerCoordinates ?: return
        if (!glass.isAttached) return
        val offset = try {
            glass.localPositionOf(drop)
        } catch (e: Exception) {
            return
        }
        // Pressed in: the lens carries an edge out toward the drop's rim, so the edge it is given sits this much
        // deeper than the bar's real one, and what shows ends up further from the rim.
        val dent = BAR_EDGE_DENT.toPx() * lift()
        val topLeft = Offset(-offset.x + dent, -offset.y + dent)
        val barSize = Size(glass.size.width.toFloat() - 2f * dent, glass.size.height.toFloat() - 2f * dent)
        // The bar's own shape, so the edge in the drop curves as the bar does.
        val barOutline = com.music.bitchord.ui.components.SquirclePillShape()
            .createOutline(barSize, androidx.compose.ui.unit.LayoutDirection.Ltr, this)
        val stroke = { width: Float -> androidx.compose.ui.graphics.drawscope.Stroke(width) }
        // The rim as the bar has it: a fine bright line, the light fading out smoothly from it. Many hairline strokes,
        // each a little narrower than the last and each a little light, add up to a ramp; two broad strokes of their
        // own showed as separate bands.
        val steps = 10
        for (i in 0 until steps) {
            val width = (1.2f + 0.7f * i).dp.toPx()
            translate(topLeft.x, topLeft.y) {
                drawOutline(barOutline, Color.White.copy(alpha = BAR_EDGE_LIGHT * lift()), style = stroke(width))
            }
        }
    }

    /** The bar's rounded outline, in the drop's own coordinates; null until both are placed. */
    private fun DrawScope.barShapeIn(coordinates: LayoutCoordinates?): androidx.compose.ui.graphics.Path? {
        val drop = coordinates ?: return null
        val glass = bar.layerCoordinates ?: return null
        if (!glass.isAttached) return null
        val offset = try {
            glass.localPositionOf(drop)
        } catch (e: Exception) {
            return null
        }
        // Pressed in by [BAR_EDGE_DENT], as the edge drawn with it: under the drop the page shows out to there, and the
        // lens — which carries what is deeper toward the rim — has page to carry, not the bar's tint.
        val dent = BAR_EDGE_DENT.toPx() * lift()
        val w = glass.size.width.toFloat() - 2f * dent
        val h = glass.size.height.toFloat() - 2f * dent
        val outline = com.music.bitchord.ui.components.SquirclePillShape()
            .createOutline(Size(w, h), androidx.compose.ui.unit.LayoutDirection.Ltr, this)
        return androidx.compose.ui.graphics.Path().apply {
            when (outline) {
                is androidx.compose.ui.graphics.Outline.Generic -> addPath(outline.path, Offset(-offset.x + dent, -offset.y + dent))
                else -> addRect(androidx.compose.ui.geometry.Rect(-offset.x + dent, -offset.y + dent, -offset.x + dent + w, -offset.y + dent + h))
            }
        }
    }
}
