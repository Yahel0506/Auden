package com.music.bitchord.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import com.music.bitchord.ui.player.AmbientMotion
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toRect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import com.music.bitchord.ui.player.LocalPlayerFrost
import com.music.bitchord.ui.utils.containSheetGestures
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/** What a panel comes out of: the bounds of what was pressed, in the window, and that itself where it can be moved. */
internal class MorphOrigin(
    val button: Rect,
    val source: MenuSource? = null,
    /** Where on it the finger was, for something too wide to come out of the middle of. */
    val touch: Offset? = source?.touch,
)

/** Whether a panel can go back into this: it has its place, and nothing else has come out of that since. */
internal fun MenuSource?.isStillThere(): () -> Boolean = { this == null || isThere && !MenuAnchor.isPast(this) }

/** Whether a finger has come down on this since now. */
internal fun MenuSource?.isTouchedFromNow(): () -> Boolean {
    val before = this?.touches ?: 0
    return { this != null && touches != before }
}

/** Where an open panel goes, and which end of it the button is at: 0 its top, 1 its foot. */
internal class MorphPlace(val at: IntOffset, val hangs: Float)

/** The room round the drops for the springs' swing past where they are going: a tall panel's goes the furthest. */
private val MORPH_ROOM = 44.dp

/** How far out of focus what is on the panel, or on the button, is where it comes in and goes. */
private val ROWS_BLUR = 4.dp

/** One drop, wherever it is in what it is the shape of. */
private class DropShape(private val drop: RoundRect) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = Outline.Rounded(drop)
}

/** The two drops of [morph] in the app's glass over [backdrop], or in a plain slab with none. */
@Composable
private fun Modifier.dropsSurface(
    morph: LiquidMorph, backdrop: Backdrop?, fill: Color, rim: Color, fromBubble: Boolean, role: GlassRole,
): Modifier {
    val drops = morph::drops
    val shown = graphicsLayer {
        alpha = morph.primed { presence() * held() }
        // The line round the glass and the glass lie side by side, so there is nothing to fade as one: a picture of all of
        // it, for only the moments it comes in and melts away, is memory asked for just then.
        compositingStrategy = CompositingStrategy.ModulateAlpha
    }
    if (backdrop == null) {
        // From the fill of the bar's bubbles to the panel's.
        val from = if (fromBubble) MaterialTheme.colorScheme.surface else fill
        return shown.solidDrops({ lerp(from.tinted(), fill.tinted(), morph.share()) }, solidRim(rim, fill), drops)
    }
    val dark = navGlassTint().luminance() <= 0.5f
    val opacity by AppSettings.glassOpacity.collectAsStateWithLifecycle()
    return shown
        .then(if (GlassChoice.isLean) Modifier else Modifier.glassDropsSideLine(dark, drops))
        // Android 12 has no shaders to draw the drops with, so what they draw is cut to them.
        .then(if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Modifier.clipToDrops(drops) else Modifier)
        .drawBackdrop(
            backdrop = backdrop,
            shape = { RectangleShape },
            effects = {
                glassMaterial(
                    dark, opacity, drops = morph.drops(), room = MORPH_ROOM.toPx(), coarse = backdrop.isCoarse,
                    role = role, hairline = rim,
                )
            },
            highlight = null,
            shadow = null,
            // Read as it is drawn too, so that every move of theirs is a new frame of it.
            onDrawBehind = { morph.drops() },
            readsOutside = true,
        )
}

/**
 * A panel of the app's glass as [morph] has it: what was pressed turning into it, the page dimmed behind. Menus and alerts
 * are this; they differ in where the open panel goes ([place]) and in what is on it. Whoever shows it runs the [morph] and
 * takes the origin's source out of its place for as long.
 */
@Composable
internal fun MorphPanel(
    morph: LiquidMorph,
    open: Boolean,
    origin: MorphOrigin?,
    onDismiss: () -> Unit,
    /** What the glass is over; with none the panel is a plain slab of [fill]. */
    backdrop: Backdrop?,
    fill: Color,
    rim: Color,
    scrim: Color,
    corner: Dp,
    kind: FlexKind,
    place: MeasureScope.(screen: IntSize, button: Rect?, measure: (Constraints) -> IntSize) -> MorphPlace,
    modifier: Modifier = Modifier,
    additive: Boolean = false,
    blurs: Boolean = true,
    /** Between the page and the scrim, coming in with it. */
    behind: Modifier = Modifier,
    /** What is at the top of the panel and never [additive], as a picture can't be. */
    header: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val flex = rememberGlassFlex(kind)
    // What moves on the page for its own sake holds still under it.
    DisposableEffect(Unit) {
        AmbientMotion.panels++
        onDispose { AmbientMotion.panels-- }
    }
    val role = when {
        kind == FlexKind.Menu -> GlassRole.MENU
        LocalPlayerFrost.current != null -> GlassRole.CARD_OVER_PLAYER
        else -> GlassRole.CARD
    }
    val source = origin?.source
    val shape = remember(corner) { RoundedCornerShape(corner).continuous(SQUIRCLE_PILL_SMOOTHING) }
    var overlayOffset by remember { mutableStateOf(Offset.Zero) }
    // Where the source is, from the corner of what is drawn: written as it is laid out, and read as it is drawn.
    val stand = remember { arrayOf(Rect.Zero) }

    Layout(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { overlayOffset = it.positionInWindow() }
            // Nothing under it moves while it is up: a drag that it didn't take would otherwise reach the sheet the
            // player is in and pull the whole player down. Taps still go through.
            .then(if (open) Modifier.containSheetGestures() else Modifier),
        content = {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = morph.share()
                        // One colour fades as well without a picture of the whole screen to fade it in.
                        if (behind === Modifier) compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                    .then(behind)
                    .background(scrim)
                    // Not there at all on the way out: the page is answered again from the moment it is closed.
                    .then(
                        if (open) {
                            Modifier.clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = onDismiss,
                            )
                        } else {
                            Modifier
                        },
                    ),
            )
            // The shadow, cast by a plate of its own: the glass is drawn into a
            // layer that would cut it off. From a plain rounded rect, which the
            // GPU blurs straight off, where a path's is rasterized on the CPU.
            Box(
                Modifier.graphicsLayer {
                    val drops = morph.drops()
                    // The panel's, which a button has none of: it comes with it.
                    alpha = morph.primed { presence() * held() * min(1f, share() * 3f) }
                    shadowElevation = 24.dp.toPx()
                    ambientShadowColor = Color.Black.copy(alpha = 0.30f)
                    spotShadowColor = Color.Black.copy(alpha = 0.30f)
                    this.shape = DropShape(drops.panelRound)
                },
            )
            Box(Modifier.dropsSurface(morph, backdrop, fill, rim, source?.isBubble == true, role))
            // What is on the button, going with its drop. Before it sets off and once it is back, the button as it was.
            Box(if (source == null) Modifier else Modifier.sourceGlyphs(morph, source) { stand[0] })
            Box(
                Modifier
                    .outOfReach { !open }
                    // What is on the panel goes with its drop: at its scale, and cut to it.
                    .graphicsLayer {
                        val drops = morph.drops()
                        val scale = morph.scale()
                        val away = morph.away()
                        translationX = away.x
                        translationY = away.y
                        scaleX = scale
                        scaleY = scale
                        val width = drops.panel.width / scale
                        val height = drops.panel.height / scale
                        clip = true
                        // A card's drop opens from its corner, everything else's from the middle.
                        val at = if (morph.isCard) Offset.Zero else Offset((size.width - width) / 2f, (size.height - height) / 2f)
                        this.shape = DropShape(
                            RoundRect(
                                Rect(at, Size(width, height)),
                                CornerRadius(drops.panelRadius / scale),
                            ),
                        )
                    }
                    .then(if (open) Modifier.glassFlexTouch(flex) else Modifier)
                    .glassFlexLight(flex, shape)
                    // Taps between what is on it land on the panel, not the scrim under it.
                    .pointerInput(Unit) {},
                propagateMinConstraints = true,
            ) {
                // In a layer of its own: drawn once, full size, and only scaled. It comes into focus as the drop opens.
                fun Modifier.focused(added: Boolean) = graphicsLayer {
                    val share = morph.share()
                    alpha = morph.primed { share }
                    compositingStrategy = CompositingStrategy.Offscreen
                    if (added) blendMode = BlendMode.Plus
                    renderEffect = if (blurs) softened(share) else null
                }
                if (header == null) {
                    Box(Modifier.focused(additive), propagateMinConstraints = true) { content() }
                } else {
                    Column {
                        Box(Modifier.fillMaxWidth().focused(false)) { header() }
                        Box(Modifier.fillMaxWidth().focused(additive), propagateMinConstraints = true) { content() }
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val scrimPlaceable = measurables[0].measure(Constraints.fixed(width, height))
        val anchor = origin?.button?.translate(-overlayOffset)
        lateinit var panel: Placeable
        val placed = place(IntSize(width, height), anchor) {
            panel = measurables[4].measure(it)
            IntSize(panel.width, panel.height)
        }
        val panelRect = IntRect(placed.at, IntSize(panel.width, panel.height))
        flex.hangs = placed.hangs

        val bubble = source?.takeIf { it.isBubble }?.bounds?.translate(-overlayOffset)?.roundToIntRect()
        val button = when {
            // With no button to come out of, one is imagined in the corner it would have hung from.
            anchor == null -> panelRect.toRect().let { Rect(it.right - 44.dp.toPx(), it.bottom - 44.dp.toPx(), it.right, it.bottom) }
            source?.isCard == true -> source.bounds.translate(-overlayOffset)
            else -> anchor.pivot(origin.touch?.minus(overlayOffset), 56.dp.toPx())
        }.roundToIntRect()
        val from = bubble ?: source?.bounds?.translate(-overlayOffset)?.roundToIntRect() ?: button
        // The box the drops move in: round both, with room for the swing past either. Once open, only round the panel:
        // all that is in it is drawn anew with the page behind.
        val room = MORPH_ROOM.roundToPx()
        val lone = IntRect(panelRect.left - room, panelRect.top - room, panelRect.right + room, panelRect.bottom + room)
        val both = IntRect(
            min(lone.left, from.left - room),
            min(lone.top, from.top - room),
            max(lone.right, from.right + room),
            max(lone.bottom, from.bottom + room),
        )
        // Not for a little: another box is all of its pictures made anew, on the last frame of the way and the first back.
        val much = both.width.toLong() * both.height > lone.width.toLong() * lone.height * 5 / 4
        val area = if (morph.isSettled && much) lone else both
        val shadowPlate = measurables[1].measure(Constraints.fixed(area.width, area.height))
        val surface = measurables[2].measure(Constraints.fixed(area.width, area.height))
        val glyphs = measurables[3].measure(Constraints.fixed(area.width, area.height))
        stand[0] = from.toRect().translate(-area.topLeft.toOffset())
        morph.place(
            panel = panelRect.toRect(),
            button = button.toRect(),
            bubble = bubble?.toRect(),
            corner = corner.toPx(),
            anchor = placed.hangs,
            density = density,
            origin = area.topLeft.toOffset(),
            card = source?.isCard == true,
        )

        // The finger's give, glass, shadow and what is on it together, about the middle of the panel.
        val pivot = Offset(
            (panelRect.center.x - area.left) / area.width.toFloat(),
            (panelRect.center.y - area.top) / area.height.toFloat(),
        )
        val give: GraphicsLayerScope.() -> Unit = {
            transformOrigin = TransformOrigin(pivot.x, pivot.y)
            flexBy(flex, TransformOrigin.Center)
        }
        layout(width, height) {
            scrimPlaceable.place(0, 0)
            shadowPlate.placeWithLayer(area.left, area.top, layerBlock = give)
            surface.placeWithLayer(area.left, area.top, layerBlock = give)
            glyphs.placeWithLayer(area.left, area.top, layerBlock = give)
            panel.placeWithLayer(placed.at) { flexBy(flex, TransformOrigin.Center) }
        }
    }
}

/**
 * Seen where it is, but laid out far off while it [isOut], so that no finger finds it. A panel on its way back goes
 * over the button it came out of, and it is that button, in its place, that is to be pressed.
 */
private fun Modifier.outOfReach(isOut: () -> Boolean): Modifier {
    fun away() = if (isOut()) FAR else 0
    return drawWithContent { translate(left = -away().toFloat()) { this@drawWithContent.drawContent() } }
        .offset { IntOffset(away(), 0) }
}

/** Further than any screen is wide, in pixels. */
private const val FAR = 20_000

/** The part of a button a drop comes out of: all of it, or of a row, too wide for that, a round piece where the finger was. */
private fun Rect.pivot(touch: Offset?, most: Float): Rect {
    if (width <= height * WIDE) return this
    val half = min(height, most) / 2f
    val x = (touch?.x ?: center.x).coerceIn(left + half, right - half)
    return Rect(Offset(x, center.y), half)
}

/** The cover at the top of a held item's menu, and how far in from the panel's corner it is. */
internal val HELD_COVER = 52.dp
internal val HELD_COVER_INSET = 16.dp

/** How many times wider than tall a row is and a button isn't. */
private const val WIDE = 2.2f

/**
 * How much of a part there is: [of] once it is out, and until then the least that is drawn at all. What is not is only made
 * ready — its pictures, its shaders, its letters — on the first frame it is seen, which is the first of the way.
 */
private inline fun LiquidMorph.primed(of: LiquidMorph.() -> Float): Float = if (isOut) of() else UNSEEN

/** One level in 255. */
private const val UNSEEN = 0.005f

/** In whole pixels, so that frames next to each other mostly share one blurred picture. */
private fun Density.softened(share: Float): BlurEffect? {
    val soft = round(ROWS_BLUR.toPx() * (1f - share))
    return if (soft > 0.5f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) BlurEffect(soft, soft, TileMode.Decal) else null
}

@Composable
private fun Modifier.sourceGlyphs(morph: LiquidMorph, source: MenuSource, stand: () -> Rect): Modifier {
    val picture = rememberGraphicsLayer()
    // A card's cover goes far, and is soft and fades with all it moves in. What is on a button is a small thing in that
    // box, and has a picture of its own size.
    val whole = if (source.isCard) {
        graphicsLayer {
            alpha = morph.glyphs().alpha * morph.held()
            renderEffect = softened(alpha)
        }
    } else {
        this
    }
    return whole.drawBehind {
        // Read first: it is what tells of a new place.
        val glyphs = morph.glyphs()
        val place = stand()
        if (!morph.isOut) {
            // Not once it has its place back, or has none any more.
            if (MenuAnchor.out === source && source.isThere) translate(place.left, place.top) { with(source) { drawWhole() } }
            return@drawBehind
        }
        if (glyphs.alpha <= 0f) return@drawBehind
        if (source.isCard) {
            // Its cover goes to where the panel's own is, at the top, and is lost in it: a row's stays as large as it is,
            // a card's shrinks to that.
            val drops = morph.drops()
            val share = morph.share()
            val inset = HELD_COVER_INSET.toPx()
            val cover = HELD_COVER.toPx()
            val row = place.width > place.height * 1.5f
            val size = if (row) 1f else 1f + (cover / max(1f, place.width) - 1f) * share
            val down = if (row) inset + (cover - place.height) / 2f else inset
            clipPath(Path().apply { addRoundRect(drops.panelRound) }) {
                translate(drops.panel.left + inset * share, drops.panel.top + down * share) {
                    scale(size, pivot = Offset.Zero) { with(source) { drawGlyphs() } }
                }
            }
            return@drawBehind
        }
        // What is on a row is too long to be carried off whole: it leans after the drop, and is gone.
        val row = !source.isBubble && place.width > place.height * WIDE
        val away = if (row) glyphs.away * 0.2f else glyphs.away
        val grown = if (row) min(glyphs.scale, 1.05f) else glyphs.scale
        val pivot = if (row) morph.from.center - place.topLeft else Offset(place.width / 2f, place.height / 2f)
        val draw: DrawScope.() -> Unit = {
            translate(place.left + away.x, place.top + away.y) { scale(grown, pivot = pivot) { with(source) { drawGlyphs() } } }
        }
        val shown = glyphs.alpha * morph.held()
        val soft = softened(shown)
        // As large from the first frame as it can get, so that it is one picture all the way.
        val edge = 2f * GLYPHS_EDGE.toPx()
        val most = if (row) 1.05f else GLYPHS_GROWN
        val box = IntSize(ceil(place.width * most + edge).toInt(), ceil(place.height * most + edge).toInt())
        val middle = place.topLeft + away + pivot + (Offset(place.width / 2f, place.height / 2f) - pivot) * grown
        // On whole pixels: what is in it is drawn where it would be without it.
        val at = Offset(round(middle.x - box.width / 2f), round(middle.y - box.height / 2f))
        picture.alpha = shown.coerceIn(0f, 1f)
        picture.renderEffect = soft
        picture.record(size = box) {
            translate(-at.x, -at.y) {
                if (source.isBubble) {
                    clipPath(Path().apply { addRoundRect(morph.drops().buttonRound) }) { draw() }
                } else {
                    draw()
                }
            }
        }
        translate(at.x, at.y) { drawLayer(picture) }
    }
}

/** The most a button's glyphs grow on their way, and the room their blur takes round them. */
private const val GLYPHS_GROWN = 1.8f
private val GLYPHS_EDGE = 12.dp
