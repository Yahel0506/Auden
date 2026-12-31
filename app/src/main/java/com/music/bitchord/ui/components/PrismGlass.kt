package com.music.bitchord.ui.components

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.backdrop.AtlasPlace
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.backdrop.BackdropAtlas
import com.music.bitchord.ui.components.backdrop.BackdropEffectScope
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.components.backdrop.effects.blur
import com.music.bitchord.ui.components.backdrop.effects.colorControls
import com.music.bitchord.ui.components.backdrop.effects.lens
import com.music.bitchord.ui.components.backdrop.shadow.Shadow
import org.intellij.lang.annotations.Language
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * The two glasses the app can be made of. They differ in what they are, not in how good they are: the listener picks.
 *
 * Their names are the strings `glass_style_*`; these are only what the choice is kept as.
 */
enum class GlassStyle {
    /** "Dynamic", the one of 2.5.0 on ([GlassMaterial]): it follows its size and what is around it, clear in a bar and deep in a panel. */
    LIQUID,

    /** "Uniform", the one of 2.4.0 to 2.4.3 (below): one milky film for every size, that parts the light into colours at its rim. */
    PRISM,
}

/**
 * Which glass is set. Snapshot state, as [GlassTint] is: every surface reads it as it puts its glass together, so all of
 * them change with it. Set by AppSettings.
 */
internal object GlassChoice {
    var style by mutableStateOf(GlassStyle.LIQUID)

    /** Either of them worked out the short way: see [leanGlass]. */
    var light by mutableStateOf(false)

    /** Whether the material is Solid, and then whether what is behind it shows through, blurred. */
    var solid by mutableStateOf(false)
    var seeThrough by mutableStateOf(false)

    /** The theme's own surface, for a film that is worked out where there is no theme to ask. Set by the app as it changes. */
    var surface by mutableStateOf(Color.Black)

    /** The solid material over a blur, which is drawn as glass is. */
    val isFrost: Boolean get() = solid && seeThrough

    /** Drawn by [PrismRecipe], as all but liquid glass is. */
    val isPrism: Boolean get() = isFrost || style != GlassStyle.LIQUID

    /** Whether the glass comes with a line of its own along its edge, and needs none laid over it. */
    val hasEdge: Boolean get() = isLean || !isPrism

    /** Drawn by [leanGlass]: one small picture and one shader, and no glass laid over other glass. */
    val isLean: Boolean get() = isFrost || light

    /** [surface] for a piece that is [dark] whatever the theme. */
    fun surfaceFor(dark: Boolean): Color = when {
        surface.luminance() <= 0.5f == dark -> surface
        dark -> Color(0xFF1C1C1E)
        else -> Color.White
    }
}

/** What a piece of glass is there for. Liquid glass goes by its size alone; the prism had a recipe for each. */
enum class GlassRole {
    /** The nav bar, the top bar's bubbles, a round button: the only one whose edges bend. */
    BAR,

    /** An alert, or a card that holds text: a denser, even film. */
    CARD,

    /** A menu, a drawer: a wide blur in strong colours. */
    MENU,

    /** An alert over the player: the film of a [CARD] on the blur of a [MENU], so that the cover, or its Canvas, is seen in it. */
    CARD_OVER_PLAYER,
}

/** One recipe of the prism, resolved for the opacity it is set to. Lengths are in dp. The values are 2.4.3's. */
internal class PrismRecipe(
    /** The page's colours against what they are. */
    val saturation: Float,
    /** The blur, as the radius of a RenderEffect over the page drawn [scale] of its size. */
    val blur: Float,
    val scale: Float,
    /** The lens: how deep in from the edge it reaches, and how far it carries what is inside out to it. 0 for none. */
    val lensHeight: Float,
    val lensAmount: Float,
    /** The film laid over: at the top and the bottom, and through the middle. */
    val film: Color,
    val filmMiddle: Color,
    /** How much of the page's own colour the line along the edge takes. */
    val edgeTint: Float,
) {
    /** The blur as a sigma in full-size pixels. */
    fun sigma(density: Float): Float = (0.57735f * blur * density * scale + 0.5f) / scale

    companion object {
        fun of(role: GlassRole, dark: Boolean, opacity: Float, gain: Float = 1f, fill: Color? = null): PrismRecipe = when {
            GlassChoice.isFrost -> frost(role, dark, opacity)
            else -> prism(role, dark, opacity, gain, fill)
        }

        /** The solid material's: the surface itself, thinned just enough for the page's colours to come through. */
        private fun frost(role: GlassRole, dark: Boolean, opacity: Float): PrismRecipe {
            val p = (opacity / 1.5f).coerceIn(0f, 1f)
            val alpha = if (p <= GLASS_DESIGN_POINT) FROST_LEAST + (FROST_ALPHA - FROST_LEAST) * p / GLASS_DESIGN_POINT
            else FROST_ALPHA + (MOST_FILM - FROST_ALPHA) * (p - GLASS_DESIGN_POINT) / (1f - GLASS_DESIGN_POINT)
            val dense = if (role == GlassRole.BAR) alpha else (alpha + FROST_PANEL_GAIN).coerceAtMost(MOST_FILM)
            return even(FROST_SATURATION, FROST_BLUR, FROST_SCALE, GlassChoice.surfaceFor(dark).tinted().copy(alpha = dense))
        }

        private fun prism(role: GlassRole, dark: Boolean, opacity: Float, gain: Float, fill: Color?): PrismRecipe = when (role) {
            GlassRole.BAR -> {
                val film = fill ?: film(dark, opacity)
                val edge = film.copy(alpha = (film.alpha + (1f - film.alpha) * BAR_EDGE_GAIN * opacity).coerceIn(0f, MOST_FILM))
                // The more opaque the glass is set, the less the middle falls short of its edges.
                val share = BAR_MIDDLE + BAR_MIDDLE_GAIN * (opacity / 1.5f).coerceIn(0f, 1f)
                PrismRecipe(
                    saturation = 1f + VIBRANCY * glassSaturationScale(opacity),
                    blur = BAR_BLUR * gain * glassBlurScale(opacity),
                    scale = BAR_SCALE,
                    lensHeight = LENS_HEIGHT,
                    lensAmount = LENS_AMOUNT * glassRefractionScale(opacity),
                    film = edge,
                    filmMiddle = edge.copy(alpha = edge.alpha * share),
                    edgeTint = EDGE_TINT,
                )
            }
            GlassRole.CARD -> even(
                saturation = 1f + VIBRANCY * glassSaturationScale(opacity),
                blur = CARD_BLUR * gain * glassBlurScale(opacity),
                scale = BAR_SCALE,
                film = fill ?: cardFilm(dark, opacity),
            )
            GlassRole.MENU -> menu(gain, fill ?: film(dark, opacity))
            GlassRole.CARD_OVER_PLAYER -> menu(gain, fill ?: cardFilm(dark, opacity))
        }

        private fun menu(gain: Float, film: Color) =
            even(MENU_SATURATION, MENU_BLUR * gain, MENU_SCALE, film.copy(alpha = film.alpha * MENU_FILM_SHARE))

        private fun even(saturation: Float, blur: Float, scale: Float, film: Color) =
            PrismRecipe(saturation, blur, scale, 0f, 0f, film, film, 0f)

        /** What `navGlassTint` is in a composable. */
        fun film(dark: Boolean, opacity: Float): Color {
            val base = if (dark) DARK_FILM else LIGHT_FILM
            return (GlassTint.colour(dark) ?: base).copy(alpha = (base.alpha * opacity).coerceIn(0f, MOST_FILM))
        }

        private fun cardFilm(dark: Boolean, opacity: Float) =
            film(dark, opacity).let { it.copy(alpha = (it.alpha * ALERT_FILM_GAIN).coerceAtMost(0.96f)) }

        private const val VIBRANCY = 0.5f * 1.95f
        private const val BAR_BLUR = 5f * 0.2f
        private const val CARD_BLUR = 5f * 0.7f

        /** Bars and cards are worked out at a third of their size, as they were: the blur hides it. */
        private const val BAR_SCALE = 0.33f
        private const val LENS_HEIGHT = 0.25f * 0.8f * 48f
        private const val LENS_AMOUNT = 0.8f * 48f
        private const val BAR_EDGE_GAIN = 0.3f
        private const val BAR_MIDDLE = 0.8f
        private const val BAR_MIDDLE_GAIN = 0.11f
        private const val EDGE_TINT = 0.1f
        private const val MENU_SATURATION = 2.3f
        private const val MENU_BLUR = 18f
        private const val MENU_SCALE = 0.25f
        private const val MENU_FILM_SHARE = 0.86f
        private const val MOST_FILM = 0.97f
        private const val FROST_BLUR = 10f
        private const val FROST_SCALE = 0.25f
        private const val FROST_SATURATION = 1.3f
        private const val FROST_LEAST = 0.5f
        private const val FROST_ALPHA = 0.8f
        private const val FROST_PANEL_GAIN = 0.08f
    }
}

/**
 * The blur against the designed one, for a glass set to [opacity] (the stored value, 1.5 at the slider's top). The more
 * see-through the glass, the more it blurs, so what shows through stays legible; the more opaque, the less it needs.
 */
internal fun glassBlurScale(opacity: Float): Float {
    val p = slider(opacity)
    return if (p <= GLASS_DESIGN_POINT) 1f + 1.6f * (GLASS_DESIGN_POINT - p) / GLASS_DESIGN_POINT
    else 1f - 0.5f * (p - GLASS_DESIGN_POINT) / (1f - GLASS_DESIGN_POINT)
}

/** How much of the glass's colour boost is kept: the more see-through it is, the more muted the colours it shows. */
internal fun glassSaturationScale(opacity: Float): Float {
    val p = slider(opacity)
    return if (p <= GLASS_DESIGN_POINT) 0.4f + 0.6f * p / GLASS_DESIGN_POINT
    else 1f + 0.1f * (p - GLASS_DESIGN_POINT) / (1f - GLASS_DESIGN_POINT)
}

/** A piece of prism that stays in its own outline: drawn exactly as 2.4.3 drew it. */
internal fun Modifier.prismSurface(
    backdrop: Backdrop,
    shape: CornerBasedShape,
    dark: Boolean,
    opacity: Float,
    role: GlassRole,
    gain: Float = 1f,
    fill: Color? = null,
    castsShadow: Boolean = true,
    exported: LayerBackdrop? = null,
): Modifier {
    val recipe = PrismRecipe.of(role, dark, opacity, gain, fill)
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            colorControls(saturation = recipe.saturation)
            blur(recipe.blur * density * recipe.scale)
            if (recipe.lensAmount > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                lens(
                    refractionHeight = recipe.lensHeight * density * recipe.scale,
                    refractionAmount = recipe.lensAmount * density * recipe.scale,
                    depthEffect = true,
                    chromaticAberration = true,
                )
            }
        },
        highlight = { NAV_GLASS_RIM },
        shadow = if (castsShadow) ({ Shadow.Default }) else null,
        onDrawSurface = {
            // Thickest along the top and the bottom, and thinnest on the line through the middle. Nothing is added at the
            // sides: the round ends are as clear as the middle.
            if (recipe.film == recipe.filmMiddle) {
                drawRect(recipe.film)
            } else {
                drawRect(
                    Brush.verticalGradient(
                        0f to recipe.film, FILM_EASE to recipe.filmMiddle, 1f - FILM_EASE to recipe.filmMiddle, 1f to recipe.film,
                    ),
                )
            }
        },
        exportedBackdrop = exported,
        backdropScale = recipe.scale,
        edgeTint = recipe.edgeTint,
    )
}

private const val FILM_EASE = 0.36f

/** The shadow under a pool's bubbles, [Shadow.Default] as the edge shaders take it: how far down, how soft (dp), how dark. */
internal val PRISM_SHADOW = floatArrayOf(4f, 39f, 0.1f)

/**
 * The prism over drops that move, which 2.4.3 had none of: the same recipes, in one shader over one picture, so that a
 * bubble that melts into another or grows into a menu is the glass it was made of all the way. Two drops go from a [BAR]'s
 * recipe, where they start from a bubble, to [role]'s as they open; a pool is a bar's.
 */
internal fun BackdropEffectScope.prismDrops(
    dark: Boolean, opacity: Float, drops: GlassForm, role: GlassRole, hairline: Color, coarse: Boolean,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !(size.minDimension >= 1f)) return
    val bar = PrismRecipe.of(GlassRole.BAR, dark, opacity)
    val panel = PrismRecipe.of(role, dark, opacity)
    val open = if (drops is GlassDrops) opened(drops) else 0f
    padding = 0f
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        atlas = prismAtlas(bar, panel, drops, open, hairline, coarse)
    } else {
        // Android 12: no shaders, so no lens and no rim, but the same blurs and the same colours.
        val now = if (open < 0.5f) bar else panel
        val film = now.filmMiddle
        val rows = glassColorMatrix(1f, 0f, now.saturation).washed(film, film.alpha)
        val values = FloatArray(20)
        for (row in 0..2) {
            for (col in 0..2) values[row * 5 + col] = rows[row][col]
            values[row * 5 + 4] = rows[row][3] * 255f
        }
        values[18] = 1f
        val colours = RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(ColorMatrix(values)))
        renderEffect = (colours after blurred(now.sigma(density))).asComposeRenderEffect()
    }
}

/** How much of the way [drops] are from the bubble they come out of to the open panel. */
internal fun opened(drops: GlassDrops): Float {
    if (drops.bubbleSide <= 0f || drops.fullSide - drops.bubbleSide < 1f) return 1f
    val t = ((drops.side - drops.bubbleSide) / (drops.fullSide - drops.bubbleSide)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun BackdropEffectScope.prismAtlas(
    bar: PrismRecipe, panel: PrismRecipe, drops: GlassForm, open: Float, hairline: Color, coarse: Boolean,
): BackdropAtlas {
    val layer = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
    val by = if (coarse && drops is GlassDrops) 2 else 1
    val place = AtlasPlace(
        region = if (drops is GlassPool) drops.bounds(2f, layer) else IntRect(0, 0, layer.width, layer.height),
        // The bar's picture is there for as long as there is a bubble to come from or go back to.
        isSoft = drops is GlassPool || drops is GlassDrops && drops.bubbleSide > 0f,
        hasBleed = false,
        by = by,
    )
    val shader = when (drops) {
        is GlassDrops -> glassShader(PRISM_DROPS).also { it.setDrops(drops, 0f, 0f) }
        is GlassPool -> glassShader(PRISM_POOL.getValue(drops.held)).also { it.setPool(drops, 0f, 0f) }
    }
    val region = place.region
    shader.setFloatUniform("origin", region.left.toFloat(), region.top.toFloat())
    shader.setFloatUniform("extent", region.width.toFloat(), region.height.toFloat())
    shader.setFloatUniform("pageAt", 0f, 0f, place.page.width.toFloat(), place.page.height.toFloat())
    shader.setFloatUniform("pageScale", 1f / by)
    shader.setFloatUniform("fillAt", place.strip.toFloat(), 0f, place.fill.width.toFloat(), place.fill.height.toFloat())
    shader.setFloatUniform("density", density)
    shader.setFloatUniform("open", open)
    shader.setFloatUniform("lens", -bar.lensAmount * density, bar.lensHeight * density)
    shader.setColour("filmEdge", bar.film)
    shader.setColour("filmMiddle", bar.filmMiddle)
    shader.setColour("filmPanel", panel.film)
    shader.setColour("hairline", hairline)
    shader.setFloatUniform("rim", ceil(NAV_GLASS_RIM.width.value * density), max(0.5f, NAV_GLASS_RIM.blurRadius.value * density))
    return BackdropAtlas(
        place = place,
        soft = keptBlur(bar.sigma(density) / by, bar.saturation),
        fill = if (drops is GlassDrops) keptBlur(panel.sigma(density) / 4f, panel.saturation) else null,
        bleed = null,
        finish = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect(),
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun RuntimeShader.setColour(name: String, colour: Color) =
    setFloatUniform(name, colour.red, colour.green, colour.blue, colour.alpha)

/**
 * The prism, from the page up, as the chain of 2.4.3 worked it out: the page in its boosted colours and a light blur,
 * carried out to the edge by the lens and parted there into seven colours, the more the further into a corner; the film;
 * and, for as much as the panel is [open], the panel's own wide blur and even film in its place. Then the rim: a white line
 * where the edge faces up or down, a black one where it faces the sides.
 *
 * `lie(coord)` is where a point is in the piece it belongs to, -1 to 1 each way, and the direction out of its middle.
 */
@Language("AGSL")
private const val PRISM_BODY = """
uniform shader content;
uniform float2 origin;
uniform float2 extent;
uniform float4 pageAt;
uniform float pageScale;
uniform float4 fillAt;
uniform float density;
uniform float open;
uniform float2 lens;
uniform float4 filmEdge;
uniform float4 filmMiddle;
uniform float4 filmPanel;
uniform float4 hairline;
uniform float2 rim;

float3 page(float2 p, float4 at, float scale) {
    half4 got = content.eval(clamp(p * scale, float2(0.5), at.zw - 0.5) + at.xy);
    return float3(got.rgb) / max(float(got.a), 0.001);
}

float3 seen(float2 p) { return page(p, pageAt, pageScale); }

half4 main(float2 p) {
    if (p.x >= extent.x || p.y >= extent.y) return half4(0.0);
    float2 coord = p + origin;
    float3 f = field(coord);
    if (f.x > 1.0) return half4(0.0);
    float depth = -f.x;

    float3 c = float3(0.0);
    if (open < 1.0) {
        float4 at = lie(coord);
        if (depth < lens.y) {
            float2 out2 = f.yz + at.zw;
            float len = length(out2);
            float2 bend = bevel(depth, lens.x, lens.y) * (len > 0.0001 ? out2 / len : f.yz);
            float2 to = p + bend;
            float2 part = bend * at.x * at.y;
            float3 red = seen(to + part);
            float3 orange = seen(to + part * 0.6667);
            float3 yellow = seen(to + part * 0.3333);
            float3 green = seen(to);
            float3 cyan = seen(to - part * 0.3333);
            float3 blue = seen(to - part * 0.6667);
            float3 purple = seen(to - part);
            c.r = (red.r + orange.r + yellow.r) / 3.5 + purple.r / 7.0;
            c.g = orange.g / 7.0 + (yellow.g + green.g + cyan.g) / 3.5;
            c.b = (cyan.b + blue.b + purple.b) / 3.0;
        } else {
            c = seen(p);
        }
        float down = at.y * 0.5 + 0.5;
        float middle = clamp(min(down, 1.0 - down) / 0.36, 0.0, 1.0);
        c = mix(c, filmEdge.rgb, mix(filmEdge.a, filmMiddle.a, middle));
    }
    if (open > 0.0) {
        float3 deep = mix(page(p, fillAt, 0.25), filmPanel.rgb, filmPanel.a);
        // The menus of then had a hairline of their own inside the rim.
        deep = mix(deep, hairline.rgb, hairline.a * clamp(0.5 * density - depth + 0.5, 0.0, 1.0));
        c = mix(c, deep, open);
    }

    float line = 1.0 - smoothstep(rim.x - rim.y, rim.x + rim.y, depth);
    c = min(c + 0.18 * pow(abs(f.z), 2.8) * line, float3(1.0));
    c *= 1.0 - 0.27 * pow(abs(f.y), 1.7) * line;
    return half4(half3(c), 1.0) * cover(f);
}"""

@Language("AGSL")
private const val UNIT = """
float2 unit(float2 v) {
    float len = length(v);
    return len > 0.0001 ? v / len : float2(0.0);
}
"""

/** Where in the two drops: shared out between them over a few dp, so that no line shows where they run together. */
@Language("AGSL")
private const val LIE_IN_DROPS = UNIT + """
float4 lie(float2 coord) {
    float2 p = coord - margin;
    float2 a = p - panel.xy;
    float2 b = p - button.xy;
    float apart = drop(a, panel.zw, corners.x).x - drop(b, button.zw, corners.y).x;
    float share = 1.0 / (1.0 + exp(clamp(apart / 12.0, -20.0, 20.0)));
    return float4(clamp(mix(b / button.zw, a / panel.zw, share), -1.0, 1.0), mix(unit(b), unit(a), share));
}
"""

/** The same in a pool of [held]. */
private fun lieInPool(held: Int): String = UNIT + """
float4 lie(float2 coord) {
    float2 p = coord - margin;
    float4 whole = float4(0.0);
    float all = 0.0;
    for (int i = 0; i < $held; i++) {
        float4 at = pieces[i];
        float weight = exp(clamp(-piece(p, at).x / 12.0, -20.0, 20.0));
        whole += weight * float4(clamp((p - at.xy) / at.zw, -1.0, 1.0), unit(p - at.xy));
        all += weight;
    }
    return whole / max(all, 0.000001);
}
"""

private const val PRISM_DROPS = DROPS + LIE_IN_DROPS + PRISM_BODY
private val PRISM_POOL = GlassPool.SIZES.associateWith { poolOf(it) + lieInPool(it) + PRISM_BODY }

/** What [glassShader] makes ready ahead of its first use. */
internal val PRISM_SHADERS: List<String> get() = listOf(PRISM_DROPS) + PRISM_POOL.values
