package com.music.bitchord.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.layerBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.rememberLayerBackdrop

/**
 * What is behind the page's own buttons: its picture and colours, without the page's contents. The app's recording
 * ([LocalAppBackdrop]) has the buttons in it, and glass cannot be looked through at itself. Null where there is none.
 */
private val LocalPageBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/** Whether glass is drawn at all: not on a device that cannot, nor with the material set to Solid. */
@Composable
private fun isGlassOn(): Boolean {
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    return isGlassSupported() && !reduceDynamicBlur
}

/** The recording of a page's background over [pageColor], for [pageBackdrop] to make and [OnPageBackdrop] to hand out. */
@Composable
internal fun rememberPageBackdrop(pageColor: Color): LayerBackdrop = rememberLayerBackdrop(
    onDraw = remember(pageColor) {
        {
            drawRect(pageColor)
            drawContent()
        }
    },
)

/** Records what it is put on as [backdrop]. Nothing while there is no glass to read it. */
@Composable
internal fun Modifier.pageBackdrop(backdrop: LayerBackdrop): Modifier = if (isGlassOn()) layerBackdrop(backdrop) else this

/** [content]'s [PageGlassButton]s are glass over [backdrop], which must not have them in it. */
@Composable
internal fun OnPageBackdrop(backdrop: Backdrop, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalPageBackdrop provides backdrop, content = content)

/**
 * A button of the app's liquid glass that lies on a page and scrolls with it. It answers a finger as the bars' do. With
 * the material set to Solid, or where there is no glass, it is a light veil with a hairline edge.
 *
 * A button that is not [enabled] stays, its content dimmed, so what it stands in keeps its shape.
 */
@Composable
internal fun PageGlassButton(
    onClick: () -> Unit,
    shape: CornerBasedShape,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier.then(if (enabled) Modifier.glassPress(shape) else Modifier),
        propagateMinConstraints = true,
    ) {
        Box(Modifier.matchParentSize().pageGlass(shape))
        Box(
            modifier = Modifier
                .clip(shape)
                .clickable(enabled = enabled, onClick = onClick)
                .alpha(if (enabled) 1f else DISABLED_ALPHA),
            contentAlignment = Alignment.Center,
            content = content,
        )
    }
}

@Composable
private fun Modifier.pageGlass(shape: CornerBasedShape): Modifier {
    val page = LocalPageBackdrop.current
    if (page == null || !isGlassOn()) {
        return background(Color.White.copy(alpha = VEIL_ALPHA), shape)
            .border(1.dp, Color.White.copy(alpha = VEIL_EDGE_ALPHA), shape)
    }
    val opacity by AppSettings.glassOpacity.collectAsStateWithLifecycle()
    return glassSurface(page, shape, MaterialTheme.colorScheme.surface.luminance() <= 0.5f, opacity)
}

private const val DISABLED_ALPHA = 0.38f
private const val VEIL_ALPHA = 0.07f
private const val VEIL_EDGE_ALPHA = 0.10f
