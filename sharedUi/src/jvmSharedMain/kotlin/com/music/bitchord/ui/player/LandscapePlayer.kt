package com.music.bitchord.ui.player

import kotlin.math.roundToInt
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawBehind
import com.music.bitchord.sharedui.resources.*

import androidx.compose.animation.Crossfade
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.request.ImageRequest
import com.music.bitchord.ui.components.ExplicitBadge
import com.music.bitchord.ui.components.menuAnchor
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.theme.stableStatusBarInsets
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.model.LikeStatus
import com.music.bitchord.data.model.Song
import dev.auden.metadata.edited

/**
 * The widest the two columns are allowed to get between them, centred in
 * whatever is left over.
 *
 * Without a cap the lyric column simply takes every pixel past the artwork,
 * and on a wide window that is a column of text with a hand's width of empty
 * backdrop trailing off the right of every line. Lyrics are read down, not
 * across: past a certain measure the extra width is further for the eye to
 * travel back rather than more room for the words.
 */
private val LANDSCAPE_PLAYER_MAX_WIDTH = 1100.dp

/**
 * Below this height the landscape player tightens its right column — smaller
 * transport, shorter gaps — so a phone on its side fits the credits, the
 * scrubber, the transport and the volume bar between its status and
 * navigation bars without any of them falling off the bottom.
 */
private val LANDSCAPE_COMPACT_HEIGHT = 440.dp

/**
 * Side margin of the landscape player's sleeve column and credits on a
 * phone-height window, in place of [PLAYER_GUTTER].
 */
private val LANDSCAPE_GUTTER_COMPACT = 20.dp

/** The left column's share of the width: the cover's side is the narrower one, and the controls get the rest. */
private const val LANDSCAPE_ART_SHARE = 0.46f

/** What is kept clear at the outer edge of the controls, which would otherwise lean on the window's side. */
private val LANDSCAPE_OUTER_MARGIN_COMPACT = 52.dp
private val LANDSCAPE_OUTER_MARGIN = 64.dp

/**
 * How the right column hands over between the player, the lyrics and the
 * queue. The left column never moves, so a crossfade is the whole transition —
 * the same page being turned, not a panel being opened.
 */
private const val LANDSCAPE_PANE_FADE_IN_MS = 220
private const val LANDSCAPE_PANE_FADE_IN_DELAY_MS = 90
private const val LANDSCAPE_PANE_FADE_OUT_MS = 140

/** Which of its three things the player's content column is showing. */
internal enum class PlayerPane { Main, Lyrics, Queue }

/** The landscape sleeve's corner radius, at rest. */
internal val LANDSCAPE_ART_CORNER = 6.dp

/** The landscape sleeve's shape at rest, for a caller with no docking to do. */
private val LandscapeArtShape = RoundedCornerShape(LANDSCAPE_ART_CORNER)

/** Room above the landscape columns for the sheet's drag handle. */
private val LANDSCAPE_HANDLE_STRIP = 24.dp

/**
 * The player in a landscape window — a tablet, or a phone on its side. See
 * [landscapePlayerAvailable].
 *
 * Two columns, the left one a little narrower. It is the same in every state: the
 * sleeve, and under it the lyrics / output / queue row with the output name —
 * the controls for *which* of the three the right column shows. The right one
 * is that one thing: the credits and transport, the lyric sheet or the queue.
 * Nothing else is drawn twice and nothing moves between columns, so opening
 * the lyrics or the queue is only ever the right column's page being turned.
 *
 * Purely the arrangement. Every slot is built by [NowPlayingScreen], which is
 * where the state behind all of them lives — the same state the portrait
 * player reads, so rotating mid-song carries the open panel, the scrub and the
 * translation mode straight across.
 *
 * Held to [LANDSCAPE_PLAYER_MAX_WIDTH] and centred, inside the safe-drawing
 * insets: a phone on its side has its status bar, navigation bar and camera
 * cutout down the short edges, and the player's content keeps clear of all
 * three while its backdrop still runs underneath them.
 */
@Composable
internal fun LandscapePlayerLayout(
    pane: PlayerPane,
    background: @Composable (Modifier) -> Unit,
    /** The sleeve; handed a modifier that already fixes its square size. */
    artwork: @Composable (Modifier) -> Unit,
    /** The row under the sleeve, emitted into its column. */
    actions: @Composable () -> Unit,
    /** Credits and transport. [compact] is a phone-height window. */
    mainPane: @Composable (compact: Boolean) -> Unit,
    lyricsPane: @Composable () -> Unit,
    queuePane: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier.fillMaxSize()) {
        background(Modifier.fillMaxSize())

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                // The status bar counted whether or not it is showing, so the
                // layout holds still when the player hides it.
                .windowInsetsPadding(WindowInsets.safeDrawing.union(stableStatusBarInsets())),
            contentAlignment = Alignment.TopCenter,
        ) {
            val compact = maxHeight < LANDSCAPE_COMPACT_HEIGHT
            val gutter = if (compact) LANDSCAPE_GUTTER_COMPACT else PLAYER_GUTTER

            Row(
                modifier = Modifier
                    .widthIn(max = LANDSCAPE_PLAYER_MAX_WIDTH)
                    .fillMaxSize()
                    .padding(
                        top = LANDSCAPE_HANDLE_STRIP,
                        bottom = if (compact) 8.dp else 20.dp,
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .weight(LANDSCAPE_ART_SHARE)
                        .fillMaxHeight()
                        .padding(horizontal = gutter),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // The sleeve is square and takes whichever of the two axes
                    // runs out first once the row below has had its height —
                    // the column's width on a big tablet, the height on
                    // anything shorter. Measured here rather than estimated,
                    // so the row under it can never be pushed off the bottom.
                    BoxWithConstraints(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        artwork(Modifier.size(minOf(maxWidth, maxHeight)))
                    }
                    Spacer(Modifier.height(if (compact) 12.dp else 24.dp))
                    actions()
                }

                AnimatedContent(
                    targetState = pane,
                    transitionSpec = {
                        fadeIn(
                            tween(
                                LANDSCAPE_PANE_FADE_IN_MS,
                                delayMillis = LANDSCAPE_PANE_FADE_IN_DELAY_MS,
                            ),
                        ) togetherWith fadeOut(tween(LANDSCAPE_PANE_FADE_OUT_MS))
                    },
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .weight(1f - LANDSCAPE_ART_SHARE)
                        .fillMaxHeight(),
                    label = "landscapePane",
                ) { shown ->
                    when (shown) {
                        PlayerPane.Main -> Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(
                                    start = gutter,
                                    end = if (compact) LANDSCAPE_OUTER_MARGIN_COMPACT else LANDSCAPE_OUTER_MARGIN,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            mainPane(compact)
                        }
                        // The lyric sheet and the queue both reach back across
                        // [PLAYER_GUTTER] on their own (see
                        // [bleedHorizontally]), so that is the padding they
                        // get: their scroll areas then run exactly to the
                        // column's edges.
                        PlayerPane.Lyrics -> Box(
                            Modifier
                                .fillMaxSize()
                                .padding(horizontal = PLAYER_GUTTER),
                        ) {
                            lyricsPane()
                        }
                        PlayerPane.Queue -> Box(
                            Modifier
                                .fillMaxSize()
                                .padding(horizontal = PLAYER_GUTTER),
                        ) {
                            queuePane()
                        }
                    }
                }
            }

            // The sheet closes from a downward drag anywhere nothing else
            // claims, as it does in portrait; this is only the promise.
            val hideHandle by PlayerSettings.hidePlayerHandle.collectAsStateWithLifecycle()
            if (!hideHandle) Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = 13.dp)
                    .width(PLAYER_HANDLE_WIDTH)
                    .height(5.dp)
                    .shadow(2.dp, RoundedCornerShape(3.dp), clip = false)
                    .clip(RoundedCornerShape(3.dp))
                    .additiveChrome(LocalPlayerChrome.current)
                    .background(chromeWhite(0.70f)),
            )
        }
    }
}

/**
 * The cover as a landscape player's full-screen artwork: against the window's starting edge from top to bottom, going out
 * behind the controls. It stays the square it is as a sleeve, large enough to fill its [area], so that it can fly into the
 * mini player's cover from either.
 */
internal class LandscapeHero(
    /** How much of the way from the sleeve to this it is, 0 to 1. */
    val shown: () -> Float,
    val window: IntSize,
    val rtl: Boolean,
) {
    /** The part of the window it fills, in pixels. */
    val area: Size = landscapeHeroArea(window)
    val side: Float = maxOf(area.width, area.height)

    /** Where across the square, from the edge it leans on, the area ends. */
    private val end = 0.5f + area.width / side / 2f
    private val start = 0.5f - area.width / side / 2f + LANDSCAPE_HERO_FADE_FROM * area.width / side

    /** The dissolve's end and the share of the way there it takes, at [strength] of itself: a hard edge at 0. */
    fun fadeEnd(strength: Float): Float = 1f + (end - 1f) * strength
    fun fadeShare(strength: Float): Float = (1f - start / end) * strength

    /** How far down the square the window's own foot is. */
    val foot: Float = 0.5f + area.height / side / 2f

    /** Where the window's left side is, in pixels from the square's own. */
    val windowLeft: Float = side / 2f - if (rtl) window.width - area.width / 2f else area.width / 2f
}

/** The dissolve as a mask over a square [width] pixels wide. */
private fun LandscapeHero.dissolve(width: Float, strength: Float): Brush {
    val to = width * fadeEnd(strength)
    val from = to * (1f - fadeShare(strength))
    return Brush.horizontalGradient(
        colorStops = Array(HeroFade.positions.size) { HeroFade.positions[it] to Color.Black.copy(alpha = HeroFade.alphas[it]) },
        startX = if (rtl) width - from else from,
        endX = if (rtl) width - to else to,
    )
}

/** Where across its area the full-screen artwork starts going out. */
private const val LANDSCAPE_HERO_FADE_FROM = 0.5f

/** The full-screen artwork's width: as wide as the window is tall, held between these shares of the window's width. */
private const val LANDSCAPE_HERO_MIN_SHARE = 0.4f
private const val LANDSCAPE_HERO_MAX_SHARE = 0.48f

internal fun landscapeHeroArea(window: IntSize): Size = Size(
    window.height.toFloat().coerceIn(window.width * LANDSCAPE_HERO_MIN_SHARE, window.width * LANDSCAPE_HERO_MAX_SHARE),
    window.height.toFloat(),
)

/**
 * Lays the sleeve out in its slot, and carries it from there to where [hero] puts it. The slot keeps its size whatever is
 * drawn, so nothing around it moves. [root] is the player's own box, which the hero is placed in.
 */
internal fun Modifier.landscapeHeroPlacement(
    hero: LandscapeHero,
    root: () -> LayoutCoordinates?,
    /** How far the square's foot ends up below the slot's, for what has to stay over the slot. */
    onDrop: (Float) -> Unit,
): Modifier = layout { measurable, constraints ->
    val slot = constraints.maxWidth
    val shown = hero.shown().coerceIn(0f, 1f)
    val side = (slot + (hero.side - slot) * shown).roundToInt()
    val placeable = measurable.measure(Constraints.fixed(side, side))
    layout(slot, slot) {
        val box = root()?.takeIf { it.isAttached }
        val here = coordinates
        if (shown <= 0f || box == null || here == null) {
            onDrop(0f)
            placeable.place((slot - side) / 2, (slot - side) / 2)
        } else {
            val at = box.localPositionOf(here, Offset.Zero)
            val centre = Offset(at.x + slot / 2f, at.y + slot / 2f)
            val across = if (hero.rtl) box.size.width - hero.area.width / 2f else hero.area.width / 2f
            val x = centre.x + (across - centre.x) * shown - side / 2f - at.x
            val y = centre.y + (hero.area.height / 2f - centre.y) * shown - side / 2f - at.y
            onDrop(y + side - slot)
            placeable.place(x.roundToInt(), y.roundToInt())
        }
    }
}

/**
 * The landscape player's sleeve: the still cover, and over it the looping
 * clip when there is one.
 *
 * Draws from the screen's own [request][PlayerArtwork.request] rather than a
 * request of its own, so it shares the portrait sleeve's bitmap, its retries
 * and its [loaded][PlayerArtwork.loaded] — rotating never reloads the cover.
 *
 * The clip keeps playing whichever pane is up. The portrait player stops it
 * because its sleeve shrinks to a thumbnail behind a panel; this one never
 * shrinks.
 */
@Composable
internal fun LandscapeArtwork(
    artRequest: ImageRequest,
    artLoaded: Boolean,
    onArtState: (AsyncImagePainter.State) -> Unit,
    canvas: CanvasArtwork?,
    canvasRendered: Boolean,
    isPlaying: Boolean,
    onCanvasRenderedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    /** Halts the clip for a transition — see [CanvasArtworkPlayer]'s own. */
    pausedForTransition: Boolean = false,
    /**
     * The sleeve's shape, asked for each frame: its corner rounds off into the
     * mini player's cover's as the player docks into it.
     */
    sleeveShape: () -> Shape = { LandscapeArtShape },
    /** How much of the sleeve's shadow is cast, 1 at rest. */
    shadowFraction: () -> Float = { 1f },
    /** The cover as full-screen artwork, whose dissolve and square corners this draws; null as a plain sleeve. */
    hero: LandscapeHero? = null,
    /** How much of the dissolve is on, which a player on its way to the bar lets go of. */
    heroFade: () -> Float = { 0f },
    /** The clip's own frames, for a backdrop in its colours — see [CanvasArtworkPlayer]. */
    onFrameCaptured: ((ImageBitmap) -> Unit)? = null,
    refreshFrameEveryMs: Long? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
) {
    val casts = artLoaded || canvasRendered
    // In steps for the clip, whose own view does its dissolve: it is composed with it.
    val clipFade by remember(hero) { derivedStateOf { (heroFade() * 24f).roundToInt() / 24f } }
    var clipCovers by remember { mutableStateOf<(() -> Float)?>(null) }
    val edge = if (hero?.rtl == true) CanvasFadeEdge.LEFT else CanvasFadeEdge.RIGHT
    var sidePx by remember { mutableIntStateOf(0) }
    Box(modifier = modifier.onSizeChanged { sidePx = it.width }) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                // What `.shadow` and then `.clip` laid down, asked for in the
                // layers' own blocks so a docking player can move them
                // without recomposing the sleeve.
                //
                // Only cast once there is a picture: on the flat placeholder
                // tile a shadow reads as a second, darker square.
                .graphicsLayer {
                    shadowElevation = if (casts) 14.dp.toPx() * shadowFraction() * (1f - heroFade()) else 0f
                    shape = sleeveShape()
                    // As `.shadow` did: it clips only when it casts.
                    clip = casts
                }
                .graphicsLayer {
                    shape = sleeveShape()
                    clip = true
                }
                .drawBehind { drawRect(Color.Black.copy(alpha = 0.18f * (1f - heroFade()))) },
            contentAlignment = Alignment.Center,
        ) {
            if (!artLoaded && !canvasRendered) {
                Icon(
                    imageVector = BitChordIcons.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.fillMaxSize(0.36f),
                )
            }
            AsyncImage(
                model = artRequest,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onState = onArtState,
                // Not drawn under a clip that got there first — see the
                // portrait sleeve's note on TextureView stacking order.
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val fade = heroFade()
                        compositingStrategy = if (fade > 0f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                        // Under a clip that goes out at its side it would show through there, so it leaves as that comes in.
                        alpha = 1f - fade * (clipCovers?.invoke() ?: 0f)
                    }
                    .drawWithContent {
                        if (artLoaded || !canvasRendered) drawContent()
                        val fade = heroFade()
                        if (hero != null && fade > 0f) drawRect(hero.dissolve(size.width, fade), blendMode = BlendMode.DstIn)
                    },
            )
            canvas?.let { clip ->
                CanvasArtworkPlayer(
                    canvas = clip,
                    isPlaying = isPlaying,
                    pausedForTransition = pausedForTransition,
                    onRenderedChanged = onCanvasRenderedChange,
                    offerCover = { clipCovers = it },
                    bottomFade = hero?.fadeShare(clipFade) ?: 0f,
                    bottomFadeEndPx = hero?.let { sidePx * it.fadeEnd(clipFade) },
                    fadeEdge = edge,
                    frameCapturePx = if (onFrameCaptured != null) CANVAS_FRAME_CAPTURE_PX else 0,
                    onFrameCaptured = { onFrameCaptured?.invoke(it) },
                    refreshFrameEveryMs = refreshFrameEveryMs,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        // Darkens the foot, where the row under the sleeve lies over the picture. From side to side of the window, so that
        // it is one shade over the cover and what it goes out into.
        if (hero != null) Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = heroFade()
                    clip = false
                }
                .drawWithCache {
                    val foot = size.height * hero.foot
                    val top = foot - hero.area.height * 0.4f
                    val shade = Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.5f to Color.Black.copy(alpha = 0.12f),
                        1f to Color.Black.copy(alpha = 0.38f),
                        startY = top,
                        endY = foot,
                    )
                    onDrawBehind {
                        drawRect(shade, Offset(hero.windowLeft, top), Size(hero.window.width.toFloat(), foot - top))
                    }
                },
        )
        overlay()
    }
}

/**
 * The landscape player's right column in its main state: where the session
 * came from, the credits, the current line, the scrubber, the transport and
 * the volume bar — the portrait half-player, less the row the left column
 * already has.
 *
 * Centred in the column rather than pinned to its foot: there is no artwork
 * above it here to hand the spare height to.
 */
@Composable
internal fun LandscapeMainPane(
    compact: Boolean,
    /** "Playing from …", or null where Settings hides it. */
    caption: String?,
    onOpenCaption: () -> Unit,
    credits: @Composable () -> Unit,
    /** The one-line lyric over the scrubber; null where synced lyrics are off. */
    lyricStrip: (@Composable () -> Unit)?,
    scrubber: @Composable () -> Unit,
    transport: @Composable () -> Unit,
    /** Null where Settings hides the volume bar. */
    volume: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .widthIn(max = PLAYER_MAX_WIDTH)
            .fillMaxWidth(),
    ) {
        if (caption != null) {
            PlaybackOriginCaption(
                text = caption,
                onClick = onOpenCaption,
                textAlign = TextAlign.Start,
                contentPadding = PaddingValues(vertical = 2.dp),
            )
            Spacer(Modifier.height(if (compact) 4.dp else 8.dp))
        }
        credits()
        Spacer(Modifier.height(if (compact) 2.dp else 10.dp))
        lyricStrip?.invoke()
        scrubber()
        Spacer(Modifier.height(if (compact) 0.dp else 8.dp))
        transport()
        if (volume != null) {
            Spacer(Modifier.height(if (compact) 0.dp else 12.dp))
            volume()
        }
    }
}

/**
 * Title, artist, like and the three-dot menu, for the landscape player.
 *
 * Marquee rather than a plain ellipsis, matching the portrait player: a tablet
 * is wider, not infinitely wide, and a long title truncated on the one surface
 * with room to scroll it would be the odd one out.
 */
@Composable
internal fun LandscapeCredits(
    song: Song,
    signedIn: Boolean,
    likeStatus: LikeStatus,
    /** The menu glyph is briefly the undo arrow after a quality upgrade. */
    showRevertCue: Boolean,
    onToggleLike: () -> Unit,
    onOpenMenu: () -> Unit,
    onOpenAlbum: (String) -> Unit,
    /** Null browse id for anyone but the lead credit — see [NowPlayingScreen]. */
    onOpenArtist: (browseId: String?, name: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown = song.edited()
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Crossfade(
            targetState = shown.title to shown.artist,
            animationSpec = tween(durationMillis = 300),
            modifier = Modifier.weight(1f).additiveChrome(LocalPlayerChrome.current),
            label = "landscapeCredits",
        ) {
            Column {
                var titleOverflowing by remember { mutableStateOf(false) }
                val artistColor = chromeWhite(0.55f)
                MarqueeText(
                    text = shown.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    onOverflowChange = { titleOverflowing = it },
                    // After the title, in the artist line's colour.
                    trailing = if (song.isExplicit == true) {
                        { ExplicitBadge(artistColor) }
                    } else {
                        null
                    },
                    modifier = Modifier.opensPage(song.albumId, onOpenAlbum),
                )
                Spacer(Modifier.height(2.dp))
                ArtistCreditsMarquee(
                    text = shown.artist,
                    credits = remember(shown.artist, shown.artists, song.artistId) {
                        artistCredits(shown.artist, shown.artists, song.artistId)
                    },
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.W500),
                    color = artistColor,
                    // A title that's also scrolling gets to go first — starting
                    // together reads as clutter, so the artist waits a beat.
                    startDelayMillis = if (titleOverflowing) MARQUEE_ARTIST_STAGGER_MS else 0L,
                    onOpenArtist = onOpenArtist,
                )
            }
        }
        Spacer(Modifier.width(10.dp))
        // Same gate as the portrait player's: no account to like against for a
        // guest — but a local file or a finished download is liked on the
        // device, which needs none.
        if (true) {
            val liked = likeStatus == LikeStatus.LIKE
            CircleGlyph(
                icon = if (liked) BitChordIcons.StarFilled else BitChordIcons.Star,
                contentDescription = stringResource(
                    if (liked) Res.string.remove_from_liked else Res.string.like,
                ),
                onClick = onToggleLike,
                active = liked,
                haptic = if (liked) Haptic.ToggleOff else Haptic.ToggleOn,
            )
        }
        CircleGlyph(
            icon = if (showRevertCue) Icons.AutoMirrored.Rounded.Undo else Icons.Rounded.MoreHoriz,
            contentDescription = stringResource(Res.string.more),
            onClick = onOpenMenu,
            modifier = Modifier.menuAnchor(),
        )
    }
}

/**
 * The landscape player's right column with the lyrics open: the sheet, and
 * under it the ⋯ / translate bar.
 *
 * The bar is where the portrait player's floating buttons went. There they
 * float over the foot of the words; here it gives them a place of their own,
 * and only what the ⋯ parts into goes over the sheet.
 */
@Composable
internal fun LandscapeLyricsPane(
    hasLyrics: Boolean,
    /** Shown in place of the sheet while there are no lines to draw. */
    placeholder: String,
    /** The ⋯ with the provider and Romanize in it, and what it does to the words under their names. */
    moreButton: @Composable () -> Unit,
    wordsAlpha: () -> Float,
    /** Whether lines are being picked, which is what the bar stands in for. */
    picking: Boolean = false,
    /** The pick bar itself, drawn in place of the row below; it hides itself. */
    pickBar: @Composable () -> Unit = {},
    translationToggle: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    panel: @Composable (Modifier) -> Unit,
) {
    Column(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (hasLyrics) {
                panel(Modifier.fillMaxSize().graphicsLayer { alpha = wordsAlpha() })
            } else {
                // Held at a fixed line rather than through
                // [LyricsUnavailableLine] or [LyricsLoadingLine]: those fade
                // out after a few seconds, which here would leave the whole
                // column blank for as long as the track keeps playing.
                Text(
                    text = placeholder,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
        // While a pick is open the row below gives way to the bar: the two
        // toggles in it would redraw the very lines the pick is indexing. The
        // bar stays composed either way, to play its own way in and out.
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
            if (!picking) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    moreButton()
                    Spacer(Modifier.weight(1f))
                    if (hasLyrics) translationToggle()
                }
            }
            pickBar()
        }
    }
}
