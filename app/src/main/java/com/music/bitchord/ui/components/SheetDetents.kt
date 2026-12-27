package com.music.bitchord.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil

/**
 * The heights a floating sheet rests at, and where it is between them. [at] counts them: 1 is the first, 2 the second,
 * and 0 is off the screen, where only a sheet that can be put away goes. It is a count and not a length so that the
 * heights can change under it, as they do when the keyboard comes up, and it stays at the one it was at.
 */
@Stable
internal class SheetDetents(
    private val count: Int,
    start: Int,
    private val leaves: Boolean,
    private val still: Boolean = false,
    /** Whether scrolling what is in it makes it taller first. Not where what it would cover is being worked on. */
    private val grows: Boolean = true,
) {
    var at by mutableFloatStateOf(start.toFloat())
        private set

    /** Told of every one it comes to rest at. */
    var onRest: (Int) -> Unit = {}

    /** Asked before it is put away by hand: false sends it back up. */
    var mayLeave: () -> Boolean = { true }

    private var heights by mutableStateOf(FloatArray(count) { 1f })
    private var foot by mutableFloatStateOf(0f)
    private var job: Job? = null
    private val least get() = if (leaves) 0 else 1

    private var restFoot by mutableFloatStateOf(0f)

    /**
     * The heights as they were last laid out, smallest first, and how far the sheet stands from the foot of the screen:
     * [foot] now, and [rest] with no keyboard up.
     */
    fun laidOut(heights: FloatArray, foot: Float, rest: Float) {
        if (restFoot != rest) restFoot = rest
        if (!this.heights.contentEquals(heights)) this.heights = heights
        if (this.foot != foot) this.foot = foot
    }

    /**
     * What it takes of the foot of the screen, and no more than it does at [most]: for what keeps clear of it. The keyboard
     * doesn't count, which is only up for a moment.
     */
    fun room(most: Int): Float = restFoot + minOf(height(), heights[most - 1])

    /** What it takes at rest at [at]. */
    fun roomAt(at: Int): Float = restFoot + heights[at - 1]

    /** How tall the sheet is: under the first height it is that, and slides instead. */
    fun height(): Float {
        val low = at.toInt().coerceIn(1, count)
        val high = (low + 1).coerceAtMost(count)
        return heights[low - 1] + (heights[high - 1] - heights[low - 1]) * (at - low).coerceIn(0f, 1f)
    }

    private fun shown(at: Int) = if (at == 0) 0f else foot + heights[at - 1]

    private fun shown(): Float = if (at < 1f) at * shown(1) else foot + height()

    private fun countOf(shown: Float): Float {
        for (low in 0 until count) {
            val from = shown(low)
            val to = shown(low + 1)
            if (shown <= to) return if (to - from < 0.5f) (low + 1).toFloat() else low + ((shown - from) / (to - from)).coerceIn(0f, 1f)
        }
        return count.toFloat()
    }

    fun hold() {
        job?.cancel()
    }

    /** Moves it [up] pixels under a finger, as far as its heights go. */
    fun drag(up: Float, most: Int = count) {
        hold()
        at = countOf((shown() + up).coerceIn(shown(least), shown(most)))
    }

    /** Let go at [velocity], up: to the height it was heading for, and a flick always goes one further. */
    fun release(scope: CoroutineScope, velocity: Float) {
        val now = shown()
        val aim = now + velocity * GLIDE
        var to = (least..count).minBy { abs(shown(it) - aim) }
        if (velocity > FLICK) to = maxOf(to, (least..count).firstOrNull { shown(it) > now + 1f } ?: count)
        if (velocity < -FLICK) to = minOf(to, (least..count).lastOrNull { shown(it) < now - 1f } ?: least)
        if (to == 0 && !mayLeave()) go(scope, 1) else go(scope, to, velocity)
    }

    fun go(scope: CoroutineScope, to: Int, velocity: Float = 0f) {
        hold()
        job = scope.launch {
            move(to, velocity)
            onRest(to)
        }
    }

    suspend fun move(to: Int, velocity: Float = 0f) {
        if (!still) {
            animate(shown(), shown(to), velocity, spring(dampingRatio = 1f, stiffness = if (to == 0) 420f else 300f)) { value, _ ->
                at = countOf(value.coerceIn(0f, shown(count)))
            }
        }
        at = to.toFloat()
    }

    /** A tap on the grabber: the next height, and from the last the first. */
    fun next(scope: CoroutineScope) = go(scope, if (at < count - 0.01f) at.toInt() + 1 else 1)

    /** What is scrolled in the sheet grows it first, and pulled down past its top takes the sheet with it. */
    fun scrolled(scope: CoroutineScope) = object : NestedScrollConnection {
        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
            val most = if (grows) count else ceil(at).toInt().coerceAtLeast(1)
            if (source != NestedScrollSource.UserInput || available.y >= 0f || at >= most) return Offset.Zero
            val before = shown()
            drag(-available.y, most)
            return Offset(0f, before - shown())
        }

        override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
            if (source != NestedScrollSource.UserInput || available.y <= 0f) return Offset.Zero
            val before = shown()
            drag(-available.y)
            return Offset(0f, before - shown())
        }

        override suspend fun onPreFling(available: Velocity): Velocity {
            if (at == at.toInt().toFloat()) return Velocity.Zero
            release(scope, -available.y)
            return available
        }
    }

    private companion object {
        /** How long a let go sheet is taken to go on for, in seconds, and what counts as a flick, in pixels a second. */
        const val GLIDE = 0.16f
        const val FLICK = 900f
    }
}
