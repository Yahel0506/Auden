package com.music.bitchord.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.RememberObserver
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.GraphicsContext
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.drawscope.translate
import kotlin.math.roundToInt

/**
 * Where the ⋮ or ⋯ that opened a menu sits, so the menu can hang off that
 * button rather than rise from the bottom of the screen.
 *
 * The counterpart to [LongPressOrigin] for a tap: a single slot, written when
 * a finger lands on the button and read by the menu's host in the click that
 * follows. Every ⋮ opens its menu through the same callback a hold does, so
 * the host asks [consume] rather than having bounds threaded through every
 * list. The timestamp keeps a press that never became a click — dragged off,
 * or a scroll that started on the button — from being claimed by a later,
 * unrelated opening.
 */
object MenuAnchor {
    private var bounds: Rect? = null
    private var recordedAt = 0L

    internal fun record(bounds: Rect) {
        this.bounds = bounds
        recordedAt = System.nanoTime()
    }

    /** The button this opening was a tap on, in window coordinates, or null. */
    fun consume(): Rect? {
        val anchor = bounds?.takeIf { System.nanoTime() - recordedAt < FRESH_NANOS }
        bounds = null
        return anchor
    }

    /** The same without claiming it. */
    fun latest(): Rect? = bounds?.takeIf { System.nanoTime() - recordedAt < FRESH_NANOS }

    private const val FRESH_NANOS = 3_000_000_000L

    private var pressed: MenuSource? = null
    private var pressedAt = 0L

    /** What was pressed at [time] (of System.nanoTime) or after, if it is something that can turn into a panel. */
    fun pressedSince(time: Long): MenuSource? = pressed?.takeIf { pressedAt >= time }

    /** What the menu opened off the button at [anchor] is made of, or null if it can't be told. */
    fun sourceOf(anchor: Rect): MenuSource? = pressed?.takeIf { it.button == anchor }

    internal fun record(source: MenuSource) {
        pressed = source
        pressedAt = System.nanoTime()
        record(source.button)
    }

    /** What has become a menu: not drawn in its own place for as long, only into its pictures. */
    internal var taken by mutableStateOf<Any?>(null)
        private set

    /** The bubble a finger came down on last, for a hold on it to turn into a menu: see [heldBubbleAnchor]. */
    internal var heldBubble: MenuSource? = null

    /** Hands [source] over to its menu, which draws it from now on. */
    fun take(source: MenuSource) {
        taken = source.key
        out = source
    }

    /** What is a panel now, or on its way back from being one. */
    var out: MenuSource? = null
        private set

    /** [source] is back in its place. */
    fun giveBack(source: MenuSource) {
        // Another button of the same bubble may have it by now.
        if (out !== source) return
        taken = null
        out = null
    }

    /** Whether something else has become a panel since [source] did: [source]'s place is drawn again, or is that one's. */
    fun isPast(source: MenuSource): Boolean = out.let { it != null && it !== source }
}

/**
 * What turns into a menu: the ⋯ that was pressed or, where it shares a bubble of glass with others, that whole bubble; or
 * the row, card or bar that was held.
 */
class MenuSource internal constructor(
    /** The ⋯ itself, in the window. */
    val button: Rect,
    private val place: () -> Rect,
    /** Whether it is a bubble, with a glass of its own. */
    val isBubble: Boolean,
    internal val key: Any,
    private val picture: () -> GraphicsLayer?,
    private val whole: () -> GraphicsLayer?,
    /** Where the finger came down, in the window. */
    val touch: Offset,
    /** Whether it is something held in a list — a row, a card — which turns into the menu whole, though it has no glass. */
    val isCard: Boolean = false,
    private val touched: () -> Int = { 0 },
    private val there: () -> Boolean,
) {
    /** Whether it still has a place to go back to. */
    val isThere: Boolean get() = there()

    /** How many times a finger has come down on it, for a bubble. */
    val touches: Int get() = touched()

    /** All that turns into the menu, in the window: the bubble, or the button again. A choice made in the menu may resize it. */
    val bounds: Rect get() = place()

    /** Draws what is on it — its glyphs, without the bubble's glass — at the origin. */
    fun DrawScope.drawGlyphs() = drawPicture(picture())

    /** Draws all of it as it stands in its place, at the origin. */
    fun DrawScope.drawWhole() = drawPicture(whole())

    private fun DrawScope.drawPicture(layer: GraphicsLayer?) {
        if (layer != null && !layer.isReleased) drawLayer(layer)
    }
}

/** A picture of something, kept only once a menu has asked for it: every row of a list has a ⋮, and few are pressed. */
internal class Picture(private val context: GraphicsContext) : RememberObserver {
    var layer: GraphicsLayer? by mutableStateOf(null)
        private set

    /** Made as the button is pressed, so the menu has it to draw in the very frame it is first recorded. */
    fun prepare(): GraphicsLayer = layer ?: context.createGraphicsLayer().also { layer = it }

    fun ContentDrawScope.take() {
        prepare().record { this@take.drawContent() }
    }

    /** The same without the first [left] and the last [right] pixels of it. */
    fun ContentDrawScope.take(left: Float, right: Float) {
        val width = (size.width - left - right).roundToInt().coerceAtLeast(1)
        prepare().record(size = IntSize(width, size.height.roundToInt().coerceAtLeast(1))) {
            translate(left = -left) { this@take.drawContent() }
        }
    }

    override fun onRemembered() {}
    override fun onAbandoned() = release()
    override fun onForgotten() = release()
    private fun release() {
        layer?.let(context::releaseGraphicsLayer)
        layer = null
    }
}

/** Whether what is composed in this is on its way off the screen: a page another is taking the place of. */
val LocalAnchorLeaving = compositionLocalOf<() -> Boolean> { { false } }

/** All of it in the window, cut by nothing. */
private fun LayoutCoordinates.wholeInWindow(): Rect {
    val a = localToWindow(Offset.Zero)
    val b = localToWindow(Offset(size.width.toFloat(), size.height.toFloat()))
    return Rect(minOf(a.x, b.x), minOf(a.y, b.y), maxOf(a.x, b.x), maxOf(a.y, b.y))
}

/** Whether most of it is on the screen, neither scrolled off nor cut away. */
private fun LayoutCoordinates.isSeen(): Boolean {
    if (!isAttached) return false
    val whole = wholeInWindow()
    val seen = boundsInWindow()
    return seen.width * seen.height >= whole.width * whole.height * 0.5f && whole.width > 0f && whole.height > 0f
}

private class MenuBubble(val whole: Picture, val glyphs: Picture) {
    var coordinates: LayoutCoordinates? = null
    var leaving: () -> Boolean = { false }
    var bounds by mutableStateOf(Rect.Zero)
    var touches = 0

    /** This, at [around], as what a menu opened from [button] in it is made of. */
    fun source(button: Rect, around: Rect, touch: Offset): MenuSource {
        glyphs.prepare()
        whole.prepare()
        bounds = around
        return MenuSource(button, { bounds }, true, this, { glyphs.layer }, { whole.layer }, touch, touched = { touches }) {
            !leaving() && coordinates?.isSeen() == true
        }
    }
}

private val LocalMenuBubble = compositionLocalOf<MenuBubble?> { null }

/**
 * A bubble of glass with several buttons in it. Whichever of them opens a menu, it is the bubble that turns into it.
 * [content] is given two modifiers: one to go before the bubble's glass, over all of it, and one right after it, over
 * what the glass holds. While it is [leaving] no menu goes back into it.
 */
@Composable
fun MenuBubbleScope(leaving: Boolean = false, content: @Composable (around: Modifier, inside: Modifier) -> Unit) {
    val context = LocalGraphicsContext.current
    val whole = remember(context) { Picture(context) }
    val glyphs = remember(context) { Picture(context) }
    val bubble = remember(whole, glyphs) { MenuBubble(whole, glyphs) }
    val pageLeaving = LocalAnchorLeaving.current
    val now by rememberUpdatedState(leaving)
    bubble.leaving = { now || pageLeaving() }
    CompositionLocalProvider(LocalMenuBubble provides bubble) {
        content(
            Modifier
                .onPlaced { bubble.coordinates = it }
                .pointerInput(bubble) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        bubble.touches++
                    }
                }
                .onGloballyPositioned {
                    // Whole even where it is cut: what is left of one half scrolled away is no bubble to go back into.
                    if (MenuAnchor.taken === bubble) it.wholeInWindow().takeIf { now -> !now.isEmpty }?.let { now -> bubble.bounds = now }
                }
                .drawWithContent {
                    if (MenuAnchor.taken === bubble) with(whole) { take() } else drawContent()
                },
            Modifier.drawWithContent {
                if (MenuAnchor.taken === bubble) with(glyphs) { take() }
                drawContent()
            },
        )
    }
}

/** Whether the bubble this is composed in, inside its [MenuBubbleScope], is a menu now and so not in its place. */
@Composable
fun menuBubbleTaken(): () -> Boolean {
    val bubble = LocalMenuBubble.current
    return remember(bubble) { { bubble != null && MenuAnchor.taken === bubble } }
}

/**
 * Marks this — a ⋮ or ⋯ button — as what a menu hangs off and grows out of: it goes to [MenuAnchor] the moment it is
 * pressed, without taking the press from the button's own click.
 *
 * One that [stays], as a row of Settings does, is only where the menu comes out from and goes back to: it is drawn in its
 * place all the while, and none of it is carried off.
 */
@Composable
fun Modifier.menuAnchor(stays: Boolean = false): Modifier {
    val context = LocalGraphicsContext.current
    val picture = remember(context) { Picture(context) }
    val anchor = remember { AnchorCoordinates() }
    val bubble = LocalMenuBubble.current
    val leaving by rememberUpdatedState(LocalAnchorLeaving.current)
    return this
        .onPlaced { anchor.coordinates = it }
        .pointerInput(bubble, stays) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val placed = anchor.coordinates?.takeIf { it.isAttached } ?: return@awaitEachGesture
                val button = placed.boundsInWindow()
                val touch = placed.localToWindow(down.position)
                val around = bubble?.coordinates?.takeIf { it.isAttached }?.wholeInWindow()
                MenuAnchor.record(
                    if (stays) {
                        // Under a key of its own, which nothing drawn goes by, and with no picture to show.
                        MenuSource(button, { button }, false, Any(), { null }, { null }, touch) {
                            !leaving() && anchor.coordinates?.isSeen() == true
                        }
                    } else if (bubble != null && around != null) {
                        bubble.source(button, around, touch)
                    } else {
                        picture.prepare()
                        MenuSource(button, { button }, false, anchor, { picture.layer }, { picture.layer }, touch) {
                            !leaving() && anchor.coordinates?.isSeen() == true
                        }
                    },
                )
            }
        }
        .drawWithContent {
            if (MenuAnchor.taken === anchor) with(picture) { take() } else drawContent()
        }
}

/**
 * For a bubble of glass that opens a menu when it is held, as the mini player does: put on it inside its [MenuBubbleScope],
 * a hold on it turns the whole of it into the menu (see [LongPressOrigin.heldBubble]).
 */
@Composable
fun Modifier.heldBubbleAnchor(): Modifier {
    val bubble = LocalMenuBubble.current ?: return this
    return pointerInput(bubble) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val placed = bubble.coordinates?.takeIf { it.isAttached } ?: return@awaitEachGesture
            val around = placed.wholeInWindow()
            MenuAnchor.heldBubble = bubble.source(around, around, placed.localToWindow(down.position))
        }
    }
}

private class AnchorCoordinates {
    var coordinates: LayoutCoordinates? = null
}
