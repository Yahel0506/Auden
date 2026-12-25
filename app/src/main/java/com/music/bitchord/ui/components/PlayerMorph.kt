package com.music.bitchord.ui.components

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.music.bitchord.ui.player.PlayerDock
import kotlin.math.roundToInt

/*
 * The mini player's surface becoming the player. There is one card ([PlayerDock.morphCard]) and two things drawn in
 * it, each in its own window: the mini player's own material, stretched to it here, and over that the player, clipped
 * to the very same outline, whose colours come up through the material until they are all there is.
 */

/** How much of the morph the bar's lines last: while the card is still about the bar's size. */
private const val LINES_SPAN = 0.14f

/**
 * How much of the morph the stretched material lasts under the player: until the player over it is opaque (its fade in
 * NowPlayingScreen, 0.02 + 0.4). Whole until then, so the card is never see-through; undrawn after, as nobody sees it.
 */
private const val MATERIAL_SPAN = 0.42f

/** How soon the transport is gone. */
private const val TRANSPORT_SPAN = 0.25f

/** How soon a pressed bar's swell and light are gone from the card. */
private const val PRESS_SPAN = 0.12f

private fun smooth(x: Float) = x * x * (3f - 2f * x)

private fun gone(t: Float, span: Float): Float = smooth((t / span).coerceIn(0f, 1f))

/** The mini player's shape: its pill at rest, and in the morph the card's corner. */
@Composable
internal fun rememberMorphShape(dock: PlayerDock?): CornerBasedShape = remember(dock) {
    MorphingSquirclePillShape(
        object : CornerSize {
            override fun toPx(shapeSize: Size, density: Density): Float {
                val half = shapeSize.minDimension / 2f
                if (dock == null || dock.morphCard() == null) return half
                return dock.morphCorner().coerceAtMost(half)
            }
        },
    )
}

/** Whether the player has covered the card, so the material under it need not be drawn. */
@Composable
internal fun rememberMorphCovered(dock: PlayerDock?): State<Boolean> = remember(dock) {
    derivedStateOf { dock != null && dock.openFraction() >= MATERIAL_SPAN && dock.morphCard() != null }
}

/** The card in the pixels of the mini player's own surface, [width] wide, whatever that is scaled by on screen. */
private fun PlayerDock.localCard(width: Float): Rect? {
    val card = morphCard() ?: return null
    val bar = miniContainerOnScreen() ?: return null
    val scale = (bar.width / width).takeIf { it > 0f } ?: return null
    return Rect((card.topLeft - bar.topLeft) / scale, card.size / scale)
}

/** Sized and placed to the morph's card while there is one; as laid out otherwise. */
internal fun Modifier.morphStretch(dock: PlayerDock?, covered: Boolean): Modifier =
    if (dock == null) this else layout { measurable, constraints ->
        if (covered) return@layout layout(constraints.maxWidth, constraints.maxHeight) {}
        val card = dock.localCard(constraints.maxWidth.toFloat())
        if (card == null) {
            val placeable = measurable.measure(constraints)
            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        } else {
            val placeable = measurable.measure(
                Constraints.fixed(card.width.roundToInt().coerceAtLeast(1), card.height.roundToInt().coerceAtLeast(1)),
            )
            layout(constraints.maxWidth, constraints.maxHeight) {
                placeable.place(card.left.roundToInt(), card.top.roundToInt())
            }
        }
    }

/** The mini player's title and artist in the morph: they ride the card's top edge and give way to the player. */
internal fun Modifier.morphLines(dock: PlayerDock?): Modifier = if (dock == null) this else graphicsLayer {
    if (dock.morphCard() != null) {
        alpha = 1f - gone(dock.openFraction(), LINES_SPAN)
        translationY = dock.rise()
    }
}

/** The same for its buttons, which last a little longer. */
internal fun Modifier.morphTransport(dock: PlayerDock?): Modifier = if (dock == null) this else graphicsLayer {
    if (dock.morphCard() != null) {
        alpha = (1f - dock.openFraction() / TRANSPORT_SPAN).coerceIn(0f, 1f)
        translationY = dock.rise()
    }
}

/** How far the card's top stands above the mini player's, this frame. */
private fun PlayerDock.rise(): Float {
    val card = morphCard() ?: return 0f
    val bar = miniContainerOnScreen() ?: return 0f
    return card.top - bar.top
}

/** A pressed mini player opening: its light is on the card, wherever that is, and goes with its swell. */
internal class MorphPress(private val dock: PlayerDock) {
    /** 1 while the bar is a bar, 0 once it is on its way. */
    fun share(): Float = if (dock.morphCard() == null) 1f else 1f - gone(dock.openFraction(), PRESS_SPAN)

    fun path(size: Size, density: Density, direction: LayoutDirection): Path? =
        dock.localCard(size.width)?.let { morphPath(it, dock.morphCorner(), density, direction) }
}

@Composable
internal fun rememberMorphPress(dock: PlayerDock?): MorphPress? = remember(dock) { dock?.let(::MorphPress) }

/** The outline of [card] with corners of [corner] px: the one both the material and the player are cut to. */
fun morphPath(card: Rect, corner: Float, density: Density, direction: LayoutDirection): Path =
    MorphingSquirclePillShape(CornerSize(corner)).createOutline(card.size, direction, density).asPath()
        .apply { translate(card.topLeft) }

/** A path of its own, whatever kind of outline this is. */
internal fun Outline.asPath(): Path = Path().also { path ->
    when (this) {
        is Outline.Rectangle -> path.addRect(rect)
        is Outline.Rounded -> path.addRoundRect(roundRect)
        is Outline.Generic -> path.addPath(this.path, Offset.Zero)
    }
}
