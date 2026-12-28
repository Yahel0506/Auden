package com.music.bitchord.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

/**
 * The ⋯ menu's frost, for the player's own drawers and popups: a still of the
 * player, drawn again under a panel blurred with its hue drawn up — the same
 * material the menu's panel is, rather than a haze that only sees the few
 * parts of the player that are haze sources.
 *
 * A still, taken as a panel opens ([capture]), rather than the player live:
 * blurring the live player re-renders all of it under the panel on every frame
 * anything in it moves — a progress tick, the mesh drifting — which is what
 * made the panels stutter. Behind a panel nobody is watching the player move.
 *
 * Supplied by the platform (see [PlayerHost.rememberPlayerFrost]), because the
 * backdrop is the platform's backdrop library's.
 */
@Stable
interface PlayerFrost {
    /** What [capture] takes its still of. Draws as if it weren't there. */
    @Composable
    fun Modifier.frostSource(): Modifier

    /** Takes a still of [frostSource] on its next frame, for the panels to blur. */
    fun capture()

    /** Lets the still go, once nothing is up to blur it. */
    fun release()

    /**
     * Paints this — a drawer, a popup card — in [shape], with what
     * [frostSource]'s still under it blurred, under [fill].
     */
    fun Modifier.frostPanel(shape: Shape, fill: Color): Modifier

    /** The give and the light of the platform's glass under a finger, for a panel of it. Ahead of [frostPanel]. */
    @Composable
    fun Modifier.frostPress(shape: Shape): Modifier
}

/**
 * The player's frost, for whatever is drawn over it; null where there is none —
 * the platform can't draw it, or "reduce dynamic blur" is on.
 */
val LocalPlayerFrost = staticCompositionLocalOf<PlayerFrost?> { null }

/**
 * The app's glass for the player's own small buttons, those over the lyrics: live, over what is behind them and the words.
 * Supplied by the platform, like [PlayerFrost]; without it they are plain discs.
 */
@Stable
interface PlayerGlass {
    /** What is behind everything: the player's backdrop. */
    fun Modifier.glassBehind(): Modifier

    /** What is over that and under the buttons: the words. */
    fun Modifier.glassWords(): Modifier

    /** The glass itself, with its answer to a finger, for a button of [shape]. */
    @Composable
    fun Modifier.glassButton(shape: Shape): Modifier

    /** Not the glass: only a blur of what is behind, under [fill], for a small card of [shape]. */
    fun Modifier.frosted(shape: Shape, fill: Color): Modifier

    /** The glass for [count] round buttons that run together as drops of one liquid. */
    @Composable
    fun rememberDrops(count: Int): PlayerDrops
}

/** Round buttons of [PlayerGlass] whose glass is one, wherever they are and however near. */
@Stable
interface PlayerDrops {
    /**
     * The glass of all of them, on a box they rest in, under what is on them. [rects] is where each is in it, in pixels,
     * null for one there is none of; [reach] how far they reach out for each other. Both are read as it is drawn.
     */
    @Composable
    fun Modifier.glassDrops(rects: () -> List<Rect?>, reach: () -> Float): Modifier

    /** The [index]th button's answer to a finger, for what is on it: its glass goes along. */
    @Composable
    fun Modifier.drop(index: Int): Modifier
}

/** The glass of the buttons over the lyrics, or null where they are plain. */
val LocalPlayerGlass = staticCompositionLocalOf<PlayerGlass?> { null }

/**
 * The player's outermost frame: the player itself, the source of [frost]'s
 * still, and [overlays] — its drawers and popups — drawn beside it rather than
 * inside it, so the still is of the player alone. Taken when [overlayOpen]
 * turns true, and let go when it turns false.
 *
 * None while [live]: the player is then a full-screen Spotify Canvas that
 * keeps playing under the panels, and a still of it would sit frozen under a
 * panel over a moving picture. The panels blur it live instead, off the haze
 * the clip is a source of — see [liveMenuFrost].
 */
@Composable
internal fun FrostedPlayerFrame(
    modifier: Modifier,
    /** [LocalPlayerChrome] for the player, not for what is drawn over it. */
    chrome: Boolean,
    frost: PlayerFrost?,
    glass: PlayerGlass?,
    live: Boolean,
    /** Read off composition, so a panel opening recomposes nothing here. */
    overlayOpen: () -> Boolean,
    overlays: @Composable () -> Unit,
    /** How far the bars' ink is eased back, 0..1: the lyrics and the queue darken the backdrop the bars are dodged on. */
    barsDim: () -> Float = { 0f },
    content: @Composable () -> Unit,
) {
    if (frost != null && !live) {
        val open by rememberUpdatedState(overlayOpen)
        LaunchedEffect(frost) {
            snapshotFlow { open() }.collectLatest { up ->
                if (up) {
                    frost.capture()
                } else {
                    // Not until the last panel has played its way out.
                    delay(FROST_RELEASE_DELAY_MS)
                    frost.release()
                }
            }
        }
    }
    Box(modifier.fillMaxSize()) {
        val source = if (frost != null) with(frost) { Modifier.frostSource() } else Modifier
        Box(Modifier.fillMaxSize().then(source)) {
            CompositionLocalProvider(
                LocalPlayerChrome provides chrome,
                LocalBarsDim provides barsDim,
                LocalPlayerGlass provides glass,
                content = content,
            )
        }
        CompositionLocalProvider(LocalPlayerFrost provides frost?.takeIf { !live }) {
            overlays()
        }
    }
}

/** Longer than any panel's exit, so none loses its frost on the way out. */
private const val FROST_RELEASE_DELAY_MS = 400L
