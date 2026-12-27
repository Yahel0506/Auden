package com.music.bitchord.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * The bubbles of a row as drops of one liquid, moving from one arrangement to the next.
 *
 * A drop belongs to no button: when the buttons change, each new bubble takes over the drop that was lying where it goes.
 * One there was no drop for is pulled out of its neighbour, and a drop no bubble wants runs into the nearest. With nothing
 * near, it swells up from the screen's edge on its side, or drains back into it. Each drop's two ends are on springs of
 * their own, the one leading quicker than the one dragged along, so it stretches as it goes.
 *
 * In pixels, [density] of them to a dp.
 */
internal class LiquidPieces {
    class Piece internal constructor(internal var target: Rect) {
        internal val left = FlexSpring(target.left)
        internal val right = FlexSpring(target.right)
        internal val swell = FlexSpring(1f)
        internal val cloud = FlexSpring(0f)
        internal var full = 1f
        internal var toCloud = 0f

        /** Where it last lay as a bubble. */
        var home: Rect = target
            internal set

        /** The bubble it is, or null once it is on its way out. */
        var owner: Any? = null
            internal set

        /** Came into being for the bubble it is: what is on it travels with it. */
        var isBorn = false
            internal set

        val rect: Rect
            get() {
                val size = Size(max(1f, right.value - left.value), target.height) * swell.value.coerceAtLeast(0f)
                return Rect(center - Offset(size.width / 2f, size.height / 2f), size)
            }
        val center: Offset get() = Offset((left.value + right.value) / 2f, target.center.y)
        val scale: Float get() = swell.value.coerceAtLeast(0f)

        /** How much of a solid surface it has over its glass. */
        val solid: Float get() = cloud.value.coerceIn(0f, 1f)

        internal fun far(within: Float) = abs(left.value - target.left) > within || abs(right.value - target.right) > within

        internal fun rests() = left.restsAt(target.left, 0.3f) && right.restsAt(target.right, 0.3f) &&
            swell.restsAt(full, 0.004f) && cloud.restsAt(toCloud, 0.01f)

        internal fun land() {
            left.snap(target.left)
            right.snap(target.right)
            swell.snap(full)
            cloud.snap(toCloud)
        }

        internal fun advance(seconds: Float) {
            fun FlexSpring.pull(to: Float, leading: Boolean) =
                if (leading) advance(seconds, to, 0.34f, 0.78f) else advance(seconds, to, 0.46f, 0.86f)
            left.pull(target.left, leading = target.left < left.value)
            right.pull(target.right, leading = target.right > right.value)
            swell.advance(seconds, full, if (full > 0f) 0.4f else 0.3f, if (full > 0f) 0.68f else 1f)
            cloud.advance(seconds, toCloud, 0.3f, 1f)
        }
    }

    class Bubble(val owner: Any, val rect: Rect, val solid: Boolean = false)

    var density = 1f

    /** All there is of them, those on their way out last. */
    var pieces: List<Piece> = emptyList()
        private set
    private var started = false
    private val flow = FlexSpring(0f)
    private var flowing = false

    /** How far, in dp, they reach out for each other: only while they are on the move. */
    val blend: Float get() = flow.value.coerceIn(0f, 1f) * FUSION

    /** Whether they are anything but the bubbles at rest. */
    var isMoving = false
        private set

    fun of(owner: Any): Piece? = pieces.firstOrNull { it.owner === owner }

    /** The bubbles are now these. With [still] they are there at once. */
    fun arrange(bubbles: List<Bubble>, still: Boolean = false) {
        if (!started || still) {
            started = true
            pieces = bubbles.map { bubble -> Piece(bubble.rect).also { it.become(bubble) }.also { it.land() } }
            flow.snap(0f)
            flowing = false
            isMoving = false
            return
        }
        if (follows(bubbles)) return

        val taken = HashMap<Bubble, Piece>()
        val free = pieces.toMutableList()
        bubbles.flatMap { bubble -> pieces.map { bubble to it } }
            .map { (bubble, piece) -> Triple(bubble, piece, shared(piece.home, bubble.rect)) }
            .filter { it.third > 0.25f }
            .sortedWith(
                compareByDescending<Triple<Bubble, Piece, Float>> { (_, piece, share) -> share - if (piece.owner == null) 1f else 0f }
                    .thenByDescending { (bubble, piece, _) -> overlap(piece.home, bubble.rect) },
            )
            .forEach { (bubble, piece, _) ->
                if (bubble !in taken && piece in free) {
                    taken[bubble] = piece
                    free -= piece
                }
            }
        val before = pieces.filter { it.owner != null }
        val next = bubbles.map { bubble ->
            val piece = taken[bubble]
            if (piece != null) {
                // One called back while it was leaving is still what it was; any other is a bubble of its own.
                piece.isBorn = piece.owner == null
                piece.target = bubble.rect
                piece.become(bubble)
                return@map piece
            }
            val beside = before.minByOrNull { gap(it.rect, bubble.rect) }?.takeIf { gap(it.rect, bubble.rect) < NEAR * density }
            born(bubble, beside)
        }
        free.filter { it.owner != null }.forEach { it.leave(bubbles.map(Bubble::rect)) }
        pieces = next + free
        flowing = true
        isMoving = true
    }

    /** [owner]'s drop is not here to run into another or drain away: it is a menu somewhere else. */
    fun forget(owner: Any) {
        pieces = pieces.filter { it.owner !== owner }
    }

    /** The same bubbles, only nudged — a ring opening beside an icon — which they go along with as they are. */
    private fun follows(bubbles: List<Bubble>): Boolean {
        val own = pieces.filter { it.owner != null }
        if (own.size != bubbles.size) return false
        val pairs = bubbles.map { bubble -> bubble to (own.firstOrNull { it.owner === bubble.owner } ?: return false) }
        if (pairs.any { (bubble, piece) -> !isNudge(piece.target, bubble.rect) }) return false
        pairs.forEach { (bubble, piece) ->
            piece.target = bubble.rect
            piece.home = bubble.rect
            if (!isMoving) piece.land()
        }
        return true
    }

    /** Whether going from one to the other is too little to be a new arrangement. */
    fun isNudge(from: Rect, to: Rect) = abs(to.left - from.left) <= NUDGE * density && abs(to.right - from.right) <= NUDGE * density

    private fun Piece.become(bubble: Bubble) {
        owner = bubble.owner
        home = bubble.rect
        full = 1f
        toCloud = if (bubble.solid) 1f else 0f
    }

    private fun born(bubble: Bubble, beside: Piece?): Piece {
        val rect = bubble.rect
        val piece = Piece(rect)
        piece.become(bubble)
        piece.isBorn = true
        if (beside == null) {
            val side = if (rect.center.x < width / 2f) -EDGE else EDGE
            piece.left.snap(rect.left + side * density)
            piece.right.snap(rect.right + side * density)
            piece.swell.snap(0f)
        } else {
            val from = beside.rect
            val half = min(from.width, rect.height) / 2f
            val x = rect.center.x.coerceIn(from.left + half, max(from.left + half, from.right - half))
            piece.left.snap(x - half)
            piece.right.snap(x + half)
            piece.swell.snap(TUCKED)
            piece.cloud.snap(beside.solid)
        }
        return piece
    }

    private fun Piece.leave(into: List<Rect>) {
        owner = null
        isBorn = false
        toCloud = 0f
        val now = rect
        val near = into.minByOrNull { gap(it, now) }?.takeIf { gap(it, now) < NEAR * density }
        if (near == null) {
            target = target.translate((if (now.center.x < width / 2f) -EDGE else EDGE) * density, 0f)
            full = 0f
        } else {
            val half = target.height / 2f
            val x = now.center.x.coerceIn(near.left + half, max(near.left + half, near.right - half))
            target = Rect(x - half, target.top, x + half, target.bottom)
            full = TUCKED / 2f
        }
    }

    /** The row they are in, to tell its two ends. */
    var width = 0f

    /** [seconds] on; false once they are the bubbles again. */
    fun advance(seconds: Float): Boolean {
        if (!isMoving) return false
        pieces.forEach { it.advance(seconds) }
        if (flowing && pieces.none { it.far(REACHED * density) }) flowing = false
        flow.advance(seconds, if (flowing) 1f else 0f, if (flowing) 0.12f else 0.4f, 1f)
        if (flowing || flow.value > 0.01f || pieces.any { !it.rests() }) return true
        pieces = pieces.filter { it.owner != null }
        pieces.forEach {
            it.land()
            it.isBorn = false
        }
        flow.snap(0f)
        isMoving = false
        return false
    }

    companion object {
        private const val FUSION = 26f
        private const val NEAR = 40f
        private const val NUDGE = 12f
        private const val EDGE = 28f
        private const val REACHED = 5f

        /** How large a drop is inside the one it comes out of, so that it does not show on it. */
        private const val TUCKED = 0.6f

        private fun overlap(a: Rect, b: Rect) = max(0f, min(a.right, b.right) - max(a.left, b.left))
        private fun shared(a: Rect, b: Rect) = overlap(a, b) / max(1f, min(a.width, b.width))

        /** How far apart two bubbles of a row are, 0 for one over the other. */
        fun gap(a: Rect, b: Rect): Float = max(0f, max(a.left, b.left) - min(a.right, b.right))
    }
}
