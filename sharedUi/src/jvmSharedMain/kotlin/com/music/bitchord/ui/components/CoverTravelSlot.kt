package com.music.bitchord.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlinx.coroutines.flow.first

private const val FLIGHT_MS = 380

/** How far through the flight the page looks landed. */
private const val ARRIVED_AT = 0.78f

/** How far through the flight the page starts to come out of the cover. */
private const val REVEAL_AT = 0.28f

/** The most the cover's height runs ahead of the rest of the move, as a share of the trip and in all. */
private const val BOW_SHARE = 0.095f
private val BOW_LIMIT = 56.dp

/** A live card giving way to the sleeve, or the other way round. */
private const val HANDOVER_MS = 160
private val FLIGHT_EASING = CubicBezierEasing(0.32f, 0.05f, 0.12f, 1f)

/**
 * What a page's content knows about the flight it is in. [flying] and the rest are read in composition;
 * the functions read the flight as it moves and belong in draw and layer blocks.
 */
class CoverMotion internal constructor(
    private val page: String?,
    private val transition: Transition<EnterExitState>?,
    private val driver: State<Float>?,
    internal val clock: State<Float>?,
) {
    // Anything but shown-and-staying: a page that has left is still in flight until it is disposed of.
    private val settled: Boolean
        get() = transition == null ||
            (transition.currentState == EnterExitState.Visible && transition.targetState == EnterExitState.Visible)

    /** A flight is going on around this slot, its own page's or another's. */
    val underway: Boolean get() = !settled && CoverTravel.activePage != null

    /** This page is the one travelling. */
    val flying: Boolean get() = !settled && page != null && CoverTravel.activePage == page

    /** Travelling back towards its card. */
    val closing: Boolean get() = flying && transition?.targetState != EnterExitState.Visible

    /** Which way the flight set off. Written by the slot, before anything is drawn. */
    internal var opening = true

    /** The whole page is closing up into a tall card, rather than its cover going back alone. */
    internal val compacting: Boolean
        get() = !opening && flying && page != null && CoverTravel.mode(page) == FlightMode.COVER &&
            CoverTravel.cardFor(page)?.shift != null

    /** The page is open: in place to the eye, the very end of a flight being too slow to see. */
    internal val arrived: Boolean
        get() = settled || (flying && !closing && time() >= ARRIVED_AT)

    internal val heading: EnterExitState? get() = transition?.targetState

    /** 0 at the card, 1 in place. */
    fun progress(): Float = driver?.value ?: 1f

    /** [progress] at an even pace. What grows out of the cover follows this, so that going back is the same in reverse. */
    internal fun time(): Float = clock?.value ?: 1f

    /** How much of the sleeve's dissolving foot to apply: none at the card, whose cover is whole. */
    fun foot(): Float = if (sharingCover()) smoothstep((time() - REVEAL_AT) / 0.5f) else 1f

    /** The opacity of what is written over the sleeve, which the card's cover does not carry. */
    fun headline(): Float = if (compacting) smoothstep(time() / 0.4f) else if (sharingCover()) smoothstep((time() - REVEAL_AT - 0.1f) / 0.5f) else 1f

    /** A moving cover fades to the still on the way back: the card holds the still. */
    fun videoAlpha(): Float = if (closing) progress().coerceIn(0f, 1f) else 1f

    /** Draws the card's own cover over the bounds, as it stood on the card: what a sleeve shows until its picture is in. */
    fun drawCard(scope: DrawScope) {
        if (!flying || closing || page == null || CoverTravel.cardFor(page) == null) return
        val picture = CoverTravel.cardPicture?.takeIf { !it.isReleased && it.size.width > 0 && it.size.height > 0 } ?: return
        with(scope) {
            // Cropped to fill, as the pictures are.
            val fill = max(size.width / picture.size.width, size.height / picture.size.height)
            withTransform({
                clipRect()
                translate((size.width - picture.size.width * fill) / 2f, (size.height - picture.size.height * fill) / 2f)
                scale(fill, fill, Offset.Zero)
            }) { drawLayer(picture) }
        }
    }

    private fun sharingCover(): Boolean = flying && page != null &&
        CoverTravel.mode(page).let { it == FlightMode.COVER || it == FlightMode.PARTIAL }

    internal companion object {
        val Idle = CoverMotion(null, null, null, null)
    }
}

val LocalCoverMotion = compositionLocalOf { CoverMotion.Idle }

/**
 * One slot of the page area. [pageId] is the browse id of a list, release or artist page, which can fly; null otherwise.
 * Every slot runs the driver: enter and exit are None, so it is what keeps the page underneath composed until the end.
 */
@Composable
fun AnimatedVisibilityScope.CoverTravelSlot(pageId: String?, content: @Composable () -> Unit) {
    val id = pageId?.removePrefix("VL")
    val driver = transition.animateFloat(
        transitionSpec = {
            if (CoverTravel.activePage != null) tween(FLIGHT_MS, easing = FLIGHT_EASING) else snap()
        },
        label = "cover travel",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    val clock = transition.animateFloat(
        transitionSpec = { if (CoverTravel.activePage != null) tween(FLIGHT_MS, easing = LinearEasing) else snap() },
        label = "cover travel time",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    // Nobody reads it: it is there to last. See [CoverTravel.lingerMs].
    transition.animateFloat(
        transitionSpec = { if (CoverTravel.activePage != null) tween(FLIGHT_MS + CoverTravel.lingerMs, easing = LinearEasing) else snap() },
        label = "cover travel linger",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    val motion = remember(id, transition) { CoverMotion(id, transition, driver, clock) }
    val claims = remember { CoverClaims() }
    CompositionLocalProvider(LocalCoverMotion provides motion, LocalCoverClaims provides claims) {
        if (id == null) content() else TravellingPage(id, motion, content)
    }
}

@Composable
private fun TravellingPage(id: String, motion: CoverMotion, content: @Composable () -> Unit) {
    val flying = motion.flying
    val heading = motion.heading
    // Set before the frame is drawn: the card under the page must not show beside it.
    SideEffect { if (flying) CoverTravel.takeOff(id, motion.clock) else CoverTravel.land(id) }
    DisposableEffect(id) { onDispose { CoverTravel.leave(id) } }

    // Which way it set off. Turned round, it goes back over the same path.
    val opening = remember(flying) { heading == EnterExitState.Visible }
    motion.opening = opening

    // How far a live card has given way to the page's own sleeve. Only once the sleeve's video is showing, on the way in, and
    // on the way back only once the card's is: until then the one that is moving stays.
    val handover = remember(flying) { Animatable(if (heading == EnterExitState.Visible) 0f else 1f) }
    LaunchedEffect(handover, flying, heading) {
        if (!flying) return@LaunchedEffect
        val arriving = heading == EnterExitState.Visible
        snapshotFlow {
            if (arriving) motion.time() >= 0.2f && CoverTravel.pageReady(id) else motion.time() <= (if (motion.compacting) 0.6f else 0.4f) && CoverTravel.cardReady(id)
        }.first { it }
        handover.animateTo(if (arriving) 1f else 0f, tween(HANDOVER_MS, easing = LinearEasing))
    }

    val outline = thumbnailBorderColor()
    Box(
        Modifier
            .fillMaxSize()
            // Outside the travelling layer: the scrim on the page below, and the outline the card's cover has, which comes
            // in as the page nears it.
            .drawWithContent {
                if (!motion.flying) {
                    drawContent()
                    return@drawWithContent
                }
                val e = motion.progress().coerceIn(0f, 1f)
                drawRect(Color.Black, alpha = 0.2f * e)
                drawContent()
                if (CoverTravel.cardFor(id)?.live == true && CoverTravel.mode(id) == FlightMode.COVER) {
                    carryCard(id, pose(id, size, e, motion.time(), opening), 1f - handover.value, motion)
                } else if (!opening && CoverTravel.sleeveDiffers(id) && CoverTravel.mode(id) == FlightMode.COVER) {
                    // The card's own picture is all there is by the time the page lands on it.
                    carryCard(id, pose(id, size, e, motion.time(), opening), smoothstep((0.85f - motion.time()) / 0.6f), motion)
                }
                val frame = 1f - smoothstep(motion.time() / 0.4f)
                if (frame > 0f && CoverTravel.cardFor(id)?.framed == true) {
                    val pose = pose(id, size, e, motion.time(), opening)
                    val line = 1.dp.toPx()
                    val rect = (pose.window ?: pose.cover).onPage(pose.scale, Offset(pose.x, pose.y)).deflate(line / 2f)
                    drawRoundRect(
                        color = outline,
                        topLeft = rect.topLeft,
                        size = rect.size,
                        cornerRadius = CornerRadius(((if (pose.window != null) pose.corner else pose.coverCorner) * pose.scale - line / 2f).coerceAtLeast(0f)),
                        style = Stroke(line),
                        alpha = frame * pose.alpha,
                    )
                }
            }
            .graphicsLayer {
                if (!motion.flying) return@graphicsLayer
                val pose = pose(id, size, motion.progress().coerceIn(0f, 1f), motion.time(), opening)
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = pose.scale
                scaleY = pose.scale
                translationX = pose.x
                translationY = pose.y
                alpha = pose.alpha
                shape = pose.window?.let { WindowShape(it, pose.corner) } ?: RoundedCornerShape(pose.corner)
                clip = pose.corner > 0f || pose.window != null
                // For the mask below, which needs the page in a buffer of its own.
                if (pose.reveal < 1f) compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                drawContent()
                if (!motion.flying) return@drawWithContent
                val pose = pose(id, size, motion.progress().coerceIn(0f, 1f), motion.time(), opening)
                if (pose.reveal < 1f) maskAround(pose)
            }
            .onPlaced { CoverTravel.placePage(id, it) },
    ) {
        content()
    }
}

/**
 * Where the page is: its scale and offset, and in its own coordinates the [cover] that lies on the card and the page's
 * [corner]. [reveal] is how much of the page around the cover has come out, 0 to 1. With a [window], the page is cut to it
 * instead: its edge goes from the page's to the card's, and all that is on the page goes in with it.
 */
private class Pose(
    val scale: Float,
    val x: Float,
    val y: Float,
    val cover: Rect,
    val coverCorner: Float,
    val corner: Float,
    val reveal: Float,
    val alpha: Float,
    val window: Rect? = null,
)

/** A round-cornered piece of a page. */
private class WindowShape(private val window: Rect, private val corner: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(window, CornerRadius(corner)))
}

/**
 * Leaves the cover, whole, and as much of the page around it as has come out. That part has no edge: it fades away over a
 * long stretch on every side, and by the end the fade has been carried off the page.
 */
private fun ContentDrawScope.maskAround(pose: Pose) {
    val soft = Size(size.width * 0.3f, size.height * 0.4f)
    val full = Rect(-soft.width, -soft.height, size.width + soft.width, size.height + soft.height)
    val out = lerp(pose.cover, full, pose.reveal)
    drawIntoCanvas { canvas ->
        // Drawn apart and laid over the page as one: only what this covers stays.
        canvas.saveLayer(Rect(Offset.Zero, size), Paint().apply { blendMode = BlendMode.DstIn })
        if (pose.reveal > 0f) {
            drawRect(Brush.horizontalGradient(colorStops = fadeStops(soft.width / out.width), startX = out.left, endX = out.right))
            drawRect(
                Brush.verticalGradient(colorStops = fadeStops(soft.height / out.height), startY = out.top, endY = out.bottom),
                blendMode = BlendMode.DstIn,
            )
        }
        drawRoundRect(Color.Black, pose.cover.topLeft, pose.cover.size, CornerRadius(pose.coverCorner))
        canvas.restore()
    }
}

/** Clear at both ends and full in between, eased so that neither end of the fade shows as a line. */
private fun fadeStops(share: Float): Array<Pair<Float, Color>> {
    val edge = share.coerceIn(0.001f, 0.5f)
    val steps = 8
    val rise = List(steps + 1) { i -> (edge * i / steps) to Color.Black.copy(alpha = smoothstep(i / steps.toFloat())) }
    return (rise + rise.asReversed().map { (at, color) -> (1f - at) to color }).toTypedArray()
}

/**
 * A live card, as it is at this moment, over the sleeve standing in for it: its picture at [amount], and what is written on
 * it only near its place. Its foot dissolves as the sleeve's does, so that the page can come out from under it.
 */
private fun DrawScope.carryCard(id: String, pose: Pose, amount: Float, motion: CoverMotion) {
    val sleeve = CoverTravel.sleeve(id) ?: return
    val offset = Offset(pose.x, pose.y)
    val rect = pose.cover.onPage(pose.scale, offset)
    val corner = Path().apply {
        val edge = pose.window?.onPage(pose.scale, offset) ?: rect
        addRoundRect(RoundRect(edge, CornerRadius((if (pose.window != null) pose.corner else pose.coverCorner) * pose.scale)))
    }

    fun carry(layer: GraphicsLayer?, alpha: Float, foot: Float) {
        if (alpha <= 0f || layer == null || layer.isReleased || layer.size.width <= 0) return
        drawIntoCanvas { canvas ->
            canvas.saveLayer(rect, Paint().apply { this.alpha = alpha.coerceAtMost(1f) })
            withTransform({
                clipPath(corner)
                translate(rect.left, rect.top)
                scale(rect.width / layer.size.width, rect.width / layer.size.width, Offset.Zero)
            }) { drawLayer(layer) }
            if (foot > 0f) {
                val end = sleeve.onPage(pose.scale, offset).bottom
                // A sleeve across the page dissolves over its last stretch; a framed one just ends.
                val stretch = sleeve.height * pose.scale * if (sleeve.width >= size.width - 1f) 0.42f else 0.02f
                val steps = 10
                val stops = Array(steps + 1) { i ->
                    val t = i / steps.toFloat()
                    t to Color.Black.copy(alpha = 1f - smoothstep(t) * foot)
                }
                drawRect(
                    Brush.verticalGradient(colorStops = stops, startY = end - stretch, endY = end),
                    rect.topLeft, rect.size, blendMode = BlendMode.DstIn,
                )
            }
            canvas.restore()
        }
    }
    carry(CoverTravel.cardPicture, amount, motion.foot())
    carry(CoverTravel.cardChrome, 1f - smoothstep(motion.time() / if (motion.compacting) 0.5f else 0.3f), 0f)
}

/** The page at the end of its travel: in place, or where the back gesture has dragged it. */
private fun restScale(drag: Float): Float = 1f - 0.07f * drag

private fun restOffset(size: Size, drag: Float): Offset {
    val scale = restScale(drag)
    return Offset(size.width / 2f * (1f - scale) + 0.55f * size.width * drag, size.height / 2f * (1f - scale))
}

private fun Rect.onPage(scale: Float, offset: Offset): Rect =
    Rect(offset.x + left * scale, offset.y + top * scale, offset.x + right * scale, offset.y + bottom * scale)

/** The part of the page that lies on the card: the biggest piece of the sleeve of the card's shape. */
private fun coverPiece(sleeve: Rect?, spot: CardSpot, pageWidth: Float): Rect {
    val card = spot.rect
    val aspect = card.height / card.width
    if (sleeve == null || sleeve.width <= 0f || sleeve.height <= 0f) return Rect(0f, 0f, pageWidth, pageWidth * aspect)
    // A tall card is as wide as the sleeve and runs on below it.
    spot.shift?.let { return Rect(Offset(sleeve.left, sleeve.top - it * sleeve.width), Size(sleeve.width, sleeve.width * aspect)) }
    val width = min(sleeve.width, sleeve.height / aspect)
    val height = width * aspect
    return Rect(Offset(sleeve.center.x - width / 2f, sleeve.center.y - height / 2f), Size(width, height))
}

private fun Density.pose(id: String, size: Size, e: Float, time: Float, opening: Boolean): Pose {
    val drag = CoverTravel.drag
    val rest = restScale(drag)
    val offset = restOffset(size, drag)
    val restCorner = 32.dp.toPx() * min(1f, drag * 4f)
    val page = Rect(0f, 0f, size.width, size.height)
    val spot = CoverTravel.cardFor(id)
    if (spot == null) {
        val scale = rest * mix(0.92f, 1f, e)
        return Pose(
            scale = scale,
            x = offset.x + size.width / 2f * (rest - scale),
            y = offset.y + size.height / 2f * (rest - scale),
            cover = page,
            coverCorner = restCorner / scale,
            corner = restCorner / scale,
            reveal = 1f,
            alpha = smoothstep(e),
        )
    }
    val sleeve = CoverTravel.sleeve(id)
    val cover = coverPiece(sleeve, spot, size.width)
    // It is the cover's way on screen that is drawn; the page's scale and offset follow from it.
    val place = cover.onPage(rest, offset)
    val now = lerp(spot.rect, place, e)
    val scale = now.width / cover.width
    // Going back to a tall card, the page closes up around its cover and is the card by the time it gets there.
    val compact = !opening && spot.shift != null && CoverTravel.mode(id) == FlightMode.COVER
    return Pose(
        scale = scale,
        x = now.left - cover.left * scale,
        y = now.top + bow(place.center.y - spot.rect.center.y, size.height, time, opening) - cover.top * scale,
        cover = cover,
        coverCorner = spot.corner / scale,
        corner = if (compact) mix(spot.corner, restCorner, e) / scale else restCorner * e / scale,
        window = if (compact) lerp(cover, page, e) else null,
        reveal = if (compact) 1f else smoothstep((time - REVEAL_AT) / (1f - REVEAL_AT)),
        // With no whole sleeve there is nothing to stand for the card's cover, so the page dissolves into it.
        alpha = when (CoverTravel.mode(id)) {
            FlightMode.COVER -> 1f
            FlightMode.PARTIAL -> smoothstep(time / 0.35f)
            else -> smoothstep(e / 0.6f)
        },
    )
}

/**
 * What bends the trip: the cover's height runs ahead of the rest of the move, so that it goes a little past its place and
 * comes back into it, in one motion with the trip and at rest when it ends. How far depends on how far off it started:
 * a cover that hardly does more than grow goes straight.
 */
private fun Density.bow(way: Float, height: Float, time: Float, opening: Boolean): Float {
    val t = (if (opening) time else 1f - time).coerceIn(0f, 1f)
    val far = min(BOW_SHARE * abs(way), BOW_LIMIT.toPx()) * smoothstep(abs(way) / (0.55f * height))
    // Rises and falls with no corner at either end; 28.9 brings its top, three fifths of the way in, to 1.
    val shape = 28.9f * t * t * t * (1f - t) * (1f - t)
    return (if (opening) sign(way) else -sign(way)) * far * shape
}

private fun mix(from: Float, to: Float, fraction: Float): Float = from + (to - from) * fraction

internal fun smoothstep(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
