@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package com.music.bitchord.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.AnimationVector
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.VectorizedFiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.ui.geometry.Rect
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/**
 * The scopes a cover is shared across pages with: the page host provides them around each page, and a cover that
 * wants to travel — the card a playlist is opened from, the sleeve it opens onto — asks for them.
 */
class CoverTransitionScopes(
    val shared: SharedTransitionScope,
    val visibility: AnimatedVisibilityScope,
)

val LocalCoverTransition = compositionLocalOf<CoverTransitionScopes?> { null }

/**
 * The card whose cover is travelling — the one a finger last went down on — named by its list and by where on the page it
 * stands ([cardCoverKey]): the same list can be on a page more than once (pinned, and again among its own shelf) and
 * only the card that was touched takes part. The name is stable when a page is built again, so a cover that is going
 * back finds the card it left from.
 */
object CoverTransitionTarget {
    var key: String? by mutableStateOf(null)
}

/** Who has taken part in the cover transition on a page, by name: two cards of one name (the same shelf twice) cannot both. */
class CoverClaims {
    private val owners = HashMap<String, Any>()

    fun claim(id: String, token: Any): Boolean = owners.getOrPut(id) { token } === token

    fun release(id: String, token: Any) {
        if (owners[id] === token) owners.remove(id)
    }
}

val LocalCoverClaims = compositionLocalOf<CoverClaims?> { null }

/** The name a card goes by in the cover transition: its list, and the part of the page it stands in. */
fun cardCoverKey(id: String, section: String): String = id.removePrefix("VL") + "|" + section

/** A card's own token, to claim the transition with. */
@Composable
fun rememberCoverToken(): Any = remember { Any() }

/** The cover of a card: shared with the page it opens, when this is the card that was touched. */
@Composable
fun Modifier.cardCoverSharedElement(id: String?, section: String, token: Any): Modifier {
    if (id == null) return this
    val key = cardCoverKey(id, section)
    if (CoverTransitionTarget.key != key) return this
    val claims = LocalCoverClaims.current ?: return this
    androidx.compose.runtime.DisposableEffect(key, token) { onDispose { claims.release(key, token) } }
    return if (claims.claim(key, token)) coverSharedElement(id) else this
}

/** The cover of a page — the sleeve at the head of a release or an artist — shared with the card it was opened from. */
@Composable
fun Modifier.coverSharedElement(id: String?): Modifier {
    val scopes = LocalCoverTransition.current
    if (id == null || scopes == null) return this
    return with(scopes.shared) {
        // Bounds rather than one element: the page's sleeve (full-bleed, dissolving into the page) and the card's
        // (rounded, outlined) are not the same picture, and a shared element shows only one of them for the whole move —
        // the card's, from the first frame of a way back, whole and sharp-edged. Both are shown, one dissolving into the other.
        this@coverSharedElement.sharedBounds(
            sharedContentState = rememberSharedContentState(key = "cover:${id.removePrefix("VL")}"),
            animatedVisibilityScope = scopes.visibility,
            enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(160)),
            exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)),
            // The account sheet's curve, a little quicker.
            boundsTransform = { initial, target -> CoverFlight(initial, target) },
        )
    }
}

/**
 * How a cover travels, made to read as liquid: it is thrown off at once and slows into place along a curve that is almost
 * all in its first moments (a spring would spend the same time creeping in), with a bow on the vertical axis. As it sets
 * off it dips for a beat the way it came from, and as it lands it runs a little past its place in the direction it is
 * going and settles back into it — the same on the way in as on the way out. The bow is a few dozen pixels at most and
 * nothing where the cover stops.
 */
private class CoverFlight(private val initial: Rect, private val target: Rect) : FiniteAnimationSpec<Rect> {
    override fun <V : AnimationVector> vectorize(converter: TwoWayConverter<Rect, V>): VectorizedFiniteAnimationSpec<V> =
        object : VectorizedFiniteAnimationSpec<V> {
            private val travel = target.top - initial.top
            private val lean = -sign(travel) * min(max(abs(travel) * 0.05f, 8f), 44f)

            override val isInfinite get() = false

            override fun getDurationNanos(initialValue: V, targetValue: V, initialVelocity: V): Long = FLIGHT_NANOS

            private fun rectAt(t: Float, from: Rect, to: Rect): Rect {
                val e = FLIGHT_CURVE.transform(t)
                // Dips back for the first beat, then over its place and back into it.
                val dy = if (t < DIP_END) {
                    -0.45f * lean * sin(PI.toFloat() * t / DIP_END)
                } else {
                    val u = ((t - DIP_END) / (1f - DIP_END)).coerceIn(0f, 1f)
                    -lean * sin(PI.toFloat() * u.pow(0.75f))
                }
                fun mix(a: Float, b: Float) = a + (b - a) * e
                return Rect(mix(from.left, to.left), mix(from.top, to.top) + dy, mix(from.right, to.right), mix(from.bottom, to.bottom) + dy)
            }

            override fun getValueFromNanos(playTimeNanos: Long, initialValue: V, targetValue: V, initialVelocity: V): V {
                val t = (playTimeNanos.toFloat() / FLIGHT_NANOS).coerceIn(0f, 1f)
                return converter.convertToVector(rectAt(t, converter.convertFromVector(initialValue), converter.convertFromVector(targetValue)))
            }

            override fun getVelocityFromNanos(playTimeNanos: Long, initialValue: V, targetValue: V, initialVelocity: V): V {
                val from = converter.convertFromVector(initialValue)
                val to = converter.convertFromVector(targetValue)
                val t = (playTimeNanos.toFloat() / FLIGHT_NANOS).coerceIn(0f, 1f)
                val step = 0.01f
                val a = rectAt((t - step).coerceAtLeast(0f), from, to)
                val b = rectAt((t + step).coerceAtMost(1f), from, to)
                val seconds = (min(t + step, 1f) - max(t - step, 0f)) * FLIGHT_NANOS / 1e9f
                return converter.convertToVector(
                    Rect((b.left - a.left) / seconds, (b.top - a.top) / seconds, (b.right - a.right) / seconds, (b.bottom - a.bottom) / seconds),
                )
            }
        }
}

private const val FLIGHT_NANOS = 380_000_000L
private const val DIP_END = 0.14f

/** Nearly all of the distance in the first fifth of the time, then a long soft arrival. */
private val FLIGHT_CURVE = CubicBezierEasing(0.12f, 0.9f, 0.2f, 1f)
