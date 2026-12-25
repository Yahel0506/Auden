package com.music.bitchord.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.pow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/** Between one element and the next. */
private const val STEP_MS = 18L

/** No element waits for more than this many others. */
private const val MAX_STEPS = 13

/** What arrives this close together comes in as one wave. */
private const val WAVE_MS = 120L

private val RISE = 24.dp

/** The way every element comes in: soft, with no overshoot. */
private val ENTRANCE = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 180f)

/**
 * How a page's content comes in once the page has opened: one element after another, each rising a little into its place.
 * What loads later does the same when it arrives.
 *
 * Elements belong to a group, whose name says what arrived: a group comes in once in the life of a page. A row that is
 * only scrolled to, or a page that is come back to, is simply there.
 */
class PageEntrance internal constructor(done: Collection<String>) {
    private val done = done.toHashSet()
    private val began = HashMap<String, Long>()
    private var waveAt = 0L
    private var waveBase = 0

    internal var open by mutableStateOf(false)
    internal var scrolling: () -> Boolean = { false }

    internal fun seen(): List<String> = (done + began.keys).toList()

    /** Whether an element of [group] appearing now is to come in, rather than be there already. */
    fun plays(group: String): Boolean {
        if (group in done || (open && scrolling())) return false
        val start = began[group] ?: return true
        return System.nanoTime() / 1_000_000 - start < WAVE_MS
    }

    /** Waits for the page to have opened, and then for the turn of the element at [place], counted from the top of the page. */
    suspend fun awaitTurn(group: String, place: Int) {
        snapshotFlow { open }.first { it }
        val now = System.nanoTime() / 1_000_000
        if (group !in began) {
            if (now - waveAt > WAVE_MS) {
                waveAt = now
                waveBase = place
            }
            began[group] = now
        }
        val steps = (place - waveBase).coerceIn(0, MAX_STEPS)
        delay((waveAt + steps * STEP_MS - now).coerceAtLeast(0L))
    }

    internal companion object {
        val Saver = listSaver<PageEntrance, String>(save = { it.seen() }, restore = { PageEntrance(it) })
    }
}

/** The page's own, or null where nothing comes in by itself. */
val LocalPageEntrance = compositionLocalOf<PageEntrance?> { null }

/** The entrance of the page [pageId], which starts as the page finishes opening. */
@Composable
fun rememberPageEntrance(pageId: String, listState: LazyListState): PageEntrance {
    val motion = LocalCoverMotion.current
    val entrance = rememberSaveable(pageId, saver = PageEntrance.Saver) { PageEntrance(emptyList()) }
    entrance.scrolling = { listState.isScrollInProgress }
    LaunchedEffect(entrance, motion) {
        snapshotFlow { motion.arrived }.first { it }
        entrance.open = true
    }
    return entrance
}

/** A picture the width of the page takes longer, and comes from further: at a row's pace it only looks swapped. */
val PHOTO_RISE = 40.dp
private val PHOTO_ENTRANCE = spring<Float>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = 80f)

suspend fun Animatable<Float, *>.enterAsPhoto() {
    animateTo(1f, PHOTO_ENTRANCE)
}

/**
 * Brings this in with the page: see [PageEntrance]. [place] is where it stands among what the page shows when it opens.
 * Until [ready], for a picture still on its way, it stays out of sight.
 */
@Composable
fun Modifier.entrance(group: String, place: Int, ready: Boolean = true): Modifier {
    val page = LocalPageEntrance.current ?: return this
    val shown = remember(page, group) { Animatable(if (page.plays(group)) 0f else 1f) }
    LaunchedEffect(shown, ready) {
        if (!ready || shown.value >= 1f) return@LaunchedEffect
        page.awaitTurn(group, place)
        shown.animateTo(1f, ENTRANCE)
    }
    return risen { shown.value }
}

/** Drawn as an element is with [amount] of its entrance done. */
fun Modifier.risen(rise: Dp = RISE, amount: () -> Float): Modifier = graphicsLayer {
    val at = amount().coerceIn(0f, 1f)
    // Behind the slide, which covers most of its way at once: a fade in step with it would be over before it is seen.
    alpha = at.pow(1.8f)
    translationY = (1f - at) * rise.toPx()
}

/** A row of a list, with its dividers, coming in as one element. */
@Composable
fun EnteringRow(group: String, place: Int, content: @Composable () -> Unit) {
    Column(Modifier.entrance(group, place)) { content() }
}
