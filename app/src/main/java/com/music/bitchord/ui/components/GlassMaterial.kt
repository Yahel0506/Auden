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
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.backdrop.BackdropEffectScope
import com.music.bitchord.ui.components.backdrop.RuntimeShader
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
) {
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

/** Skia's blur radius for a [sigma] in pixels. */
private fun blurRadius(sigma: Float): Float = ((sigma - 0.5f) / 0.57735f).coerceAtLeast(0f)

private fun blurred(sigma: Float): RenderEffect? =
    blurRadius(sigma).takeIf { it > 0f }?.let { RenderEffect.createBlurEffect(it, it, Shader.TileMode.CLAMP) }

private infix fun RenderEffect.after(first: RenderEffect?): RenderEffect =
    if (first == null) this else RenderEffect.createChainEffect(this, first)

/**
 * The material over what the backdrop recorded. [gain] multiplies its blurs, 1 as designed. With [drops] it is drawn as
 * those, run together, instead of in the surface's own outline, which is then only the box they move in, [room] pixels
 * larger all round than where they come to rest.
 */
internal fun BackdropEffectScope.glassMaterial(
    dark: Boolean, opacity: Float, gain: Float = 1f, drops: GlassForm? = null, room: Float = 0f,
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || size.minDimension < 1f) return
    val tint = GlassMaterial.tintOf(opacity)
    val side = drops?.side ?: size.minDimension
    val material = GlassMaterial.resolve(side / density, dark, tint)
    // Whole pixels, so the page's letters are recorded on the grid the page draws them on. A drop's is its full size's
    // from the start: it is what the layer is allocated by.
    val margin = if (drops == null) material.margin else GlassMaterial.resolve(drops.fullSide / density, dark, tint).margin
    padding = round((margin * density - room).coerceAtLeast(0f))
    renderEffect = (
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) refracted(material, gain, drops) else flat(material, gain)
        ).asComposeRenderEffect()
}

/** Tells a shader that includes [DROPS] where the two are, [margin] pixels into what it draws. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun android.graphics.RuntimeShader.setDrops(drops: GlassDrops, margin: Float, ovalization: Float) {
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

/** The same for [POOL]. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun android.graphics.RuntimeShader.setPool(pool: GlassPool, margin: Float = 0f, ovalization: Float = 0f) {
    setFloatUniform("margin", margin)
    setFloatUniform("ovalization", ovalization)
    setFloatUniform("pieces", pool.packed)
    setFloatUniform("blend", pool.blend)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun BackdropEffectScope.refracted(material: GlassMaterial, gain: Float, drops: GlassForm?): RenderEffect {
    val radii = cornerRadii ?: FloatArray(4) { size.minDimension / 2f }
    fun pass(code: GlassPass, uniforms: RuntimeShader.() -> Unit): RenderEffect {
        val shader = when (drops) {
            null -> obtainRuntimeShader(code.name, code.alone)
            is GlassDrops -> obtainRuntimeShader(code.name + "Drops", code.drops)
            is GlassPool -> obtainRuntimeShader(code.name + "Pool", code.pool)
        }
        when (drops) {
            null -> {
                shader.setFloatUniform("size", size.width, size.height)
                shader.setFloatUniform("margin", padding)
                shader.setFloatUniform("radii", radii)
                shader.setFloatUniform("ovalization", material.ovalization)
            }
            is GlassDrops -> shader.asAndroidRuntimeShader().setDrops(drops, padding, material.ovalization)
            is GlassPool -> shader.asAndroidRuntimeShader().setPool(drops, padding, material.ovalization)
        }
        shader.uniforms()
        return RenderEffect.createRuntimeShaderEffect(shader.asAndroidRuntimeShader(), "content")
    }
    fun RuntimeShader.matrix(rows: Array<FloatArray>) {
        for (i in 0..2) setFloatUniform("row$i", rows[i])
    }

    val seen = pass(SEEN) {
        setFloatUniform("lens", material.innerAmount * density, material.innerHeight * density)
    } after blurred(material.blur * gain * density)
    val fill = blurred(material.fillBlur * gain * density)
    val blended = RenderEffect.createBlendModeEffect(
        seen,
        pass(FILL_BLEND) {
            setFloatUniform("opacity", material.fillBlend)
            setFloatUniform("outer", 0f, 1f, 0f, 1f)
        } after fill,
        if (material.dark) BlendMode.DARKEN else BlendMode.LIGHTEN,
    )
    val filled = RenderEffect.createBlendModeEffect(
        blended,
        pass(FILL) {
            setFloatUniform("opacity", material.fillOpacity)
            setFloatUniform(
                "outer", material.outerAmount * density, material.outerHeight * density, material.outerOpacity, density,
            )
        } after fill,
        BlendMode.SRC_OVER,
    )
    var face = pass(FACE) {
        setFloatUniform("maxLuminance", material.maxLuminance)
        matrix(
            glassColorMatrix(material.white, material.black, material.saturation, material.filmWhite, material.filmOpacity),
        )
    } after filled
    if (material.bleedOpacity > 0f) {
        // Weighed by the face it falls on, which is why the face is drawn twice.
        val weight = pass(BLEED_WEIGHT) {
            setFloatUniform("bleed", density, material.bleedOpacity)
            setFloatUniform("darken", if (material.dark) 0f else 1f)
        } after face
        val colour = pass(BLEED) {
            setFloatUniform("lens", material.bleed * density, material.bleed * density)
            matrix(glassColorMatrix(material.bleedWhite, material.bleedBlack, material.bleedSaturation))
        } after blurred(material.bleedBlur * density)
        face = RenderEffect.createBlendModeEffect(
            face,
            RenderEffect.createBlendModeEffect(weight, colour, BlendMode.SRC_IN),
            BlendMode.SRC_OVER,
        )
    }
    return pass(LIGHT) {
        setFloatUniform("density", density)
        setFloatUniform("spread", cosine(material.lightSpread), cosine(material.lightSpread * DIFFUSE_SPREAD))
    } after face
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
    val rows = glassColorMatrix(material.white, material.black, material.saturation, material.filmWhite, material.filmOpacity)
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
        val shader = android.graphics.RuntimeShader(FIELD + SIDE_LINE_BODY)
        val half = size.minDimension / 2f
        shader.setFloatUniform("size", size.width, size.height)
        shader.setFloatUniform("margin", 0f)
        shader.setFloatUniform("ovalization", 0f)
        shader.setFloatUniform(
            "radii",
            floatArrayOf(
                shape.topStart.toPx(size, this).coerceAtMost(half),
                shape.topEnd.toPx(size, this).coerceAtMost(half),
                shape.bottomEnd.toPx(size, this).coerceAtMost(half),
                shape.bottomStart.toPx(size, this).coerceAtMost(half),
            ),
        )
        shader.setFloatUniform("spread", cosine(GlassMaterial.resolve(half * 2f / density, dark, 0.5f).sideSpread))
        val brush = ShaderBrush(shader)
        onDrawBehind {
            drawRect(brush, Offset(-3f, -3f), Size(size.width + 6f, size.height + 6f))
        }
    }
}

/** [glassSideLine] round two drops: drawn anew with every move of theirs. */
internal fun Modifier.glassDropsSideLine(dark: Boolean, drops: () -> GlassDrops): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
    return drawWithCache {
        val shader = android.graphics.RuntimeShader(DROPS + SIDE_LINE_BODY)
        val brush = ShaderBrush(shader)
        onDrawBehind {
            val now = drops()
            shader.setDrops(now, 0f, 0f)
            shader.setFloatUniform("spread", cosine(GlassMaterial.resolve(now.side / density, dark, 0.5f).sideSpread))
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
        val shader = android.graphics.RuntimeShader(DROPS + SOLID_BODY)
        val brush = ShaderBrush(shader)
        onDrawBehind {
            shader.setDrops(drops(), 0f, 0f)
            val colour = fill()
            shader.setFloatUniform("fill", colour.red, colour.green, colour.blue, colour.alpha)
            shader.setFloatUniform("rim", rim.red, rim.green, rim.blue, rim.alpha)
            shader.setFloatUniform("line", 0.5f * density)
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
        val shader = android.graphics.RuntimeShader(POOL + POOL_EDGE_BODY)
        val brush = ShaderBrush(shader)
        onDrawBehind {
            val now = pool()
            val material = GlassMaterial.resolve(now.side / density, dark, 0.5f)
            shader.setPool(now)
            shader.setFloatUniform("spread", cosine(material.sideSpread))
            shader.setFloatUniform("shadow", 8f * density, 2f * material.shadowRadius * density, material.shadowOpacity)
            drawRect(brush)
        }
    }
}

/** [solidDrops] for a pool. */
internal fun Modifier.solidPool(fill: Color, rim: Color, pool: () -> GlassPool): Modifier {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return drawBehind { drawPath(pool().path(), fill) }
    return drawWithCache {
        val shader = android.graphics.RuntimeShader(POOL + SOLID_BODY)
        val brush = ShaderBrush(shader)
        onDrawBehind {
            shader.setPool(pool())
            shader.setFloatUniform("fill", fill.red, fill.green, fill.blue, fill.alpha)
            shader.setFloatUniform("rim", rim.red, rim.green, rim.blue, rim.alpha)
            shader.setFloatUniform("line", 0.5f * density)
            drawRect(brush)
        }
    }
}

/** The light a finger lights, running through a whole pool from the piece it is on. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal class PoolLight {
    // One for each light of a frame, kept from one to the next: making one compiles it.
    private val washes = mutableListOf<android.graphics.RuntimeShader>()
    private val spots = mutableListOf<android.graphics.RuntimeShader>()
    private var washed = 0
    private var spotted = 0

    fun begin() {
        washed = 0
        spotted = 0
    }

    private fun MutableList<android.graphics.RuntimeShader>.at(index: Int, body: String) =
        getOrElse(index) { android.graphics.RuntimeShader(POOL + body).also(::add) }

    /** Over all of [held], and fading out within [reach] pixels of it. */
    fun DrawScope.drawWash(pool: GlassPool, held: Rect, strength: Float, reach: Float) {
        val wash = washes.at(washed++, POOL_WASH_BODY)
        wash.setPool(pool)
        wash.setFloatUniform("held", held.center.x, held.center.y, max(0.5f, held.width / 2f), max(0.5f, held.height / 2f))
        wash.setFloatUniform("wash", strength, reach)
        drawRect(ShaderBrush(wash), blendMode = ComposeBlendMode.Plus)
    }

    /** Under the finger, at [at]; [unit] is what [GlassFlex]'s light falls over, in pixels. */
    fun DrawScope.drawSpot(pool: GlassPool, at: Offset, unit: Float, strength: Float, source: Color) {
        val spot = spots.at(spotted++, POOL_SPOT_BODY)
        spot.setPool(pool)
        spot.setFloatUniform("spot", at.x, at.y, unit, strength)
        spot.setFloatUniform("source", source.red, source.green, source.blue)
        drawRect(ShaderBrush(spot), blendMode = ComposeBlendMode.ColorDodge)
    }
}

/** One pass of the material: its [body] over the one outline, over two drops, or over a pool. */
private class GlassPass(val name: String, body: String) {
    val alone = FIELD + body
    val drops = DROPS + body
    val pool = POOL + body
}

private val SEEN by lazy(LazyThreadSafetyMode.NONE) { GlassPass("GlassSeen", SEEN_BODY) }
private val FILL_BLEND by lazy(LazyThreadSafetyMode.NONE) { GlassPass("GlassFillBlend", FILL_BODY) }
private val FILL by lazy(LazyThreadSafetyMode.NONE) { GlassPass("GlassFill", FILL_BODY) }
private val FACE by lazy(LazyThreadSafetyMode.NONE) { GlassPass("GlassFace", FACE_BODY) }
private val BLEED_WEIGHT by lazy(LazyThreadSafetyMode.NONE) { GlassPass("GlassBleedWeight", BLEED_WEIGHT_BODY) }
private val BLEED by lazy(LazyThreadSafetyMode.NONE) { GlassPass("GlassBleed", BLEED_BODY) }
private val LIGHT by lazy(LazyThreadSafetyMode.NONE) { GlassPass("GlassLight", LIGHT_BODY) }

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
private const val FIELD = """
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

/** One drop: a rounded rectangle about the origin, by half its size. Its distance and direction, as `field`'s. */
@Language("AGSL")
private const val DROP = """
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
    return float3(reach + min(max(q.x, q.y), 0.0) - radius, normal);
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
private const val DROPS = """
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

/** The same for a row of them, as many as there are, all round at their ends. */
@Language("AGSL")
private const val POOL = """
uniform float margin;
uniform float ovalization;
uniform float4 pieces[${GlassPool.MOST}];
uniform float blend;
""" + DROP + """
float3 piece(float2 p, float4 at) { return drop(p - at.xy, at.zw, min(at.z, at.w)); }

float3 field(float2 coord) {
    float2 p = coord - margin;
    float3 whole = piece(p, pieces[0]);
    for (int i = 1; i < ${GlassPool.MOST}; i++) {
        whole = joined(whole, piece(p, pieces[i]), blend);
    }
    return whole;
}

float cover(float3 f) { return clamp(0.5 - f.x, 0.0, 1.0); }
""" + BEVEL

@Language("AGSL")
private const val CONTENT = """
uniform shader content;

half3 page(float2 coord) {
    half4 c = content.eval(coord);
    return c.rgb / max(c.a, 0.001);
}
"""

@Language("AGSL")
private const val SEEN_BODY = CONTENT + """
uniform float2 lens;

half4 main(float2 coord) {
    float3 f = field(coord);
    return half4(page(coord + bevel(-f.x, lens.x, lens.y) * f.yz), 1.0);
}"""

/** The blurred page, and over it, in the last dp of the edge, the outer lens. `outer`: amount, height, opacity, band. */
@Language("AGSL")
private const val FILL_BODY = CONTENT + """
uniform float opacity;
uniform float4 outer;

half4 main(float2 coord) {
    half4 fill = half4(page(coord), 1.0) * opacity;
    if (outer.z > 0.0) {
        float3 f = field(coord);
        float band = smoothstep(-outer.w, 0.0, f.x) * outer.z;
        if (band > 0.0) {
            half3 around = page(coord + bevel(-f.x, outer.x, outer.y) * f.yz);
            fill = mix(fill, half4(around, 1.0), band);
        }
    }
    return fill;
}"""

@Language("AGSL")
private const val MATRIX = """
uniform float4 row0;
uniform float4 row1;
uniform float4 row2;

half3 transfer(half3 c) {
    float4 v = float4(c, 1.0);
    return half3(clamp(float3(dot(v, row0), dot(v, row1), dot(v, row2)), 0.0, 1.0));
}
"""

@Language("AGSL")
private const val FACE_BODY = CONTENT + MATRIX + """
uniform float maxLuminance;

half4 main(float2 coord) {
    half3 c = page(coord);
    float luma = max(dot(float3(c), float3(0.2126, 0.7152, 0.0722)), 0.0);
    c *= maxLuminance / max(maxLuminance + (1.0 - maxLuminance) * luma, 0.0001);
    return half4(transfer(c), 1.0);
}"""

/** `bleed`: where it fades in at the edge, and how much of it there is. */
@Language("AGSL")
private const val BLEED_WEIGHT_BODY = CONTENT + """
uniform float2 bleed;
uniform float darken;

half4 main(float2 coord) {
    float3 f = field(coord);
    float luma = clamp(dot(float3(page(coord)), float3(0.2126, 0.7152, 0.0722)), 0.0, 1.0);
    float tone = darken > 0.5 ? luma : 1.0 - luma;
    // From 1 dp outside the edge down to the edge itself: whole everywhere inside.
    float band = 1.0 - smoothstep(0.0, bleed.x, f.x);
    return half4(0.0, 0.0, 0.0, band * tone * tone * tone * bleed.y);
}"""

@Language("AGSL")
private const val BLEED_BODY = CONTENT + MATRIX + """
uniform float2 lens;

half4 main(float2 coord) {
    float3 f = field(coord);
    return half4(transfer(page(coord + bevel(-f.x, lens.x, lens.y) * f.yz)), 1.0);
}"""

/**
 * What lies on the face: a soft shadow inside the edge, falling from above, and the two lights, above and below, each a
 * fine line along the edge with a faint glow under it. They brighten what they fall on rather than paint it white.
 */
@Language("AGSL")
private const val LIGHT_BODY = CONTENT + """
uniform float density;
uniform float2 spread;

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

half4 main(float2 coord) {
    float3 f = field(coord);
    half3 c = page(coord);

    float ring = field(coord - float2(0.0, 8.0 * density)).x / (5.0 * density);
    float band = clamp(falloff(ring * 0.7071) - falloff((ring + 0.8) * 0.7071), 0.0, 1.0);
    c *= 1.0 - 0.06 * band;

    float depth = -f.x;
    float facing = abs(f.z);
    float t = clamp(depth / density, 0.0, 1.0);
    float line = (t < 1.0 ? 0.25 : 0.0) + 0.75 * (1.0 - t);
    float light = line * lobe(depth, density, facing, spread.x);
    float glow = (1.0 - clamp(depth / (8.0 * density), 0.0, 1.0)) * lobe(depth, 8.0 * density, facing, spread.y);
    // A light of amount 0.5 is as it is; the glow's, 0.075, is bent down to almost nothing but its brightest.
    glow = glow / ((1.0 - glow) * 11.3333 + 1.0);
    light = clamp(light + glow, 0.0, 1.0);

    float luma = dot(float3(c), float3(0.2126, 0.7152, 0.0722));
    float3 lit = clamp(1.1765 * float3(c) + (0.912 - 1.1765) * luma + 0.147, 0.0, 1.0);
    return half4(half3(mix(float3(c), lit, light)), 1.0) * cover(f);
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

/** The side line, and under it the shadow. `shadow`: how far down it falls, how soft it is, how dark. */
@Language("AGSL")
private const val POOL_EDGE_BODY = """
uniform float spread;
uniform float3 shadow;

half4 main(float2 coord) {
    float3 f = field(coord);
    float outside = clamp(f.x + 0.5, 0.0, 1.0);
    float lobe = pow(clamp((abs(f.y) - spread) / (1.0 - spread), 0.0, 1.0), 1.4);
    float line = outside * clamp(mix(0.85, 1.25, lobe) - f.x + 0.5, 0.0, 1.0);
    float under = field(coord - float2(0.0, shadow.x)).x;
    float shade = outside * shadow.z * (1.0 - smoothstep(-shadow.y, shadow.y, under));
    return half4(0.0, 0.0, 0.0, 1.0 - exp(-line * mix(0.2, 0.52, lobe)) * (1.0 - shade));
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
