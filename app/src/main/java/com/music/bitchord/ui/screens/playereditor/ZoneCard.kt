package com.music.bitchord.ui.screens.playereditor

import androidx.compose.animation.core.snap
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
import kotlin.math.roundToInt

private val CardCorner = 14.dp
private val CardBorder = 1.5.dp

/**
 * A tappable outline over one part of the preview: where it is ([rect], in the frame's pixels), what it is called, and,
 * dashed, that a setting has hidden it. A press fills it a little more and presses it in, on the spring the rest of the
 * app uses. The label sits on its top-left edge, or its bottom-left where [chipAtBottom] says the top is taken.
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
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.98f else 1f,
        animationSpec = if (animate) spring(dampingRatio = 1f, stiffness = 300f) else snap(),
        label = "zoneCardPress",
    )
    val fill by animateFloatAsState(
        targetValue = if (pressed) 0.16f else 0.08f,
        animationSpec = if (animate) spring(dampingRatio = 1f, stiffness = 300f) else snap(),
        label = "zoneCardFill",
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
                scaleX = scale
                scaleY = scale
            }
            .drawBehind {
                val corner = CornerRadius(CardCorner.toPx())
                drawRoundRect(Color.White.copy(alpha = fill), cornerRadius = corner)
                val stroke = CardBorder.toPx()
                drawRoundRect(
                    color = Color.White.copy(alpha = if (hidden) 0.45f else 0.55f),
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
            modifier = Modifier.align(if (chipAtBottom) Alignment.BottomStart else Alignment.TopStart),
            atBottom = chipAtBottom,
        )
    }
}

/** The label on a card's edge: small, on a dark plate so it reads over any cover. */
@Composable
private fun BoxScope.Chip(text: String, modifier: Modifier, atBottom: Boolean) {
    Text(
        text = text,
        color = Color.White,
        fontSize = 10.5.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Clip,
        modifier = modifier
            .padding(start = 10.dp, bottom = if (atBottom) 8.dp else 0.dp)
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
