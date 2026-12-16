package com.music.bitchord.ui.screens.playereditor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val CardCorner = 14.dp
private val CardBorder = 1.5.dp

/** How a card stands while a panel is open: the one being edited is bright, the rest step back. */
internal enum class ZoneEmphasis { NORMAL, SELECTED, DIMMED }

/**
 * A tappable outline over one part of the preview: where it is ([rect], in the frame's pixels), what it is called, and,
 * dashed, that a setting has hidden it. It comes in on the spring the rest of the editor uses, [index] cards after the
 * first; a press fills it a little more and presses it in; [emphasis] brightens the card being edited and dims the rest.
 * The label sits on its top-left edge, or its bottom-left where [chipAtBottom] says the top is taken.
 */
@Composable
internal fun ZoneCard(
    rect: Rect,
    label: String,
    hidden: Boolean,
    hiddenLabel: String,
    onClick: () -> Unit,
    animate: Boolean,
    chipAtBottom: Boolean = false,
    chipCentered: Boolean = false,
    chipScale: Float = 1f,
    index: Int = 0,
    emphasis: ZoneEmphasis = ZoneEmphasis.NORMAL,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val spec = if (animate) spring<Float>(dampingRatio = 1f, stiffness = 300f) else snap()
    val scale = animateFloatAsState(if (pressed) 0.98f else 1f, spec, label = "zoneCardPress")
    val fill = animateFloatAsState(if (pressed) 0.16f else 0.08f, spec, label = "zoneCardFill")
    val outline = animateFloatAsState(
        when (emphasis) {
            ZoneEmphasis.NORMAL -> if (hidden) 0.28f else 0.55f
            ZoneEmphasis.SELECTED -> 1f
            ZoneEmphasis.DIMMED -> 0.25f
        },
        spec,
        label = "zoneCardOutline",
    )
    val dim = animateFloatAsState(if (emphasis == ZoneEmphasis.DIMMED) 0.5f else 1f, spec, label = "zoneCardDim")
    // In, one after another, when the cards first stand over the frame and when the screen changes.
    val appear = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (animate) {
            delay(140L + index * 70L)
            appear.animateTo(1f, spring(dampingRatio = 1f, stiffness = 300f))
        }
    }
    // The label shows only under the finger that presses the card: the panel that opens says the same at its head,
    // and a label left on the frame would sit over the player's own text.
    val chipAlpha = animateFloatAsState(
        if (pressed) 1f else 0f,
        if (animate) tween(300) else snap(),
        label = "zoneChip",
    )
    Box(
        Modifier
            .layout { measurable, _ ->
                val w = rect.width.roundToInt().coerceAtLeast(1)
                val h = rect.height.roundToInt().coerceAtLeast(1)
                val placeable = measurable.measure(Constraints.fixed(w, h))
                layout(w, h) { placeable.place(rect.left.roundToInt(), rect.top.roundToInt()) }
            }
            .graphicsLayer {
                val s = scale.value * (0.92f + 0.08f * appear.value)
                scaleX = s
                scaleY = s
                alpha = appear.value * dim.value
            }
            .drawBehind {
                val corner = CornerRadius(CardCorner.toPx())
                if (!hidden) drawRoundRect(Color.White.copy(alpha = fill.value), cornerRadius = corner)
                val stroke = CardBorder.toPx()
                drawRoundRect(
                    color = Color.White.copy(alpha = outline.value),
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke),
                    cornerRadius = corner,
                    style = Stroke(
                        width = stroke,
                        pathEffect = if (hidden) PathEffect.dashPathEffect(floatArrayOf(9.dp.toPx(), 6.dp.toPx())) else null,
                    ),
                )
            }
            .clickable(interactionSource = source, indication = null, onClick = onClick),
    ) {
        Chip(
            text = if (hidden) "$label · $hiddenLabel" else label,
            modifier = Modifier
                .align(if (chipCentered) Alignment.BottomCenter else if (chipAtBottom) Alignment.BottomStart else Alignment.TopStart)
                .graphicsLayer {
                    alpha = chipAlpha.value
                    // Kept at a readable size however far the frame is shrunk.
                    scaleX = chipScale
                    scaleY = chipScale
                    transformOrigin = TransformOrigin(if (chipCentered) 0.5f else 0f, if (chipAtBottom) 1f else 0.5f)
                },
            atBottom = chipAtBottom,
            centered = chipCentered,
        )
    }
}

/** The label on a card's edge: small, on a dark plate so it reads over any cover. */
@Composable
private fun BoxScope.Chip(text: String, modifier: Modifier, atBottom: Boolean, centered: Boolean) {
    Text(
        text = text,
        color = Color.White,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Clip,
        modifier = modifier
            .padding(start = if (centered) 0.dp else 10.dp, bottom = if (centered) 4.dp else if (atBottom) 8.dp else 0.dp)
            .layout { measurable, constraints ->
                // On the top edge it straddles it, half in and half out; at the bottom it sits inside. It is wider than
                // a narrow card when it has to be.
                val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0, maxWidth = Int.MAX_VALUE))
                val dy = if (atBottom) 0 else -(placeable.height / 2)
                layout(placeable.width, placeable.height) { placeable.place(IntOffset(0, dy)) }
            }
            .drawBehind {
                drawRoundRect(
                    Color.Black.copy(alpha = 0.55f),
                    cornerRadius = CornerRadius(size.height / 2),
                )
            }
            .padding(horizontal = 8.dp, vertical = 3.dp),
    )
}
