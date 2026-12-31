/*
 * Vendored from Kyant0/backdrop v2.0.0 (io.github.kyant0:backdrop)
 * https://github.com/Kyant0/backdrop — Copyright 2025 Kyant0, Apache License 2.0
 *
 * Vendored so the library ships as source with this app (binary AARs compiled
 * against older Compose broke at runtime) and to add a backdrop resolution
 * scale for cheaper effect rendering. KMP expect/actual declarations were
 * merged into this single Android source set. Package renamed accordingly.
 */
package com.music.bitchord.ui.components.backdrop

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.ObserverModifierNode
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.observeReads
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.music.bitchord.ui.components.backdrop.backdrops.LayerBackdrop
import com.music.bitchord.ui.components.backdrop.highlight.Highlight
import com.music.bitchord.ui.components.backdrop.highlight.HighlightElement
import com.music.bitchord.ui.components.backdrop.internal.ShapeProvider
import com.music.bitchord.ui.components.backdrop.internal.recordLayer
import com.music.bitchord.ui.components.backdrop.shadow.InnerShadow
import com.music.bitchord.ui.components.backdrop.shadow.InnerShadowElement
import com.music.bitchord.ui.components.backdrop.shadow.Shadow
import com.music.bitchord.ui.components.backdrop.shadow.ShadowElement

private val DefaultHighlight = { Highlight.Default }
private val DefaultShadow = { Shadow.Default }
private val DefaultOnDrawBackdrop: DrawScope.(DrawScope.() -> Unit) -> Unit = { it() }

fun Modifier.drawPlainBackdrop(
    backdrop: Backdrop,
    shape: () -> Shape,
    effects: BackdropEffectScope.() -> Unit,
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
    exportedBackdrop: LayerBackdrop? = null,
    onDrawBehind: (DrawScope.() -> Unit)? = null,
    onDrawBackdrop: DrawScope.(drawBackdrop: DrawScope.() -> Unit) -> Unit = DefaultOnDrawBackdrop,
    onDrawSurface: (DrawScope.() -> Unit)? = null,
    onDrawFront: (DrawScope.() -> Unit)? = null
): Modifier {
    val shapeProvider = ShapeProvider(shape)
    return this
        .then(
            if (layerBlock != null) {
                Modifier.graphicsLayer(layerBlock)
            } else {
                Modifier
            }
        )
        .then(
            DrawBackdropElement(
                backdrop = backdrop,
                shapeProvider = shapeProvider,
                effects = effects,
                layerBlock = layerBlock,
                exportedBackdrop = exportedBackdrop,
                onDrawBehind = onDrawBehind,
                onDrawBackdrop = onDrawBackdrop,
                onDrawSurface = onDrawSurface,
                onDrawFront = onDrawFront,
                backdropScale = 1f
            )
        )
}

fun Modifier.drawBackdrop(
    backdrop: Backdrop,
    shape: () -> Shape,
    effects: BackdropEffectScope.() -> Unit,
    highlight: (() -> Highlight?)? = DefaultHighlight,
    shadow: (() -> Shadow?)? = DefaultShadow,
    innerShadow: (() -> InnerShadow?)? = null,
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
    exportedBackdrop: LayerBackdrop? = null,
    onDrawBehind: (DrawScope.() -> Unit)? = null,
    onDrawBackdrop: DrawScope.(drawBackdrop: DrawScope.() -> Unit) -> Unit = DefaultOnDrawBackdrop,
    onDrawSurface: (DrawScope.() -> Unit)? = null,
    onDrawFront: (DrawScope.() -> Unit)? = null,
    // Vendored addition: records the backdrop into a layer at this fraction of the
    // surface resolution and draws it scaled back up, so the RenderEffect chain
    // processes far fewer pixels. Pixel-sized effect parameters (blur radius, lens
    // refraction) must be pre-multiplied by the same factor by the caller; the blur
    // hides the upscaling. 1f keeps the original full resolution behavior.
    backdropScale: Float = 1f,
    // Vendored addition: how strongly the page behind lends its own colour to the rim (0 = none). The backdrop
    // is drawn again, brighter and more saturated, over a thin ring along the edge and fading in for a few dp.
    edgeTint: Float = 0f,
    // Vendored addition: for effects that read past the surface's edge, into the padding they ask for. A
    // RenderEffect is only worked out where it is drawn, which here is inside the surface's shape: its shaders
    // found nothing outside it, or whatever else shared the texture. True draws the effect whole, padding and
    // all, into a layer of its own, and that layer inside the shape.
    readsOutside: Boolean = false
): Modifier {
    val shapeProvider = ShapeProvider(shape)
    return this
        .then(
            if (layerBlock != null) {
                Modifier.graphicsLayer(layerBlock)
            } else {
                Modifier
            }
        )
        .then(
            if (innerShadow != null) {
                InnerShadowElement(
                    shapeProvider = shapeProvider,
                    shadow = innerShadow
                )
            } else {
                Modifier
            }
        )
        .then(
            if (shadow != null) {
                ShadowElement(
                    shapeProvider = shapeProvider,
                    shadow = shadow
                )
            } else {
                Modifier
            }
        )
        .then(
            if (highlight != null) {
                HighlightElement(
                    shapeProvider = shapeProvider,
                    highlight = highlight
                )
            } else {
                Modifier
            }
        )
        .then(
            DrawBackdropElement(
                backdrop = backdrop,
                shapeProvider = shapeProvider,
                effects = effects,
                layerBlock = layerBlock,
                exportedBackdrop = exportedBackdrop,
                onDrawBehind = onDrawBehind,
                onDrawBackdrop = onDrawBackdrop,
                onDrawSurface = onDrawSurface,
                onDrawFront = onDrawFront,
                backdropScale = backdropScale.coerceIn(0.05f, 1f),
                edgeTint = edgeTint,
                readsOutside = readsOutside
            )
        )
}

private class DrawBackdropElement(
    val backdrop: Backdrop,
    val shapeProvider: ShapeProvider,
    val effects: BackdropEffectScope.() -> Unit,
    val layerBlock: (GraphicsLayerScope.() -> Unit)?,
    val exportedBackdrop: LayerBackdrop?,
    val onDrawBehind: (DrawScope.() -> Unit)?,
    val onDrawBackdrop: DrawScope.(drawBackdrop: DrawScope.() -> Unit) -> Unit,
    val onDrawSurface: (DrawScope.() -> Unit)?,
    val onDrawFront: (DrawScope.() -> Unit)?,
    val backdropScale: Float,
    val edgeTint: Float = 0f,
    val readsOutside: Boolean = false
) : ModifierNodeElement<DrawBackdropNode>() {

    override fun create(): DrawBackdropNode {
        return DrawBackdropNode(
            backdrop = backdrop,
            shapeProvider = shapeProvider,
            effects = effects,
            layerBlock = layerBlock,
            exportedBackdrop = exportedBackdrop,
            onDrawBehind = onDrawBehind,
            onDrawBackdrop = onDrawBackdrop,
            onDrawSurface = onDrawSurface,
            onDrawFront = onDrawFront,
            backdropScale = backdropScale,
            edgeTint = edgeTint,
            readsOutside = readsOutside
        )
    }

    override fun update(node: DrawBackdropNode) {
        node.backdrop = backdrop
        node.shapeProvider = shapeProvider
        node.effects = effects
        node.layerBlock = layerBlock
        if (node.exportedBackdrop != exportedBackdrop) {
            node.exportedBackdrop?.layerCoordinates = null
            node.exportedBackdrop = exportedBackdrop
        }
        node.onDrawBehind = onDrawBehind
        node.onDrawBackdrop = onDrawBackdrop
        node.onDrawSurface = onDrawSurface
        node.onDrawFront = onDrawFront
        node.backdropScale = backdropScale
        node.edgeTint = edgeTint
        node.readsOutside = readsOutside
        node.invalidateDrawCache()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "drawBackdrop"
        properties["backdrop"] = backdrop
        properties["shapeProvider"] = shapeProvider
        properties["effects"] = effects
        properties["layerBlock"] = layerBlock
        properties["exportedBackdrop"] = exportedBackdrop
        properties["onDrawBehind"] = onDrawBehind
        properties["onDrawBackdrop"] = onDrawBackdrop
        properties["onDrawSurface"] = onDrawSurface
        properties["onDrawFront"] = onDrawFront
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is DrawBackdropElement) return false

        if (backdrop != other.backdrop) return false
        if (shapeProvider != other.shapeProvider) return false
        if (effects != other.effects) return false
        if (layerBlock != other.layerBlock) return false
        if (exportedBackdrop != other.exportedBackdrop) return false
        if (onDrawBehind != other.onDrawBehind) return false
        if (onDrawBackdrop != other.onDrawBackdrop) return false
        if (onDrawSurface != other.onDrawSurface) return false
        if (onDrawFront != other.onDrawFront) return false
        if (backdropScale != other.backdropScale) return false
        if (edgeTint != other.edgeTint) return false
        if (readsOutside != other.readsOutside) return false

        return true
    }

    override fun hashCode(): Int {
        var result = backdrop.hashCode()
        result = 31 * result + shapeProvider.hashCode()
        result = 31 * result + effects.hashCode()
        result = 31 * result + (layerBlock?.hashCode() ?: 0)
        result = 31 * result + (exportedBackdrop?.hashCode() ?: 0)
        result = 31 * result + (onDrawBehind?.hashCode() ?: 0)
        result = 31 * result + onDrawBackdrop.hashCode()
        result = 31 * result + (onDrawSurface?.hashCode() ?: 0)
        result = 31 * result + (onDrawFront?.hashCode() ?: 0)
        result = 31 * result + backdropScale.hashCode()
        result = 31 * result + edgeTint.hashCode()
        result = 31 * result + readsOutside.hashCode()
        return result
    }
}

private class DrawBackdropNode(
    var backdrop: Backdrop,
    var shapeProvider: ShapeProvider,
    var effects: BackdropEffectScope.() -> Unit,
    var layerBlock: (GraphicsLayerScope.() -> Unit)?,
    var exportedBackdrop: LayerBackdrop?,
    var onDrawBehind: (DrawScope.() -> Unit)?,
    var onDrawBackdrop: DrawScope.(drawBackdrop: DrawScope.() -> Unit) -> Unit,
    var onDrawSurface: (DrawScope.() -> Unit)?,
    var onDrawFront: (DrawScope.() -> Unit)?,
    var backdropScale: Float,
    var edgeTint: Float = 0f,
    var readsOutside: Boolean = false
) : LayoutModifierNode, DrawModifierNode, GlobalPositionAwareModifierNode, ObserverModifierNode, Modifier.Node() {

    private val effectScope =
        object : BackdropEffectScopeImpl() {

            override val shape: Shape get() = shapeProvider.innerShape
        }

    private var graphicsLayer: GraphicsLayer? = null

    /** The effect drawn whole, for one that [readsOutside]; made when first needed. */
    private var wholeLayer: GraphicsLayer? = null

    /** The pictures a [BackdropAtlas] is put together from, and it; each made when first needed. */
    private val atlasLayers = arrayOfNulls<GraphicsLayer>(ATLAS_LAYERS)

    /** Read as it is drawn: another place is another recording. */
    private var atlasPlace by mutableStateOf<AtlasPlace?>(null)

    /** What the atlas's layers hold, if that can be told. */
    private var recorded: AtlasPicture? = null

    private val layoutLayerBlock: GraphicsLayerScope.() -> Unit = {
        clip = true
        shape = shapeProvider.shape
        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
    }

    private var layoutCoordinates: LayoutCoordinates? by mutableStateOf(null, neverEqualPolicy())

    private var padding by mutableFloatStateOf(0f)

    private val recordBackdropBlock: (DrawScope.() -> Unit) = {
        val canvas = drawContext.canvas
        val padding = padding
        val scale = backdropScale

        if (padding != 0f) {
            canvas.translate(padding, padding)
        }
        // Vendored addition: draw the backdrop content downscaled so the recorded
        // layer (and therefore the RenderEffect chain) covers fewer pixels.
        if (scale != 1f) {
            canvas.scale(scale, scale)
        }
        onDrawBackdrop {
            with(backdrop) {
                drawBackdrop(
                    density = effectScope,
                    coordinates = layoutCoordinates,
                    layerBlock = layerBlock
                )
            }
        }
        if (scale != 1f) {
            canvas.scale(1f / scale, 1f / scale)
        }
        if (padding != 0f) {
            canvas.translate(-padding, -padding)
        }
    }

    private fun atlasLayer(index: Int): GraphicsLayer =
        atlasLayers[index] ?: requireGraphicsContext().createGraphicsLayer().also {
            it.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
            atlasLayers[index] = it
        }

    /** The backdrop recorded once, its blurs made small out of that, and all of them side by side under one shader. */
    private fun DrawScope.drawAtlas(page: GraphicsLayer, place: AtlasPlace) {
        val node = this@DrawBackdropNode
        val region = place.region
        val whole = place.page
        // A drop that moves over a still changes only what the shader makes of the picture, not the picture: its blurs are
        // made once, not on every frame of the way.
        val picture = if (layerBlock == null) backdrop.picture(layoutCoordinates) else null
        val now = picture?.let { AtlasPicture(it, place, padding, backdropScale, density) }
        if (now == null || now != recorded) {
            page.topLeft = IntOffset.Zero
            recordLayer(node, page, size = whole) {
                scale(1f / place.by, pivot = Offset.Zero) {
                    translate(-region.left.toFloat(), -region.top.toFloat()) { recordBackdropBlock() }
                }
            }
            if (place.isLean) {
                val wide = if (place.milk != null) atlasLayer(ATLAS_FILL) else null
                if (wide != null) recordLayer(node, wide, size = place.wide) { scale(0.25f, pivot = Offset.Zero) { drawLayer(page) } }
                recordLayer(node, atlasLayer(ATLAS_WHOLE), size = place.size) {
                    clipRect(0f, 0f, whole.width.toFloat(), whole.height.toFloat()) {
                        drawLayer(page)
                        val milk = place.milk
                        if (wide != null && milk != null) {
                            lay(wide, whole, milk.blend, if (milk.darken) BlendMode.Darken else BlendMode.Lighten)
                            lay(wide, whole, milk.cover, BlendMode.SrcOver)
                        }
                    }
                }
            } else {
                recordPictures(page, place)
            }
        }
        recorded = now
        // The shader is only given what it is drawn over, so it is drawn over all of it, here.
        val drawn = wholeLayer ?: requireGraphicsContext().createGraphicsLayer().also {
            it.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
            wholeLayer = it
        }
        val atlas = atlasLayer(ATLAS_WHOLE)
        recordLayer(node, drawn, size = place.size) { drawLayer(atlas) }
        drawn.topLeft = IntOffset(region.left - padding.toInt(), region.top - padding.toInt())
        drawRecordedBackdrop()
    }

    /** [wide] over all of a page of [size], [amount] of it. */
    private fun DrawScope.lay(wide: GraphicsLayer, size: IntSize, amount: Float, blend: BlendMode) {
        if (amount <= 0f) return
        drawIntoCanvas { canvas ->
            canvas.saveLayer(
                Rect(0f, 0f, size.width.toFloat(), size.height.toFloat()),
                Paint().apply { alpha = amount.coerceAtMost(1f); blendMode = blend },
            )
            scale(4f, pivot = Offset.Zero) { drawLayer(wide) }
            canvas.restore()
        }
    }

    /** The blurs of [page], and all of them beside it. */
    private fun DrawScope.recordPictures(page: GraphicsLayer, place: AtlasPlace) {
        val node = this@DrawBackdropNode
        val whole = place.page
        val fill = atlasLayer(ATLAS_FILL)
        // Straight from the page, whatever its size: what a quarter of it misses is under the blur it is for.
        recordLayer(node, fill, size = place.fill) { scale(place.by / 4f, pivot = Offset.Zero) { drawLayer(page) } }
        val bleed = if (place.hasBleed) atlasLayer(ATLAS_BLEED) else null
        if (bleed != null) {
            recordLayer(node, bleed, size = place.bleed) { scale(0.5f, pivot = Offset.Zero) { drawLayer(fill) } }
        }
        val seen = if (place.isSoft) atlasLayer(ATLAS_SOFT) else page
        if (seen !== page) recordLayer(node, seen, size = whole) { drawLayer(page) }

        val atlas = atlasLayer(ATLAS_WHOLE)
        recordLayer(node, atlas, size = place.size) {
            // A blur reaches past its own picture, which here is into the next one.
            clipRect(0f, 0f, whole.width.toFloat(), whole.height.toFloat()) { drawLayer(seen) }
            translate(place.strip.toFloat(), 0f) {
                clipRect(0f, 0f, place.fill.width.toFloat(), place.fill.height.toFloat()) { drawLayer(fill) }
                if (bleed != null) {
                    translate(0f, place.bleedTop.toFloat()) {
                        clipRect(0f, 0f, place.bleed.width.toFloat(), place.bleed.height.toFloat()) { drawLayer(bleed) }
                    }
                }
            }
        }
    }

    private val drawBackdropLayer: DrawScope.() -> Unit = {
        val layer = graphicsLayer
        val place = atlasPlace
        if (layer != null && place != null) {
            drawAtlas(layer, place)
        } else if (layer != null) {
            recorded = null
            val padding = padding
            val scale = backdropScale

            recordLayer(
                this@DrawBackdropNode,
                layer,
                size = IntSize(
                    ((size.width * scale).toInt() + padding.toInt() * 2).coerceAtLeast(1),
                    ((size.height * scale).toInt() + padding.toInt() * 2).coerceAtLeast(1)
                ),
                block = recordBackdropBlock
            )

            val topLeft =
                if (padding != 0f) IntOffset(-padding.toInt(), -padding.toInt())
                else IntOffset.Zero
            if (readsOutside) {
                val whole = wholeLayer ?: requireGraphicsContext().createGraphicsLayer().also {
                    it.compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
                    wholeLayer = it
                }
                layer.topLeft = IntOffset.Zero
                recordLayer(this@DrawBackdropNode, whole, size = layer.size) { drawLayer(layer) }
                whole.topLeft = topLeft
            } else {
                layer.topLeft = topLeft
            }
            drawRecordedBackdrop()
        }
    }

    // Vendored change: the export below draws the layer this frame already
    // recorded, rather than recording the backdrop a second time. Upstream
    // re-runs the whole capture and effect chain for the export, which doubles
    // the surface's cost on every frame it is exported.
    private val drawRecordedBackdrop: DrawScope.() -> Unit = {
        val layer = if (readsOutside || atlasPlace != null) wholeLayer else graphicsLayer
        if (layer != null) {
            val scale = backdropScale
            if (scale != 1f) {
                // Vendored addition: stretch the low resolution layer back over the
                // full surface; the blur in the effect chain masks the upscaling.
                scale(1f / scale, pivot = Offset.Zero) {
                    drawLayer(layer)
                }
            } else {
                drawLayer(layer)
            }
        }
    }

    private val tintPaint = androidx.compose.ui.graphics.Paint().apply {
        colorFilter = androidx.compose.ui.graphics.ColorFilter.colorMatrix(
            androidx.compose.ui.graphics.ColorMatrix().apply {
                setToSaturation(1.5f)
                // Some white stays in it: the line is the page's colour lightened, not the colour alone.
                timesAssign(
                    androidx.compose.ui.graphics.ColorMatrix(
                        floatArrayOf(
                            1f, 0f, 0f, 0f, 70f,
                            0f, 1f, 0f, 0f, 70f,
                            0f, 0f, 1f, 0f, 70f,
                            0f, 0f, 0f, 1f, 0f,
                        ),
                    ),
                )
            },
        )
    }

    /**
     * The page behind, in its own colours and more saturated, along the rim: the backdrop drawn a second time through
     * one thin line at the edge. A single line, not a fade, so there is no stepping to see.
     */
    private fun DrawScope.drawEdgeTint() {
        if (graphicsLayer == null) return
        val inset = 1.2.dp.toPx()
        if (size.minDimension <= inset * 2f) return
        val outline = shapeProvider.shape.createOutline(size, layoutDirection, this)
        val inner = androidx.compose.ui.graphics.Path().apply {
            when (outline) {
                is androidx.compose.ui.graphics.Outline.Rounded -> {
                    val r = outline.roundRect
                    addRoundRect(
                        androidx.compose.ui.geometry.RoundRect(
                            r.left + inset, r.top + inset, r.right - inset, r.bottom - inset,
                            androidx.compose.ui.geometry.CornerRadius(
                                (r.topLeftCornerRadius.x - inset).coerceAtLeast(0f),
                                (r.topLeftCornerRadius.y - inset).coerceAtLeast(0f),
                            ),
                        ),
                    )
                }
                is androidx.compose.ui.graphics.Outline.Generic -> addPath(outline.path)
                is androidx.compose.ui.graphics.Outline.Rectangle -> addRect(outline.rect.deflate(inset))
            }
        }
        tintPaint.alpha = edgeTint.coerceIn(0f, 1f)
        clipPath(inner, androidx.compose.ui.graphics.ClipOp.Difference) {
            drawIntoCanvas { canvas ->
                canvas.saveLayer(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height), tintPaint)
                drawRecordedBackdrop()
                // Only along the top and the bottom: the line fades out before the round ends, so it does not go
                // round the pill.
                drawRect(
                    brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                        0f to androidx.compose.ui.graphics.Color.Transparent,
                        0.22f to androidx.compose.ui.graphics.Color.Black,
                        0.78f to androidx.compose.ui.graphics.Color.Black,
                        1f to androidx.compose.ui.graphics.Color.Transparent,
                    ),
                    size = size,
                    blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                )
                canvas.restore()
            }
        }
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        return layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(IntOffset.Zero, layerBlock = layoutLayerBlock)
        }
    }

    override fun ContentDrawScope.draw() {
        if (effectScope.update(this, backdropScale)) {
            // Vendored change: observed here too. This is the first run with a size, so what the effects read is often read
            // for the first time now, and unobserved a change in it left the glass as it was until it was resized.
            observeEffects()
        }

        onDrawBehind?.invoke(this)
        drawBackdropLayer()
        onDrawSurface?.invoke(this)
        if (edgeTint > 0f) drawEdgeTint()
        drawContent()
        onDrawFront?.invoke(this)

        exportedBackdrop?.graphicsLayer?.let { layer ->
            recordLayer(this@DrawBackdropNode, layer) {
                onDrawBehind?.invoke(this)
                drawRecordedBackdrop()
                onDrawSurface?.invoke(this)
                onDrawFront?.invoke(this)
                // Vendored addition: what only the exported copy carries.
                this@DrawBackdropNode.exportedBackdrop?.onExport?.invoke(this)
            }
        }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        if (coordinates.isAttached) {
            if (backdrop.isCoordinatesDependent) {
                layoutCoordinates = coordinates
            } else {
                if (layoutCoordinates != null) {
                    layoutCoordinates = null
                }
            }
            exportedBackdrop?.layerCoordinates = coordinates
        }
    }

    override fun onObservedReadsChanged() {
        invalidateDrawCache()
        // Vendored addition: new effects on the layers are not drawn until something asks for a frame.
        invalidateDraw()
    }

    fun invalidateDrawCache() {
        observeEffects()
    }

    private fun observeEffects() {
        observeReads { updateEffects() }
    }

    private fun updateEffects() {
        if (!isRenderEffectSupported()) return

        effectScope.apply(effects)
        val atlas = effectScope.atlas
        graphicsLayer?.let { layer ->
            layer.renderEffect = if (atlas == null) effectScope.renderEffect else if (atlas.place.isLean) atlas.soft else null
            // Read by more than one picture, so drawn once into one of its own.
            layer.compositingStrategy =
                if (atlas == null) androidx.compose.ui.graphics.layer.CompositingStrategy.Auto
                else androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
        }
        if (atlas != null) {
            if (atlas.place.isSoft && !atlas.place.isLean) atlasLayer(ATLAS_SOFT).renderEffect = atlas.soft
            if (!atlas.place.isLean || atlas.place.milk != null) atlasLayer(ATLAS_FILL).renderEffect = atlas.fill
            if (atlas.place.hasBleed) atlasLayer(ATLAS_BLEED).renderEffect = atlas.bleed
            atlasLayer(ATLAS_WHOLE).renderEffect = atlas.finish
        }
        atlasPlace = atlas?.place
        padding = effectScope.padding
    }

    override fun onAttach() {
        val graphicsContext = requireGraphicsContext()
        graphicsLayer = graphicsContext.createGraphicsLayer()

        observeEffects()
    }

    override fun onDetach() {
        val graphicsContext = requireGraphicsContext()
        graphicsLayer?.let { layer ->
            graphicsContext.releaseGraphicsLayer(layer)
            graphicsLayer = null
        }
        wholeLayer?.let { layer ->
            graphicsContext.releaseGraphicsLayer(layer)
            wholeLayer = null
        }
        for (i in atlasLayers.indices) {
            atlasLayers[i]?.let(graphicsContext::releaseGraphicsLayer)
            atlasLayers[i] = null
        }
        recorded = null

        effectScope.reset()
        layoutCoordinates = null
        exportedBackdrop?.layerCoordinates = null
    }
}

/** All that a recording of the backdrop into an atlas depends on. */
private data class AtlasPicture(
    val of: Any, val place: AtlasPlace, val padding: Float, val scale: Float, val density: Float,
)

private const val ATLAS_FILL = 0
private const val ATLAS_BLEED = 1
private const val ATLAS_SOFT = 2
private const val ATLAS_WHOLE = 3
private const val ATLAS_LAYERS = 4
