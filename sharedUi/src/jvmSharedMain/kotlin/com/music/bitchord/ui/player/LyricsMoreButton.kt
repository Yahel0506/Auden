package com.music.bitchord.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.sharedui.resources.*
import com.music.bitchord.ui.components.MenuBubbleScope
import com.music.bitchord.ui.components.menuAnchor
import com.music.bitchord.ui.components.menuBubbleTaken
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource

/** Whether the ⋯ over the lyrics is parted into its two buttons, and where those are. */
@Stable
internal class LyricsMoreState {
    var open by mutableStateOf(false)

    internal var motion by mutableStateOf(Animatable(0f))

    /** How far it is parted, 0 one button and 1 two; a little over on the way there. */
    val amount: Float get() = motion.value

    /** How much of the words is left while the names of the two are written over them. */
    val wordsAlpha: Float get() = 1f - WORDS_DIM * amount.coerceIn(0f, 1f)

    private val buttons = arrayOfNulls<LayoutCoordinates>(2)
    internal var screen: LayoutCoordinates? = null

    internal fun place(index: Int, at: LayoutCoordinates) {
        buttons[index] = at
    }

    /** Whether [at], on the screen the touches are watched on, is on one of the two. */
    internal fun isOnButton(at: Offset): Boolean {
        val point = screen?.takeIf { it.isAttached }?.localToWindow(at) ?: return false
        return buttons.any { it != null && it.isAttached && it.boundsInWindow().contains(point) }
    }

    private companion object {
        const val WORDS_DIM = 0.72f
    }
}

/**
 * For all of the screen [state]'s button is on: a touch anywhere but on the two runs them together again, and does nothing
 * else. Read as each touch arrives, so opening it recomposes nothing.
 */
internal fun Modifier.closesLyricsMore(state: LyricsMoreState): Modifier = this
    .onPlaced { state.screen = it }
    .pointerInput(state) {
        awaitPointerEventScope {
            var isTaken = false
            while (true) {
                val changes = awaitPointerEvent(PointerEventPass.Initial).changes
                val down = changes.firstOrNull { it.changedToDown() }
                if (down != null && state.open && !state.isOnButton(down.position)) {
                    state.open = false
                    isTaken = true
                }
                if (isTaken) changes.forEach { it.consume() }
                if (changes.none { it.pressed }) isTaken = false
            }
        }
    }

/** The two drops of glass, the lower first, and how far ([reach]) they reach out for each other. In pixels. */
internal class LyricsDrops(val lower: Rect, val upper: Rect?, val reach: Float)

/**
 * The drops at [amount] of the way: the upper starts out tucked inside the lower, so that it does not show on it, and the
 * two hold on to each other until it is nearly there. [side] across, [gap] apart at the end, with [fusion] the most reach.
 */
internal fun lyricsDrops(amount: Float, side: Float, gap: Float, fusion: Float): LyricsDrops {
    val step = side + gap
    val lower = Rect(Offset(0f, step), Size(side, side))
    if (amount <= 0.004f) return LyricsDrops(lower, null, 0f)
    val size = side * (TUCKED + (1f - TUCKED) * smooth(amount / 0.6f))
    val center = lower.center - Offset(0f, step * amount)
    val upper = Rect(center - Offset(size / 2f, size / 2f), Size(size, size))
    return LyricsDrops(lower, upper, fusion * smooth(amount / 0.2f) * (1f - smooth((amount - 0.55f) / 0.42f)))
}

private fun smooth(at: Float): Float = at.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }

/**
 * The ⋯ over the lyrics. Pressed, a second button is born out of it and rises over it, to change the provider, and it
 * becomes the one that romanizes; the name of each comes out at its side. It takes the room of the ⋯ alone.
 */
@Composable
internal fun LyricsMoreButton(
    state: LyricsMoreState,
    romanization: LyricsTranslationUiState,
    showingRomanization: Boolean,
    canRomanize: Boolean,
    onRomanize: () -> Unit,
    onProvider: () -> Unit,
    /** False while it is fading out: it takes no touches, and is one button again. */
    enabled: Boolean = true,
) {
    val haptics = rememberHaptics()
    val reduceAnimation by PlayerSettings.reduceAnimation.collectAsStateWithLifecycle()
    LaunchedEffect(enabled) { if (!enabled) state.open = false }
    LaunchedEffect(state, state.open, reduceAnimation) {
        val to = if (state.open) 1f else 0f
        if (reduceAnimation) state.motion.snapTo(to) else state.motion.animateTo(to, spring(PART_DAMPING, PART_STIFFNESS))
    }
    DisposableEffect(state) {
        onDispose {
            state.open = false
            state.motion = Animatable(0f)
        }
    }
    PlayerBackHandler(enabled = state.open) { state.open = false }

    val glass = LocalPlayerGlass.current
    val drops = glass?.rememberDrops(2)
    val chrome = LocalPlayerChrome.current && glass == null
    val side = if (glass != null) 42.dp else 34.dp
    val isParted by remember(state) { derivedStateOf { state.amount > 0.004f } }
    val loading = romanization is LyricsTranslationUiState.Loading
    val dimmed = !canRomanize || romanization is LyricsTranslationUiState.SameLanguage
    val lit by animateFloatAsState(
        targetValue = when {
            showingRomanization || loading -> if (glass != null) 0.26f else 0.34f
            else -> if (glass != null) 0f else 0.18f
        },
        label = "lyricsMore",
    )
    val fill = if (glass != null) 0f else 0.18f

    // The upper button turns into the alert it opens.
    MenuBubbleScope(leaving = !enabled) { around, inside ->
        val taken = menuBubbleTaken()
        Box(Modifier.size(side).wrapContentSize(Alignment.BottomStart, unbounded = true)) {
            if (drops != null) {
                val density = LocalDensity.current
                val pose = {
                    with(density) { lyricsDrops(state.amount, side.toPx(), BUTTONS_GAP.toPx(), FUSION.toPx()) }
                }
                Box(
                    with(drops) {
                        Modifier
                            .align(Alignment.BottomStart)
                            .size(side, side * 2 + BUTTONS_GAP)
                            .glassDrops(
                                rects = { pose().let { listOf(it.lower, it.upper.takeUnless { taken() }) } },
                                reach = { if (taken()) 0f else pose().reach },
                            )
                    },
                )
            }
            if (isParted) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .offset { IntOffset(0, -((side + BUTTONS_GAP).toPx() * state.amount).roundToInt()) }
                        .onPlaced { state.place(1, it) }
                        .menuAnchor()
                        .clickable(
                            enabled = enabled && state.open,
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                        ) {
                            haptics.play(Haptic.Select)
                            onProvider()
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Disc(side, around, if (drops != null) with(drops) { Modifier.drop(1) } else Modifier, chrome, { if (glass != null) 0f else fill * comeIn(state.amount) }, inside) {
                        Glyph(Icons.Rounded.SwapHoriz, null, Color.White, glass != null) { comeIn(state.amount) }
                    }
                    Name(stringResource(Res.string.change_lyrics_provider), state)
                }
            }
            Row(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .onPlaced { state.place(0, it) }
                    .clickable(
                        enabled = enabled && (!state.open || canRomanize),
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        if (state.open) {
                            onRomanize()
                        } else {
                            haptics.play(Haptic.Select)
                            state.open = true
                        }
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Disc(side, Modifier, if (drops != null) with(drops) { Modifier.drop(0) } else Modifier, chrome, { lit }) {
                    val more = stringResource(Res.string.more).takeUnless { state.open }
                    Glyph(Icons.Rounded.MoreHoriz, more, Color.White, glass != null) { 1f - smooth(state.amount / 0.45f) }
                    if (isParted) {
                        val tint = Color.White.copy(alpha = if (dimmed) 0.42f else 1f)
                        if (loading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp).graphicsLayer { alpha = comeIn(state.amount) },
                                color = tint,
                                strokeWidth = 1.7.dp,
                            )
                        } else {
                            Glyph(Icons.Rounded.Language, null, tint, glass != null) { comeIn(state.amount) }
                        }
                    }
                }
                if (isParted) {
                    Name(
                        stringResource(if (showingRomanization) Res.string.lyrics_original_short else Res.string.romanize_short),
                        state,
                        dimmed,
                    )
                }
            }
        }
    }
}

/** How much there is of what comes in with the second button. */
private fun comeIn(amount: Float): Float = smooth((amount - 0.35f) / 0.5f)

/** One of the two rounds, without its glass, which the two share. [fill] is the white on it. */
@Composable
private fun Disc(
    side: Dp,
    around: Modifier,
    drop: Modifier,
    chrome: Boolean,
    fill: () -> Float,
    inside: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(side)
            .then(around)
            .then(drop)
            .clip(CircleShape)
            .additiveChrome(chrome)
            .drawBehind { drawRect(Color.White.copy(alpha = fill())) }
            .then(inside),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
    }
}

@Composable
private fun Glyph(icon: ImageVector, description: String?, tint: Color, onGlass: Boolean, shown: () -> Float) {
    Icon(
        icon,
        description,
        tint = tint,
        modifier = Modifier.size(if (onGlass) 21.dp else 19.dp).graphicsLayer {
            val share = shown()
            alpha = share
            scaleX = 0.8f + 0.2f * share
            scaleY = scaleX
        },
    )
}

/** A button's name, out of its side. */
@Composable
private fun Name(text: String, state: LyricsMoreState, dimmed: Boolean = false) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium.copy(fontSize = 16.sp, fontWeight = FontWeight.W600),
        color = Color.White.copy(alpha = if (dimmed) 0.42f else 1f),
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .graphicsLayer {
                val share = comeIn(state.amount)
                alpha = share
                translationX = (share - 1f) * 14.dp.toPx()
            }
            .padding(start = 12.dp, end = 12.dp),
    )
}

private const val TUCKED = 0.6f

/** The drops' own spring: near enough to none over, with the give of a liquid. */
private const val PART_DAMPING = 0.82f
private const val PART_STIFFNESS = 260f
private val BUTTONS_GAP = 10.dp
private val FUSION = 26.dp
