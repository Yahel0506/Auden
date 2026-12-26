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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced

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
        if (taken !== source.key) return
        taken = null
        out = null
    }
}

/**
 * What turns into a menu: the ⋯ that was pressed or, where it shares a bubble of glass with others, that whole bubble.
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
    private val there: () -> Boolean,
) {
    /** Whether it still has a place to go back to. */
    val isThere: Boolean get() = there()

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
private class Picture(private val context: GraphicsContext) : RememberObserver {
    var layer: GraphicsLayer? by mutableStateOf(null)
        private set

    /** Made as the button is pressed, so the menu has it to draw in the very frame it is first recorded. */
    fun prepare(): GraphicsLayer = layer ?: context.createGraphicsLayer().also { layer = it }

    fun ContentDrawScope.take() {
        prepare().record { this@take.drawContent() }
    }

    override fun onRemembered() {}
    override fun onAbandoned() = release()
    override fun onForgotten() = release()
    private fun release() {
        layer?.let(context::releaseGraphicsLayer)
        layer = null
    }
}

private class MenuBubble(val whole: Picture, val glyphs: Picture) {
    var coordinates: LayoutCoordinates? = null
    var bounds by mutableStateOf(Rect.Zero)
}

private val LocalMenuBubble = compositionLocalOf<MenuBubble?> { null }

/**
 * A bubble of glass with several buttons in it. Whichever of them opens a menu, it is the bubble that turns into it.
 * [content] is given two modifiers: one to go before the bubble's glass, over all of it, and one right after it, over
 * what the glass holds.
 */
@Composable
fun MenuBubbleScope(content: @Composable (around: Modifier, inside: Modifier) -> Unit) {
    val context = LocalGraphicsContext.current
    val whole = remember(context) { Picture(context) }
    val glyphs = remember(context) { Picture(context) }
    val bubble = remember(whole, glyphs) { MenuBubble(whole, glyphs) }
    CompositionLocalProvider(LocalMenuBubble provides bubble) {
        content(
            Modifier
                .onPlaced { bubble.coordinates = it }
                .onGloballyPositioned {
                    if (MenuAnchor.taken === bubble) it.boundsInWindow().takeIf { now -> !now.isEmpty }?.let { now -> bubble.bounds = now }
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

/**
 * Marks this — a ⋮ or ⋯ button — as what a menu hangs off and grows out of: it goes to [MenuAnchor] the moment it is
 * pressed, without taking the press from the button's own click.
 */
@Composable
fun Modifier.menuAnchor(): Modifier {
    val context = LocalGraphicsContext.current
    val picture = remember(context) { Picture(context) }
    val anchor = remember { AnchorCoordinates() }
    val bubble = LocalMenuBubble.current
    return this
        .onPlaced { anchor.coordinates = it }
        .pointerInput(bubble) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                val placed = anchor.coordinates?.takeIf { it.isAttached } ?: return@awaitEachGesture
                val button = placed.boundsInWindow()
                val touch = placed.localToWindow(down.position)
                val around = bubble?.coordinates?.takeIf { it.isAttached }?.boundsInWindow()
                MenuAnchor.record(
                    if (bubble != null && around != null) {
                        bubble.glyphs.prepare()
                        bubble.whole.prepare()
                        bubble.bounds = around
                        MenuSource(button, { bubble.bounds }, true, bubble, { bubble.glyphs.layer }, { bubble.whole.layer }, touch) {
                            bubble.coordinates?.isAttached == true
                        }
                    } else {
                        picture.prepare()
                        MenuSource(button, { button }, false, anchor, { picture.layer }, { picture.layer }, touch) {
                            anchor.coordinates?.isAttached == true
                        }
                    },
                )
            }
        }
        .drawWithContent {
            if (MenuAnchor.taken === anchor) with(picture) { take() } else drawContent()
        }
}

private class AnchorCoordinates {
    var coordinates: LayoutCoordinates? = null
}

/**
 * Leaves this — a row's ⋮ — out of the picture a hold takes of its row (see
 * [longPressMenuClickable]): the lifted row is the thing the menu is about,
 * and a ⋮ on it would offer the very menu already open under it.
 *
 * Not just hidden but given no width for as long as the picture is being
 * taken, so what sat beside it — a duration, a download mark — closes up to
 * the row's edge as it would on a row with no ⋮, instead of stopping short
 * of a blank space. It has to be the outermost of the button's modifiers to
 * do that: a fixed size outside it would hold the width open.
 */
@Composable
fun Modifier.leftOutOfHeldPicture(): Modifier {
    val position = remember { HeldPosition() }
    return this
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            // Only read while a hold is being captured, and only the held
            // row's own button is inside what it covers.
            val capturing = LongPressOrigin.capturing
            if (capturing != null && position.center?.let(capturing::contains) == true) {
                layout(0, placeable.height) {}
            } else {
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            }
        }
        // Kept from the last time it was placed: while collapsed it isn't.
        .onPlaced { position.center = it.boundsInWindow().center }
}

private class HeldPosition {
    var center: Offset? = null
}
