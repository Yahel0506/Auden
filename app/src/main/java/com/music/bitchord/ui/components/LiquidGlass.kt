/*
 * The glass rendering itself is Kyant0/backdrop (Apache-2.0), vendored at
 * [com.music.bitchord.ui.components.backdrop] — see that package for the
 * upstream attribution. This file is the integration glue, adapted from
 * EchoMusicApp/Echo-Music's GlassEffectConfig/Modifier.liquidGlass
 * (GPL-3.0), cut down from Echo's full per-component/vibrancy-slider config
 * to the single on/off switch BitChord exposes in Settings. It is used by the
 * floating nav bar and, while enabled, the app-wide floating top controls.
 */
package com.music.bitchord.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.components.backdrop.highlight.Highlight
import com.music.bitchord.ui.components.backdrop.highlight.HighlightElement
import com.music.bitchord.ui.components.backdrop.internal.ShapeProvider
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint

/** The backdrop content (app UI) that a liquid glass surface samples from. */
val LocalAppBackdrop = staticCompositionLocalOf<Backdrop> { error("No AppBackdrop provided") }

/**
 * Where a [liquidGlass] surface composed under it also records the glass it
 * draws — the sampled, blurred and tinted backdrop, without its rim or shadow —
 * so a lens above it can refract that surface rather than the page behind it.
 * The tab bar's travelling selection pill is the one reader; see
 * [com.music.bitchord.ui.components.floatingtabbar.GlassSelectionPill].
 */
internal val LocalGlassExport = compositionLocalOf<LayerBackdrop?> { null }

/**
 * The backdrop blur pipeline requires [android.graphics.RenderEffect] on a
 * [android.graphics.RenderNode], available from Android 12 (API 31).
 */
fun isGlassSupported(sdkInt: Int = Build.VERSION.SDK_INT): Boolean = sdkInt >= Build.VERSION_CODES.S

/** The slider position (0..1) the glass is as designed at: 60%. */
private const val GLASS_DESIGN_POINT = 0.6f

private fun slider(opacity: Float) = (opacity / 1.5f).coerceIn(0f, 1f)

/**
 * The refraction against the designed one, bounded tighter than the blur: it costs more to draw and is the part of
 * the glass that can look wrong when strong. At most 1.2 times the designed, at least 0.4.
 */
internal fun glassRefractionScale(opacity: Float): Float {
    val p = slider(opacity)
    return if (p <= GLASS_DESIGN_POINT) 1f + 0.2f * (GLASS_DESIGN_POINT - p) / GLASS_DESIGN_POINT
    else 1f - 0.6f * (p - GLASS_DESIGN_POINT) / (1f - GLASS_DESIGN_POINT)
}

/**
 * The hairline along a bar's edge, and what stands in for the glass rim
 * wherever the glass itself is not drawn.
 *
 * A surface filled with the theme's own `surface` colour has no edge of its own
 * against a dark page — it is the same near-black the page is. The glass gets
 * its edge from [Highlight], and this is that edge for everything that does not.
 */
internal val GLASS_EDGE_WIDTH = 0.4.dp
internal val GLASS_EDGE_COLOR = Color.White.copy(alpha = 0.055f)

/**
 * Icon and label colour for content sitting on a glass surface.
 *
 * Glass shows whatever is behind it rather than the theme's surface colour, so
 * the usual onSurface greys have nothing dependable to sit against. Pure black
 * or white off the theme's luminance is the only tint that holds against
 * arbitrary artwork, and it is what Echo's own glass nav bar uses.
 */
@Composable
fun glassContentColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) Color.Black else Color.White

/**
 * Selected-tab indicator colour for a glass surface: white in both themes.
 *
 * In light theme that is the inverse of [glassContentColor], a bright lift
 * behind a dark glyph. In dark theme it is a faint white lift over the bar's
 * dark glass rather than a black scrim pressed into it — the selected tab is
 * raised out of the bar, as on iOS, not sunk.
 */
@Composable
fun glassIndicatorColor(): Color =
    if (MaterialTheme.colorScheme.surface.luminance() > 0.5f) {
        Color.Black.copy(alpha = 0.08f)
    } else {
        Color(0xFF0E0E10).copy(alpha = DARK_INDICATOR_OPACITY)
    }

/** The selected tab's pill, as Apple Music's: a darker well pressed into the milky glass. */
private const val DARK_INDICATOR_OPACITY = 0.42f

/**
 * The nav bar's glass, as Apple Music's: milkier and a touch more opaque than the app's other glass — a
 * whitish film over the page rather than a dark one — so the darker selection reads in it.
 */
@Composable
fun navGlassTint(
    /** Which palette's film: the theme's, unless a surface is dark whatever the theme. */
    dark: Boolean = MaterialTheme.colorScheme.surface.luminance() <= 0.5f,
): Color {
    val opacity by AppSettings.glassOpacity.collectAsStateWithLifecycle()
    val base = if (dark) {
        Color(0xFF454549).copy(alpha = 0.68f)
    } else {
        Color(0xFFFFFFFF).copy(alpha = 0.66f)
    }
    return base.copy(alpha = (base.alpha * opacity).coerceIn(0f, 0.97f))
}

/** How much denser the film of an alert or a menu is than the nav bar's. */
private const val ALERT_FILM_GAIN = 1.28f

/**
 * The nav bar's rim, as Apple's: a fine line, but bright, and lit from one side — light caught in the glass's
 * edge, strongest along the top and round the curved ends — rather than an even grey outline.
 */
val NAV_GLASS_RIM = Highlight(
    width = 0.45.dp,
    blurRadius = 0.2.dp,
    style = com.music.bitchord.ui.components.backdrop.highlight.HighlightStyle.Default(
        color = Color.White.copy(alpha = 0.18f),
        // Lit from above: the long top and bottom edges carry it, the round ends and corners much less.
        angle = 90f,
        falloff = 2.8f,
    ),
    // And where that light does not reach, the round ends, a fine black line of the same strength and reach:
    // the glass's edge against a bright page, where a white one is lost.
    sides = Highlight(
        width = 0.45.dp,
        blurRadius = 0.2.dp,
        style = com.music.bitchord.ui.components.backdrop.highlight.HighlightStyle.Default(
            color = Color.Black.copy(alpha = 0.27f),
            blendMode = androidx.compose.ui.graphics.BlendMode.SrcOver,
            angle = 0f,
            falloff = 1.7f,
        ),
    ),
)

/**
 * A lightweight visual match for liquid glass over a stable background.
 *
 * This keeps the same translucent tint, directional highlight and hairline as
 * [liquidGlass], but intentionally performs no backdrop capture, blur, lens
 * refraction or shadow rendering. When Liquid Glass is disabled or unsupported,
 * [fallbackColor] preserves the control's existing filled appearance.
 */
@Composable
fun Modifier.lightweightLiquidGlass(
    shape: CornerBasedShape,
    fallbackColor: Color,
): Modifier {
    val useGlass = isGlassSupported()
    val glassTint = navGlassTint()
    val shapeProvider = ShapeProvider { shape }

    return clip(shape)
        .background(
            color = if (useGlass) glassTint else fallbackColor,
            shape = shape,
        )
        .then(
            if (useGlass) {
                HighlightElement(
                    shapeProvider = shapeProvider,
                    highlight = { NAV_GLASS_RIM },
                )
            } else {
                Modifier
            },
        )
        .border(GLASS_EDGE_WIDTH, GLASS_EDGE_COLOR, shape)
}

/**
 * Just the rim of liquid glass — the directional [Highlight] that catches the
 * light along a glass edge — for a control that keeps its own fill.
 *
 * Over a flat, stable page the blur and lens of [liquidGlass] would sample a
 * single colour and change nothing a reader could see; the rim is the part
 * that reads as glass. No backdrop capture, so it costs a stroke. Nothing at
 * all while Liquid Glass is off or unsupported.
 */
@Composable
fun Modifier.liquidGlassRim(
    shape: CornerBasedShape,
    /** Which edge: [NAV_GLASS_RIM] for a surface that stands as the app's glass (its bars, menus and alerts). */
    rim: Highlight = Highlight.Default,
): Modifier {
    if (!isGlassSupported()) return this
    val shapeProvider = remember(shape) { ShapeProvider { shape } }
    return then(
        HighlightElement(
            shapeProvider = shapeProvider,
            highlight = { rim },
        ),
    )
}

/**
 * Renders this composable as a liquid glass surface sampling [LocalAppBackdrop]: UiUi's regular glass, resolved for the
 * size it is drawn at (see [GlassMaterial]), with its shadow and the line at its sides. Returns the receiver unchanged on
 * devices without RenderEffect support — callers should still gate on [isGlassSupported] to fall back to the regular Haze
 * treatment there.
 *
 * Under "reduce dynamic blur" the surface is filled solid instead, which is what
 * that setting promises everywhere else in the app. It is checked here rather
 * than at each call site so there is one answer to it: [MainActivity] also stops
 * recording the backdrop layer when it is on, and a surface that still tried to
 * sample would be sampling a layer nothing is drawing into.
 *
 * The page is recorded at full size: drawn smaller, every letter lands on a coarser grid on its own, and the letters of
 * a line shuffle sideways one by one as the page scrolls under the glass.
 *
 * [shape] is restricted to [CornerBasedShape], the corners the lens and the lights can follow.
 */
@Composable
fun Modifier.liquidGlass(
    shape: CornerBasedShape,
    /** Which glass: the theme's, unless a surface is dark whatever the theme. */
    dark: Boolean = MaterialTheme.colorScheme.surface.luminance() <= 0.5f,
    /** The blur against the material's own, 1 as it is. */
    blur: Float = 1f,
): Modifier {
    if (!isGlassSupported()) return this
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    if (reduceDynamicBlur) {
        return background(MaterialTheme.colorScheme.surface, shape)
            .border(GLASS_EDGE_WIDTH, GLASS_EDGE_COLOR, shape)
    }
    val glassOpacity by AppSettings.glassOpacity.collectAsStateWithLifecycle()
    return glassSurface(LocalAppBackdrop.current, shape, dark, glassOpacity, blur, exported = LocalGlassExport.current)
}

/** [liquidGlass] over any [backdrop]: the one place the material is put together. */
internal fun Modifier.glassSurface(
    backdrop: Backdrop,
    shape: CornerBasedShape,
    dark: Boolean,
    opacity: Float,
    blur: Float = 1f,
    castsShadow: Boolean = true,
    exported: LayerBackdrop? = null,
): Modifier = this
    .then(if (castsShadow) Modifier.glassDropShadow(shape, dark) else Modifier)
    .glassSideLine(shape, dark)
    .drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = { glassMaterial(dark, opacity, blur) },
        highlight = null,
        shadow = null,
        exportedBackdrop = exported,
        readsOutside = true,
    )

/**
 * The one glass the app is made of: the navigation bar's. Every liquid-glass surface — the top bar's pills, the tab
 * bar, the player's card — is drawn with this.
 */
@Composable
fun Modifier.navGlass(shape: CornerBasedShape): Modifier = liquidGlass(shape)

/** The film of an alert or a menu: the nav bar's tint, denser. */
@Composable
fun alertTint(dark: Boolean = MaterialTheme.colorScheme.surface.luminance() <= 0.5f): Color = navGlassTint(dark).let { it.copy(alpha = (it.alpha * ALERT_FILM_GAIN).coerceAtMost(0.96f)) }

/**
 * The same glass for a card that holds text (the alerts). It needs nothing of its own: at a card's size the material is
 * already a dim, deeply blurred pane.
 */
@Composable
fun Modifier.alertGlass(shape: CornerBasedShape, blur: Float = 1f): Modifier = liquidGlass(shape, blur = blur)

/**
 * The same glass for the surfaces that are blurred by Haze rather than drawn over the backdrop (alerts, dialogs,
 * popups): the nav bar's milky tint over a light frost, since they sit where there is no backdrop to bend.
 */
@Composable
fun navGlassHazeStyle(): HazeStyle {
    val tint = navGlassTint()
    val surface = MaterialTheme.colorScheme.surface
    return remember(tint, surface) {
        HazeStyle(backgroundColor = surface, tints = listOf(HazeTint(tint)), blurRadius = 14.dp, noiseFactor = 0f)
    }
}


/**
 * A liquid-glass button's answer to a finger: it swells and lights up the moment it is touched, and stays that way for as
 * long as the touch lasts — a long press included — then settles back when the finger leaves. Put first in a
 * modifier chain so the swell takes the glass and what is drawn on it together. Watches the touch without taking it, so
 * the button's own click, hold or drag still work.
 *
 * Both the swell and the light are springs of the app's one curve (critically damped, no bounce); with "Reduce animation"
 * on the button only lights.
 */
@Composable
fun Modifier.glassPress(shape: androidx.compose.ui.graphics.Shape, grow: Float = GLASS_PRESS_GROW): Modifier = glassPress(shape, grow, null)

/** The same for the mini player, which may be opening while still pressed: see [MorphPress]. */
@Composable
internal fun Modifier.glassPress(shape: androidx.compose.ui.graphics.Shape, grow: Float, morph: MorphPress?): Modifier {
    var pressed by remember { mutableStateOf(false) }
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed && !reduceAnimation) grow else 1f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 300f),
        label = "glass press scale",
    )
    val light by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 420f),
        label = "glass press light",
    )
    return this
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    // Initial pass and never consumed: the touch is only watched, and goes on to whoever acts on it.
                    val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                    pressed = event.changes.any { it.pressed }
                }
            }
        }
        .graphicsLayer {
            val pressedScale = 1f + (scale - 1f) * (morph?.share() ?: 1f)
            scaleX = pressedScale
            scaleY = pressedScale
        }
        .drawWithContent {
            drawContent()
            val shine = light * (morph?.share() ?: 1f)
            if (shine > 0.01f) {
                // A white wash over the glass and what is on it, brightest at the top as light from above would be.
                val path = morph?.path(size, this, layoutDirection) ?: shape.createOutline(size, layoutDirection, this).asPath()
                drawPath(
                    path = path,
                    brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.34f * shine), Color.White.copy(alpha = 0.16f * shine)),
                    ),
                )
            }
        }
}

/** How much a pressed glass button swells. */
const val GLASS_PRESS_GROW = 1.14f
