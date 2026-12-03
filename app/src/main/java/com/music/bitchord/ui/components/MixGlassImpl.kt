package com.music.bitchord.ui.components

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.backdrop.backdrops.layerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberLayerBackdrop
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.components.backdrop.effects.blur
import com.music.bitchord.ui.components.backdrop.effects.lens
import com.music.bitchord.ui.components.backdrop.effects.runtimeShaderEffect
import com.music.bitchord.ui.components.backdrop.highlight.Highlight
import com.music.bitchord.ui.components.backdrop.highlight.HighlightStyle
import com.music.bitchord.ui.components.backdrop.shadow.Shadow
import com.music.bitchord.ui.screens.FallbackMixGlass
import com.music.bitchord.ui.screens.MixGlass
import com.music.bitchord.ui.screens.MixLens
import org.intellij.lang.annotations.Language

/**
 * The glass of the generated lists' covers, on the app's own Liquid Glass (the vendored backdrop): the cover's scene
 * is recorded once and the lens samples it — its centre enlarged, the picture curving in a band along the edge — with
 * one fine specular edge lit from the top left and a soft shadow. Android 13 and later get the refraction; 12 a
 * light blur under the same edge; the rest the plain pane of [FallbackMixGlass].
 */
object AppMixGlass : MixGlass {
    @Language("AGSL")
    private const val MAGNIFY = """
uniform shader content;
uniform float2 center;
uniform float zoom;
half4 main(float2 coord) {
    return content.eval(center + (coord - center) / zoom);
}"""

    /** The lit edge, made stronger for a lens that has to be seen moving ([MixLens.rim]). */
    private fun edge(rim: Float) = Highlight(
        width = 0.6.dp * rim,
        blurRadius = 0.3.dp * rim,
        // The shader lights where the edge faces this way: 225° is up and to the left.
        style = HighlightStyle.Default(color = Color.White.copy(alpha = 0.95f), angle = 225f, falloff = 3.2f),
    )
    private val SHADOW = Shadow(radius = 14.dp, offset = DpOffset(0.dp, 4.dp), color = Color.Black.copy(alpha = 0.28f))

    @Composable
    override fun Scene(modifier: Modifier, lens: MixLens?, scene: @Composable BoxScope.() -> Unit) {
        if (lens == null || !isGlassSupported()) {
            FallbackMixGlass.Scene(modifier, lens, scene)
            return
        }
        val backdrop = rememberLayerBackdrop()
        Box(modifier) {
            Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) { scene() }
            Box(
                Modifier
                    .layout { measurable, _ ->
                        val r = lens.rect()
                        val p = measurable.measure(Constraints.fixed(r.width.toInt().coerceAtLeast(1), r.height.toInt().coerceAtLeast(1)))
                        layout(p.width, p.height) { p.place(IntOffset(r.left.toInt(), r.top.toInt())) }
                    }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = { RoundedCornerShape(lens.cornerPx()) },
                        effects = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val centre = size
                                val pad = padding
                                val k = (lens.strength?.invoke() ?: 1f).coerceIn(0f, 1f)
                                runtimeShaderEffect("MixMagnify", MAGNIFY, "content") {
                                    setFloatUniform("center", centre.width / 2f + pad, centre.height / 2f + pad)
                                    setFloatUniform("zoom", 1f + (lens.zoom - 1f) * k)
                                }
                                if (k > 0.001f) lens(refractionHeight = lens.bendPx * k, refractionAmount = lens.bendPx * lens.amount * k)
                            } else {
                                blur(1.5f * density)
                            }
                        },
                        highlight = { edge(lens.rim * (lens.strength?.invoke() ?: 1f).coerceIn(0f, 1f)) },
                        shadow = { SHADOW },
                    ),
            )
        }
    }
}
