package com.music.bitchord.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import kotlin.math.abs

/**
 * UiUi's switch: a capsule whose colour washes in from the side it is turned on from, and a white thumb that lifts into a
 * drop of glass while it is held ([LiquidLens]), follows the finger, and turns the switch once it has gone far enough.
 *
 * It takes Material3's `Switch` call shape so a settings row adopts it by name alone. [thumbContent] and [colors] are
 * accepted and ignored: on is the app's accent, where iOS has its green.
 *
 * A null [onCheckedChange] makes it a read-out, the way M3's does: the row around it owns the tap. However it is flipped,
 * the thumb lifts for the trip.
 *
 * Interactive, it takes up M3's 48dp touch target around the drawn capsule, as M3's does. The settings rows were spaced
 * around that height — a sub-row has no top padding of its own — and without it they close up on each other.
 *
 * It buzzes when [checked] flips rather than when it is tapped: most rows also toggle from their own `onClick`, which
 * never passes through here, and the value changing is the one thing every path has in common.
 */
@Composable
fun IosSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") thumbContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") colors: SwitchColors? = null,
    /** The track while off, where the theme's grey does not read (on a dark stage). */
    offTrack: Color? = null,
    /** False where the row around it already dims a disabled switch. */
    dimWhenDisabled: Boolean = true,
) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val ltr = LocalLayoutDirection.current == LayoutDirection.Ltr
    // The app's accent, where iOS has its green.
    val accent = accentColor()
    val off = offTrack ?: if (dark) Color(0x4DEBEBF5) else Color(0x4D3C3C43)
    val wash by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        // Responses of 0.68 and 0.4 seconds, without a bounce.
        animationSpec = spring(dampingRatio = 1f, stiffness = if (checked) 85f else 247f),
        label = "iosSwitchWash",
    )
    val lens = rememberLiquidLens(small = true)
    // Placed before the first frame is drawn: left to the effect below, a switch just composed (the account sheet's, which
    // is built anew when a screen is stacked on it) shows a frame without its thumb.
    remember(lens) { lens.moveTo(thumbAt(checked, ltr), THUMB, THUMB_PACE, 1f) }
    var held by remember { mutableStateOf(false) }

    val haptics = rememberHaptics()
    // Skips the first run, so a switch scrolling into view stays quiet.
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(checked) {
        if (settled) {
            haptics.play(if (checked) Haptic.ToggleOn else Haptic.ToggleOff)
            if (!held) {
                lens.lift()
                lens.drop()
            }
        }
        settled = true
    }
    LaunchedEffect(checked, held, ltr) {
        if (!held) lens.moveTo(thumbAt(checked, ltr), THUMB, THUMB_PACE, 1f)
    }

    val now by rememberUpdatedState(checked)
    val change by rememberUpdatedState(onCheckedChange)
    Box(
        modifier = modifier
            .graphicsLayer { alpha = if (enabled || !dimWhenDisabled) 1f else 0.5f }
            .then(
                if (onCheckedChange != null) {
                    Modifier
                        .minimumInteractiveComponentSize()
                        .pointerInput(enabled, ltr) {
                            if (!enabled) return@pointerInput
                            // Ahead of the tap below: a finger that goes along the switch is a drag, and the tap is off.
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                held = true
                                lens.lift()
                                val from = thumbAt(now, ltr)
                                var on = now
                                var zero = down.position.x
                                var dragging = false
                                try {
                                    while (true) {
                                        val finger = awaitPointerEvent(PointerEventPass.Initial).changes
                                            .firstOrNull { it.id == down.id } ?: break
                                        if (!finger.pressed) {
                                            if (dragging) finger.consume()
                                            break
                                        }
                                        val along = finger.position - down.position
                                        if (!dragging) {
                                            if (abs(along.x) > viewConfiguration.touchSlop && abs(along.x) > abs(along.y)) {
                                                dragging = true
                                            } else if (abs(along.y) > viewConfiguration.touchSlop) {
                                                break
                                            }
                                        }
                                        if (!dragging) continue
                                        finger.consume()
                                        lens.moveTo(dragged(from + along.x / density), THUMB, THUMB_PACE, 1f)
                                        val gone = (finger.position.x - zero) / density * (if (on == ltr) -1f else 1f)
                                        if (gone > TURNS_AT) {
                                            on = !on
                                            zero = finger.position.x
                                            change?.invoke(on)
                                        }
                                    }
                                } finally {
                                    held = false
                                    lens.drop()
                                }
                            }
                        }
                        .toggleable(
                            value = checked,
                            enabled = enabled,
                            interactionSource = null,
                            indication = null,
                            role = Role.Switch,
                            onValueChange = onCheckedChange,
                        )
                } else {
                    Modifier
                },
            )
            .size(TrackWidth, TrackHeight),
    ) {
        LensStage(
            lens = lens,
            control = false,
            // A white accent leaves a white track, where a white thumb would vanish.
            fill = if (checked && accent.luminance() > 0.8f) Color(0xFF2C2C2E) else Color.White,
            dark = dark,
        ) {
            val round = CornerRadius(size.height / 2f)
            val on = wash
            if (on < 1f) drawRoundRect(off, cornerRadius = round)
            if (on > 0f) {
                // In from the side the thumb leaves, with a soft front.
                val soft = size.width * 0.6f
                val front = on * (size.width + soft)
                val stops = arrayOf(0f to accent, 1f to accent.copy(alpha = 0f))
                val brush = if (ltr) {
                    Brush.horizontalGradient(*stops, startX = front - soft, endX = front)
                } else {
                    Brush.horizontalGradient(*stops, startX = size.width - front + soft, endX = size.width - front)
                }
                if (on >= 0.999f) drawRoundRect(accent, cornerRadius = round) else drawRoundRect(brush, Offset.Zero, size, round)
            }
        }
    }
}

private fun thumbAt(on: Boolean, ltr: Boolean): Float = if (on == ltr) THUMB_LAST else THUMB_FIRST

/** With the finger between the two ends, and giving less and less past them. */
private fun dragged(x: Float): Float {
    val within = x.coerceIn(THUMB_FIRST, THUMB_LAST)
    return within + rubber(x - within)
}

private val TrackWidth = 63.dp
private val TrackHeight = 28.dp
private val THUMB = Size(37f, 24f)
private const val THUMB_FIRST = 20.5f
private const val THUMB_LAST = 42.5f
private const val THUMB_PACE = 0.3f

/** How far a finger goes, in dp, to turn the switch without letting go. */
private const val TURNS_AT = 25f
