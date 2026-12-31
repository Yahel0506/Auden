package com.music.bitchord.ui.components

import androidx.compose.ui.layout.ContentScale
import com.music.bitchord.ui.LocalPullToRefreshEnabled
import com.music.bitchord.ui.AppUiHost
import com.music.bitchord.ui.AppUi
import com.music.bitchord.sharedui.resources.*
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.Image
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import com.music.bitchord.ui.player.MESH_CYCLE_MILLIS
import com.music.bitchord.ui.player.MeshGradientBackground
import com.music.bitchord.ui.player.WelcomeMeshPalettes
import com.music.bitchord.ui.player.cyclingMeshPalette
import androidx.compose.foundation.clickable
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlinx.coroutines.delay
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import kotlin.math.abs
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.isMatchPending
import com.music.bitchord.data.model.isMatchMissing
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.CircularProgressIndicator
import com.music.bitchord.data.model.artworkAt
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Shape
import androidx.compose.foundation.border
import dev.auden.metadata.edited

/**
 * The left and right inset every page's content sits at — the artist page's
 * edge, which every other page now shares, so a track row, a card or a
 * heading starts at the same place whichever page it is on.
 */
val PAGE_GUTTER = 16.dp

/**
 * The height of the top bar's own row — the one the account pill and photo sit centred in — and so of a tab's
 * title row. Titles of the main tabs are the first row of the scrolling list, as tall as that bar row and
 * centred in it, so that at rest they line up with the pill as if they were part of the bar.
 */
val TAB_TITLE_ROW_HEIGHT = 52.dp

/** Room kept clear at the end of a title row for the account pill. */
val TAB_TITLE_END_RESERVE = 150.dp

/** Space between a tab's title row and what follows it. */
val TAB_TITLE_GAP = 14.dp

/**
 * The inset the floating chrome sits at: the mini player, the tab bar and the
 * top bar's controls. The same as [PAGE_GUTTER], so the bars' edges line up
 * with the content scrolling beneath them rather than sitting just outside it.
 */
val BAR_GUTTER = PAGE_GUTTER

/** Where a divider under a track row starts: clear of the 52dp of artwork. */
val ROW_DIVIDER_INSET = PAGE_GUTTER + 68.dp

/**
 * A numbered row's track-number column, the number centred in it: room for
 * three digits. It sits between two page gutters — the row's own on the left,
 * a matching gap before the title on the right — so the number has the same
 * space either side of it, counted from the screen edge.
 */
val TRACK_NUMBER_WIDTH = 24.dp

/** Where a divider under a numbered row starts: at its title, past the number. */
val NUMBERED_ROW_DIVIDER_INSET = PAGE_GUTTER + TRACK_NUMBER_WIDTH + PAGE_GUTTER

/**
 * How wide the floating bars at the foot of the page — the tab bar and the mini
 * player above it — are ever allowed to get.
 *
 * Both are fixed rows of controls with a fixed amount to say, not content that
 * benefits from room, and a phone is the width they were spaced for. Run right
 * across a tablet the four tabs end up a hand apart with their labels marooned
 * in the middle of nothing, and the mini player puts its artwork and its buttons
 * at opposite ends of the screen with a lake of frosted glass between. Past this
 * they stop growing and centre themselves over the page instead.
 *
 * Set clear of the widest phone (448dp less the two [PAGE_GUTTER]s is 428dp), so
 * on a phone it does nothing and the bars still line up with the page's content.
 */
val FLOATING_BAR_MAX_WIDTH = 440.dp

/**
 * Width of a card in the compact carousels — home shelves, library shelves and
 * the artist page's releases alike.
 *
 * Sized so a phone-width row shows two cards whole with the edge of a third
 * showing: enough to say the row scrolls without a card being half a card.
 */
val SHELF_CARD_WIDTH = 150.dp

/**
 * A track's thumbnail box at [height]: square for a song, 16:9 at the same
 * height for a music video — its picture's own shape, as YouTube Music lists
 * one, rather than a still cropped into a square — unless the listener asked
 * for square, see [VideoThumbnails].
 */
fun Modifier.trackArtSize(height: Dp, isVideo: Boolean): Modifier =
    if (isVideo && !VideoThumbnails.square) size(width = height * (16f / 9f), height = height) else size(height)

/**
 * The "Square video thumbnails" setting, as every surface that sizes a music
 * video reads it. Compose state rather than a flow so a plain read anywhere in
 * composition follows it, [trackArtSize] and [VIDEO_CARD_WIDTH][com.music.bitchord.ui.screens.VIDEO_CARD_WIDTH]
 * included, without each caller collecting it.
 */
object VideoThumbnails {
    var square by mutableStateOf(false)
}

/** Share of the row a page of tracks takes, so the next page peeks in past it. */
private const val TRACK_COLUMN_FRACTION = 0.88f

/**
 * How wide a sideways-paging column of track rows is ever allowed to get.
 *
 * A fraction alone is a phone measurement wearing a percent sign, and a track row is
 * artwork, a title and a subtitle, none of which have any use for more room. At
 * 88% of a tablet the row's contents stay their own size and the space all lands
 * between the title and the overflow button, so four songs eat the width of the
 * screen and read as a page half-filled rather than a shelf.
 *
 * 400dp clears what the widest phone asks for (0.88 of 448dp is 394dp), so every
 * phone keeps the width the fraction gives it and only a tablet is held back —
 * to a column near a phone's own width, which is the size these rows were drawn
 * at, with the next page showing beside it.
 */
private val TRACK_COLUMN_MAX_WIDTH = 400.dp

/**
 * How wide a column of track rows should be in a row [available] wide — shared
 * by Home's Recents, an artist's Top songs, and the skeletons that stand in for
 * them, which have to agree to the pixel or the page jumps when the data lands.
 */
fun trackColumnWidth(available: Dp): Dp =
    minOf(available * TRACK_COLUMN_FRACTION, TRACK_COLUMN_MAX_WIDTH)

/** How many cards sit across a library grid row, and how wide each lands. */
data class LibraryGridSpec(val columns: Int, val cardWidth: Dp)

/**
 * The narrowest a library grid card is let get before another column gives way.
 *
 * Deliberately the same 140.dp minimum the Local Music and Downloads grids pass
 * to `GridCells.Adaptive`, so a cover on a "Show all" page is the same size as
 * the same cover on those pages rather than noticeably smaller.
 */
private val LIBRARY_GRID_MIN_CARD_WIDTH = 140.dp

/** Gap between cards in a library grid, in both directions. */
val LIBRARY_GRID_SPACING = 12.dp

private const val LIBRARY_GRID_MIN_COLUMNS = 2

/** Library shelves never grow past this many across, however wide the screen. */
private const val LIBRARY_GRID_MAX_COLUMNS = 5

/**
 * How a Library shelf's full "Show all" page lays out as a grid, in
 * [available] dp of row — see `LibraryGridPage`.
 *
 * Columns follow from [LIBRARY_GRID_MIN_CARD_WIDTH] — as many as fit — rather
 * than from a fixed count, so a phone settles on 2 and a tablet fills out
 * towards the 5-column ceiling. This is the same arithmetic `GridCells.Adaptive`
 * runs, at the same minimum, gutter and spacing the Local Music and Downloads
 * grids use, which is what keeps a card here the size of a card there. Every
 * width is already in dp, which is what
 * makes this "based on device width and dpi" rather than a raw pixel count: a
 * dp reads the same physical size on a 420ppi phone as on a 160ppi tablet, so
 * the column count tracks how much room there actually is rather than how
 * many pixels the panel happens to report.
 *
 * The shelf's own preview row on the Library page itself is unrelated — it
 * keeps the fixed [SHELF_CARD_WIDTH] every other shelf uses and a flat
 * five-card cap rather than a width-derived one, so a card is the same size
 * whether the row it's in scrolls or not. See `LibraryGridShelf`.
 */
fun libraryGrid(available: Dp): LibraryGridSpec {
    val raw = ((available + LIBRARY_GRID_SPACING) / (LIBRARY_GRID_MIN_CARD_WIDTH + LIBRARY_GRID_SPACING))
        .toInt()
    val columns = raw.coerceIn(LIBRARY_GRID_MIN_COLUMNS, LIBRARY_GRID_MAX_COLUMNS)
    val cardWidth = (available - LIBRARY_GRID_SPACING * (columns - 1)) / columns
    return LibraryGridSpec(columns, cardWidth)
}

/**
 * One track row, used by search, library and detail pages.
 *
 * Swiping it either way queues the track or plays it next, per
 * [AppSettings.swipeToPlayNext] — the row springs back rather than
 * dismissing, since nothing is being removed. Long-press opens the actions
 * menu.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SongRow(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongPress: (() -> Unit)? = null,
    /**
     * What the trailing ⋮ does, when it should differ from [onLongPress].
     *
     * Defaults to the long-press, since on most pages the two are the same
     * menu. Downloads is the exception: holding a row there starts a
     * multi-selection, and the ⋮ has to stay the actions sheet rather than
     * silently tick a checkbox.
     */
    onMore: (() -> Unit)? = null,
    onSwipeToQueue: (() -> Unit)? = null,
    /**
     * What the row paints over the swipe reveal as it slides back.
     *
     * It has to be the colour of the page the row is *on*, not the theme's
     * background — an album page tinted from its sleeve would otherwise drag a
     * black band across itself on every swipe.
     */
    rowBackground: Color = MaterialTheme.colorScheme.background,
    /**
     * Drawn in place of the artwork, for lists where every row would otherwise
     * repeat the same cover — an album's own track listing.
     */
    trackNumber: Int? = null,
    /**
     * The artist line, and the track number when there is one.
     *
     * A page tinted from its artwork wants this brighter than the flat feeds
     * do: the usual dim grey is pitched against black, and against a mid-toned
     * wash it stops being legible as a second line and starts disappearing.
     */
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    /**
     * What the badge on an already-downloaded row is tinted, or null to leave
     * those rows unmarked.
     *
     * Null is for the Downloads page itself, where every row qualifies and the
     * badge would say nothing. The colour is a parameter for the same reason
     * [subtitleColor] is: a page tinted from its artwork draws its accent from
     * the sleeve, and the theme's primary against that wash is exactly the
     * kind of thing that reads as pasted on.
     */
    downloadedTint: Color? = MaterialTheme.colorScheme.primary,
    /** Whether this row is the current item in the player's queue. */
    isCurrent: Boolean = false,
    /** Distinguishes active playback from the same current item while paused. */
    isPlaying: Boolean = false,
    /** Accent supplied by artwork-tinted pages. */
    activeTint: Color = MaterialTheme.colorScheme.primary,
    /** Search results use artwork bars instead of the usual current-song icon. */
    searchPlayingStyle: Boolean = false,
    /** True while a Downloads row belongs to the current multi-selection. */
    selected: Boolean = false,
    /**
     * Leads the artist line with the tier the row's source offered — Lossless,
     * Hi-Res Lossless, Dolby Atmos, High quality — for lists where rows from
     * different catalogues sit side by side: the Addons search.
     */
    showSourceQuality: Boolean = false,
    /**
     * A control of the page's own, drawn just ahead of the ⋮ — the Cached
     * songs folder's per-track download button. Null on every other list.
     */
    trailing: (@Composable () -> Unit)? = null,
    /** Leaves the song's format and bitrate off its second line. */
    hideFormat: Boolean = false,
    /** Drawn left of the title: where the file the row plays came from. */
    originIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    /** What kind of result this is ("Song"), put before the artist on lists that mix kinds, as search does. */
    typeLabel: String? = null,
) {
    // While a selection is being made the row is a tick box: a tap picks it,
    // and the hold, the swipe and the ⋮ wait until the selection is closed.
    val selection = LocalSongSelection.current
    val selecting = selection?.selecting == true
    val swipe = onSwipeToQueue.takeUnless { selecting }
    SwipeToQueueBox(
        onSwipeToQueue = swipe,
        modifier = modifier,
    ) {
        SongRowContent(
            song = song,
            onClick = if (selecting) ({ selection?.toggle(song); Unit }) else onClick,
            onLongPress = onLongPress.takeUnless { selecting },
            onMore = (onMore ?: onLongPress).takeUnless { selecting },
            modifier = if (swipe != null) Modifier.background(rowBackground) else modifier,
            trackNumber = trackNumber,
            subtitleColor = subtitleColor,
            downloadedTint = downloadedTint,
            isCurrent = isCurrent,
            isPlaying = isPlaying,
            activeTint = activeTint,
            searchPlayingStyle = searchPlayingStyle,
            selected = selected || (selecting && selection?.isSelected(song) == true),
            selecting = selecting,
            showSourceQuality = showSourceQuality,
            trailing = trailing.takeUnless { selecting },
            hideFormat = hideFormat,
            originIcon = originIcon,
            typeLabel = typeLabel,
        )
    }
}

/**
 * Wraps content with a swipe gesture revealing [QueueSwipeBackground] that
 * triggers [onSwipeToQueue] when swiped past 45% of width and snaps back.
 * If [onSwipeToQueue] is null, renders [content] directly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwipeToQueueBox(
    onSwipeToQueue: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    if (onSwipeToQueue == null) {
        content()
        return
    }

    val haptics = rememberHaptics()
    val swipeStateHolder = remember { mutableStateOf<SwipeToDismissBoxState?>(null) }
    var boxWidth by remember { mutableFloatStateOf(0f) }

    val currentOnSwipeToQueue by rememberUpdatedState(onSwipeToQueue)

    val swipeState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled && currentOnSwipeToQueue != null) {
                val offset = try { swipeStateHolder.value?.requireOffset() ?: 0f } catch (e: Exception) { 0f }
                // Only queue if the physical drag reached half the box width, ignoring short accidental flings.
                if (abs(offset) >= boxWidth * 0.45f) {
                    haptics.play(Haptic.Select)
                    currentOnSwipeToQueue?.invoke()
                }
            }
            false // never actually dismiss; snap back
        },
        positionalThreshold = { distance -> distance * 0.5f },
    )
    swipeStateHolder.value = swipeState

    // The row reveals "Queue" from the first pixel of the drag, but it only
    // *commits* past 45% of the width — so without this the label is a promise
    // the finger can't check. One light tick at the crossing is the whole point:
    // let go now and it queues.
    LaunchedEffect(swipeState, boxWidth) {
        if (boxWidth <= 0f) return@LaunchedEffect
        val armAt = boxWidth * 0.45f
        var armed = false
        snapshotFlow { try { swipeState.requireOffset() } catch (e: Exception) { 0f } }
            .collect { offset ->
                val travelled = abs(offset)
                when {
                    !armed && travelled >= armAt -> {
                        armed = true
                        haptics.play(Haptic.Tick)
                    }
                    // Silent, and with hysteresis: dragging back under the line
                    // re-arms, but so does the spring-back after a successful
                    // queue, and that must not buzz the same gesture twice.
                    armed && travelled < armAt * 0.8f -> armed = false
                }
            }
    }

    SwipeToDismissBox(
        state = swipeState,
        modifier = modifier.onSizeChanged { boxWidth = it.width.toFloat() },
        backgroundContent = { QueueSwipeBackground(swipeState) },
    ) {
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueSwipeBackground(swipeState: SwipeToDismissBoxState) {
    val playNext by AppUi.host.swipeToPlayNext.collectAsStateWithLifecycle()
    Row(
        modifier = Modifier
            .fillMaxSize()
            .drawWithContent {
                val offset = try { swipeState.requireOffset() } catch (e: Exception) { 0f }
                if (offset > 0f) {
                    clipRect(left = 0f, top = 0f, right = offset, bottom = size.height) {
                        this@drawWithContent.drawContent()
                    }
                } else if (offset < 0f) {
                    clipRect(left = size.width + offset, top = 0f, right = size.width, bottom = size.height) {
                        this@drawWithContent.drawContent()
                    }
                }
            }
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f))
            .padding(horizontal = PAGE_GUTTER),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        QueueSwipeLabel(playNext)
        QueueSwipeLabel(playNext)
    }
}

@Composable
private fun QueueSwipeLabel(playNext: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (playNext) Icons.Rounded.PlaylistPlay else Icons.Rounded.PlaylistAdd,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(if (playNext) Res.string.play_next else Res.string.queue),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * What cannot be played or opened here, without source music (offline, or the profile's choice): the rows and cards that
 * stay in their lists but stand dark and unavailable, or with [hide] are left out. Null where nothing is blocked.
 */
class OfflineBlocked(
    val song: (Song) -> Boolean,
    val item: (com.music.bitchord.data.model.ShelfItem) -> Boolean,
    val hide: Boolean = false,
)

val LocalOfflineBlocked = compositionLocalOf<OfflineBlocked?> { null }

/** The cards to draw: all of them, unless what cannot be played here is hidden. */
internal fun List<com.music.bitchord.data.model.ShelfItem>.shownWith(blocked: OfflineBlocked?): List<com.music.bitchord.data.model.ShelfItem> =
    if (blocked?.hide == true) filterNot(blocked.item) else this

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SongRowContent(
    song: Song,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)?,
    onMore: (() -> Unit)?,
    modifier: Modifier = Modifier,
    trackNumber: Int? = null,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    downloadedTint: Color? = MaterialTheme.colorScheme.primary,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
    activeTint: Color = MaterialTheme.colorScheme.primary,
    searchPlayingStyle: Boolean = false,
    selected: Boolean = false,
    /** A selection is on: every row carries a tick box, empty or filled. */
    selecting: Boolean = false,
    showSourceQuality: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    hideFormat: Boolean = false,
    originIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    /** What kind of result this is ("Song"), put before the artist on lists that mix kinds, as search does. */
    typeLabel: String? = null,
) {
    val titleColor by animateColorAsState(
        targetValue = if (isCurrent && !searchPlayingStyle) activeTint else MaterialTheme.colorScheme.onBackground,
        label = "song row title",
    )
    val activeBackground by animateColorAsState(
        targetValue = if ((isCurrent && !searchPlayingStyle) || selected) activeTint.copy(alpha = 0.14f) else Color.Transparent,
        label = "song row background",
    )
    // A Spotify track still being matched to a YouTube Music song, or one that
    // has no match: shown, but not something a tap or a menu can act on.
    val matching = song.isMatchPending
    val unavailableHere = LocalOfflineBlocked.current
    val blocked = unavailableHere?.song?.invoke(song) == true
    if (blocked && unavailableHere?.hide == true) return
    val unavailable = song.isMatchMissing || blocked
    val dim by animateFloatAsState(if (unavailable) 0.38f else 1f, label = "song row availability")
    Row(
        modifier = modifier
            .fillMaxWidth()
            .alpha(dim)
            .background(activeBackground)
            .longPressMenuClickable(
                onClick = if (blocked) ({}) else onClick,
                onLongClick = if (blocked) null else onLongPress,
                liftPadding = PaddingValues(horizontal = PAGE_GUTTER),
            )
            .contextClick(onMore ?: onLongPress)
            .padding(horizontal = PAGE_GUTTER, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (trackNumber != null) {
            // Centred between the screen edge and the title (see
            // [TRACK_NUMBER_WIDTH]). Same height as the artwork, so rows stay
            // level.
            Box(
                Modifier.width(TRACK_NUMBER_WIDTH).height(52.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (searchPlayingStyle && isCurrent && isPlaying) {
                    SearchPlayingBars()
                } else if (isCurrent) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(Res.string.now_playing),
                        tint = activeTint,
                        modifier = Modifier.size(22.dp),
                    )
                } else {
                    Text(
                        text = "$trackNumber",
                        style = MaterialTheme.typography.bodyLarge,
                        color = subtitleColor,
                        maxLines = 1,
                    )
                }
            }
        } else {
            Box(Modifier.trackArtSize(52.dp, song.isVideo)) {
                AsyncImage(
                    model = com.music.bitchord.ui.player.rememberRemoteArtworkUrl(song)?.artworkAt(ROW_ART_PX),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .clip(RoundedCornerShape(8.dp))
                        .thumbnailBorder(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
                if (searchPlayingStyle && isCurrent && isPlaying) {
                    SearchPlayingBars(Modifier.align(Alignment.Center))
                }
            }
        }
        // A number is followed by the page gutter again, so the gap from the
        // screen edge to the number and from the number to the title match,
        // whatever its digit count.
        Spacer(Modifier.width(if (trackNumber == null) 14.dp else PAGE_GUTTER))
        Column(Modifier.weight(1f)) {
            if (originIcon != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(originIcon, contentDescription = null, tint = subtitleColor, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.weight(1f)) {
                        ExplicitSongTitle(song = song, style = MaterialTheme.typography.titleMedium, color = titleColor)
                    }
                }
            } else {
                ExplicitSongTitle(
                    song = song,
                    style = MaterialTheme.typography.titleMedium,
                    color = titleColor,
                )
            }
            Spacer(Modifier.height(2.dp))
            val subtitle = listOfNotNull(
                typeLabel,
                song.edited().artist.takeIf { it.isNotBlank() },
                song.downloadFormat.takeUnless { hideFormat },
            ).joinToString(" · ")
            val quality = if (showSourceQuality) song.sourceQualityBadge() else null
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (quality != null) {
                    SourceQualityBadge(
                        quality = quality,
                        color = subtitleColor,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Text(
                    text = if (quality != null && subtitle.isNotEmpty()) " · $subtitle" else subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = subtitleColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (downloadedTint != null) {
            DownloadedBadge(song, downloadedTint)
        }
        // In a selection the tick closes the row, where the ⋮ was — see below.
        if (selected && !selecting) {
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = stringResource(Res.string.selected),
                tint = activeTint,
                modifier = Modifier.size(20.dp),
            )
        }
        if (isCurrent && trackNumber == null && !searchPlayingStyle) {
            Spacer(Modifier.width(8.dp))
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
                contentDescription = stringResource(Res.string.now_playing),
                tint = activeTint,
                modifier = Modifier.size(20.dp),
            )
        }
        if (matching) {
            Spacer(Modifier.width(8.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = subtitleColor,
            )
        } else {
            song.durationText?.let {
                Spacer(Modifier.width(8.dp))
                Text(
                    text = it,
                    style = MaterialTheme.typography.labelMedium,
                    color = subtitleColor,
                )
            }
        }
        if (trailing != null && !matching && !unavailable) {
            Spacer(Modifier.width(4.dp))
            trailing()
        }
        // Same sheet the long-press opens, for anyone who doesn't think to hold.
        if (selecting) {
            Spacer(Modifier.width(10.dp))
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (selected) stringResource(Res.string.selected) else null,
                tint = if (selected) activeTint else subtitleColor,
                modifier = Modifier.size(22.dp),
            )
        } else if (onMore != null && !matching && !unavailable) {
            RowMoreButton(onClick = onMore, tint = subtitleColor)
        }
    }
}

/**
 * The ⋮ at the end of a row. Its circle is a touch target nobody sees, so it
 * hangs [ROW_MORE_OUTSET] into the page gutter: the dots end at the row's
 * content edge, mirroring the artwork on the left, rather than a whole
 * button's width short of it — and the row's text gets that width back.
 */
@Composable
fun RowMoreButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    iconSize: Dp = 20.dp,
) {
    Box(
        modifier = modifier
            .hangIntoGutter(ROW_MORE_OUTSET)
            .size(36.dp)
            .menuAnchor()
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.MoreVert,
            contentDescription = stringResource(Res.string.more),
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/** How far a row's [RowMoreButton] reaches past the content edge into the gutter. */
val ROW_MORE_OUTSET = 14.dp

/**
 * Lays a trailing control out [outset] narrower than it draws, so it overhangs
 * its row's end edge by that much: for buttons whose glyph is far smaller than
 * their touch target, which would otherwise sit visibly inset from the edge.
 */
fun Modifier.hangIntoGutter(outset: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val width = (placeable.width - outset.roundToPx()).coerceAtLeast(0)
    layout(width, placeable.height) { placeable.place(0, 0) }
}


/**
 * The gap a decorative loop leaves after each of its frames before asking for
 * the next: 25ms lands the next frame on the vsync a thirtieth of a second on,
 * at 60, 90 and 120Hz alike.
 *
 * Every frame of anything inside the page is a frame of the whole page — the
 * glass bars sample it live, so they record it again and re-run their blur —
 * and asked for on every vsync, a 14dp glyph alone kept a 120Hz phone
 * redrawing the screen without pause until it ran hot and throttled. Nothing
 * that only decorates needs more than thirty.
 */
const val MOTION_FRAME_GAP_MS = 25L

/**
 * Whether the playing bars may move. Off while the row they sit in isn't
 * really being looked at — Now Playing pulled up over the page, the app in
 * the background, or the page on its way out — when they would go on
 * redrawing a page nobody can see. They hold where they are and carry on
 * from there when the page is back.
 */
val LocalPlayingBarsMotion = compositionLocalOf { true }

/** Each bar's lowest point; all three peak at full height. */
private val PLAYING_BAR_MINIMUMS = floatArrayOf(0.38f, 0.78f, 0.52f)

/**
 * Bar [index]'s height at [ms]: up from [minimum] to full and back down over
 * its own period, then the same again in reverse, so the three drift in and
 * out of step rather than marching.
 */
private fun playingBarHeight(index: Int, minimum: Float, ms: Long): Float {
    val duration = 520 + index * 130
    val peak = 260 + index * 50
    var t = (ms % (2L * duration)).toInt()
    if (t > duration) t = 2 * duration - t
    return if (t <= peak) {
        minimum + (1f - minimum) * t / peak
    } else {
        1f - (1f - minimum) * (t - peak) / (duration - peak)
    }
}

/**
 * The list the player's queue came from, and whether it is playing: what a card or a page reads to mark itself as the
 * list that is on. [id] is the browse id the queue was started from (see `Song.playbackSourceId`).
 */
@androidx.compose.runtime.Immutable
data class NowPlayingList(val id: String?, val playing: Boolean) {
    /** Whether [browseId] is this list; a playlist's `VL` prefix is the same list without it. */
    fun matches(browseId: String?): Boolean =
        id != null && browseId != null && id.removePrefix("VL") == browseId.removePrefix("VL")
}

val LocalNowPlayingList = compositionLocalOf { NowPlayingList(null, false) }

/** True where a card of a list should mark itself as playing — the Library, not every shelf of every page. */
val LocalMarkNowPlaying = compositionLocalOf { false }

/** True where artists are drawn with their own picture in a circle: the Library's cards and rows. */
val LocalRoundArtists = compositionLocalOf { false }

/** A YouTube Music artist's page id. */
fun isArtistBrowseId(browseId: String?): Boolean = browseId != null && (browseId.startsWith("UC") || browseId.startsWith("MPLA"))

/** The meter is shared by everything that listens to it, and on only while something does. */
private object MusicLevelMeterUsers {
    private var users = 0
    fun acquire() { if (users++ == 0) com.music.bitchord.ui.player.PlayerPlatform.host.settings.setMusicLevelMeter(true) }
    fun release() { if (--users == 0) com.music.bitchord.ui.player.PlayerPlatform.host.settings.setMusicLevelMeter(false) }
}

private val NOW_PLAYING_BAR_BASE = floatArrayOf(0.55f, 0.95f, 0.7f, 0.85f)
private val NOW_PLAYING_BAR_SPEED = floatArrayOf(5.2f, 7.1f, 6.0f, 8.3f)

/**
 * Small vertical bars that follow the music's level while it plays and stand still, at rest heights, when it is
 * paused. Drawn in [color], with nothing behind them.
 */
@Composable
fun NowPlayingBars(playing: Boolean, color: Color, modifier: Modifier = Modifier) {
    val level = remember { mutableFloatStateOf(0f) }
    val phase = remember { mutableFloatStateOf(0f) }
    val motion = LocalPlayingBarsMotion.current
    val live = playing && motion
    DisposableEffect(live) {
        if (live) MusicLevelMeterUsers.acquire()
        onDispose { if (live) MusicLevelMeterUsers.release() }
    }
    LaunchedEffect(live) {
        if (!live) { level.floatValue = 0f; return@LaunchedEffect }
        var last = Long.MIN_VALUE
        while (true) {
            withFrameNanos { now ->
                if (last != Long.MIN_VALUE) {
                    val dt = (now - last) / 1e9f
                    phase.floatValue += dt
                    val target = com.music.bitchord.ui.player.PlayerPlatform.host.settings.musicLevel().coerceIn(0f, 1f)
                    // Quick up on a beat, slower to let go of it.
                    level.floatValue += (target - level.floatValue) * (if (target > level.floatValue) 0.5f else 0.12f)
                }
                last = now
            }
            delay(MOTION_FRAME_GAP_MS)
        }
    }
    Canvas(modifier.size(width = 16.dp, height = 14.dp)) {
        val bars = NOW_PLAYING_BAR_BASE.size
        val barWidth = 2.5.dp.toPx()
        val gap = (size.width - barWidth * bars) / (bars - 1)
        val corner = CornerRadius(barWidth / 2f)
        for (i in 0 until bars) {
            val h = if (live) {
                // The music's level sets how high they reach; each bar wanders on its own beat inside that.
                val wander = 0.5f + 0.5f * kotlin.math.sin(phase.floatValue * NOW_PLAYING_BAR_SPEED[i] + i * 1.7f)
                (0.22f + 0.78f * (0.3f + 0.7f * level.floatValue) * (0.35f + 0.65f * wander)).coerceIn(0.2f, 1f)
            } else {
                NOW_PLAYING_BAR_BASE[i] * 0.7f
            }
            val height = size.height * h
            drawRoundRect(
                color = color,
                topLeft = Offset(i * (barWidth + gap), size.height - height),
                size = Size(barWidth, height),
                cornerRadius = corner,
            )
        }
    }
}

@Composable
fun SearchPlayingBars(modifier: Modifier = Modifier) {
    // Time in motion rather than an animation per bar: read only in the draw
    // below, so a frame of it redraws this canvas and never recomposes or
    // re-lays out the row it sits in.
    val elapsedNanos = remember { mutableLongStateOf(0L) }
    val running = LocalPlayingBarsMotion.current
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var last = Long.MIN_VALUE
        while (true) {
            withFrameNanos { now ->
                if (last != Long.MIN_VALUE) elapsedNanos.longValue += now - last
                last = now
            }
            delay(MOTION_FRAME_GAP_MS)
        }
    }
    // The plate is a fixed square so only the bars move, never the box around them.
    Box(
        modifier = modifier
            .size(24.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(Color.Black.copy(alpha = 0.52f)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(width = 13.dp, height = 14.dp)) {
            val barWidth = 3.dp.toPx()
            val step = barWidth + 2.dp.toPx()
            val corner = CornerRadius(minOf(2.dp.toPx(), barWidth / 2f))
            val ms = elapsedNanos.longValue / 1_000_000L
            PLAYING_BAR_MINIMUMS.forEachIndexed { index, minimum ->
                val height = size.height * playingBarHeight(index, minimum, ms)
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(index * step, size.height - height),
                    size = Size(barWidth, height),
                    cornerRadius = corner,
                )
            }
        }
    }
}

/**
 * The mark on a row whose track is already on disk.
 *
 * Sized under the row's "more" glyph on purpose: this is a statement about the
 * track, not something to press, and a status mark that matches an affordance
 * in weight invites a tap that does nothing.
 *
 * Reads the downloads the app keeps in memory ([AppUiHost.downloadedIds]) rather than touching the filesystem — a list cannot
 * afford a file check per row, and the map is kept honest by the disk check
 * every real read of a download goes through. The cost of that trade is a row
 * that can claim a file a file manager has since deleted, until something asks
 * for it and the record is pruned.
 */
@Composable
fun DownloadedBadge(song: Song, tint: Color, modifier: Modifier = Modifier) {
    if (!AppUi.host.isDownloaded(song)) return
    Spacer(Modifier.width(8.dp))
    Icon(
        Icons.Rounded.DownloadDone,
        contentDescription = stringResource(Res.string.downloaded),
        tint = tint,
        modifier = modifier.size(16.dp),
    )
}

/**
 * Pull-to-refresh for the tab feeds. There is no puck: the page itself comes down as it is pulled, to a limit, leaving
 * the room it vacates empty, and at the limit drops fall into that room for as long as the refresh runs — [Drops].
 * The page goes back up when it is done.
 *
 * [state] is hoisted, as before, because the top bar lives beside this content and reads the same drag. [topInset] is
 * where the page's first row starts (under the bar), which is where the room opens.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PullToRefresh(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    state: PullToRefreshState,
    modifier: Modifier = Modifier,
    topInset: Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    if (!LocalPullToRefreshEnabled.current) {
        Box(modifier.fillMaxSize()) { content() }
        return
    }
    val room = PULL_ROOM
    val roomPx = with(androidx.compose.ui.platform.LocalDensity.current) { room.toPx() }
    // A refresh that is over at once, or that does not flag itself as running, still lets go and plays out one pass of
    // the ripples: the page is held a moment instead of being left where the drag put it.
    var held by remember { mutableStateOf(false) }
    LaunchedEffect(held) {
        if (held) {
            kotlinx.coroutines.delay(MIN_REFRESH_MS)
            held = false
        }
    }
    val shown = refreshing || held
    PullToRefreshBox(
        isRefreshing = shown,
        onRefresh = { held = true; onRefresh() },
        state = state,
        modifier = modifier.fillMaxSize(),
        indicator = {},
    ) {
        // Read through a derived value: the page is recomposed when the pull starts and when it ends, not on every frame of
        // the drag and of the way back, which is what made that way back stutter.
        val pulling by remember(state) { androidx.compose.runtime.derivedStateOf { state.distanceFraction > 0f } }
        Box(
            Modifier
                .fillMaxSize()
                .nestedScroll(remember { SwallowDownwardFling })
                .graphicsLayer {
                    val f = state.distanceFraction.coerceIn(0f, 2f)
                    // Past the limit the page keeps following, but reluctantly.
                    translationY = roomPx * (if (f <= 1f) f else 1f + (f - 1f) * 0.3f)
                },
        ) {
            if (shown || pulling) {
                Drops(
                    refreshing = shown,
                    fraction = { state.distanceFraction },
                    modifier = Modifier.offset(y = topInset - room).fillMaxWidth().height(room),
                )
            }
            content()
        }
    }
}

/**
 * Takes the downward velocity the list could not use when a pull is let go. Left over, it reaches the app's rubber-band
 * overscroll, which springs the page out and back on top of the pull's own way back — a second return of the same
 * movement. The pull has already said what the page does; there is nothing left for the list to bounce.
 */
private object SwallowDownwardFling : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
    override suspend fun onPostFling(consumed: androidx.compose.ui.unit.Velocity, available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity =
        if (available.y > 0f) androidx.compose.ui.unit.Velocity(0f, available.y) else androidx.compose.ui.unit.Velocity.Zero
}

/** The least a refresh is shown for, so it is seen to happen even when the work is done before it starts. */
private const val MIN_REFRESH_MS = 2200L

/** How far the page comes down: the room the drops have. */
private val PULL_ROOM = 96.dp

/**
 * The refresh animation: ripples. White rings open from a point and widen until they are gone, one behind the next.
 * Each is a perfect circle with an uneven thickness — swollen in places, thin in others — as the edge of glass is.
 * Their timeline is the drag while the page is pulled and runs on by itself from there once it is let go. Flat and
 * white: no glass, no depth, nothing to blur.
 */
@Composable
private fun Drops(refreshing: Boolean, fraction: () -> Float, modifier: Modifier = Modifier) {
    // One timeline, in cycles. Pulled, it is the drag: it moves as far as the finger has. Let go, it carries on from
    // where the finger left it at its own pace, so there is not a still drawing and a moving one, only one thing moving.
    var played by remember { mutableFloatStateOf(0f) }
    var from by remember { mutableFloatStateOf(0f) }
    var running by remember { mutableStateOf(false) }
    val drag = (fraction().coerceIn(0f, 1.5f) * PULL_CYCLES)
    if (refreshing && !running) {
        from = drag
        running = true
    }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { now -> played = (now - start) / 1_000_000f / RIPPLE_CYCLE_MS }
        }
    }
    // White on a dark page; on a light one white would vanish, so a soft grey stands in.
    val ink = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color.White else Color(0xFF7C7C86)
    Canvas(modifier.clipToBounds()) {
        val centre = Offset(size.width / 2f, size.height / 2f)
        val reach = size.height * 0.48f
        val phase = if (running) from + played else fraction().coerceIn(0f, 1.5f) * PULL_CYCLES
        // Rings a half cycle apart, each living a whole one; one is not there until its time, and after it goes round again.
        for (k in 0 until RIPPLES) {
            val raw = phase - k.toFloat() / RIPPLES
            if (raw < 0f) continue
            val age = raw % 1f
            val seed = k * 2.3f + 1f
            val eased = 1f - (1f - age) * (1f - age)
            val alpha = (1f - age) * (1f - age) * (if (age < 0.06f) age / 0.06f else 1f)
            val radius = reach * (0.1f + 0.92f * eased)
            drawRipple(ink, centre, radius, 0.9f * alpha, (2.0f - 0.9f * age).dp.toPx(), seed, age)
            // Its own small ripple just ahead of it: thin and very light.
            drawRipple(ink, centre, radius * 1.13f, 0.22f * alpha, 1.1.dp.toPx(), seed + 1.3f, age)
        }
    }
}

/** How far along its timeline the ripples are when the page is pulled all the way down, in cycles. */
private const val PULL_CYCLES = 0.62f

private const val RIPPLE_CYCLE_MS = 3200
private const val RIPPLES = 2

/**
 * One ring, a perfect circle, whose thickness is not even: it swells in two places on opposite sides and thins to almost
 * nothing between, the way light gathers in the thick parts of glass. Where the swells sit is the ring's own and turns
 * slowly as it widens, so no two rings share them. Filled as one shape, so it has no seams and one even tone.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRipple(
    ink: Color, centre: Offset, radius: Float, alpha: Float, width: Float, seed: Float, age: Float,
) {
    if (radius <= 0.5f || alpha <= 0.01f) return
    val steps = 160
    val turn = seed + age * 1.4f
    val tau = (2.0 * Math.PI).toFloat()
    val outer = FloatArray(steps * 2)
    val inner = FloatArray(steps * 2)
    for (i in 0 until steps) {
        val theta = i * tau / steps
        // Two swells a turn, on opposite sides, and between them next to nothing.
        val swell = 0.5f + 0.5f * cos(2f * (theta - turn))
        val half = width * (0.06f + 0.94f * swell * swell) / 2f
        val c = cos(theta)
        val sn = sin(theta)
        outer[i * 2] = centre.x + (radius + half) * c
        outer[i * 2 + 1] = centre.y + (radius + half) * sn
        inner[i * 2] = centre.x + (radius - half) * c
        inner[i * 2 + 1] = centre.y + (radius - half) * sn
    }
    val path = androidx.compose.ui.graphics.Path()
    path.moveTo(outer[0], outer[1])
    for (i in 1 until steps) path.lineTo(outer[i * 2], outer[i * 2 + 1])
    path.close()
    // The inner edge the other way round, so the two outlines cut a ring out of one shape.
    path.moveTo(inner[0], inner[1])
    for (i in steps - 1 downTo 1) path.lineTo(inner[i * 2], inner[i * 2 + 1])
    path.close()
    drawPath(path, ink.copy(alpha = alpha), style = androidx.compose.ui.graphics.drawscope.Fill)
}

/**
 * What fills the sign-in card in place of the mesh, where the platform has something better to draw: handed the
 * modifier that sizes it to the card and whether it may move. Null on a platform that has nothing, which keeps the mesh.
 */
val LocalSignInBannerBackground = compositionLocalOf<(@Composable (Modifier, Boolean) -> Unit)?> { null }

/**
 * The prompt atop Home while signed out: a card in the welcome pages' living
 * mesh, so the one thing Home asks of a signed-out listener looks like an
 * invitation from the app rather than a settings row that wandered in.
 *
 * Drawn white-on-colour in either theme, like Replay and the welcome — the
 * mesh is the card, and white type is what sits on colour.
 */
@Composable
fun SignInBanner(
    onSignIn: () -> Unit,
    modifier: Modifier = Modifier,
    /**
     * Whether the mesh may move. Off, it finishes the fade it is in and rests:
     * a blurred layer re-drawn every frame is not something to leave running
     * under a scroll, or under the player where nobody sees it.
     */
    motion: Boolean = true,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.98f else 1f, spring(stiffness = 900f), label = "signInScale")
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER, vertical = 8.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(26.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onSignIn),
    ) {
        // A card is a few hundred dp the reader is looking straight at, which
        // is the case the mesh lets keep moving — see its `continuous` note.
        val custom = LocalSignInBannerBackground.current
        if (custom != null) {
            custom(Modifier.matchParentSize(), motion)
        } else MeshGradientBackground(
            palette = cyclingMeshPalette(WelcomeMeshPalettes, running = motion),
            modifier = Modifier.matchParentSize(),
            continuous = true,
            paused = !motion,
            driftMillis = 6_000,
            blurRadius = 36.dp,
            colorFadeMillis = MESH_CYCLE_MILLIS,
        )
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 18.dp)) {
            Text(
                text = stringResource(Res.string.sign_in_youtube_music),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.W800,
                color = Color.White,
            )
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(Color.White)
                    .padding(start = 16.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Image(
                    painter = painterResource(Res.drawable.ic_google_g),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(Res.string.sign_in_with_google),
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.W700,
                    color = Color.Black,
                )
            }
        }
    }
}

@Composable
fun MessageState(
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PAGE_GUTTER + 6.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

/**
 * The narrow, pill-shaped text field this app uses instead of Material's
 * `OutlinedTextField` — the same box the alerts and the search bar are built
 * from.
 *
 * Flat `surfaceVariant`, an 11dp radius, no outline and no floating label. A
 * stock `OutlinedTextField` dropped onto one of these pages reads as a widget
 * borrowed from another app: it is the only thing on the screen wearing a
 * border, and its label reserves a band of empty space above every row it sits
 * in whether or not there is a label to put there.
 */
@Composable
fun PillTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isPassword: Boolean = false,
    /**
     * What the box is filled with.
     *
     * The default is the fill the alerts want, since their frosted card is
     * `surface` and this sits on top of it. A field dropped into a settings
     * card has to be told otherwise: those cards are *already* `surfaceVariant`
     * (see `SettingsGroup`), and a field the colour of the card it is in is a
     * field nobody can see.
     */
    container: Color = MaterialTheme.colorScheme.surfaceVariant,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .background(container, RoundedCornerShape(11.dp))
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 15.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onBackground,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}


/**
 * Where a tab's pinned title is drawn, when the app has a place for it above its scroll-edge blur: the screen hands
 * its title here instead of drawing it in its own list, so the blur does not fall on it.
 */
class PinnedTitleHost {
    var content by androidx.compose.runtime.mutableStateOf<(@Composable () -> Unit)?>(null)

    /** Whoever set [content] last: a page going away only takes its own title with it, not the one that replaced it. */
    var owner: Any? = null
}

/** The phone app's one host, read where the titles are drawn and provided to the pages that hand theirs over. */
val AppPinnedTitleHost = PinnedTitleHost()

val LocalPinnedTitleHost = androidx.compose.runtime.staticCompositionLocalOf<PinnedTitleHost?> { null }

/**
 * A tab's title, held at the top of the page while its list scrolls. Drawn by the host above everything the page
 * scrolls under when there is one, and where it is called otherwise.
 */
@Composable
fun PinnedTabTitle(top: androidx.compose.ui.unit.Dp, content: @Composable () -> Unit) {
    val host = LocalPinnedTitleHost.current
    val body: @Composable () -> Unit = { Box(Modifier.padding(top = top)) { content() } }
    if (host == null) {
        body()
        return
    }
    val token = androidx.compose.runtime.remember { Any() }
    androidx.compose.runtime.SideEffect {
        host.owner = token
        host.content = body
    }
    androidx.compose.runtime.DisposableEffect(host) {
        onDispose {
            if (host.owner === token) {
                host.owner = null
                host.content = null
            }
        }
    }
}
