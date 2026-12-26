package com.music.bitchord.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.flow.collectLatest

/** The large heading of one page, which goes up to the middle of the top bar as it is scrolled out of sight. */
@Stable
class PageTitle internal constructor(text: String) {
    internal var text by mutableStateOf(text)

    /** Where the page has it, in the window; null until it is first laid out. */
    internal var place by mutableStateOf<Rect?>(null)

    /** A list lets go of its rows once they are off the screen, and the heading with them. */
    internal var isGone by mutableStateOf(false)

    /** 0 where the page has it, 1 in the bar. */
    internal val lift = Animatable(0f)
}

/** The headings of the pages on show: one, or two while a page is changing for another, the newest last. */
private val pageTitles = mutableStateListOf<PageTitle>()

/** For a page whose heading is a row of a list: held outside of it, it outlives the row. */
@Composable
fun rememberPageTitle(text: String): PageTitle {
    val title = remember { PageTitle(text) }
    SideEffect { title.text = text }
    DisposableEffect(title) {
        pageTitles += title
        onDispose { pageTitles -= title }
    }
    return title
}

/** [title] as the page draws it, until [PageTitlesInBar] takes it. */
@Composable
fun LargePageTitle(title: PageTitle, modifier: Modifier = Modifier) {
    DisposableEffect(title) {
        title.isGone = false
        onDispose { title.isGone = true }
    }
    Text(
        text = title.text,
        style = MaterialTheme.typography.displayLarge,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier
            .padding(start = TITLE_INSET, end = TITLE_INSET, top = 8.dp, bottom = 14.dp)
            .onGloballyPositioned { title.place = Rect(it.positionInRoot(), it.size.toSize()) }
            .graphicsLayer { alpha = if (title.lift.value > 0f) 0f else 1f },
    )
}

/**
 * Where the headings go once they are scrolled up under the bar: smaller, in its middle, over the blur at the top of the
 * page. Over that blur, so it is drawn by whoever draws the bar, and not in the page. [shown] is off on the pages that have
 * no such heading, for the last one's to leave as they arrive.
 */
@Composable
fun PageTitlesInBar(shown: Boolean) {
    pageTitles.forEach { title ->
        key(title) { TitleInBar(title, shown && title === pageTitles.last()) }
    }
}

@Composable
private fun TitleInBar(title: PageTitle, shown: Boolean) {
    val reduceAnimation by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val density = LocalDensity.current
    val middle = with(density) { (topBarHeight() - TopBarContentHeight / 2).toPx() }
    val start = middle + with(density) { TAKEN_AT.toPx() }
    var origin by remember { mutableStateOf(Offset.Zero) }

    LaunchedEffect(title, start, reduceAnimation) {
        var isFirst = true
        snapshotFlow { title.place?.let { title.isGone || it.center.y - origin.y < start } }.collectLatest { up ->
            if (up == null) return@collectLatest
            val target = if (up) 1f else 0f
            // A page come back to is found as it was left.
            if (isFirst || reduceAnimation) title.lift.snapTo(target) else title.lift.animateTo(target, LIFT)
            isFirst = false
        }
    }

    val isUp by remember(title) { derivedStateOf { title.lift.value > 0f } }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(shown) {
        if (reduceAnimation) alpha.snapTo(if (shown) 1f else 0f) else alpha.animateTo(if (shown) 1f else 0f, tween(200))
    }

    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }) {
        if (!isUp) return@BoxWithConstraints
        val measurer = rememberTextMeasurer()
        val style = MaterialTheme.typography.displayLarge.copy(color = MaterialTheme.colorScheme.onBackground)
        val width = constraints.maxWidth
        val inset = with(density) { TITLE_INSET.roundToPx() }
        val sides = with(density) { BAR_SIDES.roundToPx() }
        val large = remember(title.text, style, width, density) {
            measurer.measure(title.text, style, constraints = Constraints(maxWidth = (width - 2 * inset).coerceAtLeast(1)))
        }
        // One that takes several lines on its page has only one in the bar.
        val single = remember(large) {
            if (large.lineCount < 2) null else measurer.measure(
                title.text, style, TextOverflow.Ellipsis, maxLines = 1,
                constraints = Constraints(maxWidth = ((width - 2 * sides) / BAR_SCALE).toInt().coerceAtLeast(1)),
            )
        }
        Box(
            Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value }.drawBehind {
                val place = title.place ?: return@drawBehind
                val lift = title.lift.value
                val from = place.center - origin
                val at = Offset(
                    lerp(from.x, size.width / 2f, lift),
                    // Never above the bar's middle, however far up a fling has already taken the page's own.
                    lerp(if (title.isGone) middle else maxOf(from.y, middle), middle, lift),
                )
                val scale = lerp(1f, BAR_SCALE, lift)
                if (single == null) {
                    drawTitle(large, at, scale, 1f)
                } else {
                    drawTitle(large, at, scale, (1f - lift * 2f).coerceIn(0f, 1f))
                    drawTitle(single, at, scale, (lift * 2f - 1f).coerceIn(0f, 1f))
                }
            },
        )
    }
}

private fun DrawScope.drawTitle(text: TextLayoutResult, at: Offset, scale: Float, alpha: Float) {
    if (alpha <= 0f) return
    val half = Size(text.size.width / 2f, text.size.height / 2f)
    withTransform({
        translate(at.x - half.width, at.y - half.height)
        scale(scale, scale, Offset(half.width, half.height))
    }) { drawText(text, alpha = alpha) }
}

private val TITLE_INSET = 20.dp

/** The room kept at each side of the bar's middle: its gutter, a button and some air. */
private val BAR_SIDES = 72.dp

/** 34sp on the page, 17sp in the bar. */
private const val BAR_SCALE = 0.5f

/** How far under the bar's middle the heading's own is when the bar takes it: its top is then going under the buttons. */
private val TAKEN_AT = 40.dp

private val LIFT = spring<Float>(dampingRatio = 1f, stiffness = 300f)
