package com.music.bitchord.ui.player

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.ui.components.LensShader
import com.music.bitchord.ui.components.lensShader
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/*
 * The DJ's look, after Spotify's: nothing on the page but one clean ring that moves with the voice, on the
 * same moving mesh the player uses for artwork.
 */

/**
 * The DJ's colours for the player's mesh: soft hues that the mesh then lifts into something rich. One
 * palette after another, so the page is never at rest.
 */
val DjMeshPalettes: List<MeshPalette> = listOf(
    MeshPalette(listOf(Color(0xFFFF8FC4), Color(0xFFFFB27A), Color(0xFFA98BFF), Color(0xFF6FC8FF))),
    MeshPalette(listOf(Color(0xFFA98BFF), Color(0xFF6FC8FF), Color(0xFF6FE3C0), Color(0xFFFF8FC4))),
    MeshPalette(listOf(Color(0xFF6FE3C0), Color(0xFFFFD86B), Color(0xFFFF8FA9), Color(0xFFD28BFF))),
    MeshPalette(listOf(Color(0xFF6FC8FF), Color(0xFF8FA6FF), Color(0xFFFF7FB8), Color(0xFFFFB27A))),
)

/**
 * Seconds, for as long as it is composed and [running]; read it in a draw block, never in composition, so
 * the frame it advances on invalidates the drawing and nothing else. Held still by "reduce animation", and, on a page that
 * [yields], for as long as something moves over it ([AmbientMotion]).
 */
@Composable
internal fun rememberDjClock(running: Boolean = true, yields: Boolean = false): State<Float> {
    val reduce by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val seconds = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(running, reduce, yields) {
        if (!running || reduce) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (isActive) {
            val now = withFrameNanos { it }
            if (!yields || !AmbientMotion.waits) seconds.floatValue += (now - last) / 1_000_000_000f
            last = now
        }
    }
    return seconds
}

/**
 * The loudness of the voice at the playhead, 0 to 1, eased: it rises fast with the voice and falls away
 * gently, and while [loading] it breathes slowly so the wait is not a still face. Read as a [State].
 */
@Composable
internal fun rememberVoiceLevel(
    envelope: FloatArray,
    positionMs: () -> Long,
    durationMs: Long,
    isPlaying: Boolean,
    loading: Boolean,
): State<Float> {
    val level = remember { mutableFloatStateOf(0f) }
    val env = rememberUpdatedState(envelope)
    val playing = rememberUpdatedState(isPlaying)
    val busy = rememberUpdatedState(loading)
    val duration = rememberUpdatedState(durationMs)
    val position = rememberUpdatedState(positionMs)
    val clock = rememberDjClock()
    LaunchedEffect(Unit) {
        while (isActive) {
            withFrameNanos { }
            val e = env.value
            val t = clock.value
            val target = when {
                busy.value -> 0.14f + 0.08f * sin(t * 2.2f)
                !playing.value || e.isEmpty() || duration.value <= 0 -> 0f
                else -> {
                    val at = (position.value().toFloat() / duration.value * e.size).toInt().coerceIn(0, e.size - 1)
                    var sum = 0f
                    var n = 0
                    for (i in (at - 1)..(at + 2)) if (i in e.indices) { sum += e[i]; n++ }
                    if (n == 0) 0f else sum / n
                }
            }
            val rate = if (target > level.floatValue) 0.4f else 0.14f
            level.floatValue += (target - level.floatValue) * rate
        }
    }
    return level
}

private const val RING_POINTS = 140

/** The sines and cosines of the ring's angles, which never change; built once. */
private object RingTable {
    val c1 = FloatArray(RING_POINTS + 1); val s1 = FloatArray(RING_POINTS + 1)
    val c2 = FloatArray(RING_POINTS + 1); val s2 = FloatArray(RING_POINTS + 1)
    val c3 = FloatArray(RING_POINTS + 1); val s3 = FloatArray(RING_POINTS + 1)
    val c4 = FloatArray(RING_POINTS + 1); val s4 = FloatArray(RING_POINTS + 1)
    val c5 = FloatArray(RING_POINTS + 1); val s5 = FloatArray(RING_POINTS + 1)
    init {
        for (i in 0..RING_POINTS) {
            val a = 2f * PI.toFloat() * i / RING_POINTS
            c1[i] = cos(a); s1[i] = sin(a)
            c2[i] = cos(2 * a); s2[i] = sin(2 * a)
            c3[i] = cos(3 * a); s3[i] = sin(3 * a)
            c4[i] = cos(4 * a); s4[i] = sin(4 * a)
            c5[i] = cos(5 * a); s5[i] = sin(5 * a)
        }
    }
}

private val RingEchoes = listOf(
    Triple(0.34f, Color(0xFF6EC8FF), 0.42f),
    Triple(0.20f, Color(0xFFFF8FC4), 0.52f),
    Triple(0.09f, Color(0xFF6FE3C0), 0.62f),
)

/**
 * The DJ's voice as a ring: one thick, clean loop that wobbles as the voice rises, with echoes of itself
 * trailing behind in other colours, as in Spotify's DJ, but lit rather than flat — a white ring with a sweep
 * of pastel through it, over the moving mesh. At rest it breathes; [level] (0 to 1) is how far it is pushed
 * out of round. With [talking] it speaks on its own, for where there is no voice to follow (the card on Home). On a page
 * that [yields] it holds still while something moves over it.
 *
 * Worked out by the GPU, point by point. As outlines, which is how it is drawn where there are no shaders, a new shape every
 * frame is five masks filled in by the processor and sent over on every frame.
 */
@Composable
fun DjRing(
    level: () -> Float, modifier: Modifier = Modifier, running: Boolean = true, talking: Boolean = false, yields: Boolean = false,
) {
    val clock = rememberDjClock(running, yields)
    val shader = remember { lensShader(RING_SHADER) }
    Canvas(modifier) {
        val t = clock.value
        val l = if (talking) {
            // Something like speech: bursts and pauses, never a steady wave.
            (0.14f + 0.6f * abs(sin(t * 2.7f) * sin(t * 1.1f + 0.6f))).coerceIn(0f, 1f)
        } else {
            level().coerceIn(0f, 1f)
        }
        val s = min(size.width, size.height)
        val c = Offset(size.width / 2f, size.height / 2f)
        val radius = s * 0.30f * (1f + 0.03f * l + 0.012f * sin(t * 1.4f))
        val stroke = s * 0.062f
        val push = 0.035f + 0.19f * l

        if (shader != null) {
            shader.set("center", c.x, c.y)
            shader.set("ring", radius, push, stroke)
            val turn = t * 22f * PI.toFloat() / 180f
            shader.set("turn", cos(turn), sin(turn))
            shader.setRing("main", t)
            RingEchoes.forEachIndexed { i, (lag, color, alpha) ->
                val drift = drift(t, lag, l, s)
                shader.setRing(ECHO[i], t - lag)
                shader.set(DRIFT[i], drift.x, drift.y)
                shader.set(COLOUR[i], color.red, color.green, color.blue, alpha)
            }
            // The ring at its widest stands out of the box a little.
            val room = s * 0.1f
            drawRect(shader.brush, Offset(-room, -room), Size(size.width + 2 * room, size.height + 2 * room))
            return@Canvas
        }

        fun ring(time: Float): Path {
            val path = Path()
            // The wobble is four sines of (k * angle + phase); sin(x + p) = sin x cos p + cos x sin p, so the
            // sines of the angles come from a table and only the four phases are worked out per ring.
            val p2 = 0.9f * time + 0.3f
            val p3 = -1.3f * time + 1.1f
            val p4 = 1.7f * time + 2.0f
            val p5 = -2.3f * time
            val a2 = 0.55f * cos(p2); val b2 = 0.55f * sin(p2)
            val a3 = 0.32f * cos(p3); val b3 = 0.32f * sin(p3)
            val a4 = 0.22f * cos(p4); val b4 = 0.22f * sin(p4)
            val a5 = 0.13f * cos(p5); val b5 = 0.13f * sin(p5)
            val t = RingTable
            for (i in 0..RING_POINTS) {
                val wobble = a2 * t.s2[i] + b2 * t.c2[i] + a3 * t.s3[i] + b3 * t.c3[i] +
                    a4 * t.s4[i] + b4 * t.c4[i] + a5 * t.s5[i] + b5 * t.c5[i]
                val r = radius * (1f + push * wobble)
                val x = c.x + r * t.c1[i]
                val y = c.y + r * t.s1[i]
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            return path
        }

        // The echoes: the same ring a moment ago, a little off to one side, each in its own colour.
        for ((lag, color, alpha) in RingEchoes) {
            val drift = drift(t, lag, l, s)
            translate(drift.x, drift.y) {
                drawPath(ring(t - lag), color.copy(alpha = alpha), style = Stroke(stroke * 0.96f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        val main = ring(t)
        // A soft glow under the ring, then the ring itself with colour moving round it.
        drawPath(main, Color.White.copy(alpha = 0.16f), style = Stroke(stroke * 2.1f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        rotate(degrees = t * 22f, pivot = c) {
            drawPath(
                main,
                brush = Brush.sweepGradient(
                    listOf(Color.White, Color(0xFFFFD6EC), Color.White, Color(0xFFD3E8FF), Color.White),
                    center = c,
                ),
                style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
        }
    }
}

/** How far off the ring an echo of it, [lag] behind, is at [t]. */
private fun drift(t: Float, lag: Float, level: Float, side: Float) =
    Offset(cos(t * 0.7f + lag * 3f), sin(t * 0.55f + lag * 5f)) * (side * 0.045f * (0.4f + level) * (lag / 0.34f))

private val ECHO = listOf("echo0", "echo1", "echo2")
private val DRIFT = listOf("drift0", "drift1", "drift2")
private val COLOUR = listOf("colour0", "colour1", "colour2")

/** The four waves of the ring at [time], each as how much of the sine and of the cosine of its angle is in it. */
private fun LensShader.setRing(name: String, time: Float) {
    val p2 = 0.9f * time + 0.3f
    val p3 = -1.3f * time + 1.1f
    val p4 = 1.7f * time + 2.0f
    val p5 = -2.3f * time
    set("${name}Sin", 0.55f * cos(p2), 0.32f * cos(p3), 0.22f * cos(p4), 0.13f * cos(p5))
    set("${name}Cos", 0.55f * sin(p2), 0.32f * sin(p3), 0.22f * sin(p4), 0.13f * sin(p5))
}

/** The ring, its echoes and its glow, by how far each point is from the line they run along. */
internal const val RING_SHADER = """
uniform float2 center;
uniform float3 ring; // how far out it runs, how far it is pushed out of round, how thick it is
uniform float2 turn;
uniform float4 mainSin; uniform float4 mainCos;
uniform float4 echo0Sin; uniform float4 echo0Cos; uniform float2 drift0; uniform float4 colour0;
uniform float4 echo1Sin; uniform float4 echo1Cos; uniform float2 drift1; uniform float4 colour1;
uniform float4 echo2Sin; uniform float4 echo2Cos; uniform float2 drift2; uniform float4 colour2;

// How far p is from the line whose waves these are.
float away(float2 p, float4 sines, float4 cosines) {
    float len = max(length(p), 0.001);
    float2 a1 = p / len;
    float2 a2 = float2(a1.x * a1.x - a1.y * a1.y, 2.0 * a1.x * a1.y);
    float2 a3 = float2(a2.x * a1.x - a2.y * a1.y, a2.y * a1.x + a2.x * a1.y);
    float2 a4 = float2(a2.x * a2.x - a2.y * a2.y, 2.0 * a2.x * a2.y);
    float2 a5 = float2(a4.x * a1.x - a4.y * a1.y, a4.y * a1.x + a4.x * a1.y);
    float4 s = float4(a2.y, a3.y, a4.y, a5.y);
    float4 c = float4(a2.x, a3.x, a4.x, a5.x);
    float r = ring.x * (1.0 + ring.y * (dot(sines, s) + dot(cosines, c)));
    float slope = ring.x * ring.y * dot(float4(2.0, 3.0, 4.0, 5.0), sines * c - cosines * s) / r;
    return abs(len - r) / sqrt(1.0 + slope * slope);
}

float4 over(float4 under, float3 colour, float a) {
    return float4(colour * a, a) + under * (1.0 - a);
}

float inside(float reach, float d) { return clamp(reach - d + 0.5, 0.0, 1.0); }

half4 main(float2 coord) {
    float2 p = coord - center;
    float len = length(p);
    // Nothing reaches the middle, nor far outside.
    float loose = ring.x * ring.y * 1.22 + ring.z * 2.0;
    if (abs(len - ring.x) > loose) return half4(0.0);
    float half_ = ring.z * 0.48;
    float4 c = float4(0.0);
    c = over(c, colour0.rgb, colour0.a * inside(half_, away(p - drift0, echo0Sin, echo0Cos)));
    c = over(c, colour1.rgb, colour1.a * inside(half_, away(p - drift1, echo1Sin, echo1Cos)));
    c = over(c, colour2.rgb, colour2.a * inside(half_, away(p - drift2, echo2Sin, echo2Cos)));
    c = over(c, float3(1.0), 0.16 * inside(ring.z * 1.05, away(p, mainSin, mainCos)));
    float2 q = float2(p.x * turn.x + p.y * turn.y, p.y * turn.x - p.x * turn.y);
    float a = inside(ring.z * 0.5, away(q, mainSin, mainCos));
    if (a > 0.0) {
        // White to pink, to white, to blue and back, round from the right.
        float round_ = fract(atan(q.y, q.x) / 6.2831853) * 4.0;
        float pastel = 1.0 - abs(fract(round_ * 0.5) * 2.0 - 1.0);
        float3 tone = round_ < 2.0 ? float3(1.0, 0.8392157, 0.9254902) : float3(0.827451, 0.9098039, 1.0);
        c = over(c, mix(float3(1.0), tone, pastel), a);
    }
    return half4(c);
}"""
