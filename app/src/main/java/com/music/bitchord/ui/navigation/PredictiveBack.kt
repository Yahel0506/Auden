package com.music.bitchord.ui.navigation

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.music.bitchord.ui.components.draggedCorner
import com.music.bitchord.ui.components.draggedX
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.ExperimentalTransitionApi
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalView
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntOffset
import androidx.compose.animation.core.animate
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.CoverTravel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/**
 * A page area whose transition follows the back gesture: the page on top is dragged away and the one under it shows
 * as it goes. Let go before the edge and the page comes back; finish the gesture and [onBack] makes the step.
 */
@OptIn(ExperimentalTransitionApi::class)
@Composable
internal fun rememberDestinationState(now: AppDestination): SeekableTransitionState<AppDestination> {
    val state = remember { SeekableTransitionState(now) }
    LaunchedEffect(now) { state.animateTo(now) }
    return state
}

/** Where one step back leaves the page area, worked out the way [AppNavigator.pop] will do it. */
internal fun destinationAfterBack(
    entries: List<RouteEntry>,
    releaseIds: List<String>,
    tab: Int,
): AppDestination {
    fun at(list: List<RouteEntry>, depth: Int): AppDestination {
        val entry = list.lastOrNull()?.takeIf { depth <= it.detailDepth && it.route !is AppRoute.ArtistShelf }
        return when {
            entry != null -> AppDestination.Route(entry)
            depth > 0 -> AppDestination.Release(releaseIds[depth - 1])
            else -> AppDestination.Tab(tab)
        }
    }
    val top = entries.lastOrNull()
    return if (releaseIds.size > (top?.detailDepth ?: 0)) at(entries, releaseIds.size - 1) else at(entries.dropLast(1), releaseIds.size)
}

/** A page being taken away. With [byGesture] it follows a finger first, and then goes on by itself. */
internal class PageDrag(val byGesture: Boolean) {
    /** How far the finger has gone, in page widths. */
    var share by mutableFloatStateOf(0f)

    /** Which way: 1 to the right, from the left edge, and -1 to the left, from the right one. */
    var side by mutableIntStateOf(1)
}

/**
 * The back gesture under way, from its first frame until it has been settled one way or the other. The page area reads it
 * when it picks the transition: whichever pair of pages is involved, the gesture carries the page on top over the one
 * under it — a crossfade would draw the page being returned to over the one being left.
 */
@Volatile
private var dragUnderWay: PageDrag? = null

internal val predictiveBackInFlight: Boolean get() = dragUnderWay != null

private const val STACK_PUSH_MS = 340

/** A screen stacked on another. See [StackPushEasing]. */
internal val StackPushSpec = tween<IntOffset>(
    durationMillis = STACK_PUSH_MS,
    easing = StackPushEasing,
)

/**
 * A page being taken off the one under it: a slide off to the right. In a back gesture neither moves here: both are where
 * [draggedOff] has them.
 */
internal fun popSlide(): ContentTransform {
    val slide = if (predictiveBackInFlight) {
        EnterTransition.None togetherWith ExitTransition.None
    } else {
        slideInHorizontally(StackPushSpec) { -it / 3 } togetherWith slideOutHorizontally(StackPushSpec) { it }
    }
    return slide.apply { targetContentZIndex = backZ() }
}

/**
 * A page a back gesture takes away: it goes with the finger, from either edge, its size kept and its corners rounding, and
 * let go of it goes on the same way. The page under it comes in a little from the other side. [flies] is asked as it starts
 * to leave: a flight has a pose of its own. Left by a button it is the transition's to move, or with [slides], this one's.
 */
@Composable
internal fun AnimatedVisibilityScope.draggedOff(
    background: Color,
    slides: Boolean = false,
    flies: () -> Boolean = { false },
): Modifier {
    val leaving = transition.targetState == EnterExitState.PostExit
    // Settled as it starts to leave and kept to the end: the page goes on by itself once the gesture is over.
    val drag = remember(leaving) {
        if (!leaving || flies()) null else dragUnderWay ?: if (slides) PageDrag(byGesture = false) else null
    }
    // The way out once let go of. It is also what keeps the page composed until it is gone.
    val out by transition.animateFloat(
        transitionSpec = {
            when {
                drag == null -> snap()
                drag.byGesture -> spring(dampingRatio = 1f, stiffness = 300f)
                else -> tween(STACK_PUSH_MS, easing = StackPushEasing)
            }
        },
        label = "dragged off",
    ) { if (it == EnterExitState.PostExit) 1f else 0f }
    // The page returned to, for as long as it is the one under a gesture.
    val over = remember(leaving) {
        if (leaving || transition.currentState != EnterExitState.PreEnter || flies()) null else dragUnderWay
    }
    val back by transition.animateFloat(
        transitionSpec = { if (over == null) snap() else spring(dampingRatio = 1f, stiffness = 300f) },
        label = "returned to",
    ) { if (it == EnterExitState.Visible) 1f else 0f }
    if (over != null) return Modifier.graphicsLayer {
        translationX = -over.side * size.width * UNDER_REACH * (1f - over.share) * (1f - back)
    }
    if (drag == null) return Modifier
    return Modifier
        // Over the page under it, which shows on every side of this one.
        .drawBehind { if (drag.byGesture) drawRect(Color.Black, alpha = 0.2f * (1f - out).coerceIn(0f, 1f)) }
        .graphicsLayer {
            val from = draggedX(size.width, drag.share, drag.side)
            translationX = from + (size.width * drag.side - from) * out
            if (!drag.byGesture) return@graphicsLayer
            // A flick lets go of it with its corners hardly begun: they go on rounding on its way out.
            val share = maxOf(drag.share, out)
            shape = RoundedCornerShape(draggedCorner(share))
            clip = share > 0f
        }
        // Most pages leave the window's own background to show, and this one is over another page.
        .background(background)
}

/** How far to the side the page under a dragged one starts, in page widths. */
private const val UNDER_REACH = 1f / 3f

@OptIn(ExperimentalTransitionApi::class)
@Composable
internal fun PredictivePageBack(
    enabled: Boolean,
    state: SeekableTransitionState<AppDestination>,
    current: AppDestination,
    target: () -> AppDestination,
    onBack: () -> Unit,
) {
    val now by rememberUpdatedState(current)
    val view = LocalView.current
    PredictiveBackHandler(enabled = enabled) { progress ->
        val to = target()
        val seekable = to.key != now.key
        val drag = PageDrag(byGesture = true)
        dragUnderWay = if (seekable) drag else null
        var committed = false
        val window = view.width.toFloat()
        val finger = BackDrag(CoverTravel.areaWidth ?: window, window)
        // Back into its card: the page flies there once let go.
        val from = (now as? AppDestination.Release)?.browseId
        val mayFly = seekable && CoverTravel.closes(from, to.key, AppSettings.reduceAnimation.value)
        var flight = false
        var begun = false
        if (mayFly) CoverTravel.drag = 0f
        try {
            progress.collect { event ->
                val share = finger.move(event)
                if (!seekable) return@collect
                if (!begun) {
                    begun = true
                    // Composes the page underneath, which is also when the transition is chosen: it may not be a flight. It
                    // stays at its start while the page is dragged, and runs once it is let go of.
                    state.seekTo(0f, to)
                    if (mayFly) {
                        withFrameNanos { }
                        flight = CoverTravel.activePage == from?.removePrefix("VL")
                    }
                }
                if (flight) {
                    CoverTravel.dragSide = event.side
                    CoverTravel.drag = share
                } else {
                    drag.side = event.side
                    drag.share = share
                }
            }
            committed = true
            onBack()
            if (seekable) {
                // The page area animates on by itself once the step has changed what is on top (see
                // [rememberDestinationState]). If the step left it where it was, nothing will, and the scrub would
                // stay where the finger let go: look again once the new state has surely been composed, and if the
                // transition is heading anywhere but where the area is, send it there — back the way it came.
                withFrameNanos { }
                withFrameNanos { }
                if (state.targetState.key != now.key) withContext(NonCancellable) { state.animateTo(now) }
            }
        } catch (e: CancellationException) {
            // Let go before the edge. This coroutine is already cancelled, so the way back has to run outside it or
            // it never runs at all and the two pages are left half-way, both on screen and both reachable.
            // Only if the step was not taken: once it has been, the page area is on its way to the page it opens.
            if (seekable && !committed) withContext(NonCancellable) {
                if (flight) {
                    animate(CoverTravel.drag, 0f, animationSpec = spring(dampingRatio = 1f, stiffness = 300f)) { value, _ ->
                        CoverTravel.drag = value
                    }
                } else {
                    drag.settle()
                }
                // What is on top, rather than the state's idea of where it was: they differ if a flight was caught half-way.
                state.snapTo(now)
            }
            throw e
        } finally {
            if (dragUnderWay === drag) dragUnderWay = null
        }
    }
}

private val BackEventCompat.side: Int get() = if (swipeEdge == BackEventCompat.EDGE_RIGHT) -1 else 1

private fun BackDrag.move(event: BackEventCompat): Float = move(event.touchX, event.progress, event.side > 0)

/** Let go of early: back to its place. */
private suspend fun PageDrag.settle() {
    animate(share, 0f, animationSpec = spring(dampingRatio = 1f, stiffness = 300f)) { value, _ -> share = value }
}

/** The same for a screen that slides in over another and is not a destination: [state] is whether it is shown. */
@OptIn(ExperimentalTransitionApi::class)
@Composable
internal fun rememberShownState(shown: Boolean): SeekableTransitionState<Boolean> {
    val state = remember { SeekableTransitionState(shown) }
    LaunchedEffect(shown) { state.animateTo(shown) }
    return state
}

@OptIn(ExperimentalTransitionApi::class)
@Composable
internal fun PredictiveSlideBack(enabled: Boolean, state: SeekableTransitionState<Boolean>, onBack: () -> Unit) {
    val view = LocalView.current
    PredictiveBackHandler(enabled = enabled) { progress ->
        val finger = BackDrag(view.width.toFloat(), view.width.toFloat())
        val drag = PageDrag(byGesture = true)
        dragUnderWay = drag
        var begun = false
        try {
            progress.collect { event ->
                if (!begun) {
                    begun = true
                    state.seekTo(0f, false)
                }
                drag.side = event.side
                drag.share = finger.move(event)
            }
            onBack()
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                drag.settle()
                state.snapTo(true)
            }
            throw e
        } finally {
            if (dragUnderWay === drag) dragUnderWay = null
        }
    }
}

private var zTicker = 0f

/**
 * The stacking of the page a transition brings in, over every page that has been brought in before it.
 *
 * AnimatedContent remembers the stacking each page was given the last time it was the one coming in, and a page that
 * is going out keeps it. A fixed 1 for a push and -1 for a pop therefore tied as soon as a page that had been returned
 * to (-1) was itself left by a back gesture (to -1 again): a tie is settled by which page was composed last, which is
 * the one being returned to — drawn over the one being left. Counting up from every earlier value, in either
 * direction, never ties.
 */
internal fun pushZ(): Float { zTicker += 1f; return zTicker }

/** The stacking of the page a pop returns to: under every page seen so far, see [pushZ]. */
internal fun backZ(): Float { zTicker += 1f; return -zTicker }
