package com.music.bitchord.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.ui.graphics.fadingEdges
import com.music.bitchord.ui.haptics.HapticsSettings
import com.music.bitchord.ui.player.PlayerSettings
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * UiUi's segmented control: a capsule in the tertiary fill and the selected segment a lighter one inside it, which lifts
 * into a drop of glass on its way to another ([LiquidLens]), the labels bending through it. Held, it can be dragged
 * along, and chooses where it is let go.
 *
 * Every "pick one of these" in the app — Settings' choices, a folder's Songs / Albums / Artists tabs, Search's sources
 * and its YouTube filters.
 *
 * Segments share the track evenly while every label fits its share, take what their labels need and split what is left
 * while the labels fit together, and past that keep their own widths and scroll, faded out at whichever edge has more
 * beyond it. The selection is kept in view. While it scrolls a drag is the scroll's.
 */
@Composable
fun PillSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    /** Segments shown but not offered: their labels dimmed, taps ignored. */
    disabled: Set<Int> = emptySet(),
) {
    if (options.isEmpty()) return
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val style = MaterialTheme.typography.labelMedium.copy(
        fontSize = 13.sp, lineHeight = 18.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Normal,
    )
    val chosen = style.copy(fontWeight = FontWeight.Medium)
    val measurer = rememberTextMeasurer()
    val dark = MaterialTheme.colorScheme.surface.luminance() <= 0.5f
    val trackColor = TRACK_FILL.copy(alpha = if (dark) 0.24f else 0.12f)
    val labelColor = if (dark) Color.White else Color.Black
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    val selected = selectedIndex.takeIf { it in options.indices }

    // Wider and taller than it is laid out, so that the lens can stand out of it even where the labels scroll and fade.
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val inset = with(density) { INSET.toPx() }
        val labelPadding = with(density) { LABEL_PADDING.toPx() }
        val viewport = constraints.maxWidth.toFloat()
        val natural = remember(options, chosen, measurer, density) {
            options.map { label ->
                measurer.measure(label, chosen, maxLines = 1, softWrap = false).size.width + labelPadding * 2f
            }
        }
        val tall = remember(chosen, measurer, density) {
            with(density) { max(32f, measurer.measure("A", chosen).size.height.toDp().value + 12f) }
        }
        val needed = natural.sum()
        val scrolls = needed > viewport
        val widths = when {
            scrolls -> natural
            natural.max() * options.size <= viewport -> List(options.size) { viewport / options.size }
            else -> natural.map { it + (viewport - needed) / options.size }
        }
        val starts = widths.runningFold(0f) { start, width -> start + width }
        val contentWidth = if (scrolls) needed else viewport

        val lens = rememberLiquidLens(small = false)
        /** The segment under the finger, while the lens is dragged; -1 when it is not. */
        var over by remember { mutableIntStateOf(-1) }
        /** The one a finger is on, that is not the selected one: its label dims. */
        var touched by remember { mutableIntStateOf(-1) }
        var settled by remember { mutableStateOf<Int?>(null) }
        var gestures by remember { mutableIntStateOf(0) }
        fun centre(index: Int): Float = (starts[index] + widths[index] / 2f) / density.density
        fun sizeOf(index: Int) = Size((widths[index] - 2f * inset) / density.density, tall - 2f * INSET.value)

        LaunchedEffect(selected, widths, gestures) {
            if (selected == null || over >= 0) return@LaunchedEffect
            val moved = settled != null && settled != selected
            if (moved) lens.lift()
            lens.moveTo(centre(selected), sizeOf(selected), 0.4f, 0.85f, animate = moved || gestures > 0)
            lens.drop()
            settled = selected
        }

        val scroll = rememberScrollState()
        // The selection centred, as far as the ends allow: there at once the
        // first time, slid there after.
        val shown = remember { booleanArrayOf(false) }
        LaunchedEffect(selected, natural, viewport) {
            if (!scrolls || selected == null) return@LaunchedEffect
            val max = snapshotFlow { scroll.maxValue }.first { it > 0 }
            val centred = (starts[selected] + widths[selected] / 2f - viewport / 2f).roundToInt().coerceIn(0, max)
            if (shown[0] && !reduceAnimation) scroll.animateScrollTo(centred) else scroll.scrollTo(centred)
            shown[0] = true
        }

        val pick by rememberUpdatedState { index: Int ->
            if (index != selected && index !in disabled) {
                if (HapticsSettings.enabled) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelect(index)
            }
        }
        val current by rememberUpdatedState(selected)
        val offered by rememberUpdatedState(disabled)
        val room = if (scrolls) LIFT_ROOM else 0.dp

        Box(
            Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = if (enabled) 1f else 0.5f }
                .height(tall.dp)
                .then(
                    if (scrolls) {
                        Modifier.drawBehind { drawRoundRect(trackColor, cornerRadius = CornerRadius(size.height / 2f)) }
                    } else {
                        Modifier
                    },
                )
                .outgrown(room)
                .then(
                    if (scrolls) {
                        // Out at whichever edge has more beyond it, deepening as
                        // that edge's overflow grows to a fade's width.
                        val fadePx = with(density) { EDGE_FADE.toPx() }
                        Modifier
                            .fadingEdges(
                                EDGE_FADE,
                                start = { scroll.value / fadePx },
                                end = { (scroll.maxValue - scroll.value) / fadePx },
                            )
                            .horizontalScroll(scroll)
                    } else {
                        Modifier
                    },
                ),
        ) {
            Box(
                Modifier
                    .padding(vertical = room)
                    .width(with(density) { contentWidth.toDp() })
                    .height(tall.dp)
                    .pointerInput(enabled, widths, scrolls) {
                        if (!enabled) return@pointerInput
                        // Watches until the lens is dragged; a tap is the segment's own.
                        awaitEachGesture {
                            fun at(x: Float) = widths.indices.last { it == 0 || x >= starts[it] }
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            val first = at(down.position.x)
                            if (first in offered) return@awaitEachGesture
                            val grabbed = first == current && !scrolls
                            if (grabbed) lens.lift() else if (first != current) touched = first
                            var dragging = false
                            var chosenOver = first
                            var release = false
                            try {
                                while (true) {
                                    val finger = awaitPointerEvent(PointerEventPass.Initial).changes
                                        .firstOrNull { it.id == down.id } ?: break
                                    if (!finger.pressed) {
                                        if (dragging) {
                                            finger.consume()
                                            release = true
                                        }
                                        break
                                    }
                                    val along = finger.position - down.position
                                    if (!dragging) {
                                        val slop = viewConfiguration.touchSlop
                                        if (abs(along.x) > slop && abs(along.x) > abs(along.y)) {
                                            if (!grabbed) break
                                            dragging = true
                                        } else if (abs(along.y) > slop) {
                                            break
                                        }
                                    }
                                    if (!dragging) continue
                                    finger.consume()
                                    val next = at(finger.position.x.coerceIn(0f, contentWidth))
                                    if (next !in offered) chosenOver = next
                                    over = chosenOver
                                    val free = centre(first) + along.x / this.density
                                    val held = free.coerceIn(centre(0), centre(widths.lastIndex))
                                    lens.moveTo(held + rubber(free - held), sizeOf(chosenOver), 0.2f, 0.85f)
                                }
                            } finally {
                                touched = -1
                                over = -1
                                if (release) pick(chosenOver)
                                lens.drop()
                                if (dragging) gestures++
                            }
                        }
                    },
            ) {
                if (selected != null) {
                    LensStage(
                        lens = lens,
                        control = true,
                        fill = if (dark) DARK_PILL else Color.White,
                        dark = dark,
                    ) {
                        // The lens bends the track's edge where it stands over it.
                        if (!scrolls) drawRoundRect(trackColor, cornerRadius = CornerRadius(size.height / 2f))
                    }
                } else if (!scrolls) {
                    Box(
                        Modifier.matchParentSize().drawBehind {
                            drawRoundRect(trackColor, cornerRadius = CornerRadius(size.height / 2f))
                        },
                    )
                }
                val through = remember { LensContent() }
                Box(
                    Modifier
                        .matchParentSize()
                        .lensRoom()
                        .graphicsLayer {
                            val pose = lens.pose()
                            renderEffect = if (selected != null && pose.lift > 0f && size.minDimension > 0f) {
                                through.effect(
                                    Offset(LENS_ROOM.toPx() + pose.x * this.density, size.height / 2f),
                                    Size(pose.width * this.density, pose.height * this.density),
                                    this.density, pose.lift,
                                )
                            } else {
                                null
                            }
                        }
                        .padding(LENS_ROOM),
                ) {
                    options.forEachIndexed { index, label ->
                        val lit = if (over >= 0) index == over else index == selected
                        val shade by animateFloatAsState(
                            if (index == touched) (if (dark) 0.4f else 0.2f) else 1f,
                            tween(HIGHLIGHT_MS),
                            label = "segmentTouched",
                        )
                        Box(
                            modifier = Modifier
                                .atX(starts[index])
                                .width(with(density) { widths[index].toDp() })
                                .height(tall.dp)
                                .semantics { this.selected = index == selected }
                                .clickable(
                                    enabled = enabled && index !in disabled,
                                    role = Role.Tab,
                                    interactionSource = null,
                                    indication = null,
                                ) { pick(index) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = label,
                                style = if (lit) chosen else style,
                                color = if (index in disabled) labelColor.copy(alpha = DISABLED_LABEL_ALPHA) else labelColor,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.graphicsLayer { alpha = shade },
                            )
                        }
                    }
                }
            }
        }
    }
}

/** Placed [x] pixels along. */
private fun Modifier.atX(x: Float): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(placeable.width, placeable.height) { placeable.place(IntOffset(x.roundToInt(), 0)) }
}

/** Laid out as it was, but [by] taller above and below, for what is clipped to its bounds. */
private fun Modifier.outgrown(by: androidx.compose.ui.unit.Dp): Modifier = layout { measurable, constraints ->
    val room = by.roundToPx()
    val placeable = measurable.measure(
        constraints.copy(minHeight = constraints.minHeight + 2 * room, maxHeight = constraints.maxHeight + 2 * room),
    )
    layout(placeable.width, placeable.height - 2 * room) { placeable.place(0, -room) }
}

/** Apple's tertiary fill: a grey at a quarter on dark and an eighth on light. */
private val TRACK_FILL = Color(0xFF767680)

/** The selected segment on dark, the secondary label at UiUi's strength; on light it is white. */
private val DARK_PILL = Color(red = 235, green = 235, blue = 245, alpha = 77)

private val INSET = 2.dp
/** Air either side of a label. */
private val LABEL_PADDING = 9.dp
private val EDGE_FADE = 28.dp
private val LIFT_ROOM = 12.dp
private const val HIGHLIGHT_MS = 470
private const val DISABLED_LABEL_ALPHA = 0.3f
