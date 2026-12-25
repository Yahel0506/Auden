/*
 * How the glass answers a finger, after UiUi's FlexInteraction (https://github.com/ktiays/UiUi, 02fb420): its values and
 * its maths, adapted.
 *
 * MIT License. Copyright (c) 2026 ktiays. The whole notice is in GlassMaterial.kt.
 */
package com.music.bitchord.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/** What kind of piece it is: a control or a card, or a menu, which does not lift but gives with the finger's pace. */
enum class FlexKind { Control, Menu }

/** What a piece of glass does under a finger, by its size in dp: a small one leaps, a wide one barely stirs. */
internal data class FlexSpec(
    /** How much longer its longer side gets, in dp. */
    val lift: Float,
    /** The drag, in dp, that would stretch it to twice its size. */
    val threshold: Float,
    /** The spring it lets go on, and the one it follows the finger on. */
    val response: Float,
    val damping: Float,
    val trackingResponse: Float,
    val trackingDamping: Float,
    /** How strong the light over all of it is, and the one under the finger. */
    val wash: Float,
    val spot: Float,
    /** The nudge a change of heading gives the springs, as a share of their stiffness. */
    val nudge: Float = 0f,
) {
    companion object {
        private val Menu = FlexSpec(0f, 6000f, 0.6f, 0.5f, 0.15f, 0.5f, 0f, 0.5f, nudge = 0.016f)

        fun of(width: Float, height: Float, kind: FlexKind = FlexKind.Control): FlexSpec {
            if (kind == FlexKind.Menu) return Menu
            if (max(width, height) < 120f) return FlexSpec(16f, 2000f, 0.4f, 0.375f, 0.262f, 0.625f, 1f, 1f)
            val t = ((min(width, height) - 44f) / 116f).coerceIn(0f, 1f)
            val s = ((max(width, height) - 44f) / 116f).coerceIn(0f, 1f)
            return FlexSpec(
                lift = mix(16f, 4f, t),
                threshold = mix(6000f, 24000f, t),
                response = mix(0.4f, 0.36f, s),
                damping = mix(0.375f, 0.6f, s),
                trackingResponse = mix(0.262f, 0.314f, s),
                trackingDamping = 0.625f,
                wash = 1f - t,
                spot = mix(0.3f, 0.2f, t),
            )
        }

        private fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t
    }
}

/** Where a pressed piece is heading: its scale, and its shift in dp. */
internal data class FlexTarget(val scaleX: Float, val scaleY: Float, val shiftX: Float, val shiftY: Float) {
    companion object {
        val Rest = FlexTarget(1f, 1f, 0f, 0f)

        /**
         * [drag] is how far the finger has gone since it came down, [inside] how much of that was within the piece, which
         * counts for a quarter: it stretches along the drag, thins across it, and leans after the finger.
         *
         * A menu also gives with [pace], how fast the finger moves up or down in dp a second, away from the edge it hangs
         * by: [hangs] is 0 at its top, 1 at its foot.
         */
        fun of(
            width: Float, height: Float, drag: Offset, inside: Offset,
            kind: FlexKind = FlexKind.Control, pace: Float = 0f, hangs: Float = 0f,
        ): FlexTarget {
            if (width <= 0f || height <= 0f) return Rest
            val spec = FlexSpec.of(width, height, kind)
            val menu = kind == FlexKind.Menu
            fun pull(total: Float, within: Float, side: Float) =
                (abs(total) - abs(within) * (1f - if (menu) 40f / side else 0.25f)) / spec.threshold
            val lift = 1f + spec.lift / max(width, height)
            val x = pull(drag.x, inside.x, width)
            val y = pull(drag.y, inside.y, height)
            val to = FlexTarget(lift + x - y, lift + y - x, width * x * sign(drag.x), height * y * sign(drag.y))
            if (!menu) return to
            val way = 1f - 2f * hangs
            val pulse = pace * way / 8000f
            val taller = 1f + pulse * 32f / height
            return FlexTarget(
                scaleX = soft(to.scaleX * (1f - pulse * 50f / width)),
                scaleY = soft(to.scaleY * taller),
                shiftX = to.shiftX,
                shiftY = to.shiftY - way * height * (1f - taller) * 0.7f,
            )
        }

        /** Held to a tenth either way, giving less and less past it. */
        private fun soft(value: Float): Float {
            val tail = 0.2f / 3f
            return when {
                value < 0.9f -> 0.9f + tail * tanh(0.55f * (value - 0.9f) / tail)
                value > 1.1f -> 1.1f + tail * tanh(0.55f * (value - 1.1f) / tail)
                else -> value
            }
        }
    }
}

/** A value on a spring that can be sent elsewhere at any time and keeps its speed. */
internal class FlexSpring(var value: Float) {
    var velocity = 0f
        private set

    fun snap(to: Float) {
        value = to
        velocity = 0f
    }

    /** [seconds] on, towards [target]: the exact solution, so a dropped frame changes nothing. */
    fun advance(seconds: Float, target: Float, response: Float, damping: Float) {
        if (seconds <= 0f) return
        val omega = 2f * PI.toFloat() / response
        val from = value - target
        if (damping >= 1f) {
            val b = velocity + omega * from
            val decay = exp(-omega * seconds)
            value = target + (from + b * seconds) * decay
            velocity = (b - omega * (from + b * seconds)) * decay
        } else {
            val pull = damping * omega
            val ring = omega * sqrt(1f - damping * damping)
            val b = (velocity + pull * from) / ring
            val decay = exp(-pull * seconds)
            val c = cos(ring * seconds)
            val s = sin(ring * seconds)
            value = target + (from * c + b * s) * decay
            velocity = ((b * ring - pull * from) * c - (from * ring + pull * b) * s) * decay
        }
    }

    fun push(by: Float) {
        velocity += by
    }

    fun restsAt(target: Float, within: Float): Boolean = abs(value - target) < within && abs(velocity) < within * 10f
}

/** The light one touch lit. A new touch lights its own, and the last one's goes on fading. */
private class FlexSpot(var toX: Float, var toY: Float) {
    val x = FlexSpring(toX)
    val y = FlexSpring(toY)
    val opacity = FlexSpring(0f)
    val scale = FlexSpring(1f)
    var held = true

    /** The finger has gone [SPOT_SPREADS] dp from where it came down: the light is looser from then on. */
    var spread = false

    fun advance(seconds: Float) {
        val pace = if (spread || !held) 0.5f else 0.1f
        opacity.advance(seconds, if (!held) 0f else if (spread) 0.5f else 1f, pace, 1f)
        scale.advance(seconds, if (!held) 4f else if (spread) 2f else 1f, pace, 1f)
        x.advance(seconds, toX, 0.15f, 1f)
        y.advance(seconds, toY, 0.15f, 1f)
    }
}

/**
 * One piece of glass under a finger. [glassFlexTouch] tells it of the finger; [glassFlexMove] moves what belongs to it and
 * [glassFlex] lights it too. They are apart because a piece's touch, glass and glyph are not always one element.
 */
internal class GlassFlex(private val scope: CoroutineScope, private val kind: FlexKind = FlexKind.Control) {
    /** Where a menu hangs from: 0 its top, 1 its foot. */
    var hangs = 0f

    /** Lights without moving, for "Reduce animation". */
    var still = false

    /** Moves with every frame there is something new to draw. */
    private var frame by mutableIntStateOf(0)

    private var width = 0f
    private var height = 0f
    private var start = Offset.Zero
    private var drag = Offset.Zero
    private var inside = Offset.Zero
    private var held = false
    private var seen = false
    private var letGo = false
    private val scaleX = FlexSpring(1f)
    private val scaleY = FlexSpring(1f)
    private val shiftX = FlexSpring(0f)
    private val shiftY = FlexSpring(0f)
    private val wash = FlexSpring(0f)

    /** The finger up and down, on a spring: its speed is the pace a menu gives with. */
    private val pace = FlexSpring(0f)
    private var heading = FlexTarget.Rest
    private val spots = mutableListOf<FlexSpot>()
    private var loop: Job? = null

    /** The finger comes down at [at] on a piece of [size], both in dp. */
    fun press(at: Offset, size: Size) {
        width = size.width
        height = size.height
        start = at
        drag = Offset.Zero
        inside = Offset.Zero
        held = true
        seen = false
        pace.snap(0f)
        letGo = false
        spots.forEach { it.held = false }
        spots += FlexSpot(at.x, at.y)
        run()
    }

    fun move(to: Offset) {
        if (!held || letGo) return
        val within = Offset(to.x.coerceIn(0f, width), to.y.coerceIn(0f, height))
        drag = to - start
        inside = within - start
        spots.lastOrNull()?.let {
            it.toX = within.x
            it.toY = within.y
            if (hypot(drag.x, drag.y) > SPOT_SPREADS) it.spread = true
        }
    }

    fun release() {
        if (!held) return
        // A tap over before a frame was drawn is still seen: it is let go on the next one.
        if (seen) rest() else letGo = true
    }

    private fun rest() {
        held = false
        letGo = false
        drag = Offset.Zero
        inside = Offset.Zero
        spots.forEach { it.held = false }
    }

    private fun run() {
        if (loop?.isActive == true) return
        loop = scope.launch {
            var last = withFrameNanos { it }
            do {
                val now = withFrameNanos { it }
                val moving = advance((now - last) / 1_000_000_000f)
                last = now
            } while (moving)
        }
    }

    /** One frame; false once everything is home. */
    private fun advance(seconds: Float): Boolean {
        val spec = FlexSpec.of(width, height, kind)
        if (kind == FlexKind.Menu) pace.advance(seconds, drag.y, 0.574f, 0.548f)
        val to = if (held && !still) {
            FlexTarget.of(width, height, drag, inside, kind, pace.velocity, hangs)
        } else {
            FlexTarget.Rest
        }
        val response = if (held) spec.trackingResponse else spec.response
        val damping = if (held) spec.trackingDamping else spec.damping
        if (spec.nudge > 0f && to != heading) {
            val push = spec.nudge * (2f * PI.toFloat() / response).let { it * it }
            scaleX.push((to.scaleX - heading.scaleX) * push)
            scaleY.push((to.scaleY - heading.scaleY) * push)
            shiftX.push((to.shiftX - heading.shiftX) * push)
            shiftY.push((to.shiftY - heading.shiftY) * push)
        }
        heading = to
        scaleX.advance(seconds, to.scaleX, response, damping)
        scaleY.advance(seconds, to.scaleY, response, damping)
        shiftX.advance(seconds, to.shiftX, response, damping)
        shiftY.advance(seconds, to.shiftY, response, damping)
        wash.advance(seconds, if (held) 1f else 0f, if (held) 0.1f else 0.5f, 1f)
        spots.forEach { it.advance(seconds) }
        spots.removeAll { !it.held && it.opacity.value < 0.001f }
        frame++
        if (held) {
            seen = true
            if (letGo) rest()
            return true
        }
        val home = scaleX.restsAt(1f, 0.0002f) && scaleY.restsAt(1f, 0.0002f) &&
            shiftX.restsAt(0f, 0.02f) && shiftY.restsAt(0f, 0.02f) && wash.value < 0.001f && spots.isEmpty()
        if (home) {
            scaleX.snap(1f)
            scaleY.snap(1f)
            shiftX.snap(0f)
            shiftY.snap(0f)
            wash.snap(0f)
        }
        return !home
    }

    /** Scale and shift (in dp) as they are now, [share] of them. Read in a layer, it follows every frame. */
    fun pose(share: Float): FlexTarget {
        frame
        val x = 1f + (scaleX.value - 1f) * share
        val y = 1f + (scaleY.value - 1f) * share
        return FlexTarget(x, y, shiftX.value * x * share, shiftY.value * y * share)
    }

    /**
     * The light on what is already drawn. It multiplies what it falls on rather than whiten it, so glass over a colour
     * shines in that colour and dark letters stay dark.
     */
    fun ContentDrawScope.drawLight(dark: Boolean, share: Float, outline: () -> Path) {
        frame
        if (share <= 0f || (wash.value <= 0f && spots.isEmpty())) return
        val spec = FlexSpec.of(width, height, kind)
        val path = outline()
        val all = 0.05f * spec.wash * wash.value.coerceIn(0f, 1f) * share
        if (all > 0f) drawPath(path, Color.White, alpha = all, blendMode = BlendMode.Plus)
        val source = if (dark) SPOT_DARK else SPOT_LIGHT
        val across = min(160f, 1.5f * min(width, height)) * density
        for (spot in spots) {
            val strength = spec.spot * spot.opacity.value.coerceIn(0f, 1f) * share
            val radius = across * SPOT_REACH * spot.scale.value
            if (strength <= 0f || radius <= 0f) continue
            drawPath(
                path = path,
                brush = Brush.radialGradient(
                    colorStops = Array(SPOT_FALLOFF.size) { i ->
                        i / (SPOT_FALLOFF.size - 1f) to source.copy(alpha = SPOT_FALLOFF[i] * strength)
                    },
                    center = Offset(spot.x.value, spot.y.value) * density,
                    radius = radius,
                ),
                blendMode = BlendMode.ColorDodge,
            )
        }
    }
}

/** How far, in dp, the finger goes before the light under it spreads. */
private const val SPOT_SPREADS = 50f

/** Dodging by these multiplies what is under them by 4 and by 1.67. */
private val SPOT_DARK = Color(0.75f, 0.75f, 0.75f)
private val SPOT_LIGHT = Color(0.4f, 0.4f, 0.4f)

/** How far the light reaches, in its own diameters, and its fall over that: a disc blurred by half its width. */
private const val SPOT_REACH = 1.5f
private val SPOT_FALLOFF = FloatArray(13) { i ->
    val d = SPOT_REACH * i / 12f
    val edge = exp(-SPOT_REACH * SPOT_REACH / 0.625f)
    0.393f * (exp(-d * d / 0.625f) - edge) / (1f - edge)
}

@Composable
internal fun rememberGlassFlex(kind: FlexKind = FlexKind.Control): GlassFlex {
    val scope = rememberCoroutineScope()
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    return remember(scope, kind) { GlassFlex(scope, kind) }.also { it.still = reduceAnimation }
}

/** Tells [flex] of the finger. Only watched, never taken: the element's own click, hold or drag still work. */
internal fun Modifier.glassFlexTouch(flex: GlassFlex): Modifier = pointerInput(flex) {
    try {
        awaitPointerEventScope {
            var finger: PointerId? = null
            while (true) {
                val changes = awaitPointerEvent(PointerEventPass.Initial).changes
                val current = changes.firstOrNull { it.id == finger && it.pressed }
                if (current != null) {
                    flex.move(current.position / density)
                    continue
                }
                if (finger != null) flex.release()
                val next = changes.firstOrNull { it.pressed && !it.previousPressed }
                finger = next?.id
                if (next != null) {
                    flex.press(next.position / density, Size(size.width / density, size.height / density))
                }
            }
        }
    } finally {
        flex.release()
    }
}

/** Moves this with [flex]'s glass, for what lies on it as an element of its own, about the same centre. */
internal fun Modifier.glassFlexMove(flex: GlassFlex, share: () -> Float = { 1f }): Modifier = graphicsLayer {
    val pose = flex.pose(share())
    scaleX = pose.scaleX
    scaleY = pose.scaleY
    translationX = pose.shiftX * density
    translationY = pose.shiftY * density
}

/**
 * [glassFlexMove] for a layer that already grows from [origin]: it goes on growing from there, and flexes about its middle.
 */
internal fun GraphicsLayerScope.flexBy(flex: GlassFlex, origin: TransformOrigin) {
    val pose = flex.pose(1f)
    translationX += size.width * (0.5f - origin.pivotFractionX) * (1f - pose.scaleX) + pose.shiftX * density
    translationY += size.height * (0.5f - origin.pivotFractionY) * (1f - pose.scaleY) + pose.shiftY * density
    scaleX *= pose.scaleX
    scaleY *= pose.scaleY
}

/** Lights [flex]'s glass, and what is on it. [dark] is which glass it is: the theme's unless said. */
@Composable
internal fun Modifier.glassFlexLight(
    flex: GlassFlex,
    shape: Shape,
    morph: MorphPress? = null,
    dark: Boolean = MaterialTheme.colorScheme.surface.luminance() <= 0.5f,
): Modifier = drawWithContent {
    drawContent()
    with(flex) {
        drawLight(dark, morph?.share() ?: 1f) {
            morph?.path(size, this@drawWithContent, layoutDirection)
                ?: shape.createOutline(size, layoutDirection, this@drawWithContent).asPath()
        }
    }
}

/** Moves [flex]'s glass and lights it. Before the glass in the chain, so it takes the glass and what is on it. */
@Composable
internal fun Modifier.glassFlex(
    flex: GlassFlex,
    shape: Shape,
    morph: MorphPress? = null,
    dark: Boolean = MaterialTheme.colorScheme.surface.luminance() <= 0.5f,
): Modifier = glassFlexMove(flex) { morph?.share() ?: 1f }.glassFlexLight(flex, shape, morph, dark)

/**
 * A liquid-glass control's answer to a finger: it lifts the moment it is touched, the more the smaller it is, stretches
 * after a finger that drags away from it, and springs back when let go; and it lights up where the finger is. It stays so
 * for as long as the touch lasts, a long press included. Put first in a modifier chain so it takes the glass and what is
 * drawn on it together. With "Reduce animation" on, it only lights.
 */
@Composable
fun Modifier.glassPress(
    shape: Shape,
    kind: FlexKind = FlexKind.Control,
    dark: Boolean = MaterialTheme.colorScheme.surface.luminance() <= 0.5f,
): Modifier {
    val flex = rememberGlassFlex(kind)
    return glassFlexTouch(flex).glassFlex(flex, shape, dark = dark)
}

/** The same for the mini player, which may be opening while still pressed: see [MorphPress]. */
@Composable
internal fun Modifier.glassPress(shape: Shape, morph: MorphPress?): Modifier {
    val flex = rememberGlassFlex()
    return glassFlexTouch(flex).glassFlex(flex, shape, morph)
}

/**
 * A card of the app's glass — an alert, a dialog, a menu — as a whole: it answers the finger, stands on its shadow with
 * its edge round it, and what it holds is cut to it. Solid with the blur reduced, or where there is no glass.
 */
@Composable
fun Modifier.glassCard(shape: CornerBasedShape, kind: FlexKind = FlexKind.Control): Modifier {
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    return glassPress(shape, kind)
        .then(
            if (reduceDynamicBlur || !isGlassSupported()) {
                Modifier.background(MaterialTheme.colorScheme.surface, shape)
            } else {
                Modifier.alertGlass(shape)
            },
        )
        .clip(shape)
}
