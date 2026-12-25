/*
 * The lens the switches, the sliders and the segmented controls lift under a finger, after UiUi's LiquidLensView
 * (https://github.com/ktiays/UiUi, 02fb420) and the shaders that draw it (https://github.com/ktiays/IPR): its sizes, its
 * springs and its optics.
 *
 * MIT License. Copyright (c) 2026 ktiays.
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated
 * documentation files (the "Software"), to deal in the Software without restriction, including without limitation the
 * rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit
 * persons to whom the Software is furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all copies or substantial portions of the
 * Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE
 * WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR
 * COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR
 * OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */
package com.music.bitchord.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.ui.player.PlayerSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.tanh

/** Where the lens is this frame, in dp: its centre along the control, its size, and how much of it is glass, 0 to 1. */
data class LensPose(val x: Float, val width: Float, val height: Float, val lift: Float, val expansion: Float)

/** How a lens [m] dp tall bends and lights. [control] is the clearer one of the segmented controls and the tab bar. */
data class LensLook(
    val innerAmount: Float,
    val innerHeight: Float,
    /** How far white and black are drawn together, toward white. */
    val black: Float,
    val ring: Float,
    /** What it carries, bent on its own: the labels of a segmented control, the glyphs of the tab bar. */
    val contentAmount: Float,
    val contentHeight: Float,
    val aberration: Float,
) {
    companion object {
        fun of(m: Float, control: Boolean, dark: Boolean): LensLook = LensLook(
            innerAmount = max((if (control) -0.15f else -0.3f) * m, -60f),
            innerHeight = min((if (control) 0.1f else 0.18f) * m, 20f),
            black = if (control) 0f else 0.1f,
            ring = if (control) 0.1f else if (dark) 0.4f else 0.15f,
            contentAmount = if (control) -0.2f * m else 0f,
            contentHeight = if (control) 0.16f * m else 0f,
            aberration = if (control) m / 19f else 0f,
        )
    }
}

/**
 * How a lens gives with its own motion: longer and flatter as it gathers speed, shorter and taller as it loses it.
 * [size] is its size lifted; the acceleration is that of its speed, in dp a second squared, whichever way it goes.
 */
internal fun lensStretch(acceleration: Float, size: Size): Pair<Float, Float> {
    val t = lensBulk(size)
    fun mix(a: Float, b: Float) = a + (b - a) * t
    val reach = mix(10f, 100f)
    fun low(side: Float) = max(mix(0.9f, 0.75f), 1f - reach / side)
    fun high(side: Float) = min(mix(1.1f, 1.15f), 1f + reach / side)
    fun soft(value: Float, low: Float, high: Float): Float {
        val tail = (high - low) / 3f
        return when {
            value < low -> low + tail * tanh(0.55f * (value - low) / tail)
            value > high -> high + tail * tanh(0.55f * (value - high) / tail)
            else -> value
        }
    }
    val a = acceleration / mix(2000f, 2500f)
    return soft(1f + a * (high(size.width) - 1f), low(size.width), high(size.width)) to
        soft(1f + a * (low(size.height) - 1f), low(size.height), high(size.height))
}

/** 0 for a lens 37 dp tall, 1 from 70. */
private fun lensBulk(size: Size): Float = ((min(size.width, size.height) - 37f) / 33f).coerceIn(0f, 1f)

/**
 * The thumb of a switch or a slider, or the selection of a segmented control: a plain fill at rest that swells into a
 * drop of glass while it is held, and for a moment after, so that a quick tap is seen. [small] is the thumbs'.
 */
@Stable
class LiquidLens internal constructor(private val scope: CoroutineScope, private val small: Boolean) {
    internal var still = false

    /**
     * With the app's material set to solid there is no glass anywhere, this included: it slides as the plain fill it is
     * at rest. One that is up when the setting changes comes down.
     */
    internal var flat = false
        set(value) {
            field = value
            if (value) {
                lifted = false
                dropping = false
            }
        }

    private var frame by mutableIntStateOf(0)
    private var placed = false
    private val x = FlexSpring(0f)
    private var toX = 0f
    private var paceX = 0.3f
    private var dampX = 1f
    private val width = FlexSpring(0f)
    private val height = FlexSpring(0f)
    private var toWidth = 0f
    private var toHeight = 0f
    private val growth = if (small) Size(21f, 115f / 3f - 24f) else Size(24f, 16f)

    private var lifted = false
    private var dropping = false
    private var upFor = 0f
    private val expansion = FlexSpring(0f)
    private val glass = FlexSpring(0f)

    // The motion's own measure: the last place, speed and acceleration, smoothed.
    private var lastX = Float.NaN
    private var lastSpeed = 0f
    private var speed = 0f
    private var acceleration = 0f
    private val scaleX = FlexSpring(1f)
    private val scaleY = FlexSpring(1f)
    private val shift = FlexSpring(0f)
    private var loop: Job? = null

    /** Where it rests, and how large, both in dp. At once the first time and whenever [animate] is false. */
    fun moveTo(x: Float, size: Size, response: Float, damping: Float, animate: Boolean = true) {
        toX = x
        toWidth = size.width
        toHeight = size.height
        paceX = response
        dampX = damping
        if (!placed || !animate || still) {
            placed = true
            this.x.snap(x)
            width.snap(size.width)
            height.snap(size.height)
            lastX = Float.NaN
            frame++
        } else {
            run()
        }
    }

    fun lift() {
        if (still || flat) return
        dropping = false
        if (lifted) return
        lifted = true
        upFor = 0f
        if (small) nudge(1f, 0.27f, 0.032f)
        run()
    }

    fun drop() {
        if (lifted) dropping = true
    }

    private fun nudge(way: Float, response: Float, share: Float) {
        val push = way * share * (2f * PI.toFloat() / response).let { it * it }
        expansion.push(push)
        if (way > 0f) glass.push(push)
    }

    /** Read where it is drawn or laid out: it moves on every frame. */
    fun pose(): LensPose {
        frame
        val e = expansion.value
        return LensPose(
            x = x.value + shift.value * scaleX.value,
            width = (width.value + growth.width * e).coerceAtLeast(0f) * scaleX.value,
            height = (height.value + growth.height * e).coerceAtLeast(0f) * scaleY.value,
            lift = glass.value.coerceIn(0f, 1f).let { if (it < 1f / 512f) 0f else it },
            expansion = e,
        )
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

    /** One frame; false once it is home. */
    internal fun advance(seconds: Float): Boolean {
        if (seconds <= 0f) return true
        if (lifted) {
            upFor += seconds
            if (dropping && upFor >= HANG) {
                lifted = false
                dropping = false
                if (small) nudge(-1f, 0.5f, 0.016f)
            }
        }
        val up = if (lifted) 1f else 0f
        val response = if (small) (if (lifted) 0.27f else 0.5f) else 0.25f
        val damping = if (small) (if (lifted) 0.625f else 0.7f) else 1f
        expansion.advance(seconds, up, response, damping)
        glass.advance(seconds, up, if (lifted) response else 0.4f, if (lifted) damping else 1f)
        x.advance(seconds, toX, paceX, dampX)
        width.advance(seconds, toWidth, 0.25f, 1f)
        height.advance(seconds, toHeight, 0.25f, 1f)
        stretch(seconds)
        frame++
        val home = !lifted && expansion.restsAt(0f, 0.001f) && glass.restsAt(0f, 0.001f) &&
            x.restsAt(toX, 0.02f) && width.restsAt(toWidth, 0.02f) && height.restsAt(toHeight, 0.02f) &&
            scaleX.restsAt(1f, 0.0005f) && scaleY.restsAt(1f, 0.0005f) && shift.restsAt(0f, 0.02f)
        if (!home) return true
        listOf(expansion, glass, shift).forEach { it.snap(0f) }
        scaleX.snap(1f)
        scaleY.snap(1f)
        x.snap(toX)
        width.snap(toWidth)
        height.snap(toHeight)
        lastX = Float.NaN
        return false
    }

    private fun stretch(seconds: Float) {
        val size = Size(toWidth + growth.width, toHeight + growth.height)
        var alongX = 1f
        var alongY = 1f
        // Only glass gives: a thumb set from elsewhere slides as it is.
        if (lifted && !lastX.isNaN()) {
            val here = lastX + SMOOTH * (x.value - lastX)
            speed += SMOOTH * ((here - lastX) / seconds - speed)
            acceleration += SMOOTH * ((abs(speed) - abs(lastSpeed)) / seconds - acceleration)
            lastSpeed = speed
            lastX = here
            lensStretch(acceleration, size).let {
                alongX = it.first
                alongY = it.second
            }
        } else {
            lastX = x.value
            speed = 0f
            lastSpeed = 0f
            acceleration = 0f
        }
        val t = lensBulk(size)
        val response = 0.444f + 0.056f * t
        val damping = 0.56f + (if (lifted) 0.34f else 0.44f) * t
        scaleX.advance(seconds, alongX, response, damping)
        scaleY.advance(seconds, alongY, response, damping)
        shift.advance(seconds, (1f - alongX) * size.width * 0.5f * sign(speed), response, damping)
    }

    private companion object {
        /** The least it stays up. */
        const val HANG = 0.22f
        const val SMOOTH = 0.3f
    }
}

@Composable
fun rememberLiquidLens(small: Boolean): LiquidLens {
    val scope = rememberCoroutineScope()
    val still by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val solid by PlayerSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    return remember { LiquidLens(scope, small) }.also {
        it.still = still
        it.flat = solid
    }
}

/** The glass itself: what is under it bent toward its rim, a shadow inside the rim and the light along it. */
class LensGlass(private val control: Boolean) {
    private val shader = lensShader(LENS_SHADER)

    val works: Boolean get() = shader != null

    /**
     * [centre] and [size] are the lens's, in the pixels of the layer it is an effect of. With [around] the layer shows
     * outside it too.
     */
    fun effect(centre: Offset, size: Size, density: Float, lift: Float, expansion: Float, dark: Boolean, around: Boolean) =
        shader?.run {
            val look = LensLook.of(size.minDimension / density, control, dark)
            val warp = if (control) 9f * expansion else 50f - 41f * expansion
            set("lens", centre.x, centre.y, size.width / 2f, size.height / 2f)
            set(
                "bend", look.innerAmount * density * lift, look.innerHeight * density * lift,
                warp.coerceIn(0f, 50f) * density * lift, 36f * density,
            )
            set("look", look.black * lift, look.ring * lift, lift, if (around) 1f else 0f)
            set("density", density)
            set("shadow", if (dark) 0f else 0.14f * lift)
            effect()
        }
}

/** What the lens carries, magnified toward its rim and split into colours there. */
class LensContent {
    private val shader = lensShader(LENS_CONTENT_SHADER)

    fun effect(centre: Offset, size: Size, density: Float, lift: Float) = shader?.run {
        val look = LensLook.of(size.minDimension / density, control = true, dark = false)
        set("lens", centre.x, centre.y, size.width / 2f, size.height / 2f)
        set("bend", -17.5f * density * lift, 11.2f * density, look.contentAmount * density * lift, look.contentHeight * density)
        set("split", look.aberration * density * lift, 14f * density)
        effect()
    }
}

/** Drawn over more than its own bounds, by [LENS_ROOM] all round: the lens stands out of its control. */
internal fun Modifier.lensRoom(): Modifier = layout { measurable, constraints ->
    val room = LENS_ROOM.roundToPx()
    val placeable = measurable.measure(
        Constraints.fixed(constraints.maxWidth + 2 * room, constraints.maxHeight + 2 * room),
    )
    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(-room, -room) }
}

/**
 * The control's ground and [lens] over it, filling the box. [ground] is drawn in the box's own coordinates, and the lens
 * bends it; what it leaves empty stays clear, so nothing behind the control has to be read.
 */
@Composable
fun BoxScope.LensStage(
    lens: LiquidLens,
    control: Boolean,
    fill: Color,
    dark: Boolean,
    shadow: Boolean = false,
    ground: DrawScope.(LensPose) -> Unit,
) {
    val glass = remember(control) { LensGlass(control) }
    Box(
        Modifier
            .matchParentSize()
            .lensRoom()
            .graphicsLayer {
                val pose = lens.pose()
                val room = LENS_ROOM.toPx()
                renderEffect = if (pose.lift > 0f && size.minDimension > 0f) {
                    glass.effect(
                        Offset(room + pose.x * density, size.height / 2f),
                        Size(pose.width * density, pose.height * density),
                        density, pose.lift, pose.expansion, dark, around = true,
                    )
                } else {
                    null
                }
            }
            .drawBehind {
                val pose = lens.pose()
                val room = LENS_ROOM.toPx()
                val inner = Size(size.width - 2f * room, size.height - 2f * room)
                translate(room, room) {
                    // The scope's size is the whole stage's; the ground is told the control's.
                    drawContext.size = inner
                    ground(pose)
                    drawContext.size = Size(inner.width + 2f * room, inner.height + 2f * room)
                    val solid = if (glass.works) 1f - pose.lift else 1f
                    if (solid <= 0f) return@translate
                    // No glass to swell into: the thumb only leans out a little.
                    val swell = if (glass.works) 0f else 0.75f * pose.expansion
                    val lens = Size(
                        (pose.width - swell * 21f).coerceAtLeast(0f) * density,
                        (pose.height - swell * 14f).coerceAtLeast(0f) * density,
                    )
                    val at = Offset(pose.x * density - lens.width / 2f, (inner.height - lens.height) / 2f)
                    if (shadow) {
                        for (i in 1..4) {
                            val out = i * 0.8f * density
                            drawRoundRect(
                                Color.Black.copy(alpha = 0.025f * solid),
                                at + Offset(-out, -out + density),
                                Size(lens.width + 2f * out, lens.height + 2f * out),
                                CornerRadius(lens.height / 2f + out),
                            )
                        }
                    }
                    drawRoundRect(fill.copy(alpha = fill.alpha * solid), at, lens, CornerRadius(lens.minDimension / 2f))
                }
            },
    )
}

/** The room a lifted lens has round its control. */
internal val LENS_ROOM = 24.dp

private const val LENS_FIELD = """
uniform shader content;
uniform float4 lens;

float3 field(float2 p, float oval) {
    float2 halfSize = max(lens.zw, float2(0.5));
    float radius = min(halfSize.x, halfSize.y);
    float2 q = abs(p) - (halfSize - radius);
    float2 outside = max(q, float2(0.0));
    float reach = length(outside);
    float2 side = float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0);
    float2 normal = reach > 0.0001 ? outside / reach : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
    normal *= side;
    if (oval > 0.0) {
        float2 ellipse = float2(p.x, halfSize.x * p.y / halfSize.y);
        float far = length(ellipse);
        float2 mixed = mix(normal, far > 0.0001 ? ellipse / far : normal, oval);
        float len = length(mixed);
        normal = len > 0.0001 ? mixed / len : normal;
    }
    return float3(reach + min(max(q.x, q.y), 0.0) - radius, normal);
}

float bevel(float depth, float amount, float height) {
    float u = clamp(depth / max(height, 0.001), 0.0, 1.0);
    return amount * (1.0 - sqrt(max(0.0, u * (2.0 - u))));
}
"""

/** `look`: black, ring shadow, light, and whether the layer shows round the lens. */
private const val LENS_SHADER = LENS_FIELD + """
uniform float4 bend;
uniform float4 look;
uniform float density;
uniform float shadow;

float falloff(float z) {
    float x = abs(clamp(z, -2.0, 2.0));
    float t = 1.0 / (1.0 + 0.3275911 * x);
    float poly = ((((1.061405429 * t - 1.453152027) * t + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t;
    float e = 1.0 - poly * exp(-x * x);
    return clamp(0.5 - 0.5023498 * (z >= 0.0 ? e : -e), 0.0, 1.0);
}

half4 main(float2 coord) {
    float2 p = coord - lens.xy;
    float3 f = field(p, 0.0);
    float4 rest = float4(content.eval(coord)) * look.w;
    // On light a clear drop needs a little shadow round it to be seen.
    float dim = 1.0 - clamp((field(p - float2(0.0, 1.5 * density), 0.0).x + density) / (9.0 * density), 0.0, 1.0);
    dim = shadow * look.w * dim * dim;
    half4 around = half4(float4(rest.rgb * (1.0 - dim), rest.a * (1.0 - dim) + dim));
    float inside = clamp(0.5 - f.x, 0.0, 1.0);
    if (inside <= 0.0) return around;

    float2 q = p + bevel(-f.x, bend.x, bend.y) * f.yz;
    float3 g = field(q, 0.5);
    q += bevel(-g.x, bend.z, bend.w) * g.yz;
    float4 c = float4(content.eval(lens.xy + q));
    c = c * (1.0 - look.x) + look.x;

    float ring = field(p - float2(0.0, 8.0 * density), 0.0).x / (3.0 * density);
    float shade = look.y * clamp(falloff(ring * 0.7071) - falloff((ring + 1.3333) * 0.7071), 0.0, 1.0);
    c = float4(c.rgb * (1.0 - shade), c.a * (1.0 - shade) + shade);

    float depth = clamp(-f.x / density, 0.0, 1.0);
    float line = (depth < 1.0 ? 0.25 : 0.0) + 0.75 * (1.0 - depth);
    float light = look.z * line * clamp((abs(f.z) - 0.1736) / 0.8264, 0.0, 1.0);
    c = c * (1.0 - 0.45 * light) + 0.45 * light;
    return mix(around, half4(c), half(inside));
}"""

/** `bend`: two lenses, amount and height of each. `split`: how far the colours part, and how deep from the rim. */
private const val LENS_CONTENT_SHADER = LENS_FIELD + """
uniform float4 bend;
uniform float2 split;

// What the two lenses show at p, its colour not multiplied by its alpha.
float4 through(float2 p) {
    float3 f = field(p, 0.0);
    if (f.x > 0.5) return float4(0.0);
    float2 q = p + bevel(-f.x, bend.z, bend.w) * f.yz;
    float3 g = field(q, 0.5);
    float4 c = float4(content.eval(lens.xy + q + bevel(-g.x, bend.x, bend.y) * g.yz));
    return float4(c.rgb / max(c.a, 0.001), c.a);
}

half4 main(float2 coord) {
    float2 p = coord - lens.xy;
    float3 f = field(p, 0.0);
    float inside = clamp(0.5 - f.x, 0.0, 1.0);
    half4 around = content.eval(coord);
    if (inside <= 0.0) return around;
    float4 c = through(p);
    // The colours part in what the lenses already bent, as in the glass's own foreground.
    float apart = split.x * smoothstep(-split.y, 0.0, f.x);
    if (apart > 0.0) {
        float2 way = (float2(-f.z, f.y) * 0.9659 - f.yz * 0.2588) * apart;
        float4 a = through(p - way);
        float4 b = through(p - way * 0.5);
        float4 d = through(p + way * 0.5);
        float4 e = through(p + way);
        c = float4(
            0.35 * d.r + 0.65 * e.r,
            0.25 * b.g + 0.5 * c.g + 0.25 * d.g,
            0.65 * a.b + 0.35 * b.b,
            (a.a + b.a + c.a + d.a + e.a) * 0.2
        );
    }
    return mix(around, half4(float4(c.rgb * c.a, c.a)), half(inside));
}"""
