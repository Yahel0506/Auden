package com.music.bitchord.ui.components

import android.os.Build
import androidx.compose.animation.core.EaseInOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.backdrop.BackdropEffectScope
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.components.backdrop.effects.runtimeShaderEffect
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import org.intellij.lang.annotations.Language

/**
 * How far below the top bar's controls the blur runs out — enough that it
 * reaches nothing with no edge the eye can find, and no further. The blur
 * belongs to the top of the screen, not to the page under it.
 */
private val FADE_RUN = 16.dp

/**
 * The same under a title pinned in the bar, where the strip holds as strong as it starts down to the title's middle: a
 * longer way out, so that what passes behind the title is gone before it and comes back softly below it.
 */
private val HEADING_FADE_RUN = 36.dp

/** How far above the bar's foot a pinned title's letters end. */
private val HEADING_FOOT = 10.dp

/**
 * The blur along the very top edge, where it is at its strongest: enough that
 * whatever scrolls under the status bar reads as frosted rather than legible.
 */
private val BLUR_MAX = 24.dp

/**
 * Where down the strip it starts handing over to the page beneath, as a
 * fraction of its height. By here the blur is under half strength.
 */
private const val FOOT_FADE_START = 0.6f

/** Enough stops that the eased fade does not band across a near-flat colour. */
private const val FOOT_FADE_STOPS = 8

/** The strip's opacity: whole down to [from], then eased out to none at its foot. */
private fun footFade(from: Float) = Brush.verticalGradient(
    colorStops = Array(FOOT_FADE_STOPS + 1) { i ->
        val t = i / FOOT_FADE_STOPS.toFloat()
        val at = from + (1f - from) * t
        at to Color.Black.copy(alpha = 1f - EaseInOut.transform(t))
    },
)

/** How much of the page's colour lies over the blur along the top edge. Short of whole, so the blur still shows through. */
private const val WASH_MAX = 0.75f

/** Enough stops for the wash's whole run, which is the strip's. */
private const val WASH_STOPS = 16

/** The wash over the blur, on the blur's own curve: whole down to [hold]. Black, to be tinted with the page's colour. */
private fun wash(hold: Float) = Brush.verticalGradient(
    colorStops = Array(WASH_STOPS + 1) { i ->
        val t = i / WASH_STOPS.toFloat()
        hold + (1f - hold) * t to Color.Black.copy(alpha = WASH_MAX * (1f - EaseInOut.transform(t)))
    },
)

/** The resolution the strip is blurred at. A whole third, so that its last column falls on the screen's. */
private const val BLUR_SCALE = 1f / 3f

/** One direction of a blur that is whole along the top edge and none at the foot, never reading outside the strip. */
@Language("AGSL")
private const val EDGE_BLUR = """
uniform shader content;
uniform float2 size;
uniform float2 along;
uniform float radius;
uniform float hold;

half4 main(float2 coord) {
    float reach = radius * (1.0 - smoothstep(hold, 1.0, coord.y / size.y));
    if (reach < 0.5) return content.eval(coord);
    float sigma = max(reach * 0.5, 0.5);
    half4 sum = content.eval(coord);
    float weights = 1.0;
    // Two pixels at a time: read between them, where the page is mixed as much as each weighs.
    for (int i = 1; i <= 63; i += 2) {
        float d = float(i);
        if (d > reach) break;
        float near = exp(-d * d / (2.0 * sigma * sigma));
        float far = d + 1.0 > reach ? 0.0 : exp(-(d + 1.0) * (d + 1.0) / (2.0 * sigma * sigma));
        float w = near + far;
        d += far / w;
        sum += (content.eval(clamp(coord - d * along, float2(0.5), size - 0.5)) +
            content.eval(clamp(coord + d * along, float2(0.5), size - 0.5))) * w;
        weights += 2.0 * w;
    }
    return sum / weights;
}"""

private fun BackdropEffectScope.edgeBlur(hold: Float) {
    if (size.minDimension < 1f) return
    // The layer it runs over is as large as whole pixels allow.
    val width = size.width.toInt().toFloat()
    val height = size.height.toInt().toFloat()
    val radius = BLUR_MAX.toPx() * BLUR_SCALE
    fun pass(key: String, x: Float, y: Float) = runtimeShaderEffect(key, EDGE_BLUR, "content") {
        setFloatUniform("size", width, height)
        setFloatUniform("along", x, y)
        setFloatUniform("radius", radius)
        setFloatUniform("hold", hold)
    }
    pass("EdgeBlurAcross", 1f, 0f)
    pass("EdgeBlurDown", 0f, 1f)
}

/**
 * Apple's scroll edge at the top of the screen: whatever scrolls up under the
 * status bar and the floating controls is blurred, hardest along the top edge
 * and easing out to none just below the controls.
 *
 * Over the blur lies a wash of the page's own colour, on the same curve and of
 * the same height: the blur alone left the titles and the controls up there hard
 * to read over a bright picture. Eased at both ends of the ramp, so neither where
 * it starts to give out nor where it stops shows as a line.
 *
 * [pageColor] is what shows where the blur has nothing to sample: past the top
 * of the screen. Haze lays it under the blurred content, so along the top edge
 * the frosting settles into the page's own colour rather than into black. It is
 * asked for inside Haze's own block, so a colour that moves redraws the strip
 * without recomposing anything.
 *
 * [live] redraws the strip every frame, for a page whose picture moves in layers
 * of its own: nothing else damages the strip then, and it keeps what it sampled
 * first.
 *
 * [heading] says a page's title is pinned among the controls: the strip then keeps its strength behind it.
 *
 * [backdrop] is the recording the glass over the page reads, and what is blurred wherever there are shaders to do it with.
 * Haze keeps a recording of its own, and the strip could be left without it: nothing but [pageColor], a black fade in
 * the dark theme, until another page was opened. It is left for Android 12, which has no shaders.
 *
 * Sampled at a third and scaled back up. At full resolution this strip was the
 * most expensive thing drawn on a feed — around 5ms of GPU time a frame against
 * an 8.3ms budget at 120Hz — and a blur is low-frequency by definition: a third
 * of the pixels carries the same picture.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun TopFadeBlur(
    hazeState: HazeState,
    pageColor: () -> Color,
    modifier: Modifier = Modifier,
    live: Boolean = false,
    backdrop: Backdrop? = null,
    heading: Boolean = false,
) {
    val bar = topBarHeight()
    val tall = bar + if (heading) HEADING_FADE_RUN else FADE_RUN
    val hold = if (heading) (bar - TopBarContentHeight / 2) / tall else 0f
    val foot = if (heading) (bar - HEADING_FOOT) / tall else FOOT_FADE_START
    val wash = remember(hold) { wash(hold) }
    val footFade = remember(foot) { footFade(foot) }
    val holdPx = with(LocalDensity.current) { (tall * hold).toPx() }
    var frame by remember { mutableLongStateOf(0L) }
    LaunchedEffect(live) {
        while (live) withFrameNanos { frame = it }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(tall)
            // The strip is a third-resolution copy of the page, softer than the
            // page itself even where the blur has run out, so ending it outright
            // left a line across whatever text it ended on. Its last stretch
            // fades out instead, handing over to the page underneath.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                // Read only to be drawn again with it, Haze's part included.
                if (live) frame
                drawContent()
                drawRect(wash, colorFilter = ColorFilter.tint(pageColor()))
                drawRect(footFade, blendMode = BlendMode.DstIn)
            }
            .then(
                if (backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Modifier.drawBackdrop(
                        backdrop = backdrop,
                        shape = { RectangleShape },
                        effects = { edgeBlur(hold) },
                        highlight = null,
                        shadow = null,
                        onDrawBackdrop = { page ->
                            // The pages paint no background of their own.
                            drawRect(pageColor(), size = size / BLUR_SCALE)
                            page()
                        },
                        backdropScale = BLUR_SCALE,
                    )
                } else {
                    Modifier.hazeEffect(state = hazeState) {
                        backgroundColor = pageColor()
                        tints = emptyList()
                        blurRadius = BLUR_MAX
                        noiseFactor = 0f
                        inputScale = HazeInputScale.Fixed(0.33f)
                        progressive = HazeProgressive.verticalGradient(
                            easing = EaseInOut,
                            startY = holdPx,
                            startIntensity = 1f,
                            endIntensity = 0f,
                        )
                    }
                },
            ),
    )
}

/**
 * The uniform glass used by ordinary top bars.
 *
 * Unlike [TopFadeBlur], this occupies only the status-bar inset and the 52dp
 * bar itself. Its material is deliberately identical to [FloatingBottomBar]'s
 * non-liquid-glass surface: the same regular Haze material, the same surface
 * colour and the same reduced-resolution sampling supplied by
 * [optimizedHazeEffect]. [FrostedTopBar] draws the hairline at its lower edge.
 *
 * Replay and artwork detail pages draw neither component and let their own
 * full-bleed background show through unchanged.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun TopBarBlur(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
) {
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    // FrostedTopBar supplies the solid surface when dynamic blur is reduced.
    if (reduceDynamicBlur) return

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(topBarHeight())
            .optimizedHazeEffect(
                state = hazeState,
                style = HazeMaterials.regular(MaterialTheme.colorScheme.surface),
            ),
    )
}
