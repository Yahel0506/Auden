package com.music.bitchord.ui.components

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * UiUi's slider: a thin track and a white thumb that lifts into a drop of glass while it is held ([LiquidLens]). Pulled
 * past either end the track gives a little, longer and thinner; let go in a flick, the thumb carries on.
 *
 * [value] and what [onValueChange] gets run from 0 to 1. With [steps] stops between the ends only those are given, and the
 * thumb settles on one when it is let go.
 */
@Composable
fun LiquidSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    steps: Int = 0,
    enabled: Boolean = true,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    dark: Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f,
    inactiveColor: Color = if (dark) Color.White.copy(alpha = 0.1f) else Color.Black.copy(alpha = 0.1f),
) {
    val density = LocalDensity.current.density
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val haptics = rememberHaptics()
    val lens = rememberLiquidLens(small = true)
    var width by remember { mutableFloatStateOf(0f) }
    var held by remember { mutableStateOf(false) }
    val now by rememberUpdatedState(value.coerceIn(0f, 1f))
    val change by rememberUpdatedState(onValueChange)

    fun stop(at: Float): Float {
        val within = at.coerceIn(0f, 1f)
        return if (steps > 0) (within * (steps + 1)).roundToInt() / (steps + 1f) else within
    }
    fun place(at: Float): Float = SLIDER_THUMB.width / 2f + (width - SLIDER_THUMB.width) * (if (rtl) 1f - at else at)

    LaunchedEffect(now, width, held, rtl) {
        if (width > SLIDER_THUMB.width && !held) lens.moveTo(place(now), SLIDER_THUMB, 0.4f, 0.8f)
    }

    Box(
        modifier
            .fillMaxWidth()
            .height(34.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.5f }
            .onSizeChanged { width = it.width / density }
            .progressSemantics(now, 0f..1f, steps)
            .semantics {
                setProgress { to ->
                    if (enabled) change(stop(to))
                    enabled
                }
            }
            .onKeyEvent { event ->
                val way = when (event.key) {
                    Key.DirectionRight -> if (rtl) -1 else 1
                    Key.DirectionLeft -> if (rtl) 1 else -1
                    else -> 0
                }
                if (way == 0 || !enabled) return@onKeyEvent false
                if (event.type == KeyEventType.KeyDown) change(stop(now + way / (if (steps > 0) steps + 1f else 20f)))
                true
            }
            .focusable(enabled)
            .pointerInput(enabled, steps, rtl) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val span = width - SLIDER_THUMB.width
                    if (span <= 0f) return@awaitEachGesture
                    val onThumb = abs(down.position.x / density - place(now)) <= 24f
                    // The thumb answers at once; the rest of the track waits to see a tap or a drag, not a page scrolling.
                    if (onThumb) lens.lift()
                    val speed = VelocityTracker()
                    var dragging = false
                    var from = 0f
                    var anchor = 0f
                    var at = now
                    var given = now
                    fun give(to: Float) {
                        val next = stop(to)
                        if (next == given) return
                        given = next
                        change(next)
                        if (next == 0f || next == 1f) haptics.play(Haptic.Tick)
                    }
                    fun under(x: Float): Float {
                        val along = (x / density - SLIDER_THUMB.width / 2f) / span
                        return if (rtl) 1f - along else along
                    }
                    try {
                        while (true) {
                            val finger = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            speed.addPosition(finger.uptimeMillis, finger.position)
                            if (!dragging && finger.isConsumed) break
                            if (!finger.pressed) {
                                if (dragging) {
                                    finger.consume()
                                    val flick = speed.calculateVelocity().x / density * 0.099f
                                    if (abs(flick) >= 10f) give(at + flick / span * (if (rtl) -1f else 1f))
                                } else {
                                    lens.lift()
                                    give(under(finger.position.x))
                                }
                                break
                            }
                            val along = finger.position - down.position
                            if (!dragging) {
                                if (abs(along.x) > viewConfiguration.touchSlop && abs(along.x) > abs(along.y)) {
                                    dragging = true
                                    held = true
                                    lens.lift()
                                    anchor = finger.position.x
                                    from = if (onThumb) now else under(anchor)
                                } else if (abs(along.y) > viewConfiguration.touchSlop) {
                                    break
                                }
                            }
                            if (!dragging) continue
                            finger.consume()
                            at = from + (finger.position.x - anchor) / density / span * (if (rtl) -1f else 1f)
                            val within = at.coerceIn(0f, 1f)
                            val past = rubber((at - within) * span) * (if (rtl) -1f else 1f)
                            lens.moveTo(place(within) + past * THUMB_GOES, SLIDER_THUMB, 0.4f, 1f)
                            give(at)
                        }
                    } finally {
                        held = false
                        lens.drop()
                    }
                }
            },
    ) {
        LensStage(lens, control = false, fill = Color.White, dark = dark, shadow = true) { pose ->
            val whole = size.width / density
            val thumb = SLIDER_THUMB.width
            if (whole <= thumb) return@LensStage
            val within = pose.x.coerceIn(thumb / 2f, whole - thumb / 2f)
            val past = ((pose.x - within) / THUMB_GOES).coerceIn(-RUBBER_LIMIT, RUBBER_LIMIT)
            // Past an end: longer by 0.73 of it, gone along by 0.77, and down to 2 dp from 6.
            val long = whole + 0.73f * abs(past)
            val thick = 6f - 4f * abs(past) / RUBBER_LIMIT
            val left = (whole - long) / 2f + 0.77f * past
            val top = (size.height / density - thick) / 2f
            val round = CornerRadius(thick / 2f * density)
            drawRoundRect(inactiveColor, Offset(left, top) * density, Size(long, thick) * density, round)
            // The fill ends under the middle of the thumb, and in the last of the way runs on to the end of the track.
            val share = (within - thumb / 2f) / (whole - thumb)
            val lead = thumb / 2f * (minOf(share, 1f - share) / 0.02f).coerceIn(0f, 1f)
            val edge = left + lead + share * (long - 2f * lead)
            val start = if (rtl) edge else left
            val end = if (rtl) left + long else edge
            if (end - start > 0.01f) {
                drawRoundRect(activeColor, Offset(start, top) * density, Size(end - start, thick) * density, round)
            }
        }
    }
}

/** How far something held gives, in dp, for a finger [past] its end: less and less, and never the limit. */
fun rubber(past: Float): Float =
    if (past == 0f) 0f else sign(past) * RUBBER_LIMIT * (1f - 1f / (0.55f * abs(past) / RUBBER_LIMIT + 1f))

internal const val RUBBER_LIMIT = 12f

/** The thumb goes with the end of the track, which both moves along and grows. */
private const val THUMB_GOES = 1.135f

private val SLIDER_THUMB = Size(37f, 24f)
