package com.music.bitchord.ui.components.floatingtabbar

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.LocalAppBackdrop
import com.music.bitchord.ui.components.NAV_GLASS_RIM
import com.music.bitchord.ui.components.SquirclePillShape
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.components.backdrop.effects.lens
import com.music.bitchord.ui.components.backdrop.shadow.Shadow
import com.music.bitchord.ui.components.glassRefractionScale

/**
 * [GlassSelectionPill] in the other glass (`GlassStyle.PRISM`), as 2.4.3 drew it: one lens over the bar's own glass and its
 * tab row together, with a rim and a contact shadow that are the first things shed on landing, and refraction that eases
 * out behind them. It moves as the other one does.
 */
@Composable
internal fun PrismSelectionPill(
    motion: GlassPillMotion,
    fillColor: Color,
    barGlass: LayerBackdrop,
    tabRow: LayerBackdrop,
    /** The colour every tab takes inside the drop, as if it were the selected one. */
    accent: Color,
    modifier: Modifier,
) {
    val page = LocalAppBackdrop.current
    val shape = remember { SquirclePillShape() }
    val opacity by AppSettings.glassOpacity.collectAsStateWithLifecycle()
    val backdrop = remember(page, barGlass, tabRow, fillColor, accent) {
        PrismPillBackdrop(page, barGlass, tabRow, accent, lift = { motion.glassPresence }) {
            fillColor.copy(alpha = fillColor.alpha * (1f - motion.material))
        }
    }
    Box(
        modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    lens(
                        refractionHeight = LENS_HEIGHT.toPx() * motion.glassPresence,
                        refractionAmount = LENS_AMOUNT.toPx() * motion.material *
                            glassRefractionScale(opacity),
                        chromaticAberration = true,
                        // The surroundings carried in at the rim: the bar's edge, running just inside the drop,
                        // is bent inward from it instead of being folded away.
                        inward = false,
                        chromaticStrength = 0.4f,
                    )
                }
            },
            highlight = {
                val alpha = motion.material * prismRim(motion.glassPresence)
                // The bar's own rim, with the same strength and tint: light along the top and bottom, a fine black
                // line at the ends, which fade away together as the drop lands.
                if (alpha > 0f) NAV_GLASS_RIM.copy(alpha = alpha) else null
            },
            shadow = {
                val alpha = motion.material * prismRim(motion.glassPresence)
                if (alpha > 0f) PRISM_PILL_SHADOW.copy(alpha = alpha) else null
            },
        ),
    )
}

/** The rim and its shadow are gone by the time the hand-off is 55% through. */
private fun prismRim(presence: Float): Float = ((presence - 0.45f) / 0.55f).coerceIn(0f, 1f)

/** How far the bar's edge, as the drop sees it, is pressed in from where it really is. */
private val BAR_EDGE_DENT = 8.dp

/** How much of the bar's glass is laid over itself again inside the drop. */
private const val BAR_GLASS_BOOST = 0.4f

/** The light the bar's edge casts inward inside the drop, per hairline stroke: the soft rim that fades off its inside. */
private const val BAR_EDGE_LIGHT = 0.0055f

/** The drop's edge: a wider and stronger bend than the bar's, the clear centre left as it is. */
private val LENS_HEIGHT = 22.dp
private val LENS_AMOUNT = 12.dp

private val PRISM_PILL_SHADOW = Shadow(
    radius = 12.dp,
    offset = DpOffset(0.dp, 2.dp),
    color = Color.Black.copy(alpha = 0.3f),
)

/**
 * What the pill refracts, bottom to top: the page, the bar's glass, the
 * selection fill, and the tab row. The fill sits under the tabs here for the
 * same reason the flat pill does — over them it would grey the glyphs.
 */
private class PrismPillBackdrop(
    private val page: Backdrop,
    private val bar: LayerBackdrop,
    private val tabs: Backdrop,
    private val accent: Color,
    /** How lifted the drop is, 0 at rest to 1: the bar's edge is pressed in only as far as the drop is up. */
    private val lift: () -> Float,
    private val fill: () -> Color,
) : Backdrop {

    override val isCoordinatesDependent: Boolean = true

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
    ) {
        with(page) { drawBackdrop(density, coordinates, layerBlock) }
        // The bar's glass was recorded as a plain rectangle; only its own rounded shape is glass. Outside that, under
        // the drop, is the page — not the bar's tint.
        val barShape = barShapeIn(coordinates)
        if (barShape != null) {
            clipPath(barShape) {
                with(bar) { drawBackdrop(density, coordinates, layerBlock) }
                // The bar's glass laid over itself once more, lightly: what the drop shows of the bar is a little more
                // solid than the bar is, as far as the drop is lifted.
                val boost = BAR_GLASS_BOOST * lift()
                if (boost > 0f) {
                    with(bar) {
                        drawBackdrop(density, coordinates) {
                            layerBlock?.invoke(this)
                            alpha = boost
                        }
                    }
                }
            }
        } else {
            with(bar) { drawBackdrop(density, coordinates, layerBlock) }
        }
        drawBarEdge(coordinates)
        val color = fill()
        if (color.alpha > 0f) {
            // Past every edge: the recorded area includes the lens's padding.
            drawRect(
                color = color,
                topLeft = Offset(-size.width, -size.height),
                size = Size(size.width * 3, size.height * 3),
            )
        }
        // Every tab in the accent, as if it were the selected one: the row's glyphs keep their shapes and take its colour.
        val paint = Paint().apply {
            colorFilter = ColorFilter.tint(accent, BlendMode.SrcIn)
        }
        drawIntoCanvas { canvas ->
            canvas.saveLayer(Rect(-size.width, -size.height, size.width * 2, size.height * 2), paint)
            with(tabs) { drawBackdrop(density, coordinates, layerBlock) }
            canvas.restore()
        }
    }

    /**
     * The bar's own edge — its rim — drawn where the bar is under the drop, so the lens
     * carries it with everything else. The bar's glass is recorded without them (the bar draws them around itself),
     * and a drop that only saw the glass would see no edge to bend.
     */
    private fun DrawScope.drawBarEdge(coordinates: LayoutCoordinates?) {
        val drop = coordinates ?: return
        val glass = bar.layerCoordinates ?: return
        if (!glass.isAttached) return
        val offset = try {
            glass.localPositionOf(drop)
        } catch (e: Exception) {
            return
        }
        // Pressed in: the lens carries an edge out toward the drop's rim, so the edge it is given sits this much
        // deeper than the bar's real one, and what shows ends up further from the rim.
        val dent = BAR_EDGE_DENT.toPx() * lift()
        val topLeft = Offset(-offset.x + dent, -offset.y + dent)
        val barSize = Size(glass.size.width.toFloat() - 2f * dent, glass.size.height.toFloat() - 2f * dent)
        // The bar's own shape, so the edge in the drop curves as the bar does.
        val barOutline = SquirclePillShape()
            .createOutline(barSize, LayoutDirection.Ltr, this)
        val stroke = { width: Float -> Stroke(width) }
        // The rim as the bar has it: a fine bright line, the light fading out smoothly from it. Many hairline strokes,
        // each a little narrower than the last and each a little light, add up to a ramp; two broad strokes of their
        // own showed as separate bands.
        val steps = 10
        for (i in 0 until steps) {
            val width = (1.2f + 0.7f * i).dp.toPx()
            translate(topLeft.x, topLeft.y) {
                drawOutline(barOutline, Color.White.copy(alpha = BAR_EDGE_LIGHT * lift()), style = stroke(width))
            }
        }
    }

    /** The bar's rounded outline, in the drop's own coordinates; null until both are placed. */
    private fun DrawScope.barShapeIn(coordinates: LayoutCoordinates?): Path? {
        val drop = coordinates ?: return null
        val glass = bar.layerCoordinates ?: return null
        if (!glass.isAttached) return null
        val offset = try {
            glass.localPositionOf(drop)
        } catch (e: Exception) {
            return null
        }
        // Pressed in by [BAR_EDGE_DENT], as the edge drawn with it: under the drop the page shows out to there, and the
        // lens — which carries what is deeper toward the rim — has page to carry, not the bar's tint.
        val dent = BAR_EDGE_DENT.toPx() * lift()
        val w = glass.size.width.toFloat() - 2f * dent
        val h = glass.size.height.toFloat() - 2f * dent
        val outline = SquirclePillShape()
            .createOutline(Size(w, h), LayoutDirection.Ltr, this)
        return Path().apply {
            when (outline) {
                is Outline.Generic -> addPath(outline.path, Offset(-offset.x + dent, -offset.y + dent))
                else -> addRect(Rect(-offset.x + dent, -offset.y + dent, -offset.x + dent + w, -offset.y + dent + h))
            }
        }
    }
}
