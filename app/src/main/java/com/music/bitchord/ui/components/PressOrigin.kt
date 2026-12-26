package com.music.bitchord.ui.components

import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.Modifier
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.getOrNull
import kotlin.math.abs

/**
 * What an alert was opened from: whatever was pressed just before it. An alert is shown from some state and doesn't know
 * who set it, so the finger is followed for the whole window, and what is under it is asked for as the alert comes up.
 */
internal object PressOrigin {
    /** On an alert, so that it isn't taken for something of the page under it. */
    val OverPage = SemanticsPropertyKey<Unit>("OverPage")

    private var touch = Offset.Zero
    private var downAt = 0L
    private var lastAt = 0L

    private var menuButton: MorphOrigin? = null
    private var menuLeftAt = 0L

    private var before: AlertOrigin? = null
    private var beforeLeftAt = 0L

    /** Told of every touch of the app's window. */
    fun follow(event: MotionEvent) {
        lastAt = System.nanoTime()
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            downAt = lastAt
            touch = Offset(event.x, event.y)
        }
    }

    /** Where the player's window has its content: the activity is not told of what is pressed there. */
    private var sheet: LayoutCoordinates? = null

    /** The same for what is in the player's window, put round all of it. */
    fun Modifier.followPresses(): Modifier = this
        .onPlaced { sheet = it }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    lastAt = System.nanoTime()
                    if (event.type != PointerEventType.Press || event.changes.count { it.pressed } != 1) continue
                    val placed = sheet?.takeIf { it.isAttached } ?: continue
                    downAt = lastAt
                    touch = placed.localToWindow(event.changes.first().position)
                }
            }
        }

    /** The menu that came out of [button] is going: what its rows open goes back to the button, there being no row. */
    fun leaveMenu(button: MorphOrigin) {
        menuButton = button
        menuLeftAt = System.nanoTime()
    }

    /** An alert that came out of [origin] is going: one that follows on it comes out of the same. */
    fun leaveAlert(origin: AlertOrigin?) {
        before = origin
        beforeLeftAt = System.nanoTime()
    }

    /** What was pressed just now in [view]'s window, or null for an alert that came up on its own. */
    fun latest(view: View): AlertOrigin? {
        val now = System.nanoTime()
        // In a window nobody follows, only what can turn into a panel tells of itself.
        if (now - lastAt > FRESH_NANOS) {
            return MenuAnchor.pressedSince(now - FRESH_NANOS)?.let { AlertOrigin(MorphOrigin(it.button, it), null) }
        }
        if (beforeLeftAt >= downAt) return before?.takeIf { it.home(view) != null }
        MenuAnchor.pressedSince(downAt)?.let { return AlertOrigin(MorphOrigin(it.button, it), null) }
        // Asked in the very frame the menu is told to go, it is still out.
        val fromMenu = MenuAnchor.out?.let { MorphOrigin(it.button, it) } ?: menuButton?.takeIf { menuLeftAt >= downAt }
        // A while after the menu went, what is under the finger is the page.
        val pressed = if (fromMenu != null && MenuAnchor.out == null && now - menuLeftAt > ROW_LASTS_NANOS) null else clickableAt(view, touch)
        val button = pressed ?: fromMenu?.button ?: Rect(touch, view.resources.displayMetrics.density * 22f)
        return AlertOrigin(MorphOrigin(button, touch = touch), fromMenu)
    }

    /** The smallest thing that can be clicked at [at], if it is a button or a row and not a whole page. */
    fun clickableAt(view: View, at: Offset): Rect? {
        val root = (view as? RootForTest)?.semanticsOwner?.rootSemanticsNode ?: return null
        return runCatching { find(root, at) }.getOrNull()?.takeIf { !it.isEmpty && it.height < view.height * 0.3f }
    }

    private fun find(node: SemanticsNode, at: Offset): Rect? {
        if (node.config.getOrNull(OverPage) != null || !node.boundsInWindow.contains(at)) return null
        node.children.asReversed().forEach { child -> find(child, at)?.let { return it } }
        return node.boundsInWindow.takeIf { SemanticsActions.OnClick in node.config }
    }

    private const val FRESH_NANOS = 1_200_000_000L
    private const val ROW_LASTS_NANOS = 60_000_000L
}

/** What an alert comes out of, and the button of the menu it was chosen from, if it was. */
internal class AlertOrigin(val from: MorphOrigin, private val menu: MorphOrigin?) {
    /** What it goes back into: where it came out of if that is still there, or the menu's button; or nothing. */
    fun home(view: View): MorphOrigin? {
        val source = from.source
        if (source != null) return from.takeIf { source.isThere }
        // The menu's button again, and not something laid over it.
        if (menu != null) return if (menu.source?.isThere == false) null else menu
        val now = PressOrigin.clickableAt(view, from.touch ?: return null) ?: return null
        // A button gives under the finger, so it is a little off from where it was when it was pressed.
        val near = maxOf(8f, minOf(now.width, now.height) / 3f)
        val same = abs(now.center.x - from.button.center.x) < near && abs(now.center.y - from.button.center.y) < near
        return if (same) MorphOrigin(now, touch = from.touch) else null
    }
}
