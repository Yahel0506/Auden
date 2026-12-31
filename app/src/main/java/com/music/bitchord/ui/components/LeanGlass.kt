package com.music.bitchord.ui.components

import android.graphics.RenderEffect
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import com.music.bitchord.ui.components.backdrop.AtlasPlace
import com.music.bitchord.ui.components.backdrop.BackdropAtlas
import com.music.bitchord.ui.components.backdrop.BackdropEffectScope
import com.music.bitchord.ui.components.backdrop.Milk
import com.music.bitchord.ui.components.backdrop.effects.cornerRadii
import org.intellij.lang.annotations.Language
import kotlin.math.max
import kotlin.math.round

/*
 * Either glass worked out the short way ("Light glass"), and the solid material that lets what is behind it through.
 *
 * The full glasses put up to five pictures of the page side by side on every frame. Here there is one, a sixteenth of the
 * pixels, blurred by a little; and one shader over it, which reads it once (three times in the prism's edge) and does the
 * rest in numbers: the lens that carries the page out to the rim, the face's colours, and the light along the edge. The
 * colours are the full glass's own, and so is the dynamic one's milk, the page's wide blur over the page: that is laid on
 * while the picture is small, and costs the shader nothing. So turning this on changes how much there is to work out and not what it is.
 */

/** What the shader needs, for a piece of one size. Lengths are in dp. */
private class LeanFace(
    val lensAmount: Float,
    val lensHeight: Float,
    /** How far apart the prism's colours are at the rim, as a share of what the lens carries. */
    val split: Float,
    /** The blur of the page, a sigma. */
    val blur: Float,
    val rows: Array<FloatArray>,
    val maxLuminance: Float,
    /** The light along the top and the bottom, and the shade at the sides. */
    val rim: Float,
    /** The wide blur over the page, and how wide it is, a sigma. */
    val milk: Milk? = null,
    val milkBlur: Float = 0f,
) {
    fun mixed(to: LeanFace, t: Float): LeanFace {
        if (t <= 0f) return this
        if (t >= 1f) return to
        fun mix(a: Float, b: Float) = a + (b - a) * t
        return LeanFace(
            mix(lensAmount, to.lensAmount), mix(lensHeight, to.lensHeight), mix(split, to.split), mix(blur, to.blur),
            Array(3) { row -> FloatArray(4) { mix(rows[row][it], to.rows[row][it]) } },
            mix(maxLuminance, to.maxLuminance), mix(rim, to.rim), milk, milkBlur,
        )
    }

    companion object {
        /** Of a piece [side] dp across, there as [role]. */
        fun of(role: GlassRole, side: Float, dark: Boolean, opacity: Float): LeanFace = when {
            GlassChoice.isFrost -> filmed(PrismRecipe.of(role, dark, opacity), FROST_BLUR, 0f)
            GlassChoice.isPrism -> PrismRecipe.of(role, dark, opacity).let {
                filmed(it, if (role == GlassRole.BAR) BAR_BLUR else PANEL_BLUR, RIM)
            }
            else -> {
                val tint = GlassMaterial.tintOf(opacity)
                val full = GlassMaterial.resolve(side, dark, tint)
                    .copy(wash = GlassTint.colour(dark), washAmount = GlassTint.amount(tint))
                LeanFace(
                    lensAmount = full.innerAmount, lensHeight = full.innerHeight, split = 0f,
                    blur = full.blur,
                    rows = full.face(), maxLuminance = full.maxLuminance, rim = RIM,
                    milk = Milk(dark, full.fillBlend, full.fillOpacity), milkBlur = full.fillBlur,
                )
            }
        }

        private fun filmed(recipe: PrismRecipe, blur: Float, rim: Float) = LeanFace(
            -recipe.lensAmount, recipe.lensHeight, if (recipe.lensAmount > 0f) SPLIT else 0f, blur,
            glassColorMatrix(1f, 0f, recipe.saturation).washed(recipe.filmMiddle, recipe.filmMiddle.alpha), 1f, rim,
        )

        private const val BAR_BLUR = 1.6f
        private const val PANEL_BLUR = 9f
        private const val FROST_BLUR = 9f
        private const val SPLIT = 0.22f
        private const val RIM = 1f
    }
}

/** [glassMaterial] the short way: in the surface's own outline, or as [drops], which open from a bar's glass into [role]'s. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun BackdropEffectScope.leanGlass(
    dark: Boolean, opacity: Float, gain: Float, drops: GlassForm?, role: GlassRole, hairline: Color,
): BackdropAtlas {
    val layer = IntSize(size.width.toInt().coerceAtLeast(1), size.height.toInt().coerceAtLeast(1))
    val face = when (drops) {
        null -> LeanFace.of(role, size.minDimension / density, dark, opacity)
        is GlassPool -> LeanFace.of(GlassRole.BAR, drops.side / density, dark, opacity)
        // It goes by its size as it grows, and the recipes that go by what they are for from one to the other.
        is GlassDrops -> LeanFace.of(GlassRole.BAR, drops.side / density, dark, opacity).let {
            if (GlassChoice.isPrism) it.mixed(LeanFace.of(role, drops.side / density, dark, opacity), opened(drops)) else it
        }
    }
    // A sixteenth of the pixels, or a quarter where there are few to begin with.
    val by = if (density >= 2f) 4 else 2
    val place = AtlasPlace(
        region = if (drops is GlassPool) drops.bounds(2f, layer) else IntRect(0, 0, layer.width, layer.height),
        isSoft = false, hasBleed = false, by = by, isLean = true, milk = face.milk,
    )
    val shader = when (drops) {
        null -> glassShader(LEAN_ALONE).also {
            it.setFloatUniform("size", size.width, size.height)
            it.setFloatUniform("margin", 0f)
            it.setFloatUniform("radii", cornerRadii ?: FloatArray(4) { size.minDimension / 2f })
            it.setFloatUniform("ovalization", 0f)
        }
        is GlassDrops -> glassShader(LEAN_DROPS).also { it.setDrops(drops, 0f, 0f) }
        is GlassPool -> glassShader(LEAN_POOL.getValue(drops.held)).also { it.setPool(drops, 0f, 0f) }
    }
    val region = place.region
    shader.setFloatUniform("origin", region.left.toFloat(), region.top.toFloat())
    shader.setFloatUniform("extent", region.width.toFloat(), region.height.toFloat())
    shader.setFloatUniform("page", place.page.width.toFloat(), place.page.height.toFloat(), 1f / by)
    shader.setFloatUniform("density", density)
    shader.setFloatUniform("lens", face.lensAmount * density, face.lensHeight * density, face.split)
    face.rows.forEachIndexed { i, row -> shader.setFloatUniform("face$i", row) }
    shader.setFloatUniform("maxLuminance", face.maxLuminance)
    shader.setFloatUniform("rim", face.rim)
    shader.setFloatUniform("hairline", hairline.red, hairline.green, hairline.blue, hairline.alpha)
    shader.setFloatUniform("line", GLASS_EDGE_WIDTH.value * density)
    // In half pixels, so that glass that grows is not another blur on every frame.
    val sigma = max(0.5f, round(face.blur * gain * density / by * 2f) / 2f)
    return BackdropAtlas(
        place = place, soft = keptBlur(sigma),
        fill = if (face.milk != null) keptBlur(face.milkBlur * gain * density / (by * 4)) else null, bleed = null,
        finish = RenderEffect.createRuntimeShaderEffect(shader, "content").asComposeRenderEffect(),
    )
}

@Language("AGSL")
private const val LEAN_BODY = """
uniform shader content;
uniform float2 origin;
uniform float2 extent;
uniform float3 page;
uniform float density;
uniform float3 lens;
uniform float4 face0;
uniform float4 face1;
uniform float4 face2;
uniform float maxLuminance;
uniform float rim;
uniform float4 hairline;
uniform float line;

float3 seen(float2 p) {
    half4 c = content.eval(clamp(p * page.z, float2(0.5), page.xy - 0.5));
    return float3(c.rgb) / max(float(c.a), 0.001);
}

half4 main(float2 p) {
    if (p.x >= extent.x || p.y >= extent.y) return half4(0.0);
    float3 f = field(p + origin);
    if (f.x > 6.0 * density) return half4(0.0);
    float depth = -f.x;

    float2 bend = float2(0.0);
    if (depth < lens.y) bend = bevel(depth, lens.x, lens.y) * f.yz;
    float3 c = seen(p + bend);
    if (lens.z > 0.0 && depth < lens.y) {
        c.r = seen(p + bend * (1.0 + lens.z)).r;
        c.b = seen(p + bend * (1.0 - lens.z)).b;
    }

    float luma = max(dot(c, float3(0.2126, 0.7152, 0.0722)), 0.0);
    c *= maxLuminance / max(maxLuminance + (1.0 - maxLuminance) * luma, 0.0001);
    float4 v = float4(c, 1.0);
    c = clamp(float3(dot(v, face0), dot(v, face1), dot(v, face2)), 0.0, 1.0);

    if (rim > 0.0 && depth < 7.0 * density) {
        // Lit from above and below: a fine bright line on the edge, over a glow that fades inwards. Shaded at the sides.
        float facing = f.z * f.z;
        float edge = clamp(1.25 - depth / density, 0.0, 1.0);
        float glow = clamp(1.0 - depth / (7.0 * density), 0.0, 1.0);
        c += rim * facing * (0.24 * edge + 0.05 * glow * glow) * (0.35 + 0.65 * c);
        c *= 1.0 - rim * 0.26 * edge * f.y * f.y;
    }
    c = mix(c, hairline.rgb, hairline.a * clamp(line - depth + 0.5, 0.0, 1.0));
    return half4(half3(clamp(c, 0.0, 1.0)), 1.0) * cover(f);
}"""

private const val LEAN_ALONE = FIELD + LEAN_BODY
private const val LEAN_DROPS = DROPS + LEAN_BODY
private val LEAN_POOL = GlassPool.SIZES.associateWith { poolOf(it) + LEAN_BODY }

/** What [glassShader] makes ready ahead of its first use. */
internal val LEAN_SHADERS: List<String> get() = listOf(LEAN_ALONE, LEAN_DROPS) + LEAN_POOL.values
