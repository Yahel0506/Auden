package com.music.bitchord.ui.components.backdrop

import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize

/**
 * What a shader that needs the page at several blurs reads instead of a chain of effects, each as large as the surface:
 * one picture with the page as it is on the left and, in a strip beside it, its blurs, small. A `RenderEffect` shader is
 * given a single input, so the four have to be in it.
 *
 * The page is halved twice for [fill] and a third time, out of that one, for [bleed]: halving is an exact average, where
 * drawing it four times smaller at once would drop pixels and shimmer as the page scrolls.
 */
class BackdropAtlas internal constructor(
    internal val place: AtlasPlace,
    /** The page's own blur, at its full size; none for glass that shows it sharp. */
    internal val soft: RenderEffect?,
    /** Its blur a quarter of the size, in the pixels of that. */
    internal val fill: RenderEffect?,
    /** What is added to [fill] for the widest one, in pixels of an eighth. */
    internal val bleed: RenderEffect?,
    /** The shader over the whole picture. Outside [AtlasPlace.region] it has to leave nothing. */
    internal val finish: RenderEffect,
)

/**
 * The page's own wide blur laid over it where it is small: [blend] of it only where it is darker ([darken]; lighter, if
 * not), then [cover] of it as it is. What gives the dynamic glass its milk, worked out ahead of its shader.
 */
internal data class Milk(val darken: Boolean, val blend: Float, val cover: Float)

/** Where in the picture each is. [region] is the part of the recorded backdrop it is made of, in its pixels. */
internal data class AtlasPlace(
    val region: IntRect, val isSoft: Boolean, val hasBleed: Boolean,
    /** How many times smaller than [region] the page itself is: 1, or 2 where half of it is enough. */
    val by: Int = 1,
    /** The page is all there is: small, blurred on its own layer, in the corner of what the shader is drawn over. */
    val isLean: Boolean = false,
    /** What is laid over that page, if anything. */
    val milk: Milk? = null,
) {
    val page = shrunk(by)
    val fill = shrunk(4)
    val bleed = shrunk(8)

    /** The wide blur for [milk]: a quarter of the small page. */
    val wide = shrunk(by * 4)

    /** Left of the strip. */
    val strip = page.width + GAP

    /** The bleed's top, under the fill. */
    val bleedTop = fill.height + GAP

    val size = if (isLean) IntSize(maxOf(region.width, page.width), maxOf(region.height, page.height)) else IntSize(
        // The shader leaves the glass over the region, so there is never less of it than that.
        maxOf(region.width, strip + fill.width),
        maxOf(region.height, if (hasBleed) bleedTop + bleed.height else fill.height),
    )

    private fun shrunk(by: Int) = IntSize((region.width + by - 1) / by, (region.height + by - 1) / by)

    private companion object {
        const val GAP = 2
    }
}
