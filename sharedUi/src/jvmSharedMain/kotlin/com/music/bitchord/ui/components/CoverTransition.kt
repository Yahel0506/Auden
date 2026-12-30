package com.music.bitchord.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.toSize
import kotlin.math.max
import kotlin.math.min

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

/** Which way a flight goes: a page growing out of its card, or going back into it. */
enum class CoverMove { OPEN, CLOSE }

/**
 * How much of a flight there is to make: the whole cover, one the page has scrolled part of away, only its place (the
 * page has no sleeve yet), or neither.
 */
internal enum class FlightMode { COVER, PARTIAL, CONTAINER, FADE }

/** What a video takes to seek and draw its first frame, near enough. */
private const val VIDEO_LEAD_MS = 200L

/** Less of the sleeve than this is under the top bar, and counts as gone. */
private const val SLEEVE_SEEN = 0.25f

/**
 * A card's cover in the page area, with its corner in px and whether it has an outline. A [live] one is not the page's
 * sleeve to the pixel (it moves, or is another shape), so the card itself is carried over the sleeve for part of the way.
 * [shift] is for a tall card: how far down it, in widths, the top of the page's square sleeve falls.
 */
internal data class CardSpot(
    val owner: Any, val key: String, val rect: Rect, val corner: Float, val framed: Boolean, val live: Boolean, val shift: Float?,
)

/** A page's sleeve, in that page's own coordinates, before the flight moves it. */
internal data class SleeveSpot(val owner: Any, val rect: Rect, val another: Boolean = false)

/**
 * The flight of a page out of its card and back. No element is shared: the page itself travels, placed so that its own
 * sleeve lies on the card's cover, which is hidden meanwhile. A singleton, as the transition is chosen outside composition.
 * Pages are named by browse id without its "VL".
 */
object CoverTravel {
    /** The page area, which cards are measured in. */
    internal var root: LayoutCoordinates? = null

    /** How wide the page area is, once it has been laid out. */
    val areaWidth: Float? get() = root?.takeIf { it.isAttached }?.size?.width?.toFloat()?.takeIf { it > 0f }

    /** The page of the flight planned last; null when the transition is not a flight. */
    var activePage: String? by mutableStateOf(null)
        private set

    private var runner: String? by mutableStateOf(null)

    /** The running flight's even time, 0 at the card and 1 in place. */
    private var clock: State<Float>? by mutableStateOf(null)

    val running: Boolean get() = runner != null && runner == activePage

    /** How far the finger of a back gesture has gone, in page widths. The page goes with it: see [draggedX]. */
    var drag: Float by mutableFloatStateOf(0f)

    /** Which way it goes: 1 to the right, from the left edge, and -1 to the left, from the right one. */
    var dragSide: Int by mutableIntStateOf(1)

    internal var card: CardSpot? by mutableStateOf(null)
        private set
    private var cardGone = false

    /** The touched card's cover as it was last drawn, for a page whose own picture is not in yet. */
    internal var cardPicture: GraphicsLayer? = null

    /** What is written over a live card's cover, as last drawn. */
    internal var cardChrome: GraphicsLayer? = null

    /**
     * How long the page underneath, or the one leaving, is kept past the flight. A moving cover needs it: the video taking
     * over has to be on screen, and at the same moment of its loop, before the one it takes over from goes.
     */
    internal var lingerMs = 0
        private set

    // Moving covers: where each one's video is, and whether it is the video that shows. Cards by key, pages by id.
    private val cardHeads = HashMap<String, () -> Long>()
    private val pageHeads = HashMap<String, () -> Long>()
    private val cardVideos = mutableStateMapOf<String, Boolean>()
    private val pageVideos = mutableStateMapOf<String, Boolean>()

    internal fun offerCardHead(key: String, head: (() -> Long)?) {
        if (head == null) cardHeads.remove(key) else cardHeads[key] = head
    }

    fun offerPageHead(pageId: String, head: (() -> Long)?) {
        val page = pageId.removePrefix("VL")
        if (head == null) pageHeads.remove(page) else pageHeads[page] = head
    }

    /** Page id -> how its tall card's picture sits on its square sleeve, for as long as the app runs. */
    private val tallCards = HashMap<String, Float>()

    /**
     * Which picture a page's moving cover is: null for the square one made for pages, or the [CardSpot.shift] of the tall card
     * it was opened from. The two are composed differently, so the page goes on with the card's own: it is one cover all the way.
     */
    fun tallCover(pageId: String): Float? {
        val page = pageId.removePrefix("VL")
        val spot = card?.takeIf { it.live && it.key == CoverTransitionTarget.key && it.key.startsWith("$page|") } ?: return tallCards[page]
        if (spot.shift == null) tallCards.remove(page) else tallCards[page] = spot.shift
        return spot.shift
    }

    /** Whether the card's video is showing; null when it has none to wait for. */
    internal fun reportCardVideo(key: String, showing: Boolean?) {
        if (showing == null) cardVideos.remove(key) else if (cardVideos[key] != showing) cardVideos[key] = showing
    }

    /** Whether the page's video is showing; null when it has none to wait for. */
    fun reportPageVideo(pageId: String, showing: Boolean?) {
        val page = pageId.removePrefix("VL")
        if (showing == null) pageVideos.remove(page) else if (pageVideos[page] != showing) pageVideos[page] = showing
    }

    /** Where in its loop of [periodMs] the page's video starts, to be with the card's by the time it shows; 0 for the start. */
    fun startFromCard(pageId: String, periodMs: Int): Long =
        ahead(card?.key?.takeIf { it.startsWith(pageId.removePrefix("VL") + "|") }?.let(cardHeads::get), periodMs)

    /** The same for a card's video, from its page's. */
    internal fun startFromPage(key: String, periodMs: Int): Long = ahead(pageHeads[key.substringBefore('|')], periodMs)

    private fun ahead(head: (() -> Long)?, periodMs: Int): Long =
        if (head == null || periodMs <= 0) 0L else (head() + VIDEO_LEAD_MS) % periodMs

    internal fun pageReady(page: String): Boolean = pageVideos[page] ?: true

    internal fun cardReady(page: String): Boolean = cardFor(page)?.let { cardVideos[it.key] } ?: true

    /** Page id -> the destination it was flown out of. */
    private val origins = HashMap<String, String>()

    internal val pageCoords = HashMap<String, LayoutCoordinates>()
    internal val pageSizes = mutableStateMapOf<String, Size>()
    private val sleeves = mutableStateMapOf<String, SleeveSpot>()

    /**
     * The flight between two destinations, if there is one. Asked several times for one transition, so it gives the
     * same answer for the same arguments and registered state. Nothing it reads is observed: the card's place changes
     * with every scroll, which is no reason to compose the page area again.
     */
    fun plan(initialKey: String, initialId: String?, targetKey: String, targetId: String?, reduceMotion: Boolean): CoverMove? =
        Snapshot.withoutReadObservation {
            val from = initialId?.removePrefix("VL")
            val to = targetId?.removePrefix("VL")
            var page: String? = null
            var move: CoverMove? = null
            if (!reduceMotion) {
                if (from != null && origins[from] == targetKey) {
                    // With the sleeve scrolled away there is nothing to fly: the page leaves as any other does.
                    if ((running && activePage == from) || sleeve(from) != null) {
                        page = from
                        move = CoverMove.CLOSE
                    }
                } else if (to != null) {
                    // A flight already under way stays one, whatever is touched on the page under it.
                    val underWay = running && activePage == to && origins[to] == initialKey
                    val spot = card
                    if (underWay || (spot != null && spot.key == CoverTransitionTarget.key && spot.key.startsWith("$to|"))) {
                        origins[to] = initialKey
                        page = to
                        move = CoverMove.OPEN
                    }
                }
            }
            if (activePage != page) activePage = page
            lingerMs = if (page?.startsWith("local:mix:") != true) 0 else if (move == CoverMove.OPEN) 370 else 350
            move
        }

    /** The transition chosen is not a flight: a page left marked would have its driver lengthen it. */
    fun ground() {
        if (activePage != null) activePage = null
    }

    /** Whether going from page [fromId] to [toKey] would be a flight. Changes nothing. */
    fun closes(fromId: String?, toKey: String, reduceMotion: Boolean): Boolean {
        val from = fromId?.removePrefix("VL") ?: return false
        return !reduceMotion && origins[from] == toKey && ((running && activePage == from) || sleeve(from) != null)
    }

    internal fun cardFor(page: String): CardSpot? = card?.takeIf { it.key.startsWith("$page|") }

    /** The page's sleeve while it can be seen, all of it or the part a scroll has left. */
    internal fun sleeve(page: String): Rect? {
        val rect = sleeves[page]?.rect?.takeIf { it.height > 0f } ?: return null
        val size = pageSizes[page] ?: return null
        val seen = min(rect.bottom, size.height) - max(rect.top, 0f)
        return rect.takeIf { seen >= it.height * SLEEVE_SEEN }
    }

    internal fun mode(page: String): FlightMode {
        if (cardFor(page) == null) return FlightMode.FADE
        val sleeve = sleeve(page) ?: return FlightMode.CONTAINER
        val whole = sleeve.top >= -2f && sleeve.bottom <= (pageSizes[page]?.height ?: 0f)
        return if (whole) FlightMode.COVER else FlightMode.PARTIAL
    }

    /**
     * Only one cover is ever on screen: the card's goes while the page's sleeve stands in for it. A sleeve with part of
     * it scrolled away can't land as the card's cover, so the card's is back under it by the time it dissolves.
     */
    internal fun cardAlpha(token: Any): Float {
        val page = activePage ?: return 1f
        if (!running || card?.owner !== token) return 1f
        return when (mode(page)) {
            FlightMode.COVER -> 0f
            FlightMode.PARTIAL -> smoothstep((0.5f - (clock?.value ?: 1f)) / 0.15f)
            else -> 1f
        }
    }

    internal fun takeOff(page: String, time: State<Float>?) {
        runner = page
        clock = time
    }

    internal fun land(page: String) {
        if (runner != page) return
        runner = null
        drag = 0f
        if (cardGone) {
            card = null
            cardGone = false
        }
    }

    internal fun placePage(page: String, coords: LayoutCoordinates) {
        pageCoords[page] = coords
        val size = coords.size.toSize()
        if (pageSizes[page] != size) pageSizes[page] = size
    }

    internal fun leave(page: String) {
        land(page)
        pageCoords.remove(page)
        pageSizes.remove(page)
    }

    internal fun placeCard(owner: Any, key: String, coords: LayoutCoordinates, corner: Float?, framed: Boolean, live: Boolean, shift: Float?) {
        val area = root?.takeIf { it.isAttached } ?: return
        if (!coords.isAttached) return
        val rect = area.localBoundingBoxOf(coords, clipBounds = false)
        if (rect.isEmpty) return
        cardGone = false
        val spot = CardSpot(owner, key, rect, min(corner ?: Float.MAX_VALUE, min(rect.width, rect.height) / 2f), framed, live, shift)
        if (card != spot) card = spot
    }

    internal fun dropCard(owner: Any) {
        if (card?.owner !== owner) return
        cardPicture = null
        cardChrome = null
        // A flight still needs to know where it left from: the page under it can go before it lands.
        if (running) cardGone = true else card = null
    }

    internal fun placeSleeve(page: String, owner: Any, coords: LayoutCoordinates, another: Boolean) {
        val host = pageCoords[page]?.takeIf { it.isAttached } ?: return
        if (!coords.isAttached) {
            dropSleeve(page, owner)
            return
        }
        val spot = SleeveSpot(owner, host.localBoundingBoxOf(coords, clipBounds = false), another)
        if (sleeves[page] != spot) sleeves[page] = spot
    }

    /** The page's sleeve shows another picture than its card does. */
    internal fun sleeveDiffers(page: String): Boolean = sleeves[page]?.another == true

    internal fun dropSleeve(page: String, owner: Any) {
        if (sleeves[page]?.owner === owner) sleeves.remove(page)
    }
}

/** The page area the pages travel in: a plain box that says where it is. */
@Composable
fun CoverTravelArea(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.onPlaced { CoverTravel.root = it }) { content() }
}

/**
 * The cover of a card: where the page it opens flies from, when this is the card that was touched.
 * [corner] is the cover's own; [Dp.Infinity] for a circle. [framed] when it has the thumbnails' outline.
 * For [live] and [shift] see [CardSpot]; a card with a [shift] says what its picture is with [cardLayer].
 */
@Composable
fun Modifier.cardCover(
    id: String?,
    section: String,
    token: Any,
    corner: Dp,
    framed: Boolean = true,
    live: Boolean = false,
    shift: Float? = null,
): Modifier {
    if (id == null) return this
    val key = cardCoverKey(id, section)
    if (CoverTransitionTarget.key != key) return this
    val claims = LocalCoverClaims.current ?: return this
    DisposableEffect(key, token) {
        onDispose {
            claims.release(key, token)
            CoverTravel.dropCard(token)
        }
    }
    if (!claims.claim(key, token)) return this
    val cornerPx = if (corner == Dp.Infinity) null else with(LocalDensity.current) { corner.toPx() }
    val hidden = this
        .onGloballyPositioned { CoverTravel.placeCard(token, key, it, cornerPx, framed, live, shift) }
        .graphicsLayer {
            // Never quite nothing: a layer at 0 may stop being drawn, and a video in it with it, while the page still shows it.
            alpha = CoverTravel.cardAlpha(token).coerceAtLeast(0.002f)
        }
    return if (shift == null) hidden.cardLayer(key) else hidden
}

/** Keeps what is drawn here as the picture of the touched card [key], or as the [chrome] written over it, for the page to carry. */
@Composable
fun Modifier.cardLayer(key: String?, chrome: Boolean = false): Modifier {
    if (key == null || CoverTransitionTarget.key != key) return this
    val layer = rememberGraphicsLayer()
    return drawWithContent {
        layer.record { this@drawWithContent.drawContent() }
        if (chrome) CoverTravel.cardChrome = layer else CoverTravel.cardPicture = layer
        drawLayer(layer)
    }
}

/**
 * The sleeve of a page — a release's cover, an artist's photograph — which lies on the card's cover as the page flies. With
 * [another] it can be showing a picture the card doesn't have, and turns into the card's on the way back.
 */
@Composable
fun Modifier.pageCover(id: String?, another: Boolean = false): Modifier {
    if (id == null) return this
    val page = id.removePrefix("VL")
    val token = remember(page) { Any() }
    DisposableEffect(page, token) { onDispose { CoverTravel.dropSleeve(page, token) } }
    return onGloballyPositioned { CoverTravel.placeSleeve(page, token, it, another) }
}
