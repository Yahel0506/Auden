package com.music.bitchord.ui.components

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.LayoutDirection

/**
 * A pill cut with Apple's continuous corner, fully rounded: each end keeps its true round tip, and the curve eases
 * into the long edges through a curvature ramp (see [ContinuousCornerShape]) instead of meeting them with a jump
 * from a circle's curvature to none. That jump is what a circular-arc capsule shows as a hard shoulder; the ramp is
 * G2. [smoothing] is how much of each corner's turn goes to the ramp — Figma's 100% is the most there is.
 *
 * A [CornerBasedShape] of half the height, so the backdrop's lens, which reads corner radii off one, takes it for the
 * capsule it resembles.
 */
class SquirclePillShape(val smoothing: Float = SQUIRCLE_PILL_SMOOTHING) :
    CornerBasedShape(CornerSize(50), CornerSize(50), CornerSize(50), CornerSize(50)) {

    private val corners = ContinuousCornerShape(50, smoothing)

    /** Always fully rounded, whatever corners are asked for. */
    override fun copy(
        topStart: CornerSize,
        topEnd: CornerSize,
        bottomEnd: CornerSize,
        bottomStart: CornerSize,
    ): CornerBasedShape = SquirclePillShape(smoothing)

    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline {
        val r = size.minDimension / 2f
        if (r <= 0f) return Outline.Rectangle(size.toRect())
        return corners.createOutline(size, r, r, r, r, layoutDirection)
    }

    override fun equals(other: Any?): Boolean = other is SquirclePillShape && other.smoothing == smoothing

    override fun hashCode(): Int = smoothing.hashCode()

    override fun toString(): String = "SquirclePillShape(smoothing = $smoothing)"
}

/** How much of each end's turn is spent on the curvature ramp: 0 is a plain capsule, 1 the most Apple's corner has. */
const val SQUIRCLE_PILL_SMOOTHING = 0.82f

/** How many times its corner a card's half height is by the time the corner's own curve no longer tells. */
private const val PLAIN_CORNER_FROM = 1.6f

/**
 * The squircle pill while the corners are the full half-height, and a continuous rounded rectangle of the corner
 * given once they are less — the mini player's own, which opens into the player and back.
 */
class MorphingSquirclePillShape(
    private val corner: CornerSize,
) : CornerBasedShape(corner, corner, corner, corner) {
    private val pill = SquirclePillShape()

    override fun copy(
        topStart: CornerSize,
        topEnd: CornerSize,
        bottomEnd: CornerSize,
        bottomStart: CornerSize,
    ): CornerBasedShape = MorphingSquirclePillShape(topStart)

    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline {
        val half = size.minDimension / 2f
        if (topStart >= half - 0.5f) return pill.createOutline(size, topStart, topEnd, bottomEnd, bottomStart, layoutDirection)
        // Well open, a plain rounded rectangle, which the renderer draws as such. Anything else is a path to it: rasterised
        // by the CPU at the size of the card, nearly the screen's, and again on every frame as the card is another size.
        if (half > topStart * PLAIN_CORNER_FROM) {
            return Outline.Rounded(RoundRect(size.toRect(), CornerRadius(topStart)))
        }
        return ContinuousCornerShape(CornerSize(topStart), CornerSize(topStart), CornerSize(topStart), CornerSize(topStart))
            .createOutline(size, topStart, topStart, topStart, topStart, layoutDirection)
    }
}
