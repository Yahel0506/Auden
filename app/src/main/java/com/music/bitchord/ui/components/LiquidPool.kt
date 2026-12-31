package com.music.bitchord.ui.components

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.backdrop.drawBackdrop
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** One bubble of a [LiquidPool]. */
internal class LiquidSlot(
    private val pool: LiquidPool,
    /** How it answers a finger; null for one that does not. */
    val flex: GlassFlex?,
    /** The colour it is filled with, for a bubble that is not of glass. */
    val solid: Color? = null,
) {
    internal var coordinates: LayoutCoordinates? = null

    /** Where it is laid out, in the pool. */
    internal var rest = Rect.Zero

    /** Whether it is on its own for now: a menu, or on its way to being the player. */
    internal var away: () -> Boolean = { false }

    /** What is on it, as last drawn, and how much of it there is. */
    internal var picture: GraphicsLayer? = null
    internal val shown = FlexSpring(1f)
    internal var wait = 0f
    internal var isNew = true
    internal var isSwapped = false
    private var buttons: List<Pair<Any, Boolean>> = emptyList()

    /**
     * What it holds now, and whether each is at its full size. Something else than before is something to melt into; what
     * opens out of nothing on its own, as the download ring does, is not.
     */
    fun holds(now: List<Pair<Any, Boolean>>) {
        val before = buttons
        buttons = now
        val came = now.any { (it, whole) -> whole && before.none { (other, _) -> other === it } }
        val went = before.any { (it, whole) -> whole && now.none { (other, _) -> other === it } }
        if (came || went) {
            isSwapped = true
            pool.touch()
        }
    }
}

/**
 * Bubbles of glass that are near one another, as one liquid.
 *
 * At rest each draws its own glass and this draws nothing. While one swells under a finger beside another, or — in a pool
 * that [flows] — while the bubbles change for others, it is this that draws them all, as one glass that runs together
 * where they are close ([LiquidPieces]), and they draw none.
 */
internal class LiquidPool(
    private val scope: CoroutineScope,
    private val graphics: GraphicsContext,
    /** Whether a new arrangement of its bubbles is flowed into. If not, they are wherever they are laid out. */
    private val flows: Boolean,
) {
    private class Ghost(val picture: GraphicsLayer, val rect: Rect, val piece: LiquidPieces.Piece) {
        val from = piece.center
        val shown = FlexSpring(1f)
    }

    var still = false
    private val slots = mutableListOf<LiquidSlot>()
    private val motion = LiquidPieces()
    private val ghosts = mutableListOf<Ghost>()
    private var coordinates: LayoutCoordinates? = null
    private var density = 1f
    private var changed = false
    private var closed = false
    private var loop: Job? = null

    private var ticks = 0
    private val frame = mutableIntStateOf(0)

    /** Written without being read, so that whoever does it is not made to run again by it. */
    private fun tick() {
        frame.intValue = ++ticks
    }

    fun touch() {
        changed = true
        tick()
    }

    fun placed(at: LayoutCoordinates, density: Float) {
        coordinates = at
        this.density = density
        slots.forEach { slot -> slot.coordinates?.let { place(slot, it) } }
    }

    fun place(slot: LiquidSlot, at: LayoutCoordinates) {
        slot.coordinates = at
        if (!flows) return
        val rect = boundsOf(slot) ?: return
        if (rect == slot.rest) return
        slot.rest = rect
        touch()
    }

    private fun boundsOf(slot: LiquidSlot): Rect? {
        val pool = coordinates?.takeIf { it.isAttached } ?: return null
        val at = slot.coordinates?.takeIf { it.isAttached } ?: return null
        return pool.localBoundingBoxOf(at, clipBounds = false)
    }

    fun join(slot: LiquidSlot) {
        slots += slot
        slot.solid?.let { solidColour = it }
        touch()
    }

    fun leave(slot: LiquidSlot) {
        slots -= slot
        val piece = motion.of(slot)
        if (piece != null && !slot.isNew && !closed) haunt(slot, piece)
        if (slot.away()) motion.forget(slot)
        slot.picture?.let(graphics::releaseGraphicsLayer)
        slot.picture = null
        touch()
    }

    fun close() {
        closed = true
        loop?.cancel()
        ghosts.forEach { graphics.releaseGraphicsLayer(it.picture) }
        ghosts.clear()
    }

    /**
     * Takes in what changed since the last frame. Whoever draws calls it first, so that all of them draw the same moment,
     * whichever is drawn first; by then everything has been laid out.
     */
    private fun settle() {
        if (!changed || !flows || coordinates == null) return
        changed = false
        motion.density = density
        motion.width = coordinates?.size?.width?.toFloat() ?: 0f
        val here = slots.filter { it.rest.width > 1f && it.rest.height > 1f }
        for (slot in slots) {
            if (slot in here || slot.isNew) continue
            // Its bubble is gone, though it is still there to have one again.
            motion.of(slot)?.let { haunt(slot, it) }
            if (slot.away()) motion.forget(slot)
            slot.isNew = true
        }
        for (slot in here) {
            val lay = motion.of(slot)?.target
            val moved = lay != null && !motion.isNudge(lay, slot.rest)
            if (still || slot.away()) {
                slot.shown.snap(1f)
            } else if (slot.isNew && started || !slot.isNew && (slot.isSwapped || moved)) {
                if (!slot.isNew) motion.of(slot)?.let { haunt(slot, it) }
                slot.shown.snap(0f)
                slot.wait = GLYPHS_WAIT
            }
            slot.isNew = false
            slot.isSwapped = false
        }
        motion.arrange(here.map { LiquidPieces.Bubble(it, it.rest, it.solid != null) }, still)
        started = true
        if (isBusy()) run()
    }

    private var started = false

    /** What was on [slot], where [piece] had it, is left to melt away. */
    private fun haunt(slot: LiquidSlot, piece: LiquidPieces.Piece) {
        val picture = slot.picture ?: return
        slot.picture = null
        if (still || slot.away()) graphics.releaseGraphicsLayer(picture)
        else ghosts += Ghost(picture, piece.target, piece).also { it.shown.snap(slot.shown.value) }
    }

    private fun isBusy() = motion.isMoving || ghosts.isNotEmpty() || slots.any { it.shown.value < 1f }

    private fun run() {
        if (loop?.isActive == true || closed) return
        loop = scope.launch {
            var last = withFrameNanos { it }
            do {
                val now = withFrameNanos { it }
                advance(((now - last) / 1_000_000_000f).coerceIn(0f, 1f / 30f))
                last = now
                tick()
            } while (isBusy())
        }
    }

    private fun advance(seconds: Float) {
        motion.advance(seconds)
        slots.forEach { slot ->
            slot.wait -= seconds
            if (slot.wait <= 0f) slot.shown.advance(seconds, 1f, 0.3f, 1f)
            if (slot.shown.restsAt(1f, 0.01f)) slot.shown.snap(1f)
        }
        ghosts.forEach { it.shown.advance(seconds, 0f, 0.2f, 1f) }
        ghosts.removeAll { ghost ->
            (ghost.shown.value < 0.01f).also { if (it) graphics.releaseGraphicsLayer(ghost.picture) }
        }
    }

    /** Whether it is this that draws the bubbles now. */
    fun isOut(): Boolean {
        frame.intValue
        settle()
        return motion.isMoving || heat() > 0.004f
    }

    /** Whether [slot]'s glass is drawn here, and not by itself. */
    fun draws(slot: LiquidSlot): Boolean = isOut() && !slot.away()

    /** How much a finger is swelling a bubble that has another beside it. */
    private fun heat(): Float {
        var most = 0f
        for (slot in slots) {
            val heat = slot.flex?.heat() ?: continue
            if (heat <= most || slot.away()) continue
            val rect = restOf(slot) ?: continue
            if (slots.any { it !== slot && !it.away() && restOf(it)?.let { other -> isBeside(rect, other) } == true }) most = heat
        }
        return most
    }

    private fun isBeside(a: Rect, b: Rect) =
        a.top < b.bottom && b.top < a.bottom && LiquidPieces.gap(a, b) < BESIDE * density

    private fun restOf(slot: LiquidSlot): Rect? =
        (if (flows) slot.rest else boundsOf(slot))?.takeIf { it.width > 1f && it.height > 1f }

    /** Where [slot] is now, before the finger has its say. */
    private fun lieOf(slot: LiquidSlot): Rect? = if (flows) motion.of(slot)?.rect else restOf(slot)

    private fun Rect.under(flex: GlassFlex?): Rect {
        val pose = flex?.pose(1f) ?: return this
        val size = Size(width * pose.scaleX, height * pose.scaleY)
        val middle = center + Offset(pose.shiftX, pose.shiftY) * density
        return Rect(middle - Offset(size.width / 2f, size.height / 2f), size)
    }

    /** The bubbles as they are now. Read in a draw, it follows every frame. */
    fun glass(): GlassPool {
        frame.intValue
        settle()
        val lying = slots.filter { !it.away() }.mapNotNull { slot -> lieOf(slot)?.under(slot.flex) }
        val leaving = if (flows) motion.pieces.filter { it.owner == null }.map { it.rect } else emptyList()
        val all = (lying + leaving).filter { it.width > 1f && it.height > 1f }
        val side = slots.mapNotNull { restOf(it)?.minDimension }.maxOrNull() ?: 0f
        return GlassPool(all, maxOf(motion.blend, heat() * MELT) * density, side)
    }

    /** Draws [glass], when it is this that is to: the solid ones over it, and the light on all of it. */
    fun ContentDrawScope.drawPool(dark: Boolean, light: PoolLight?) {
        if (!isOut()) return
        drawContent()
        for (slot in slots) {
            val colour = slot.solid ?: continue
            if (!slot.away()) lieOf(slot)?.let { drawSolid(it.under(slot.flex), colour, motion.of(slot)?.solid ?: 1f) }
        }
        // One that was solid turns back into glass.
        for (piece in motion.pieces) {
            if ((piece.owner as? LiquidSlot)?.solid == null) drawSolid(piece.rect, solidColour, piece.solid)
        }
        drawLight(dark, light)
    }

    private var solidColour = Color.Transparent

    private fun DrawScope.drawSolid(rect: Rect, colour: Color, share: Float) {
        if (share <= 0.004f || rect.width <= 0f) return
        drawRoundRect(colour, rect.topLeft, rect.size, CornerRadius(rect.minDimension / 2f), alpha = share)
    }

    private fun DrawScope.drawLight(dark: Boolean, light: PoolLight?) {
        val lit = slots.filter { it.flex != null && !it.away() }
        if (light == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            for (slot in lit) {
                val rect = lieOf(slot)?.under(slot.flex) ?: continue
                translate(rect.left, rect.top) { with(slot.flex!!) { drawLight(dark, 1f) { Rect(Offset.Zero, rect.size).round() } } }
            }
            return
        }
        val pool = glass()
        for (slot in lit) {
            val rest = lieOf(slot) ?: continue
            val rect = rest.under(slot.flex)
            val scaleX = rect.width / rest.width.coerceAtLeast(1f)
            val scaleY = rect.height / rest.height.coerceAtLeast(1f)
            with(light) {
                val wash = slot.flex!!.lights { at, unit, strength ->
                    val point = rect.topLeft + Offset(at.x * density * scaleX, at.y * density * scaleY)
                    drawSpot(pool, point, unit * density, strength, if (dark) SPOT_DARK else SPOT_LIGHT)
                }
                if (wash > 0f) drawWash(pool, rect, wash, WASH_REACH * density)
            }
        }
    }

    /** What is on [slot], going with its drop: cut to it, and coming into focus as it gets there. */
    fun ContentDrawScope.drawOn(slot: LiquidSlot) {
        frame.intValue
        settle()
        if (size.minDimension < 1f) return drawContent()
        val layer = slot.picture?.takeIf { !it.isReleased } ?: graphics.createGraphicsLayer().also { slot.picture = it }
        layer.record { this@drawOn.drawContent() }
        val piece = motion.of(slot)?.takeIf { motion.isMoving && !slot.away() }
        layer.pose(slot.shown.value, piece?.takeIf { it.isBorn })
        layer.translationX = if (piece?.isBorn == true) piece.center.x - piece.target.center.x else 0f
        if (piece == null) drawLayer(layer) else clipPath(piece.rect.translate(-slot.rest.topLeft).round()) { drawLayer(layer) }
    }

    /** What was on those that changed, melting away over them. */
    fun DrawScope.drawGhosts() {
        frame.intValue
        settle()
        for (ghost in ghosts) {
            if (ghost.picture.isReleased) continue
            val piece = ghost.piece
            val leaving = piece.owner == null
            ghost.picture.pose(ghost.shown.value, piece.takeIf { leaving })
            ghost.picture.translationX = if (leaving) piece.center.x - ghost.from.x else 0f
            clipPath(piece.rect.round()) { translate(ghost.rect.left, ghost.rect.top) { drawLayer(ghost.picture) } }
        }
    }

    private fun GraphicsLayer.pose(shown: Float, with: LiquidPieces.Piece?) {
        val share = shown.coerceIn(0f, 1f)
        val size = (0.8f + 0.2f * share) * (with?.scale ?: 1f)
        alpha = share
        scaleX = size
        scaleY = size
        val blur = (1f - share) * GLYPHS_BLUR * density
        renderEffect = if (blur > 0.5f && share > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            BlurEffect(blur, blur, TileMode.Decal)
        } else {
            null
        }
    }

    private fun Rect.round() = Path().apply { addRoundRect(RoundRect(this@round, CornerRadius(minDimension / 2f))) }

    private companion object {
        /** How near, in dp, two bubbles have to be for one to melt into the other when it is touched, and how much it does. */
        const val BESIDE = 20f
        const val MELT = 24f
        const val WASH_REACH = 20f

        /** How long what is on a new drop waits for the drop, and how blurred it starts, in dp. */
        const val GLYPHS_WAIT = 0.06f
        const val GLYPHS_BLUR = 7f
    }
}

@Composable
internal fun rememberLiquidPool(flows: Boolean): LiquidPool {
    val scope = rememberCoroutineScope()
    val graphics = LocalGraphicsContext.current
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val pool = remember(scope, graphics) { LiquidPool(scope, graphics, flows) }
    pool.still = reduceAnimation
    DisposableEffect(pool) { onDispose { pool.close() } }
    return pool
}

/** [away]: whether the bubble is on its own for now. */
@Composable
internal fun rememberLiquidSlot(
    pool: LiquidPool, flex: GlassFlex?, solid: Color? = null, away: () -> Boolean = { false },
): LiquidSlot {
    val slot = remember(pool, flex, solid) { LiquidSlot(pool, flex, solid) }
    slot.away = away
    DisposableEffect(slot) {
        pool.join(slot)
        onDispose { pool.leave(slot) }
    }
    return slot
}

/** Where [slot]'s glass is laid out. Before the modifiers that move it under a finger. */
internal fun Modifier.liquidSlot(pool: LiquidPool, slot: LiquidSlot): Modifier = onPlaced { pool.place(slot, it) }

/** Before [slot]'s own glass: not drawn while it is the pool that draws it. */
internal fun Modifier.liquidGlassOf(pool: LiquidPool, slot: LiquidSlot): Modifier = drawWithContent {
    if (!pool.draws(slot)) drawContent()
}

/** [glassPress]'s moving and lighting for a bubble of [pool], which lights it itself while it draws it. */
@Composable
internal fun Modifier.pooledFlex(pool: LiquidPool, slot: LiquidSlot, flex: GlassFlex, morph: MorphPress? = null): Modifier =
    glassFlexMove(flex) { morph?.share() ?: 1f }
        .glassFlexLight(flex, remember { SquirclePillShape() }, morph, lit = { !pool.draws(slot) })

/** What is on [slot], for a pool that flows. */
internal fun Modifier.liquidContent(pool: LiquidPool, slot: LiquidSlot): Modifier = drawWithContent {
    with(pool) { drawOn(slot) }
}

/** Larger all round than the box it is in, by the room the drops are given to swell in. */
internal fun Modifier.poolRoom(): Modifier = layout { measurable, constraints ->
    val room = POOL_ROOM.roundToPx()
    val inside = measurable.measure(
        Constraints.fixed(constraints.maxWidth + 2 * room, constraints.maxHeight + 2 * room),
    )
    layout(constraints.maxWidth, constraints.maxHeight) { inside.place(-room, -room) }
}

/** [pool]'s glass, in the material the bubbles are in. Under all of them, in the box they share. */
@Composable
internal fun BoxScope.LiquidPoolGlass(pool: LiquidPool, hazeState: HazeState? = null) {
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val opacity by AppSettings.glassOpacity.collectAsStateWithLifecycle()
    val surface = MaterialTheme.colorScheme.surface
    val dark = surface.luminance() <= 0.5f
    val shaders = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    // Its edge is in its own shader.
    val lean = shaders && GlassChoice.isLean
    val light = remember { if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) PoolLight() else null }
    val glass = pool::glass
    val density = LocalDensity.current.density
    val cut = Modifier.drawWithContent { clipPath(glass().path()) { this@drawWithContent.drawContent() } }
    Box(
        Modifier
            .matchParentSize()
            .poolRoom()
            .onPlaced { pool.placed(it, density) }
            .drawWithContent { with(pool) { drawPool(dark, light) } }
            .then(
                when {
                    reduceDynamicBlur || !isGlassSupported() && hazeState == null -> Modifier.solidPool(surface.tinted(), GLASS_EDGE_COLOR, glass)
                    !isGlassSupported() -> cut.optimizedHazeEffect(state = hazeState!!, style = navGlassHazeStyle())
                    else -> Modifier
                        .then(if (lean) Modifier else Modifier.glassPoolEdge(dark, glass))
                        .then(if (shaders) Modifier else cut)
                        .drawBackdrop(
                            backdrop = LocalAppBackdrop.current,
                            shape = { RectangleShape },
                            effects = { if (pool.isOut()) glassMaterial(dark, opacity, drops = pool.glass(), room = POOL_ROOM.toPx()) },
                            highlight = null,
                            shadow = null,
                            // Read as it is drawn too, so that every move of theirs is a new frame of it.
                            onDrawBehind = { pool.glass() },
                            readsOutside = true,
                        )
                },
            ),
    )
}

/**
 * The glass of drops that are moved by someone else, on the box they rest in: always one glass, touching or not. [rects]
 * and [reach] as they are to be drawn, in pixels of that box; [flexes] is how each answers a finger.
 */
@Composable
internal fun Modifier.dropsGlass(
    backdrop: Backdrop, flexes: List<GlassFlex>, opacity: Float, dark: Boolean, rects: () -> List<Rect?>, reach: () -> Float,
): Modifier {
    val density = LocalDensity.current.density
    val shaders = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    val room = POOL_ROOM.value * density
    val glass = {
        val resting = rects()
        val now = resting.mapIndexedNotNull { i, rect ->
            if (rect == null) return@mapIndexedNotNull null
            val pose = flexes[i].pose(1f)
            val size = Size(rect.width * pose.scaleX, rect.height * pose.scaleY)
            val middle = rect.center + Offset(pose.shiftX, pose.shiftY) * density + Offset(room, room)
            Rect(middle - Offset(size.width / 2f, size.height / 2f), size)
        }
        // One that swells under a finger melts into the one beside it, as in a [LiquidPool].
        val melt = if (now.size > 1) flexes.maxOf { it.heat() } * DROPS_MELT * density else 0f
        GlassPool(now, maxOf(reach(), melt), resting.filterNotNull().maxOfOrNull { it.minDimension } ?: 0f)
    }
    return poolRoom()
        .then(if (shaders && GlassChoice.isLean) Modifier else Modifier.glassPoolEdge(dark, glass))
        .then(if (shaders) Modifier else Modifier.drawWithContent { clipPath(glass().path()) { this@drawWithContent.drawContent() } })
        .drawBackdrop(
            backdrop = backdrop,
            shape = { RectangleShape },
            effects = { glassMaterial(dark, opacity, drops = glass(), room = room) },
            highlight = null,
            shadow = null,
            onDrawBehind = { glass() },
            readsOutside = true,
        )
}

private const val DROPS_MELT = 24f

/** What was on the bubbles that changed. Over all of them, in the same box. */
@Composable
internal fun BoxScope.LiquidPoolGhosts(pool: LiquidPool) {
    Box(Modifier.matchParentSize().poolRoom().drawWithContent { with(pool) { drawGhosts() } })
}

internal val POOL_ROOM = 28.dp
