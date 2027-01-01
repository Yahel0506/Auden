package com.music.bitchord.ui.components

import android.os.Build
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.positionOnScreen
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.backdrop.backdrops.SnapshotBackdrop
import com.music.bitchord.ui.components.backdrop.backdrops.snapshotBackdropSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.music.bitchord.ui.player.PlayerDock
import kotlin.math.roundToInt

/*
 * The mini player's surface becoming the player. There is one card ([PlayerDock.morphCard]) and two things drawn in
 * it, each in its own window: the mini player's own material, stretched to it here, and over that the player, clipped
 * to the very same outline, whose colours come up through the material until they are all there is.
 */

/**
 * How much of the morph the bar's real glass is drawn for, and where in it the still ([morphPane]) lies over it whole and
 * not at all. The glass is worked out again at every size it is given, which near the screen's is more than a frame has:
 * large, the card is a blurred picture of the page instead, and turns into the glass as it comes down to the bar. The
 * glass is there from before the still begins to go, as it takes a couple of frames to be.
 */
private const val GLASS_SPAN = 0.26f
private const val PANE_WHOLE = 0.19f
private const val PANE_GONE = 0.06f

/** How soon a pressed bar's swell and light are gone from the card. */
private const val PRESS_SPAN = 0.12f

private fun smooth(x: Float) = x * x * (3f - 2f * x)

private fun gone(t: Float, span: Float): Float = smooth((t / span).coerceIn(0f, 1f))

/** The mini player's shape: its pill at rest, and in the morph the card's corner. */
@Composable
internal fun rememberMorphShape(dock: PlayerDock?): CornerBasedShape = remember(dock) {
    MorphingSquirclePillShape(
        object : CornerSize {
            override fun toPx(shapeSize: Size, density: Density): Float {
                val half = shapeSize.minDimension / 2f
                if (dock == null || dock.morphCard() == null) return half
                return dock.morphCorner().coerceAtMost(half)
            }
        },
    )
}

/** Whether the card is past the size its glass is drawn at. */
@Composable
internal fun rememberMorphCovered(dock: PlayerDock?): State<Boolean> = remember(dock) {
    derivedStateOf { dock != null && dock.openFraction() >= GLASS_SPAN && dock.morphCard() != null }
}

/** The card in the pixels of the mini player's own surface, [width] wide, whatever that is scaled by on screen. */
private fun PlayerDock.localCard(width: Float): Rect? {
    val card = morphCard() ?: return null
    val bar = miniContainerOnScreen() ?: return null
    val scale = (bar.width / width).takeIf { it > 0f } ?: return null
    return Rect((card.topLeft - bar.topLeft) / scale, card.size / scale)
}

/** Sized and placed to the morph's card while there is one; as laid out otherwise. */
internal fun Modifier.morphStretch(dock: PlayerDock?, covered: Boolean): Modifier =
    if (dock == null) this else layout { measurable, constraints ->
        if (covered) return@layout layout(constraints.maxWidth, constraints.maxHeight) {}
        val card = dock.localCard(constraints.maxWidth.toFloat())
        if (card == null) {
            val placeable = measurable.measure(constraints)
            layout(placeable.width, placeable.height) { placeable.place(0, 0) }
        } else {
            val placeable = measurable.measure(
                Constraints.fixed(card.width.roundToInt().coerceAtLeast(1), card.height.roundToInt().coerceAtLeast(1)),
            )
            layout(constraints.maxWidth, constraints.maxHeight) {
                placeable.place(card.left.roundToInt(), card.top.roundToInt())
            }
        }
    }

/** The page behind a player opening or closing, once, small and blurred: what the card shows of it while it is large. */
internal object MorphStill {
    internal val source = SnapshotBackdrop()
    internal var image: ImageBitmap? by mutableStateOf(null)

    /**
     * The same page, sharp and at its full size: what stands back behind the player while it is on its way (see
     * [recedingPage]). The page live is drawn over again on every frame of that way, with all the glass on it, which
     * is most of what a frame of it cost.
     */
    internal val page = SnapshotBackdrop(resolution = 1f)
    private var pageAsked by mutableStateOf(false)

    /** Whether there is nothing to wait for: they are in, or none was asked for. */
    val ready: Boolean get() = (image != null || !asked) && (page.image != null || !pageAsked)
    private var asked by mutableStateOf(false)

    fun take() {
        image = null
        asked = !AppSettings.reduceDynamicBlur.value
        if (asked) source.capture()
        page.release()
        // Before Android 10 a still is drawn by the CPU, which the page's hardware pictures do not allow.
        pageAsked = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        if (pageAsked) page.capture()
    }

    /** The player is up: the page is its own again, for a finger that slides the player off it. */
    fun landed() {
        pageAsked = false
        page.release()
    }

    fun drop() {
        asked = false
        image = null
        source.release()
        landed()
    }

    internal suspend fun follow() {
        snapshotFlow { source.image }.collectLatest { still ->
            if (still == null || !asked) return@collectLatest
            val small = withContext(Dispatchers.Default) {
                val height = (STILL_WIDTH * still.height / still.width.toFloat()).roundToInt().coerceAtLeast(1)
                still.asAndroidBitmap().shrunkBlur(STILL_WIDTH, height, STILL_RADIUS).asImageBitmap()
            }
            if (asked) image = small
        }
    }

    private const val STILL_WIDTH = 72
    private const val STILL_RADIUS = 1
}

/** Makes this the page [MorphStill] is taken of. */
@Composable
internal fun Modifier.morphStillSource(floor: Color): Modifier {
    LaunchedEffect(Unit) { MorphStill.follow() }
    return snapshotBackdropSource(MorphStill.source, floor)
}

/**
 * Over the bar's glass in the morph: the still of the page while the card is large.
 */
@Composable
internal fun Modifier.morphPane(dock: PlayerDock?): Modifier {
    if (dock == null) return this
    val film = navGlassTint()
    val solid = MaterialTheme.colorScheme.surface.tinted()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    return drawBehind {
        val card = dock.localCard(size.width) ?: return@drawBehind
        val t = dock.openFraction()
        val path = morphPath(card, dock.morphCorner())
        val still = MorphStill.image
        // With no still in yet there is only the bar's own glass to see, which has its film already: the film again by
        // itself was a dark blink as the player set off. It waits for the still, or for the glass to be gone.
        val from = if (still != null || reduceDynamicBlur) PANE_GONE else PANE_WHOLE
        val whole = if (still != null || reduceDynamicBlur) PANE_WHOLE else GLASS_SPAN
        val pane = smooth(((t - from) / (whole - from)).coerceIn(0f, 1f))
        if (pane > 0f) {
            if (still != null) clipPath(path) { stillOnScreen(dock, still, pane) }
            drawPath(path, if (reduceDynamicBlur) solid else film, alpha = pane)
        }
    }
}

/** [still] where the page it is of is on screen, in the pixels of the mini player's own surface. */
private fun DrawScope.stillOnScreen(dock: PlayerDock, still: ImageBitmap, alpha: Float) {
    val page = MorphStill.source.sourceCoordinates?.takeIf { it.isAttached } ?: return
    val bar = dock.miniContainerOnScreen() ?: return
    val scale = (bar.width / size.width).takeIf { it > 0f } ?: return
    val at = (page.positionOnScreen() - bar.topLeft) / scale
    drawImage(
        image = still,
        dstOffset = IntOffset(at.x.roundToInt(), at.y.roundToInt()),
        dstSize = IntSize((page.size.width / scale).roundToInt(), (page.size.height / scale).roundToInt()),
        alpha = alpha,
        filterQuality = FilterQuality.Medium,
    )
}

/** The mini player's title and artist in the morph: they ride the card's top edge, and the player comes up over them. */
internal fun Modifier.morphLines(dock: PlayerDock?): Modifier = if (dock == null) this else graphicsLayer {
    if (dock.morphCard() != null) {
        translationY = dock.rise()
    }
}

/** The same for its buttons. */
internal fun Modifier.morphTransport(dock: PlayerDock?): Modifier = morphLines(dock)

/** How far the card's top stands above the mini player's, this frame. */
private fun PlayerDock.rise(): Float {
    val card = morphCard() ?: return 0f
    val bar = miniContainerOnScreen() ?: return 0f
    return card.top - bar.top
}

/** A pressed mini player opening: its light is on the card, wherever that is, and goes with its swell. */
internal class MorphPress(private val dock: PlayerDock) {
    /** 1 while the bar is a bar, 0 once it is on its way. */
    fun share(): Float = if (dock.morphCard() == null) 1f else 1f - gone(dock.openFraction(), PRESS_SPAN)

    fun path(size: Size): Path? = dock.localCard(size.width)?.let { morphPath(it, dock.morphCorner()) }
}

@Composable
internal fun rememberMorphPress(dock: PlayerDock?): MorphPress? = remember(dock) { dock?.let(::MorphPress) }

/**
 * The outline of [card] with corners of [corner] px: the one both the material and the player are cut to. Plainly round:
 * that the GPU cuts by itself, where a continuous corner is a mask as large as the screen, drawn on the CPU for every
 * frame of the way. They are half a dp apart at the most.
 */
fun morphPath(card: Rect, corner: Float): Path =
    Path().apply { addRoundRect(RoundRect(card, CornerRadius(corner.coerceIn(0f, card.minDimension / 2f)))) }

/** A path of its own, whatever kind of outline this is. */
internal fun Outline.asPath(): Path = Path().also { path ->
    when (this) {
        is Outline.Rectangle -> path.addRect(rect)
        is Outline.Rounded -> path.addRoundRect(roundRect)
        is Outline.Generic -> path.addPath(this.path, Offset.Zero)
    }
}
