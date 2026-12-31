/*
 * The glass's material, after UiUi's "regular" glass (https://github.com/ktiays/UiUi, 02fb420) and the shader that draws
 * it (https://github.com/ktiays/IPR): its values, its colour maths and the shape of its lenses and lights. The shaders
 * below are adapted from IPR's Glass.frag, SDFElement.glsl and SDFEffect.glsl.
 *
 * MIT License. Copyright (c) 2026 ktiays.
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated
 * documentation files (the "Software"), to deal in the Software without restriction, including without limitation the
 * rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of the Software, and to permit
 * persons to whom the Software is furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all copies or substantial portions of the
 * Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE
 * WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR
 * COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR
 * OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */
package com.music.bitchord.ui.components

import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import android.graphics.BlendMode
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode as ComposeBlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.backdrop.AtlasPlace
import com.music.bitchord.ui.components.backdrop.BackdropAtlas
import com.music.bitchord.ui.components.backdrop.BackdropEffectScope
import com.music.bitchord.ui.components.backdrop.SharedRuntimeShaders
import com.music.bitchord.ui.components.backdrop.asAndroidRuntimeShader
import com.music.bitchord.ui.components.backdrop.effects.cornerRadii
import com.music.bitchord.ui.components.backdrop.internal.ShapeProvider
import com.music.bitchord.ui.components.backdrop.shadow.Shadow
import com.music.bitchord.ui.components.backdrop.shadow.ShadowElement
import org.intellij.lang.annotations.Language
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sqrt

/**
 * One piece of glass, resolved for its size: everything scales with [resolve]'s `m`, the piece's shorter side, so a bar
 * is clear with a sharp edge and a panel is a deep, dim pane. Lengths are in dp, blurs are sigmas in dp.
 */
internal data class GlassMaterial(
    /** The lens inside the edge: the piece's own middle, carried out to the rim. */
    val innerAmount: Float,
    val innerHeight: Float,
    /** The second one, on the very edge: what is outside the piece, carried in. */
    val outerAmount: Float,
    val outerHeight: Float,
    val outerOpacity: Float,
    /** The blur of what is seen through the lens: none up to 64 dp. */
    val blur: Float,
    /** The blurred page laid over that, twice: [fillBlend] of it only where it is darker (lighter, in light), then plain. */
    val fillBlur: Float,
    val fillBlend: Float,
    val fillOpacity: Float,
    /** The face: where white and black go, how saturated it is, and the film on it. */
    val white: Float,
    val black: Float,
    val saturation: Float,
    val filmWhite: Float,
    val filmOpacity: Float,
    /** The brightest the page may shine through. */
    val maxLuminance: Float,
    /** The surroundings' colour spilling in from the edge, for a piece larger than 64 dp. */
    val bleed: Float,
    val bleedBlur: Float,
    val bleedOpacity: Float,
    val bleedWhite: Float,
    val bleedBlack: Float,
    val bleedSaturation: Float,
    /** How far the lens's direction leans from the nearest edge to the middle of the piece. */
    val ovalization: Float,
    val shadowOpacity: Float,
    val shadowRadius: Float,
    /** Half the angle the two edge lights (above and below) and the dark line at the sides reach round to, in degrees. */
    val lightSpread: Float,
    val sideSpread: Float,
    val dark: Boolean,
    /** A colour laid over the face and the bleed, [washAmount] of it: the accent, where the glass is tinted with it. */
    val wash: Color? = null,
    val washAmount: Float = 0f,
) {
    fun face(): Array<FloatArray> = glassColorMatrix(white, black, saturation, filmWhite, filmOpacity).washed(wash, washAmount)

    fun spill(): Array<FloatArray> = glassColorMatrix(bleedWhite, bleedBlack, bleedSaturation).washed(wash, washAmount)

    /** How far outside the piece the page is read. */
    val margin: Float get() = max(outerAmount, if (bleedOpacity > 0f) bleed else 0f)

    companion object {
        /** [tint] is how tinted the glass is set: 0 clear, 0.5 the standard, 1 tinted. */
        fun resolve(m: Float, dark: Boolean, tint: Float): GlassMaterial {
            val t = ((m - 64f) / 96f).coerceIn(0f, 1f)
            val bleedOpacity = (if (dark) 0.8f else 0.5f) * t
            return GlassMaterial(
                innerAmount = -min(m / 2f, 60f),
                innerHeight = min(m / 4f, 20f),
                outerAmount = max(16f, m / 4f),
                outerHeight = max(16f, m / 5f),
                outerOpacity = 0.6f,
                // UiUi's radii are half a sigma. Its blur eases from 0.8 in the middle to 0.4 by the edge: their mean.
                blur = 2f * 5f * 0.6f * t,
                fillBlur = 2f * 8f,
                fillBlend = tinted(tint, 0.675f, 0.9f, 0.9f),
                fillOpacity = tint,
                white = if (dark) 1.125f else 1.03f,
                black = if (dark) 0.125f else 0.4f,
                saturation = if (dark) 1.3f else 1.2f,
                filmWhite = if (dark) 0.125f else 1f,
                filmOpacity = if (dark) tinted(tint, 0f, 0f, 0.5f) else tinted(tint, 0f, 0.2f, 0.5f),
                maxLuminance = if (dark) {
                    mix(0.6f, tinted(tint, 0.45f, 0.35f, 0.35f), ((m - 64f) / 40f).coerceIn(0f, 1f))
                } else {
                    0.94f
                },
                bleed = 0.35f * m,
                bleedBlur = min(0.35f * m, 160f),
                bleedOpacity = bleedOpacity,
                bleedWhite = if (dark) 0.5f else 1f,
                bleedBlack = if (dark) 0.125f else 0.9f,
                bleedSaturation = if (dark) 1f else 1.2f,
                ovalization = if (bleedOpacity > 0f) 0.5f else 0f,
                shadowOpacity = mix(0.04f, if (dark) 0.6f else 0.4f, t),
                shadowRadius = mix(4f, 24f, t),
                lightSpread = mix(80f, 90f, ((m - 96f) / 96f).coerceIn(0f, 1f)),
                sideSpread = if (dark) 75f else 106f,
                dark = dark,
            )
        }

        /** The glass opacity setting (0..1.5) as a tint: the slider's default, 60%, is the standard glass. */
        fun tintOf(opacity: Float): Float {
            val p = (opacity / 1.5f).coerceIn(0f, 1f)
            return if (p <= DEFAULT_POSITION) 0.5f * p / DEFAULT_POSITION
            else 0.5f + 0.5f * (p - DEFAULT_POSITION) / (1f - DEFAULT_POSITION)
        }

        private const val DEFAULT_POSITION = 0.6f

        private fun tinted(tint: Float, clear: Float, standard: Float, full: Float): Float =
            if (tint < 0.5f) mix(clear, standard, tint * 2f) else mix(standard, full, tint * 2f - 1f)

        private fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t
    }
}

/**
 * The colour transfer a face and its bleed go through, as the three rows of an RGB matrix with its bias last: luma from
 * [black] to [white], chroma times [saturation] (Rec. 709), then a film of [filmWhite] grey over it.
 */
internal fun glassColorMatrix(
    white: Float, black: Float, saturation: Float, filmWhite: Float = 0f, filmOpacity: Float = 0f,
): Array<FloatArray> {
    val luma = floatArrayOf(0.2126f, 0.7152f, 0.0722f)
    val keep = 1f - filmOpacity
    return Array(3) { row ->
        FloatArray(4) { col ->
            if (col == 3) black * keep + filmWhite * filmOpacity
            else ((white - black - saturation) * luma[col] + if (row == col) saturation else 0f) * keep
        }
    }
}

internal fun Array<FloatArray>.washed(color: Color?, amount: Float): Array<FloatArray> {
    if (color == null) return this
    val channels = floatArrayOf(color.red, color.green, color.blue)
    return Array(3) { row -> FloatArray(4) { col -> this[row][col] * (1f - amount) + if (col == 3) channels[row] * amount else 0f } }
}

/**
 * "Tint with the accent colour". Snapshot state, so that every piece of glass, which observes what it reads as it
 * builds its effects, is redrawn as either changes. Set by AppSettings.
 */
internal object GlassTint {
    var on by mutableStateOf(false)
    var accent by mutableStateOf(AccentChoice.BLUE)

    /** The accent as glass wears it: deep under the dark theme's white ink, pale under the light one's black. */
    fun colour(dark: Boolean): Color? = when {
        !on -> null
        dark -> lerp(accent.color, Color.Black, 0.6f)
        else -> lerp(accent.color, Color.White, 0.65f)
    }

    /** How much of it a solid surface takes: its colour, not a film over it. */
    const val SOLID = 0.42f

    /** How much of it, by how tinted the glass is set (see [GlassMaterial.tintOf]). */
    fun amount(tint: Float): Float = 0.3f + 0.3f * tint
}

/** Skia's blur radius for a [sigma] in pixels. */
private fun blurRadius(sigma: Float): Float = ((sigma - 0.5f) / 0.57735f).coerceAtLeast(0f)

internal fun blurred(sigma: Float): RenderEffect? =
    blurRadius(sigma).takeIf { it > 0f }?.let { RenderEffect.createBlurEffect(it, it, Shader.TileMode.CLAMP) }

/**
 * [blurred], the same one for the same radius: set again on a layer it changes nothing, where another as strong would have
 * the layer drawn and blurred anew. [saturation] is that of the page before it is blurred. Only from the main thread.
 */
@RequiresApi(Build.VERSION_CODES.S)
internal fun keptBlur(sigma: Float, saturation: Float = 1f): androidx.compose.ui.graphics.RenderEffect? {
    val radius = blurRadius(sigma)
    if (radius <= 0f && saturation == 1f) return null
    return blurs.getOrPut(radius to saturation) {
        val colours = if (saturation == 1f) null else RenderEffect.createColorFilterEffect(
            ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(saturation) }),
        )
        val blur = if (radius > 0f) RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP) else null
        (blur?.after(colours) ?: colours!!).asComposeRenderEffect()
    }
}

private val blurs = object : LinkedHashMap<Pair<Float, Float>, androidx.compose.ui.graphics.RenderEffect>(16, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<Float, Float>, androidx.compose.ui.graphics.RenderEffect>) = size > 48
}

@RequiresApi(Build.VERSION_CODES.S)
internal infix fun RenderEffect.after(first: RenderEffect?): RenderEffect =
    if (first == null) this else RenderEffect.createChainEffect(this, first)

/**
 * The material over what the backdrop recorded. [gain] multiplies its blurs, 1 as designed. With [drops] it is drawn as
 * those, run together, instead of in the surface's own outline, which is then only the box they move in, [room] pixels
 * larger all round than where they come to rest. [coarse] is the backdrop's own word: see `Backdrop.isCoarse`.
 */
internal fun BackdropEffectScope.glassMaterial(
    dark: Boolean, opacity: Float, gain: Float = 1f, drops: GlassForm? = null, room: Float = 0f, coarse: Boolean = false,
    /** What two drops open into, and the line round it: the prism is made for each, where this goes by its size. */
    role: GlassRole = GlassRole.CARD, hairline: Color = Color.Transparent,
) {
    if (GlassChoice.isLean && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        if (!(size.minDimension >= 1f)) return
        padding = 0f
        // The solid material keeps its hairline, which goes round all that has run together.
        atlas = leanGlass(dark, opacity, gain, drops, role, if (GlassChoice.isFrost) glassEdgeColor(dark) else hairline)
        return
    }
    if (drops != null && GlassChoice.isPrism) return prismDrops(dark, opacity, drops, role, hairline, coarse)
    // Of no size at all yet when it is attached, which is no number either.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !(size.minDimension >= 1f)) return
    val tint = GlassMaterial.tintOf(opacity)
    val side = drops?.side ?: size.minDimension
    val material = GlassMaterial.resolve(side / density, dark, tint)
        .copy(wash = GlassTint.colour(dark), washAmount = GlassTint.amount(tint))
    // Whole pixels, so the page's letters are recorded on the grid the page draws them on. A drop's is its full size's
    // from the start: it is what the layer is allocated by.
    val margin = if (drops == null) material.margin else GlassMaterial.resolve(drops.fullSide / density, dark, tint).margin
    padding = round((margin * density - room).coerceAtLeast(0f))
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        atlas = refracted(material, gain, drops, margin * density, coarse)
    } else {
        renderEffect = flat(material, gain).asComposeRenderEffect()
    }
}

/** Tells a shader that includes [DROPS] where the two are, [margin] pixels into what it draws. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun android.graphics.RuntimeShader.setDrops(drops: GlassDrops, margin: Float, ovalization: Float) {
    fun half(rect: Rect) = max(rect.width / 2f, 0.5f) to max(rect.height / 2f, 0.5f)
    val (panelWidth, panelHeight) = half(drops.panel)
    val (buttonWidth, buttonHeight) = half(drops.button)
    setFloatUniform("margin", margin)
    setFloatUniform("ovalization", ovalization)
    setFloatUniform("panel", drops.panel.center.x, drops.panel.center.y, panelWidth, panelHeight)
    setFloatUniform("button", drops.button.center.x, drops.button.center.y, buttonWidth, buttonHeight)
    setFloatUniform(
        "corners", min(drops.panelRadius, min(panelWidth, panelHeight)), min(drops.buttonRadius, min(buttonWidth, buttonHeight)),
    )
    setFloatUniform("blend", drops.blend)
}

/** The same for a [poolOf] as many as it holds. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun android.graphics.RuntimeShader.setPool(pool: GlassPool, margin: Float = 0f, ovalization: Float = 0f) {
    setFloatUniform("margin", margin)
    setFloatUniform("ovalization", ovalization)
    setFloatUniform("pieces", pool.packed)
    setFloatUniform("blend", pool.blend)
}

/** The blur, a sigma in pixels, from which a page at half its size cannot be told from one at all of it. */
private const val PANE_BLUR = 5f

/** The whole material in one shader, over the page and its blurs side by side. [reach] is how far it reads round a piece. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun BackdropEffectScope.refracted(
    material: GlassMaterial, gain: Float, drops: GlassForm?, reach: Float, coarse: Boolean,
): BackdropAtlas {
    // As large as the backdrop is recorded: the surface in whole pixels, and the padding round it.
    val layer = IntSize(
        (size.width.toInt() + 2 * padding.toInt()).coerceAtLeast(1), (size.height.toInt() + 2 * padding.toInt()).coerceAtLeast(1),
    )
    // While a drop grows its blur goes up in steps too small to see, rather than being another on every frame.
    val growing = drops is GlassDrops && drops.side < drops.fullSide - 0.5f
    fun stepped(sigma: Float, step: Float) = if (growing) round(sigma / step) * step else sigma
    // A pane blurs what is behind it more than half its size loses, and is made of a quarter as many pixels so. Not a bar,
    // whose page is seen sharp.
    val pane = drops == null && material.blur * gain * density >= PANE_BLUR
    val by = if (coarse && drops is GlassDrops || pane) 2 else 1
    val soft = keptBlur(stepped(material.blur * gain * density, 1f) / by)
    // What it will need open it has from the start: a picture that comes in on the way is a stumble on the way.
    val full = if (drops is GlassDrops) GlassMaterial.resolve(drops.fullSide / density, material.dark, 0.5f) else material
    val place = AtlasPlace(
        // Two drops grow into their box: theirs is that from the start, rather than a larger picture on every frame.
        region = if (drops is GlassPool) {
            GlassPool(drops.rects.map { it.translate(padding, padding) }, 0f, 0f).bounds(reach + 2f, layer)
        } else {
            IntRect(0, 0, layer.width, layer.height)
        },
        isSoft = soft != null || full.blur > 0f && drops is GlassDrops,
        hasBleed = material.bleedOpacity > 0f || full.bleedOpacity > 0f,
        by = by,
    )

    val shader = when (drops) {
        null -> glassShader(MATERIAL_ALONE)
        is GlassDrops -> glassShader(MATERIAL_DROPS)
        is GlassPool -> glassShader(MATERIAL_POOL.getValue(drops.held))
    }
    when (drops) {
        null -> {
            shader.setFloatUniform("size", size.width, size.height)
            shader.setFloatUniform("margin", padding)
            shader.setFloatUniform("radii", cornerRadii ?: FloatArray(4) { size.minDimension / 2f })
            shader.setFloatUniform("ovalization", material.ovalization)
        }
        is GlassDrops -> shader.setDrops(drops, padding, material.ovalization)
        is GlassPool -> shader.setPool(drops, padding, material.ovalization)
    }
    val region = place.region
    shader.setFloatUniform("origin", region.left.toFloat(), region.top.toFloat())
    shader.setFloatUniform("extent", region.width.toFloat(), region.height.toFloat())
    shader.setFloatUniform("pageAt", 0f, 0f, place.page.width.toFloat(), place.page.height.toFloat())
    shader.setFloatUniform("pageScale", 1f / by)
    shader.setFloatUniform("fillAt", place.strip.toFloat(), 0f, place.fill.width.toFloat(), place.fill.height.toFloat())
    shader.setFloatUniform(
        "bleedAt", place.strip.toFloat(), place.bleedTop.toFloat(), place.bleed.width.toFloat(), place.bleed.height.toFloat(),
    )
    shader.setFloatUniform("density", density)
    shader.setFloatUniform("darken", if (material.dark) 1f else 0f)
    shader.setFloatUniform("lens", material.innerAmount * density, material.innerHeight * density)
    shader.setFloatUniform("filling", material.fillBlend, material.fillOpacity)
    shader.setFloatUniform("outer", material.outerAmount * density, material.outerHeight * density, material.outerOpacity)
    shader.setFloatUniform("maxLuminance", material.maxLuminance)
    material.face().forEachIndexed { i, row -> shader.setFloatUniform("face$i", row) }
    shader.setFloatUniform("bleed", material.bleed * density, material.bleedOpacity)
    material.spill().forEachIndexed { i, row -> shader.setFloatUniform("spill$i", row) }
    shader.setFloatUniform("spread", cosine(material.lightSpread), cosine(material.lightSpread * DIFFUSE_SPREAD))

    val fill = material.fillBlur * gain * density
    val bleed = material.bleedBlur * density
    return BackdropAtlas(
        place = place,
        soft = soft,
        fill = keptBlur(fill / 4f),
        // Of what is blurred by that already: one blur over another is one of the root of their squares.
        bleed = keptBlur(stepped(sqrt(max(0f, bleed * bleed - fill * fill)) / 8f, 0.5f)),
        finish = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect(),
    )
}

/** The one of [code] there is: every uniform of it is set again before each use. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun glassShader(@Language("AGSL") code: String): android.graphics.RuntimeShader {
    warmed
    return SharedRuntimeShaders.obtain(code).asAndroidRuntimeShader()
}

/** The first glass drawn has the rest of the shaders made meanwhile, so that no menu or button waits for its own. */
@delegate:RequiresApi(Build.VERSION_CODES.TIRAMISU)
private val warmed: Unit by lazy(LazyThreadSafetyMode.NONE) {
    kotlin.concurrent.thread(name = "glass-shaders", priority = Thread.MIN_PRIORITY) {
        val pools = MATERIAL_POOL.values + POOL_EDGE.values + POOL_WASH.values + POOL_SPOT.values
        for (code in listOf(MATERIAL_ALONE, SIDE_LINE_ALONE, MATERIAL_DROPS, SIDE_LINE_DROPS) + pools + PRISM_SHADERS + LEAN_SHADERS) {
            SharedRuntimeShaders.obtain(code)
        }
    }
    Unit
}

/** Android 12: no shaders, so no lens and no lights, but the same blurs and the same colours. */
@RequiresApi(Build.VERSION_CODES.S)
private fun BackdropEffectScope.flat(material: GlassMaterial, gain: Float): RenderEffect {
    fun faded(alpha: Float) = RenderEffect.createColorFilterEffect(
        ColorMatrixColorFilter(ColorMatrix().apply { setScale(1f, 1f, 1f, alpha) }),
    )
    val fill = blurred(material.fillBlur * gain * density)
    val seen = blurred(material.blur * gain * density) ?: RenderEffect.createOffsetEffect(0f, 0f)
    val blend = if (material.dark) BlendMode.DARKEN else BlendMode.LIGHTEN
    val blended = RenderEffect.createBlendModeEffect(seen, faded(material.fillBlend) after fill, blend)
    val filled = RenderEffect.createBlendModeEffect(blended, faded(material.fillOpacity) after fill, BlendMode.SRC_OVER)
    val rows = material.face()
    // The luminance ceiling as a plain dimming: exact for white, a little darker than it should be for the rest.
    val values = FloatArray(20)
    for (row in 0..2) {
        for (col in 0..2) values[row * 5 + col] = rows[row][col] * material.maxLuminance
        values[row * 5 + 4] = rows[row][3] * 255f
    }
    values[18] = 1f
    return RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(ColorMatrix(values))) after filled
}

private const val DIFFUSE_SPREAD = 0.65f

private fun cosine(degrees: Float): Float = cos(degrees * PI.toFloat() / 180f)

/** The shadow under a piece of glass, by its size. */
internal fun Modifier.glassDropShadow(shape: CornerBasedShape, dark: Boolean): Modifier {
    var size = Size.Zero
    var density = 1f
    return this
        .drawWithContent {
            size = this.size
            density = this.density
            drawContent()
        }
        .then(ShadowElement(shapeProvider = ShapeProvider { shape }, shadow = { glassShadow(size, density, dark) }))
}

/** The shadow a piece of glass [size] (in px) stands on. UiUi's falloff at a radius is a sigma of radius / sqrt 2. */
internal fun glassShadow(size: Size, density: Float, dark: Boolean): Shadow {
    val material = GlassMaterial.resolve(size.minDimension / density, dark, 0.5f)
    return Shadow(
        radius = (material.shadowRadius * 0.7071f / 0.57735f).dp,
        offset = DpOffset(0.dp, 8.dp),
        color = Color.Black.copy(alpha = material.shadowOpacity),
    )
}

/**
 * The dark line just outside the edge: a little wider and darker at the piece's sides, where the lights above and below
 * do not reach. UiUi's is 1.6 px and all but gone above and below; here the two are closer together, so that in light
 * the piece is drawn evenly all round. Drawn before the glass, unclipped.
 */
internal fun Modifier.glassSideLine(shape: CornerBasedShape, dark: Boolean): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
    return drawWithCache {
        val shader = glassShader(SIDE_LINE_ALONE)
        val brush = ShaderBrush(shader)
        val half = size.minDimension / 2f
        val radii = floatArrayOf(
            shape.topStart.toPx(size, this).coerceAtMost(half),
            shape.topEnd.toPx(size, this).coerceAtMost(half),
            shape.bottomEnd.toPx(size, this).coerceAtMost(half),
            shape.bottomStart.toPx(size, this).coerceAtMost(half),
        )
        val spread = cosine(GlassMaterial.resolve(half * 2f / density, dark, 0.5f).sideSpread)
        onDrawBehind {
            // The shader is every glass's, so it is told whose this is each time.
            shader.setFloatUniform("size", size.width, size.height)
            shader.setFloatUniform("margin", 0f)
            shader.setFloatUniform("ovalization", 0f)
            shader.setFloatUniform("radii", radii)
            shader.setFloatUniform("spread", spread)
            drawRect(brush, Offset(-3f, -3f), Size(size.width + 6f, size.height + 6f))
        }
    }
}

/** [glassSideLine] round two drops: drawn anew with every move of theirs. */
internal fun Modifier.glassDropsSideLine(dark: Boolean, drops: () -> GlassDrops): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
    return drawWithCache {
        val shader = glassShader(SIDE_LINE_DROPS)
        val brush = ShaderBrush(shader)
        onDrawBehind {
            val now = drops()
            shader.setDrops(now, 0f, 0f)
            shader.setFloatUniform("spread", cosine(GlassMaterial.resolve(now.side / density, dark, 0.5f).sideSpread))
            if (GlassChoice.isPrism) {
                // It has no line outside its edge, only the bubble's shadow.
                shader.setFloatUniform("strength", 0f)
                val (down, soft, shade) = PRISM_SHADOW
                shader.setFloatUniform("shadow", down * density, soft * density, shade * now.shade)
            } else {
                val bubble = GlassMaterial.resolve(now.bubbleSide / density, dark, 0.5f)
                shader.setFloatUniform("strength", 1f)
                shader.setFloatUniform("shadow", 8f * density, 2f * bubble.shadowRadius * density, bubble.shadowOpacity * now.shade)
            }
            drawRect(brush)
        }
    }
}

/**
 * Two drops of a plain [fill] with a fine [rim], run together as the glass ones are: what a menu is made of with no glass.
 * Before Android 13 they only overlap.
 */
internal fun Modifier.solidDrops(fill: () -> Color, rim: Color, drops: () -> GlassDrops): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return drawBehind {
            val now = drops()
            drawPath(now.path(), fill())
        }
    }
    return drawWithCache {
        val shader = glassShader(DROPS + SOLID_BODY)
        val brush = ShaderBrush(shader)
        onDrawBehind {
            shader.setDrops(drops(), 0f, 0f)
            val colour = fill()
            shader.setFloatUniform("fill", colour.red, colour.green, colour.blue, colour.alpha)
            shader.setFloatUniform("rim", rim.red, rim.green, rim.blue, rim.alpha)
            shader.setFloatUniform("line", maxOf(0.5.dp, GLASS_EDGE_WIDTH).toPx())
            drawRect(brush)
        }
    }
}

/** What is drawn, cut to two drops, where there are no shaders to draw it as them. */
internal fun Modifier.clipToDrops(drops: () -> GlassDrops): Modifier = drawWithContent {
    clipPath(drops().path()) { this@drawWithContent.drawContent() }
}

private fun GlassDrops.path(): Path = Path().apply {
    addRoundRect(panelRound)
    op(this, Path().also { it.addRoundRect(buttonRound) }, PathOperation.Union)
}

internal fun GlassPool.path(): Path = Path().apply {
    rects.forEach { rect ->
        val round = Path().also { it.addRoundRect(RoundRect(rect, CornerRadius(rect.minDimension / 2f))) }
        op(this, round, PathOperation.Union)
    }
}

/** [glassSideLine] round a pool, with the shadow it stands on. Drawn before its glass. */
internal fun Modifier.glassPoolEdge(dark: Boolean, pool: () -> GlassPool): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
    return drawWithCache {
        onDrawBehind {
            val now = pool()
            val shader = glassShader(POOL_EDGE.getValue(now.held))
            val material = GlassMaterial.resolve(now.side / density, dark, 0.5f)
            shader.setPool(now)
            shader.setFloatUniform("spread", cosine(material.sideSpread))
            if (GlassChoice.isPrism) {
                val (down, soft, shade) = PRISM_SHADOW
                shader.setFloatUniform("strength", 0f)
                shader.setFloatUniform("shadow", down * density, soft * density, shade)
            } else {
                shader.setFloatUniform("strength", 1f)
                shader.setFloatUniform("shadow", 8f * density, 2f * material.shadowRadius * density, material.shadowOpacity)
            }
            drawRect(ShaderBrush(shader))
        }
    }
}

/** [solidDrops] for a pool. */
internal fun Modifier.solidPool(fill: Color, rim: Color, pool: () -> GlassPool): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return drawBehind { drawPath(pool().path(), fill) }
    return drawWithCache {
        onDrawBehind {
            val now = pool()
            val shader = glassShader(POOL_SOLID.getValue(now.held))
            shader.setPool(now)
            shader.setFloatUniform("fill", fill.red, fill.green, fill.blue, fill.alpha)
            shader.setFloatUniform("rim", rim.red, rim.green, rim.blue, rim.alpha)
            shader.setFloatUniform("line", GLASS_EDGE_WIDTH.toPx())
            drawRect(ShaderBrush(shader))
        }
    }
}

/** The light a finger lights, running through a whole pool from the piece it is on. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class PoolLight {
    /** Over all of [held], and fading out within [reach] pixels of it. */
    fun DrawScope.drawWash(pool: GlassPool, held: Rect, strength: Float, reach: Float) {
        val wash = glassShader(POOL_WASH.getValue(pool.held))
        wash.setPool(pool)
        wash.setFloatUniform("held", held.center.x, held.center.y, max(0.5f, held.width / 2f), max(0.5f, held.height / 2f))
        wash.setFloatUniform("wash", strength, reach)
        drawRect(ShaderBrush(wash), blendMode = ComposeBlendMode.Plus)
    }

    /** Under the finger, at [at]; [unit] is what [GlassFlex]'s light falls over, in pixels. */
    fun DrawScope.drawSpot(pool: GlassPool, at: Offset, unit: Float, strength: Float, source: Color) {
        val spot = glassShader(POOL_SPOT.getValue(pool.held))
        spot.setPool(pool)
        spot.setFloatUniform("spot", at.x, at.y, unit, strength)
        spot.setFloatUniform("source", source.red, source.green, source.blue)
        drawRect(ShaderBrush(spot), blendMode = ComposeBlendMode.ColorDodge)
    }
}

@Language("AGSL")
private const val BEVEL = """
float bevel(float depth, float amount, float height) {
    float u = clamp(depth / max(height, 0.001), 0.0, 1.0);
    return amount * (1.0 - sqrt(max(0.0, u * (2.0 - u))));
}
"""

/**
 * The piece's outline: `field(coord)` is the distance to its edge (negative inside) and the direction out of it,
 * leaning towards the direction from its middle by `ovalization`. `bevel` is how far a lens of this amount and height
 * carries what is seen at a depth: all of it at the edge, nothing past its height, along a quarter circle.
 */
@Language("AGSL")
internal const val FIELD = """
uniform float2 size;
uniform float margin;
uniform float4 radii;
uniform float ovalization;

float3 field(float2 coord) {
    float2 halfSize = max(size * 0.5, float2(0.5));
    float2 p = coord - margin - halfSize;
    float radius = p.x >= 0.0 ? (p.y <= 0.0 ? radii.y : radii.z) : (p.y <= 0.0 ? radii.x : radii.w);
    float2 q = abs(p) - (halfSize - radius);
    float2 outside = max(q, float2(0.0));
    float reach = length(outside);
    float2 side = float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0);
    float2 normal = reach > 0.0001 ? outside / reach : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
    normal *= side;
    if (ovalization > 0.0) {
        float2 ellipse = float2(p.x, halfSize.x * p.y / halfSize.y);
        float far = length(ellipse);
        float2 mixed = mix(normal, far > 0.0001 ? ellipse / far : normal, ovalization);
        float len = length(mixed);
        normal = len > 0.0001 ? mixed / len : normal;
    }
    return float3(reach + min(max(q.x, q.y), 0.0) - radius, normal);
}

// Cut to its outline by the surface it is drawn on.
float cover(float3 f) { return 1.0; }
""" + BEVEL

/** One drop: a rounded rectangle with continuous corners about the origin, by half its size. Its distance and direction, as `field`'s. */
@Language("AGSL")
private const val DROP = """
// How far inside the round corner the continuous one lies (ContinuousCornerShape's, as SquirclePillShape has it), in radii:
// `at` is along an edge from where the round corner would leave it, `run` how much of that edge is straight.
float eased(float at, float run) {
    float s = min(0.82, run);
    if (s < 0.01) return 0.0;
    float v = clamp((at + s) / (s + sin(0.7854 * s)), 0.0, 1.0);
    return 0.166 * s * s * v * v * (1.0 - v);
}

float3 drop(float2 p, float2 halfSize, float radius) {
    float2 q = abs(p) - (halfSize - radius);
    float2 outside = max(q, float2(0.0));
    float reach = length(outside);
    float2 side = float2(p.x >= 0.0 ? 1.0 : -1.0, p.y >= 0.0 ? 1.0 : -1.0);
    float2 normal = reach > 0.0001 ? outside / reach : (q.x > q.y ? float2(1.0, 0.0) : float2(0.0, 1.0));
    normal *= side;
    if (ovalization > 0.0) {
        float2 ellipse = float2(p.x, halfSize.x * p.y / halfSize.y);
        float far = length(ellipse);
        float2 mixed = mix(normal, far > 0.0001 ? ellipse / far : normal, ovalization);
        float len = length(mixed);
        normal = len > 0.0001 ? mixed / len : normal;
    }
    float r = max(radius, 0.5);
    float2 run = (halfSize - radius) / r;
    float inside = r * (eased(q.x / r, run.x) + eased(q.y / r, run.y));
    return float3(reach + min(max(q.x, q.y), 0.0) - radius + inside, normal);
}

// Two of them run together where they are nearer than `reach`.
float3 joined(float3 a, float3 b, float reach) {
    if (reach < 0.5) return a.x <= b.x ? a : b;
    float t = clamp(0.5 + 0.5 * (b.x - a.x) / reach, 0.0, 1.0);
    float2 leaning = mix(b.yz, a.yz, t);
    float len = length(leaning);
    float2 normal = len > 0.0001 ? leaning / len : (a.x <= b.x ? a.yz : b.yz);
    return float3(mix(b.x, a.x, t) - reach * t * (1.0 - t), normal);
}
"""

/**
 * The same for two drops, each a rounded rectangle given by its middle and half its size, that run together where they are
 * nearer than `blend`. Nothing else cuts these, so `cover` does.
 */
@Language("AGSL")
internal const val DROPS = """
uniform float margin;
uniform float ovalization;
uniform float4 panel;
uniform float4 button;
uniform float2 corners;
uniform float blend;

""" + DROP + """
float3 field(float2 coord) {
    float2 p = coord - margin;
    float3 a = drop(p - panel.xy, panel.zw, corners.x);
    float3 b = drop(p - button.xy, button.zw, corners.y);
    return joined(a, b, blend);
}

float cover(float3 f) { return clamp(0.5 - f.x, 0.0, 1.0); }
""" + BEVEL

/** The same for a row of [held] of them, all round at their ends. */
internal fun poolOf(held: Int): String = """
uniform float margin;
uniform float ovalization;
uniform float4 pieces[$held];
uniform float blend;
""" + DROP + """
float3 piece(float2 p, float4 at) { return drop(p - at.xy, at.zw, min(at.z, at.w)); }

float3 field(float2 coord) {
    float2 p = coord - margin;
    float3 whole = piece(p, pieces[0]);
    for (int i = 1; i < $held; i++) {
        whole = joined(whole, piece(p, pieces[i]), blend);
    }
    return whole;
}

float cover(float3 f) { return clamp(0.5 - f.x, 0.0, 1.0); }
""" + BEVEL

/**
 * The material over a [BackdropAtlas], from the page up: the page through the inner lens; its blur over that, first only
 * where it is darker (lighter, in light), then plain, and in the last dp of the edge through the outer lens; the ceiling
 * on its brightness and the face's colours; the surroundings spilling in, more the darker (lighter) the face is; and what
 * lies on it, a soft shadow inside the edge, falling from above, and the two lights, above and below, each a fine line
 * along the edge with a faint glow under it, which brighten what they fall on rather than paint it white.
 *
 * `origin` is where the picture's corner is in what `field` measures. Each `At` is where in it a page is, and its size.
 */
@Language("AGSL")
private const val MATERIAL_BODY = """
uniform shader content;
uniform float2 origin;
uniform float2 extent;
uniform float4 pageAt;
uniform float pageScale;
uniform float4 fillAt;
uniform float4 bleedAt;
uniform float density;
uniform float darken;
uniform float2 lens;
uniform float2 filling;
uniform float3 outer;
uniform float maxLuminance;
uniform float4 face0;
uniform float4 face1;
uniform float4 face2;
uniform float2 bleed;
uniform float4 spill0;
uniform float4 spill1;
uniform float4 spill2;
uniform float2 spread;

const float3 LUMA = float3(0.2126, 0.7152, 0.0722);

float3 page(float2 p, float4 at, float scale) {
    half4 c = content.eval(clamp(p * scale, float2(0.5), at.zw - 0.5) + at.xy);
    return float3(c.rgb) / max(float(c.a), 0.001);
}

float3 transfer(float3 c, float4 r, float4 g, float4 b) {
    float4 v = float4(c, 1.0);
    return clamp(float3(dot(v, r), dot(v, g), dot(v, b)), 0.0, 1.0);
}

float falloff(float z) {
    float x = abs(clamp(z, -2.0, 2.0));
    float t = 1.0 / (1.0 + 0.3275911 * x);
    float poly = ((((1.061405429 * t - 1.453152027) * t + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t;
    float e = 1.0 - poly * exp(-x * x);
    return clamp(0.5 - 0.5023498 * (z >= 0.0 ? e : -e), 0.0, 1.0);
}

float lobe(float depth, float height, float facing, float cosine) {
    float within = clamp(depth + 0.5, 0.0, 1.0) * clamp(height - depth + 0.5, 0.0, 1.0);
    return within * clamp((facing - cosine) / max(1.0 - cosine, 0.0001), 0.0, 1.0);
}

half4 main(float2 p) {
    // Past the glass, where there are only pictures to be read.
    if (p.x >= extent.x || p.y >= extent.y) return half4(0.0);
    float2 coord = p + origin;
    float3 f = field(coord);
    // Well outside the edge, where it is cut away whatever its corners are like.
    if (f.x > 6.0 * density) return half4(0.0);
    float depth = -f.x;

    float3 c = page(p + bevel(depth, lens.x, lens.y) * f.yz, pageAt, pageScale);
    float3 blurred = page(p, fillAt, 0.25);
    c = mix(c, darken > 0.5 ? min(c, blurred) : max(c, blurred), filling.x);
    float band = smoothstep(-density, 0.0, f.x) * outer.z;
    float4 fill = float4(blurred, 1.0) * filling.y;
    if (band > 0.0) fill = mix(fill, float4(page(p + bevel(depth, outer.x, outer.y) * f.yz, fillAt, 0.25), 1.0), band);
    c = fill.rgb + c * (1.0 - fill.a);

    c *= maxLuminance / max(maxLuminance + (1.0 - maxLuminance) * max(dot(c, LUMA), 0.0), 0.0001);
    c = transfer(c, face0, face1, face2);

    if (bleed.y > 0.0) {
        float luma = clamp(dot(c, LUMA), 0.0, 1.0);
        float tone = darken > 0.5 ? 1.0 - luma : luma;
        // From 1 dp outside the edge down to the edge itself: whole everywhere inside.
        float weight = (1.0 - smoothstep(0.0, density, f.x)) * tone * tone * tone * bleed.y;
        float3 around = page(p + bevel(depth, bleed.x, bleed.x) * f.yz, bleedAt, 0.125);
        c = mix(c, transfer(around, spill0, spill1, spill2), weight);
    }

    // Nothing of the shadow falls deeper than this.
    if (depth < 28.0 * density) {
        float ring = field(coord - float2(0.0, 8.0 * density)).x / (5.0 * density);
        c *= 1.0 - 0.06 * clamp(falloff(ring * 0.7071) - falloff((ring + 0.8) * 0.7071), 0.0, 1.0);
    }
    if (depth < 9.0 * density) {
        float facing = abs(f.z);
        float t = clamp(depth / density, 0.0, 1.0);
        float line = (t < 1.0 ? 0.25 : 0.0) + 0.75 * (1.0 - t);
        float light = line * lobe(depth, density, facing, spread.x);
        float glow = (1.0 - clamp(depth / (8.0 * density), 0.0, 1.0)) * lobe(depth, 8.0 * density, facing, spread.y);
        // A light of amount 0.5 is as it is; the glow's, 0.075, is bent down to almost nothing but its brightest.
        glow = glow / ((1.0 - glow) * 11.3333 + 1.0);
        light = clamp(light + glow, 0.0, 1.0);
        float3 lit = clamp(1.1765 * c + (0.912 - 1.1765) * dot(c, LUMA) + 0.147, 0.0, 1.0);
        c = mix(c, lit, light);
    }
    return half4(half3(c), 1.0) * cover(f);
}"""

@Language("AGSL")
private const val SOLID_BODY = """
uniform float4 fill;
uniform float4 rim;
uniform float line;

half4 main(float2 coord) {
    float3 f = field(coord);
    float edge = clamp(f.x + line + 0.5, 0.0, 1.0) * rim.a;
    float4 c = float4(mix(fill.rgb, rim.rgb, edge), fill.a);
    return half4(half3(c.rgb * c.a), c.a) * cover(f);
}"""

@Language("AGSL")
private const val SIDE_LINE_BODY = """
uniform float spread;

half4 main(float2 coord) {
    float3 f = field(coord);
    float lobe = pow(clamp((abs(f.y) - spread) / (1.0 - spread), 0.0, 1.0), 1.4);
    float line = clamp(f.x + 0.5, 0.0, 1.0) * clamp(mix(0.85, 1.25, lobe) - f.x + 0.5, 0.0, 1.0);
    return half4(0.0, 0.0, 0.0, 1.0 - exp(-line * mix(0.2, 0.52, lobe)));
}"""

/** The side line, by its `strength`, and under it the shadow. `shadow`: how far down it falls, how soft it is, how dark. */
@Language("AGSL")
private const val POOL_EDGE_BODY = """
uniform float spread;
uniform float strength;
uniform float3 shadow;

half4 main(float2 coord) {
    float3 f = field(coord);
    float outside = clamp(f.x + 0.5, 0.0, 1.0);
    float lobe = pow(clamp((abs(f.y) - spread) / (1.0 - spread), 0.0, 1.0), 1.4);
    float line = outside * clamp(mix(0.85, 1.25, lobe) - f.x + 0.5, 0.0, 1.0);
    float under = field(coord - float2(0.0, shadow.x)).x;
    float shade = outside * shadow.z * (1.0 - smoothstep(-shadow.y, shadow.y, under));
    return half4(0.0, 0.0, 0.0, 1.0 - exp(-line * strength * mix(0.2, 0.52, lobe)) * (1.0 - shade));
}"""

/** The dark line round both drops, and the shadow a bubble has at rest under the button's: as in [POOL_EDGE_BODY]. */
@Language("AGSL")
private const val DROPS_EDGE_BODY = """
uniform float spread;
uniform float strength;
uniform float3 shadow;

half4 main(float2 coord) {
    float3 f = field(coord);
    float outside = clamp(f.x + 0.5, 0.0, 1.0);
    float lobe = pow(clamp((abs(f.y) - spread) / (1.0 - spread), 0.0, 1.0), 1.4);
    float line = outside * clamp(mix(0.85, 1.25, lobe) - f.x + 0.5, 0.0, 1.0);
    float shade = 0.0;
    if (shadow.z > 0.0) {
        float under = drop(coord - margin - button.xy - float2(0.0, shadow.x), button.zw, corners.y).x;
        shade = outside * shadow.z * (1.0 - smoothstep(-shadow.y, shadow.y, under));
    }
    return half4(0.0, 0.0, 0.0, 1.0 - exp(-line * strength * mix(0.2, 0.52, lobe)) * (1.0 - shade));
}"""

@Language("AGSL")
private const val POOL_WASH_BODY = """
uniform float4 held;
uniform float2 wash;

half4 main(float2 coord) {
    float a = wash.x * (1.0 - smoothstep(0.0, wash.y, piece(coord, held).x)) * cover(field(coord));
    return half4(a, a, a, a);
}"""

/** The fall of a [GlassFlex] spot. */
@Language("AGSL")
private const val POOL_SPOT_BODY = """
uniform float4 spot;
uniform float3 source;

half4 main(float2 coord) {
    float d = length(coord - spot.xy) / max(spot.z, 0.001);
    if (d >= 1.5) return half4(0.0);
    float edge = exp(-3.6);
    float a = 0.393 * (exp(-d * d / 0.625) - edge) / (1.0 - edge) * spot.w * cover(field(coord));
    return half4(half3(source * a), a);
}"""

// The material and the lines round it over the one outline, over two drops, and over a pool of each size there is.
private const val MATERIAL_ALONE = FIELD + MATERIAL_BODY
private const val MATERIAL_DROPS = DROPS + MATERIAL_BODY
private val MATERIAL_POOL = GlassPool.SIZES.associateWith { poolOf(it) + MATERIAL_BODY }
private const val SIDE_LINE_ALONE = FIELD + SIDE_LINE_BODY
private const val SIDE_LINE_DROPS = DROPS + DROPS_EDGE_BODY
private val POOL_EDGE = GlassPool.SIZES.associateWith { poolOf(it) + POOL_EDGE_BODY }
private val POOL_SOLID = GlassPool.SIZES.associateWith { poolOf(it) + SOLID_BODY }
private val POOL_WASH = GlassPool.SIZES.associateWith { poolOf(it) + POOL_WASH_BODY }
private val POOL_SPOT = GlassPool.SIZES.associateWith { poolOf(it) + POOL_SPOT_BODY }
