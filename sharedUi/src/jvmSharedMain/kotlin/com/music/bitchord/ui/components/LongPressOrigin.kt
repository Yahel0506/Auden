package com.music.bitchord.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalGraphicsContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.toSize

/** One held row, card or bar: where it was on the screen, in the window, and that itself, to be turned into its menu. */
class HeldItem internal constructor(val bounds: Rect, val source: MenuSource?)

/**
 * The last hold, for a menu that is made of the held item.
 *
 * Only a *hold* records anything. The ⋮ on the same row opens the same menu
 * through the same callback, and that path has to make the menu of the button
 * instead (see [MenuAnchor]) — so the menu's host asks [consume] whether this
 * particular opening came from a finger held on an item, and gets null for
 * everything else.
 *
 * A single slot rather than state threaded through every list: only one item
 * can be held at a time, and the host reads it in the same call stack the hold
 * fired in. The timestamp is the guard against a hold whose host never asked —
 * Downloads' multi-select, or the desktop build — being claimed later by an
 * unrelated tap on a ⋮.
 */
object LongPressOrigin {
    private var held: HeldItem? = null
    private var recordedAt = 0L

    /** The bubble under the finger, at [bounds], held: see [heldBubbleAnchor]. */
    fun heldBubble(bounds: Rect): HeldItem = HeldItem(bounds, MenuAnchor.heldBubble)

    internal fun record(item: HeldItem) {
        held = item
        recordedAt = System.nanoTime()
    }

    /** The item this opening was a hold on, or null when it wasn't a hold. */
    fun consume(): HeldItem? {
        val item = held?.takeIf { System.nanoTime() - recordedAt < FRESH_NANOS }
        held = null
        return item
    }

    private const val FRESH_NANOS = 500_000_000L
}

/**
 * [combinedClickable] that also tells [LongPressOrigin] what was held, and lets the menu have it: for as long as it is one
 * the item is not drawn in its place but into a picture, which the menu draws (see [MenuSource]). The picture is of the
 * item and not of the press highlight over it. Nothing is paid until a hold actually lands.
 *
 * [liftPadding] is the side padding the row draws inside itself, between its
 * edge and its content — a list row's page gutter, kept inside so the press
 * reaches the screen's edge. What turns into the menu is the row without it.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.longPressMenuClickable(
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    enabled: Boolean = true,
    liftPadding: PaddingValues = NoLiftPadding,
): Modifier {
    val context = LocalGraphicsContext.current
    val picture = remember(context) { Picture(context) }
    val hold = remember { Hold() }
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val longClick = onLongClick?.let { held ->
        {
            with(density) {
                hold.trimLeft = liftPadding.calculateLeftPadding(layoutDirection).toPx()
                hold.trimRight = liftPadding.calculateRightPadding(layoutDirection).toPx()
            }
            hold.bounds()?.let { bounds ->
                picture.prepare()
                val source = MenuSource(
                    button = bounds,
                    place = { hold.bounds() ?: bounds },
                    isBubble = false,
                    key = hold,
                    picture = { picture.layer },
                    whole = { picture.layer },
                    touch = hold.touch,
                    isCard = true,
                    there = { hold.coordinates?.isAttached == true },
                )
                LongPressOrigin.record(HeldItem(bounds, source))
            }
            held()
        }
    }
    return this
        .onPlaced { hold.coordinates = it }
        .then(
            if (longClick == null) {
                Modifier
            } else {
                Modifier.pointerInput(hold) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        hold.coordinates?.takeIf { it.isAttached }?.let { hold.touch = it.localToWindow(down.position) }
                    }
                }
            },
        )
        // Taken, nothing of it is seen here, the highlight under the finger included: it is only drawn into its picture.
        .drawWithContent {
            if (MenuAnchor.taken === hold) clipRect(0f, 0f, 0f, 0f) { this@drawWithContent.drawContent() } else drawContent()
        }
        .combinedClickable(enabled = enabled, onClick = onClick, onLongClick = longClick)
        .drawWithContent {
            if (MenuAnchor.taken === hold) with(picture) { take(hold.trimLeft, hold.trimRight) } else drawContent()
        }
}

private class Hold {
    var coordinates: LayoutCoordinates? = null
    var touch = Offset.Zero

    /** [longPressMenuClickable]'s liftPadding in pixels, left and right, as of the hold. */
    var trimLeft = 0f
    var trimRight = 0f

    /** Not clipped to what shows: a card half off the screen turns into the menu whole. */
    fun bounds(): Rect? = coordinates?.takeIf { it.isAttached }?.let {
        val whole = Rect(it.positionInWindow(), it.size.toSize())
        Rect(whole.left + trimLeft, whole.top, whole.right - trimRight, whole.bottom)
    }
}

private val NoLiftPadding = PaddingValues()
