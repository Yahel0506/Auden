package com.music.bitchord.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.IntOffset

/**
 * The one glass piece of a generated list's cover: a lens that sits over the [MixGlass.Scene]'s picture, bends what is
 * under it along its edge and enlarges its centre a little, with a single fine specular edge lit from the top left and
 * a soft shadow.
 *
 * [rect] is where it stands, in pixels from the scene's top left, and [cornerPx] how round its corners are. Both are
 * read when the scene is laid out and drawn — never in composition — so a lens that travels costs no recomposition.
 * [bendPx] is the width of the band along the edge where the picture curves; [zoom] the enlargement at its centre;
 * [amount] how far the picture is pushed in that band, as a share of [bendPx]; [rim] how strong its lit edge is.
 */
@Immutable
class MixLens(
    val rect: () -> Rect,
    val cornerPx: () -> Float,
    val bendPx: Float,
    val zoom: Float = 1.1f,
    val amount: Float = 0.6f,
    val rim: Float = 1f,
    /**
     * How strong the glass is this frame, 0..1, read where it is drawn: at 0 it neither enlarges, bends nor shows its
     * rim, so a lens can come and go without a jump. Null is always 1.
     */
    val strength: (() -> Float)? = null,
)

/**
 * Draws a cover's scene with its [MixLens] on top. The app's own implementation is its Liquid Glass (a refraction
 * shader on Android 13 and later, a blur under it on 12); [FallbackMixGlass] is a plain frosted pane for the rest
 * (older phones, the TV), so a cover is the same picture everywhere and only the bending is missing.
 */
interface MixGlass {
    @Composable
    fun Scene(modifier: Modifier, lens: MixLens?, scene: @Composable BoxScope.() -> Unit)
}

/** What [LocalMixGlass] answers until the app sets its own with [installMixGlass]. */
object FallbackMixGlass : MixGlass {
    @Composable
    override fun Scene(modifier: Modifier, lens: MixLens?, scene: @Composable BoxScope.() -> Unit) {
        Box(modifier) {
            Box(Modifier.fillMaxSize()) { scene() }
            if (lens != null) {
                Box(
                    Modifier
                        .layout { measurable, _ ->
                            val r = lens.rect()
                            val p = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(r.width.toInt().coerceAtLeast(1), r.height.toInt().coerceAtLeast(1)))
                            layout(p.width, p.height) { p.place(IntOffset(r.left.toInt(), r.top.toInt())) }
                        }
                        .drawBehind {
                            val corner = CornerRadius(lens.cornerPx().coerceAtMost(size.minDimension / 2f))
                            drawRoundRect(Color.Black.copy(alpha = 0.18f), Offset(0f, size.minDimension * 0.06f), size, corner)
                            drawRoundRect(Color.White.copy(alpha = 0.16f), Offset.Zero, size, corner)
                            drawRoundRect(
                                Brush.linearGradient(
                                    0f to Color.White.copy(alpha = 0.85f), 0.45f to Color.Transparent, 1f to Color.Transparent,
                                    start = Offset.Zero, end = Offset(size.width, size.height),
                                ),
                                Offset.Zero, size, corner, style = Stroke(1.2f * lens.rim),
                            )
                        },
                )
            }
        }
    }
}

private var installed: MixGlass = FallbackMixGlass

/** The app's own glass, set once at start before any cover is composed. */
fun installMixGlass(glass: MixGlass) {
    installed = glass
}

val LocalMixGlass = staticCompositionLocalOf { installed }

/** A rect of [w] by [h] centred on [cx], [cy]. */
internal fun centred(cx: Float, cy: Float, w: Float, h: Float) = Rect(Offset(cx - w / 2f, cy - h / 2f), Size(w, h))
