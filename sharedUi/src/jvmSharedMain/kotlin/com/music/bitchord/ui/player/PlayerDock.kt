package com.music.bitchord.ui.player

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize

/**
 * The mini player the expanded player docks into, for a host that has one.
 *
 * Opening and closing the player is one movement on screen: the sheet's
 * artwork travels between its own place and the mini player's cover while the
 * rest of the player fades — see the sleeve in [NowPlayingScreen]. The two are
 * in different windows on a phone (the player is a modal sheet over the page),
 * so nothing here is shared layout; it is the two ends of the movement, each
 * reported by the side that owns it, and met in screen coordinates.
 *
 * Read in layout and draw only. Nothing in it is worth a recomposition: a
 * frame of the sheet's travel moves the artwork and re-tints a layer, and that
 * is all it does.
 */
@Stable
class PlayerDock {
    /**
     * The mini player's cover, as last laid out. Held as coordinates rather than
     * as a rect, and only turned into one when the player asks: the bar moves
     * on every scroll that folds it, and working out a screen position for each
     * of those frames would be paid for by a player that isn't open.
     */
    private var miniArt: LayoutCoordinates? = null
    private var miniArtCorner: Dp = 8.dp

    /**
     * How far the player sheet sits below fully open, in pixels. Set by the
     * host while the sheet is up, null while it is not. `NaN` before the sheet
     * has been laid out.
     */
    var sheetOffset: (() -> Float)? by mutableStateOf(null)

    /** How far the sheet travels from fully open to gone, in pixels. */
    var sheetTravel by mutableFloatStateOf(0f)

    /**
     * Whether the player on screen takes part. Only its portrait shape does —
     * a landscape player has no sleeve that could become a cover, and keeps
     * the plain slide.
     */
    var attached by mutableStateOf(false)
        internal set

    /** The mini player's whole surface, and the title and artist lines on it: the other ends of the morph. */
    private var miniContainer: LayoutCoordinates? = null
    private var miniCredits: LayoutCoordinates? = null

    fun reportMiniContainer(coordinates: LayoutCoordinates) {
        miniContainer = coordinates
    }

    fun releaseMiniContainer(coordinates: LayoutCoordinates) {
        if (miniContainer === coordinates) miniContainer = null
    }

    fun reportMiniCredits(coordinates: LayoutCoordinates) {
        miniCredits = coordinates
    }

    fun releaseMiniCredits(coordinates: LayoutCoordinates) {
        if (miniCredits === coordinates) miniCredits = null
    }

    /** The player's own title and artist lines, where the morph's credits land. */
    private var playerCredits: LayoutCoordinates? = null

    fun reportPlayerCredits(coordinates: LayoutCoordinates) {
        playerCredits = coordinates
    }

    fun playerCreditsOnScreen(): Rect? = playerCredits?.takeIf { it.isAttached }?.let(::screenRect)

    fun miniContainerOnScreen(): Rect? = miniContainer?.takeIf { it.isAttached }?.let(::screenRect)

    fun miniCreditsOnScreen(): Rect? = miniCredits?.takeIf { it.isAttached }?.let(::screenRect)

    private fun screenRect(coordinates: LayoutCoordinates): Rect {
        val size = coordinates.size.toSize()
        return Rect(coordinates.localToScreen(Offset.Zero), coordinates.localToScreen(Offset(size.width, size.height)))
    }

    /**
     * Set by the host while it drives an open or a close itself (a tap, a pull on the mini player, a close
     * from wherever the player was let go): the morph's own fraction, 1 open and 0 on the mini player, and
     * where the player's content stands meanwhile. While the sheet is being dragged by a finger these say
     * "fully open, where the sheet is" — the player slides as a sheet and nothing morphs.
     */
    var fractionOverride: (() -> Float?)? = null
    var placementOverride: (() -> Float?)? = null

    /**
     * Whether the open or close on screen is the morph — the mini player becoming the player and back. State, like the
     * two below: the mini player's layers read them at rest, and must hear of it when the player comes up.
     */
    var morphing: () -> Boolean by mutableStateOf({ false })

    /**
     * The card the mini player's surface is this frame of the morph, on screen, and its corner radius in px —
     * the same shape the player is drawn inside — or null with no morph on screen. The mini player stretches
     * its own glass to it, so the surface that grows into the player is the mini player's.
     */
    var morphCard: () -> Rect? by mutableStateOf({ null })
    var morphCorner: () -> Float by mutableStateOf({ 0f })

    /** Where in this morph the player is opaque: [MORPH_PLAYER_OPAQUE] on the way up, earlier in a close. */
    var opaqueAt: () -> Float by mutableStateOf({ MORPH_PLAYER_OPAQUE })

    /**
     * Whether the player is about to go, or is being pulled down: known before the morph starts, so that what has to be
     * ready for it (a motion cover stopped, and its frame in hand to fly) is.
     */
    var leaving: () -> Boolean by mutableStateOf({ false })

    /** Whether the artwork can fly: a motion cover's frame takes a moment to be read off it. Set by the player. */
    var flightReady: () -> Boolean by mutableStateOf({ true })
        internal set

    /**
     * What colour the player is, on the whole. The mini player's glass takes it on as it is stretched to the card: the
     * player comes up over it in a window of its own, which the page's can be a frame ahead of or behind, and a glass
     * left with its own colour showed through as a flash in every one of those frames.
     */
    var playerTint: Color by mutableStateOf(Color.Unspecified)
        internal set

    /** Reported by the mini player's cover whenever it is placed. */
    fun reportMiniArt(coordinates: LayoutCoordinates, corner: Dp) {
        miniArt = coordinates
        miniArtCorner = corner
    }

    /** From the cover leaving composition, so a stale rect is never flown to. */
    fun releaseMiniArt(coordinates: LayoutCoordinates) {
        if (miniArt === coordinates) miniArt = null
    }

    internal fun hasMiniArt(): Boolean = miniArt?.isAttached == true

    /**
     * Both corners mapped through every transform above the cover, not its
     * position plus its laid-out size: the glass bar draws its player scaled,
     * and the artwork landed on a cover a fifth bigger than the one on screen.
     */
    internal fun miniArtOnScreen(): Rect? {
        val coordinates = miniArt?.takeIf { it.isAttached } ?: return null
        val size = coordinates.size.toSize()
        return Rect(
            coordinates.localToScreen(Offset.Zero),
            coordinates.localToScreen(Offset(size.width, size.height)),
        )
    }

    internal fun miniArtCorner(): Dp = miniArtCorner

    /** The sheet's offset this frame, or null with no sheet laid out. */
    internal fun offset(): Float? {
        return rawSheetOffset()?.let { raw -> placementOverride?.invoke() ?: raw }
    }

    private fun rawSheetOffset(): Float? =
        sheetOffset?.invoke()?.takeUnless { it.isNaN() }

    /**
     * 1 with the player fully open, 0 down on the mini player. 0 too while
     * there is no sheet yet, which is where an opening player starts.
     */
    fun openFraction(): Float {
        val travel = sheetTravel
        val rawOffset = rawSheetOffset() ?: return 0f
        fractionOverride?.invoke()?.let { return it.coerceIn(0f, 1f) }
        val offset = placementOverride?.invoke() ?: rawOffset
        if (travel <= 0f) return 0f
        return (1f - offset / travel).coerceIn(0f, 1f)
    }

    /**
     * Whether the mini player's own cover should stand aside, because the
     * player's is on its way to or from it. Not before the sheet has moved at
     * all: the sheet's window can land a frame after the page's, and a cover
     * hidden in that frame is a hole in the bar.
     */
    val coversMiniArt: Boolean
        get() = coversMiniArtState.value

    // Derived, so a reader hears about it twice a transition — when it flips
    // — rather than on every frame of the sheet's travel. Read straight off
    // the fraction, the cover's layer re-ran every frame of an open or a close,
    // and every one of those invalidated the page's whole window behind the
    // player: a full redraw, liquid glass and all, for a cover that hadn't
    // changed.
    private val coversMiniArtState = derivedStateOf { attached && openFraction() > 0f }
}

/**
 * How much of the morph's card is the player's, at [t] of it: none on the mini player, all of it from
 * [opaqueAt] on. The player fades by this, and the glass under it takes its colour by it.
 */
fun morphPlayerShare(t: Float, opaqueAt: Float): Float {
    val x = ((t - MORPH_FADE_FROM) / (opaqueAt - MORPH_FADE_FROM)).coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

private const val MORPH_FADE_FROM = 0.02f

/** Where in the morph the player is opaque, and hides whatever is under it. */
const val MORPH_PLAYER_OPAQUE = 0.28f

/**
 * The same for a close, which turns to glass from almost its first frame and all the way down: left to the last quarter,
 * all of the change came as the card was dropping onto the bar, and the bar's glass seemed to switch on.
 */
const val MORPH_CLOSE_OPAQUE = 0.95f

/** The [PlayerDock] around the player, if its host has a mini player to dock into. */
val LocalPlayerDock = staticCompositionLocalOf<PlayerDock?> { null }
