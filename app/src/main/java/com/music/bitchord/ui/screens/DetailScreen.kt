package com.music.bitchord.ui.screens

import com.music.bitchord.ui.components.SquirclePillShape
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.key
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.text.appendInlineContent
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.spotify_logo
import com.music.bitchord.sharedui.resources.ytmusic_logo
import com.music.bitchord.ui.components.trackArtSize
import android.os.Build
import com.music.bitchord.R
import com.music.bitchord.ui.components.EnteringRow
import com.music.bitchord.ui.components.LocalCoverMotion
import com.music.bitchord.ui.components.LocalPageEntrance
import com.music.bitchord.ui.components.PHOTO_RISE
import com.music.bitchord.ui.components.enterAsPhoto
import com.music.bitchord.ui.components.entrance
import com.music.bitchord.ui.components.rememberPageEntrance
import com.music.bitchord.ui.components.risen
import com.music.bitchord.ui.components.pageCover

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import com.music.bitchord.ui.components.OnPageBackdrop
import com.music.bitchord.ui.components.PageGlassButton
import com.music.bitchord.ui.components.pageBackdrop
import com.music.bitchord.ui.components.rememberPageBackdrop
import com.music.bitchord.ui.components.continuous
import com.music.bitchord.ui.components.FadingText
import com.music.bitchord.ui.components.longPressMenuClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberOverscrollEffect
import com.music.bitchord.ui.utils.PulledOverscroll
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import com.music.bitchord.data.model.LibraryState
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.compose.AsyncImagePainter
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.transformations
import androidx.compose.runtime.mutableIntStateOf
import com.music.bitchord.download.Downloads
import com.music.bitchord.download.ListDownload
import kotlinx.coroutines.delay
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Folder
import com.music.bitchord.data.LocalGroups
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.data.matchesSearch
import com.music.bitchord.data.sortedForLibrary
import com.music.bitchord.data.useTrackTags
import com.music.bitchord.ui.components.CoverPlaceholder
import com.music.bitchord.data.canvas.AppleArtistArt
import com.music.bitchord.data.DebugLog as Log
import com.music.bitchord.data.canvas.AppleArtistArtRepository
import com.music.bitchord.data.canvas.appleCatalogue
import com.music.bitchord.data.canvas.ArtistSignature
import com.music.bitchord.data.canvas.ArtistSignatureRepository
import com.music.bitchord.data.canvas.SignatureInkTransformation
import com.music.bitchord.data.canvas.keyColors
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import dev.chrisbanes.haze.materials.HazeMaterials
import com.music.bitchord.data.canvas.CanvasArtwork
import com.music.bitchord.data.canvas.CanvasRepository
import com.music.bitchord.data.model.BrowseType
import com.music.bitchord.data.model.DetailPage
import com.music.bitchord.data.model.CARD_ART_PX
import com.music.bitchord.data.model.HEADER_ART_PX
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.settings.SongSort
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.SubscriptionState
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.model.durationMillis
import com.music.bitchord.data.model.playingRowMatcher
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.DownloadedBadge
import com.music.bitchord.ui.components.ExplicitSongTitle
import com.music.bitchord.ui.components.LIBRARY_GRID_SPACING
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.FolderCover
import com.music.bitchord.ui.components.folderCoverStyle
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import com.music.bitchord.ui.theme.ArtworkKeyColors
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.NUMBERED_ROW_DIVIDER_INSET
import com.music.bitchord.ui.components.RowMoreButton
import com.music.bitchord.ui.components.ROW_DIVIDER_INSET
import com.music.bitchord.ui.components.SHELF_CARD_WIDTH
import com.music.bitchord.ui.components.LocalSongSelection
import com.music.bitchord.ui.components.SongRow
import com.music.bitchord.ui.components.SearchPlayingBars
import com.music.bitchord.ui.components.libraryGrid
import com.music.bitchord.ui.components.lightweightLiquidGlass
import com.music.bitchord.ui.components.thumbnailBorder
import com.music.bitchord.ui.components.detailSkeleton
import com.music.bitchord.ui.components.topBarContentPadding
import com.music.bitchord.ui.components.trackColumnWidth
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.graphics.FADE_CURVE_STOPS
import com.music.bitchord.ui.graphics.smootherStep
import com.music.bitchord.ui.player.CanvasArtworkPlayer
import com.music.bitchord.ui.player.ArtworkMeshBackdrop
import com.music.bitchord.ui.player.rememberArtworkMesh
import com.music.bitchord.ui.theme.ArtworkPalette
import com.music.bitchord.ui.theme.rememberArtworkPalette
import kotlin.math.roundToInt
import java.util.Locale
import dev.auden.metadata.edited

private const val MAX_ARTIST_SONGS = 20
private const val SONGS_PER_COLUMN = 4
private const val ARTIST_ROW_MAX_ITEMS = 5

/** The artist photo, very slightly taller than it is wide. */
private const val ARTIST_PHOTO_RATIO = 0.95f

/** The framed sleeve on a release page, as a fraction of the page width. */
private const val SLEEVE_FRACTION = 0.76f

/** ...and of its height, so a landscape window still shows the title under it. */
private const val SLEEVE_MAX_HEIGHT = 0.5f

private val SLEEVE_SHAPE = RoundedCornerShape(12.dp)
private val SLEEVE_SHADOW = 18.dp

/**
 * The tallest a full-bleed sleeve may be, as a fraction of the page's height.
 * A square the page's width that would stand taller than this — a landscape
 * window, a wide tablet — keeps the framed sleeve, so the title is never
 * pushed off the bottom of the screen.
 */
private const val FULL_BLEED_MAX_HEIGHT = 0.62f

/** How much of a full-bleed sleeve's foot dissolves into the page — the player's banner's share. */
private const val FULL_BLEED_FADE_FRACTION = 0.42f

/** How far the title rides up into that dissolve, where the sleeve has all but gone. */
private val FULL_BLEED_TITLE_OVERLAP = 44.dp

/** Shuffle and Add to Library either side of the release page's Play pill. */
private val RELEASE_SIDE_BUTTON = 50.dp
private val RELEASE_ACTION_GAP = 14.dp

/** A playlist's circles and Play pill: Apple Music's, with the group no wider than they are. */
private val PLAYLIST_SIDE_BUTTON = 48.dp
private val PLAYLIST_ACTIONS_MAX_WIDTH = 310.dp

/** The width a playlist's Play pill ends up with between its two circles. */
private val PLAYLIST_PLAY_WIDTH = 138.dp

/** Past this the Play pill stops growing, so a tablet doesn't get a bar. */
private val RELEASE_ACTIONS_MAX_WIDTH = 420.dp
private val PILL_SHAPE = RoundedCornerShape(12.dp)

/**
 * Where the search field sits once it is open — directly under the header,
 * which is item zero. The one place that has to know, so that opening the
 * search can carry the page up to it.
 */
private const val SEARCH_ITEM_INDEX = 1

/** The inset the header text and the action pills share. */
private val HEADER_GUTTER = PAGE_GUTTER + 8.dp

/** Extra breathing room for the editorial copy on album and artist pages. */
private val ABOUT_GUTTER = PAGE_GUTTER + 6.dp

/** The artist bio and everything below it: the page edge every page shares. */
private val ARTIST_CONTENT_GUTTER = PAGE_GUTTER

/**
 * How far past the foot of the artist photo the name is allowed to hang.
 *
 * Sat flush to the bottom of the picture it lands wherever the picture happens
 * to be busy, and on a photo with anything going on down there the name reads
 * as part of it rather than as a caption to it. Dropped clear, it sits on the
 * blurred colour instead, which has nothing in it to compete.
 */
private val HEADER_DROP = 44.dp

/** How far the artist name/logo and everything under it sit above the usual [HEADER_DROP]. */
private val ARTIST_HEADER_LIFT = 64.dp

/** The artist action row: a large Play flanked by two smaller glass circles. */
private val ARTIST_PLAY_BUTTON = 70.dp

/** A larger share of a smaller circle than the release headers' 0.44. */
private const val ARTIST_PLAY_ICON_SCALE = 0.56f
private val ARTIST_SIDE_BUTTON = 52.dp
private val ARTIST_ACTION_GAP = 24.dp

/** The title logo's widest share of the page, and tallest share of the photo. */
private const val ARTIST_LOGO_WIDTH = 0.82f

/** The signature closing the About section. */
private val ABOUT_LOGO_HEIGHT = 56.dp

/** A signature is drawn at this share of a title logo's size. */
private const val SIGNATURE_SCALE = 0.7f
private const val ARTIST_LOGO_MAX_HEIGHT = 0.30f

private const val LOGO_RETRIES = 2
private const val LOGO_RETRY_DELAY_MS = 800L

/** Vector signatures decode at this width so small files stay crisp laid out large. */
private const val SVG_DECODE_WIDTH = 1600

private val CREDIT_SEPARATOR = Regex(""",\s|\s&\s|\s(?:x|and|feat\.?|ft\.?|with)\s""", RegexOption.IGNORE_CASE)

/** Whether this reads as several artists credited together rather than one name. */
private fun String.looksLikeCredit() = CREDIT_SEPARATOR.containsMatchIn(this)

/**
 * Album / artist / playlist page. Rendered inside the main content area
 * rather than as a sheet, so the tab bar and mini player stay visible.
 *
 * The page paints itself in the artwork's own colours — one solid tint behind
 * everything, secondary text in a lighter shade of the same hue, and an accent
 * taken off the sleeve for whatever is playing. See [rememberArtworkPalette]
 * for how those are derived and kept legible.
 *
 * A release is one layer: the list, sleeve and all, on a flat colour. An
 * artist page adds [PageBackground] under it — the photograph, dissolving into
 * the tint — since that picture runs edge to edge up under the bar. Nothing in
 * either is re-blurred while the page scrolls.
 */
@Composable
fun DetailScreen(
    page: DetailPage,
    currentSong: Song?,
    isPlaying: Boolean,
    onSongClick: (List<Song>, Int) -> Unit,
    onSongLongPress: (Song) -> Unit,
    onSongSwipe: (Song) -> Unit,
    onShuffle: (List<Song>) -> Unit,
    /** The Play button: starts the page in order, whatever shuffle was. Falls back to [onSongClick] from the top. */
    onPlayAll: ((List<Song>) -> Unit)? = null,
    onSectionItemClick: (ShelfItem) -> Unit,
    onArtistClick: (String, String) -> Unit,
    onAddSuggested: (Song) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    activeShelf: HomeShelf? = null,
    onActiveShelfChange: (HomeShelf?) -> Unit = {},
    /**
     * Holding one of the album cards on an artist page — the same menu the
     * shelves on every other tab open, so a release can be queued from
     * wherever it is seen rather than only from its own page.
     */
    onSectionItemLongPress: ((ShelfItem) -> Unit)? = null,
    /**
     * Whether the filter box is open under the header. Owned by the caller
     * because the control that opens it sits in the top bar, beside the sort
     * and overflow buttons, not on this page.
     */
    searching: Boolean = false,
    onSearchingChange: (Boolean) -> Unit = {},
    /**
     * Saves this release to the account's library, or takes it out —
     * [DetailPage.library] says which way round. Null hides the control
     * entirely, which is the answer for a guest and for the pages YouTube never
     * offers to save; there is nothing to show a signed-out user here that
     * wouldn't just be refused.
     */
    onToggleLibrary: (() -> Unit)? = null,
    /** Saves this cloud release into the device library (works signed out); null where it makes no sense. */
    onToggleDevice: (() -> Unit)? = null,
    savedOnDevice: Boolean = false,
    savingOnDevice: Boolean = false,
    /**
     * A library list's download of itself: [onDownloadList] fetches what is not on the device, [onStopDownload] calls off
     * what is queued or running (the songs already saved stay), [onDeleteListDownload] asks to delete every download of
     * the list. Null on every page that is not a list of the library, which keeps the buttons it has.
     */
    onDownloadList: ((List<Song>) -> Unit)? = null,
    onStopDownload: ((List<String>) -> Unit)? = null,
    onDeleteListDownload: ((List<Song>) -> Unit)? = null,
    /**
     * Subscribes to this artist's channel, or unsubscribes —
     * [DetailPage.subscription] says which way round. The artist page's answer
     * to [onToggleLibrary], and null in the same circumstances: a guest, or a
     * page whose header never offered the button.
     */
    onToggleSubscription: (() -> Unit)? = null,
    /** Library state of releases shown as cards on this page, by browse id. */
    releaseLibrary: Map<String, LibraryState> = emptyMap(),
    onLoadReleaseLibrary: ((String) -> Unit)? = null,
    /** Null where saving isn't offered — a guest. */
    onToggleReleaseLibrary: ((String) -> Unit)? = null,
    /**
     * How the track list is ordered — the release's own running order by
     * default, or alphabetical. Owned by the caller rather than this page
     * because the control for it lives in the top bar, alongside the account
     * photo, not in this header.
     */
    songSort: SongSort = SongSort.DEFAULT,
    /**
     * Set when this page is a device folder — Downloads, Local Music and the
     * like. The header is the same as any playlist's; under it, instead of one
     * running order, come the folder's Songs / Artists / Albums tabs. See
     * [LocalFolder].
     */
    folder: LocalFolder? = null,
    /**
     * Set while this playlist's songs are being rearranged: drawn in place of
     * the track list, over the same page colour, and handed the page's
     * [ArtworkPalette] so it reads as this page rather than a sheet over it.
     */
    reorder: (@Composable (ArtworkPalette) -> Unit)? = null,
) {
    val artwork = rememberSteadyArtwork(page.browseId, page.thumbnailUrl)
    @Suppress("NAME_SHADOWING")
    val page = remember(page, artwork) { if (page.thumbnailUrl == artwork) page else page.copy(thumbnailUrl = artwork) }
    val rawSongs = (page.songs as? UiState.Success)?.data.orEmpty()
    // A folder keeps its own sort — the one its top bar menu sets — rather
    // than the per-page one a release takes.
    val folderSort = folder?.sort
    val edits by dev.auden.metadata.SongEdits.all.collectAsStateWithLifecycle()
    val songs = remember(rawSongs, songSort, folderSort, page.browseId, edits) {
        if (folderSort != null) rawSongs.sortedForLibrary(folderSort) else rawSongs.sortedForDetail(songSort, page.browseId)
    }
    // What a numbered row shows regardless of [songSort] — an album's track
    // numbers are the sleeve's own and must not relabel themselves to match
    // wherever a sort put the row. An album grouped off a device's files
    // numbers from its tags where they say, since a release with a track
    // missing must not renumber the rest.
    val originalTrackNumbers = remember(rawSongs, edits) {
        val byTag = rawSongs.useTrackTags()
        rawSongs.withIndex().associate { (i, s) -> s.videoId to ((if (byTag) s.edited().trackNumber else null) ?: (i + 1)) }
    }
    val isArtist = page.type == BrowseType.ARTIST
    // A page of the device's own music, for which "covers and details online" may be off.
    val deviceMusic = page.browseId.startsWith("local:")
    // Whether the top release card's album is already saved isn't on the shelf
    // item; it is read off the album once, as soon as the card is known.
    val topReleaseId = if (isArtist) page.sections.topRelease()?.browseId else null
    LaunchedEffect(topReleaseId) { topReleaseId?.let { onLoadReleaseLibrary?.invoke(it) } }
    // Apple Music's hero photo and title logo for this artist, found by name and
    // confirmed by a shared title in both catalogues — so it waits for the
    // page's songs. Null until (and unless) it arrives; the YouTube header
    // stands in meanwhile.
    var appleArt by remember(page.browseId) {
        mutableStateOf(if (isArtist) AppleArtistArtRepository.cached(page.browseId) else null)
    }
    val songsLoading = page.songs is UiState.Loading
    LaunchedEffect(page.browseId, page.title, songsLoading) {
        if (isArtist && !songsLoading && dev.auden.profile.Profiles.detailsOnline(deviceMusic)) {
            appleArt = AppleArtistArtRepository.artFor(page.browseId, page.title) { page.appleCatalogue() } ?: appleArt
        }
    }
    // Secondary provider: handwritten signature from the user's own
    // artist-signature API. Drawn only when Apple has no title logo.
    val signatureEnabled by AppSettings.signatureApiEnabled.collectAsStateWithLifecycle()
    val signatureBaseUrl by AppSettings.signatureApiUrl.collectAsStateWithLifecycle()
    val signatureUpdates by ArtistSignatureRepository.updates.collectAsStateWithLifecycle()
    var signature by remember(page.browseId) { mutableStateOf<ArtistSignature?>(null) }
    // Opened from a track, the title is the whole credit ("A, B & C") until the
    // page loads and swaps in the one artist's name. Searching a credit finds
    // nobody, so a title that reads as several artists waits for that swap; any
    // other name starts the moment the page opens.
    val nameSettled = !page.title.looksLikeCredit() || page.songs !is UiState.Loading
    LaunchedEffect(page.browseId, page.title, nameSettled, signatureEnabled, signatureBaseUrl, signatureUpdates) {
        if (!isArtist || !nameSettled) return@LaunchedEffect
        val base = ArtistSignatureRepository.effectiveBaseUrl(signatureEnabled, signatureBaseUrl)
        if (base == null) {
            signature = null
            return@LaunchedEffect
        }
        // The one kept on the phone stands until a fresh one arrives; with no connection it is the only one there is.
        if (signature == null) signature = dev.auden.offline.ArtistInfoStore.signature(page.title)
        if (!dev.auden.profile.Profiles.detailsOnline(deviceMusic)) return@LaunchedEffect
        // Bounded retries with backoff: a sleeping self-hosted API needs
        // ~30-60s to wake (Render free tier), and a single miss here would
        // otherwise stand until the page is reopened. Genuine misses aren't
        // cached, so retrying is cheap. Covers roughly a full wake cycle.
        val backoff = listOf(0L, 5_000L, 15_000L, 30_000L)
        for (wait in backoff) {
            if (wait > 0) delay(wait)
            val fresh = ArtistSignatureRepository.cached(page.title, base)
                ?: ArtistSignatureRepository.signatureFor(page.title, base)
            if (fresh != null) {
                signature = fresh
                dev.auden.offline.ArtistInfoStore.saveSignature(page.title, fresh)
                return@LaunchedEffect
            }
            if (signature != null) return@LaunchedEffect
        }
    }
    // One of the lists made each day: its cover is made of its own pictures, so the page is tinted, and its cover
    // carried on below it, from the first of them — the sleeve or the photograph the cover is built on.
    val isMix = remember(page.browseId) { com.music.bitchord.ui.screens.mixKindOf(page.browseId) != null }
    // The page is tinted by, and its cover carried on from, the playlist's own cover as drawn at the top of the page,
    // never by one of the albums inside it: a small copy of that cover, read off the screen as it plays.
    var mixFrame by remember(page.browseId) { mutableStateOf<ImageBitmap?>(null) }
    val mixKeyColors = remember(mixFrame == null) { mixFrame?.let(::coverKeyColors) }
    val palette = rememberArtworkPalette(
        imageUrl = if (isMix) null else appleArt?.heroUrl ?: page.thumbnailUrl,
        keyColors = appleArt?.keyColors() ?: mixKeyColors,
    )

    // Narrowing the running order in place — the release equivalent of the
    // filter box on the Local Music tab, and the one thing a long track list
    // needs that scrolling can't give it. [searching] says whether it is open;
    // the text itself is the page's, and goes when the box does: a filter left
    // on an album that was closed and reopened would be a page that appears to
    // have lost most of its tracks.
    var query by rememberSaveable(page.browseId) { mutableStateOf("") }
    // Whether the field still owes the keyboard an appearance. Held here rather
    // than in the field, which is a row in a lazy list: scrolled out of sight it
    // is disposed, and a field that asks for focus every time it is composed
    // would throw the keyboard back up each time it scrolled into view.
    var focusSearch by remember(page.browseId) { mutableStateOf(false) }
    val closeSearch = { onSearchingChange(false) }
    // Back closes the search first — this handler is registered after the one
    // that pops the page, so it is the one that answers while it's enabled.
    BackHandler(enabled = searching) { closeSearch() }

    // Each surviving row still knows where it sat in the full running order, so
    // an album's track numbers stay the album's rather than becoming positions
    // in the filtered list.
    // With "hide" chosen, what cannot be played here has no row, and so no divider either.
    val unavailable = com.music.bitchord.ui.components.LocalOfflineBlocked.current
    fun leftOut(song: Song) = unavailable?.hide == true && unavailable.song(song)
    val matches = remember(songs, query, unavailable) { songs.matching(query).filterNot { leftOut(it.value) } }
    // What a tap plays: the filtered set of tracks currently standing in the
    // list. When no filter is active, matches contains the full running order
    // and plays the complete release/playlist from the tapped position.
    val queue = remember(matches) { matches.map { it.value } }
    val suggested = remember(page.suggestedSongs, query, unavailable) {
        page.suggestedSongs.matching(query).map { it.value }.filterNot(::leftOut)
    }

    // A device folder's tab.
    val folderState = folder?.state
    val folderGroups = if (folder != null && folderState != null) {
        rememberLocalFolderGroups(page.browseId, folder, folderState.tab, rawSongs, query)
    } else {
        emptyList()
    }
    // While songs are being picked here, "Select all" means the rows standing
    // in this list: what the filter box and the sort left of it.
    val selection = LocalSongSelection.current
    val selecting = selection?.selecting == true
    LaunchedEffect(selecting, queue) { if (selecting) selection?.offer(queue) }

    // What marks a row as already downloaded, tinted from the sleeve like the
    // rest of the page. Null on any page that is itself a reading of this
    // device — the Downloads folder, one downloaded playlist — where every row
    // qualifies and the badge would be decoration rather than information.
    // A folder is all on the device, so a mark on every row would say nothing. A playlist kept in the
    // library holds songs from anywhere, and the mark is how to tell which are downloaded.
    val downloadedTint = palette.accent.takeUnless {
        page.browseId.startsWith("local:") && dev.auden.library.LocalPlaylists.get(page.browseId) == null
    }

    // Animated cover art on the header, the same feature the player has.
    // Albums only: a playlist's artwork is a collage and an artist page's is a
    // photograph, and neither is something a label publishes a canvas for.
    val canvasEnabled by AppSettings.anyCanvas.collectAsStateWithLifecycle()
    val fullBleedArtwork by AppSettings.fullBleedDetailArtwork.collectAsStateWithLifecycle()
    val prioritizeSpotifyCanvas by AppSettings.prioritizeSpotifyCanvas.collectAsStateWithLifecycle()
    // The credit line the header shows is the artist as far as the catalogue
    // services are concerned. A browse card's subtitle sometimes omits it, in
    // which case the tracks themselves know who it is.
    val credit = page.headerLines(songs.size).first.ifBlank { songs.firstOrNull()?.artist.orEmpty() }
    var canvas by remember(page.browseId) { mutableStateOf<CanvasArtwork?>(null) }
    LaunchedEffect(page.browseId, page.title, credit, canvasEnabled, prioritizeSpotifyCanvas) {
        // An artist's clip is set below, by the lookup that finds it.
        if (isArtist) return@LaunchedEffect
        if (!canvasEnabled || page.type != BrowseType.ALBUM) {
            canvas = null
            return@LaunchedEffect
        }
        // As on the player: the credit fills in once the tracks load, so this
        // can run twice. Keep a clip that is already playing if the second
        // pass comes back empty.
        canvas = CanvasRepository.canvasForAlbum(page.title, credit, deviceMusic) ?: canvas
    }
    // An artist's clip comes with the same Apple lookup as its photograph.
    val artistVideo = appleArt?.videoUrl
    LaunchedEffect(artistVideo, canvasEnabled) {
        if (isArtist) canvas = artistVideo?.takeIf { canvasEnabled }?.let { CanvasArtwork(url = it) }
    }

    // Opening the search carries the page up to it, so the field lands just
    // clear of the frosted bar with the tracks under it rather than at the foot
    // of a screen still filled with artwork. Done as an effect rather than in
    // the tap, so the row it scrolls to is already in the list by the time it
    // runs.
    val searchStop = with(LocalDensity.current) { topBarContentPadding().roundToPx() }
    LaunchedEffect(searching) {
        if (searching) {
            focusSearch = true
            listState.animateScrollToItem(SEARCH_ITEM_INDEX, -searchStop)
        } else {
            query = ""
        }
    }

    // What is on the page comes in one after another as it finishes opening, and what loads later as it arrives.
    val still by AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    val pageEntrance = rememberPageEntrance(page.browseId, listState)
    CompositionLocalProvider(LocalPageEntrance provides pageEntrance.takeUnless { still }) {
    AnimatedContent(
        targetState = activeShelf,
        transitionSpec = {
            fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(180))
        },
        label = "artist_shelf_transition",
        modifier = modifier.fillMaxSize(),
    ) { targetShelf ->
        if (targetShelf == null) {
            // An artist's photograph dissolves into [ArtworkPalette.wash]; a
            // release's sleeve sits framed on one flat colour with nothing to
            // dissolve, so it takes the same [ArtworkPalette.background] the
            // bars at either end of the screen are already fading into.
            val pageColor = if (isArtist) palette.wash else palette.background
            BoxWithConstraints(Modifier.fillMaxSize().background(pageColor)) {
                // Measured rather than read off the window. The player runs
                // full-screen at every window size, so this page's own width in
                // landscape is the *whole* window. Straight off that width, the ratio hands back
                // a picture taller than the window itself — the artwork and track list
                // end up scrolled out of sight beneath what reads as a blank page.
                // Capping against the window's own height is what keeps the ratio's
                // math honest once the width it's fed is no longer guaranteed to be
                // the narrow one it was written for.
                val artHeight = (maxWidth / ARTIST_PHOTO_RATIO).coerceAtMost(maxHeight * 0.6f)
                val sleeveSize = (maxWidth * SLEEVE_FRACTION).coerceAtMost(maxHeight * SLEEVE_MAX_HEIGHT)
                val fullBleedSleeve = fullBleedArtwork && maxWidth <= maxHeight * FULL_BLEED_MAX_HEIGHT
                // A folder's grid view: the same column count the Library's
                // "Show all" grids reach at this width.
                val gridColumns = libraryGrid(maxWidth - PAGE_GUTTER * 2).columns
                // A small copy of the artist clip's current frame feeds the continuation mesh below it.
                // Keying by both page and clip keeps a prior artist's colours out of a new page.
                var artistCanvasFrame by remember(page.browseId, canvas?.url) { mutableStateOf<ImageBitmap?>(null) }

                // What the page's glass buttons are seen through to: everything under the list, and nothing of it.
                val backdrop = rememberPageBackdrop(pageColor)
                val pageWidth = maxWidth
                val pageHeight = maxHeight
                // How far the list is pulled down past its top. A cover that starts at the top of the screen fills what
                // that opens above it by growing; the others come down with the list.
                val overscroll = rememberOverscrollEffect()
                val pull: () -> Float = {
                    if (isArtist || fullBleedSleeve) (overscroll as? PulledOverscroll)?.pullY?.coerceAtLeast(0f) ?: 0f else 0f
                }
                Box(Modifier.matchParentSize().pageBackdrop(backdrop)) {
                // The cover's colours carrying on below it, fading down into the page's own colour: from
                // where a full-bleed sleeve or an artist's photograph ends, or from under a framed sleeve.
                if (reorder == null) {
                    val continuationSeam = when {
                        isArtist -> artHeight
                        fullBleedSleeve -> pageWidth
                        else -> topBarContentPadding() + sleeveSize
                    }
                    CoverContinuation(
                        imageUrl = if (isMix) null else if (isArtist) appleArt?.heroUrl ?: page.thumbnailUrl else page.thumbnailUrl,
                        canvasFrame = if (isMix) mixFrame?.let { remember(it) { flatBottomRow(it) } } else artistCanvasFrame,
                        folderId = page.browseId.takeIf { page.thumbnailUrl == null && !isMix && !isArtist },
                        gradient = null,
                        seam = continuationSeam,
                        length = pageHeight * COVER_CONTINUATION_LENGTH,
                        pageColor = pageColor,
                        ink = palette.onBackgroundVariant,
                        framed = !isArtist && !fullBleedSleeve,
                        listState = listState,
                        pull = pull,
                        modifier = Modifier.matchParentSize(),
                    )
                }

                // The artist photo is drawn behind the list rather than in it, so
                // both need to agree on its height without being able to ask each
                // other — see [artHeight]. A release has no such layer: its sleeve
                // is an ordinary item at the top of the list.
                if (isArtist) {
                    PageBackground(
                        page = page,
                        palette = palette,
                        canvas = canvas,
                        artHeight = artHeight,
                        listState = listState,
                        pull = pull,
                        heroUrl = appleArt?.heroUrl,
                        onCanvasRenderedChanged = { if (!it) artistCanvasFrame = null },
                        onCanvasFrameCaptured = { artistCanvasFrame = it },
                        modifier = Modifier.matchParentSize(),
                    )
                }
                }

                if (reorder != null) {
                    reorder(palette)
                } else LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    overscrollEffect = overscroll,
                    // The artist photo runs edge-to-edge up under the glass bar;
                    // a release header clears the bar itself, see [ReleaseHeader].
                    contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                ) {
            item(key = "header") {
                if (isArtist) {
                    ArtistHeader(page = page, palette = palette, artHeight = artHeight, appleArt = appleArt, signature = signature)
                } else OnPageBackdrop(backdrop) {
                    ReleaseHeader(
                        page = page,
                        palette = palette,
                        sleeveSize = sleeveSize,
                        fullBleed = fullBleedSleeve,
                        pull = pull,
                        canvas = canvas,
                        songs = songs,
                        onPlay = { onPlayAll?.invoke(songs) ?: onSongClick(songs, 0) },
                        onShuffle = { onShuffle(songs) },
                        // A folder's credit says where its tracks live, not who made them.
                        onArtistClick = onArtistClick.takeIf { folder == null },
                        onToggleLibrary = onToggleLibrary,
                        onToggleDevice = onToggleDevice,
                        savedOnDevice = savedOnDevice,
                        savingOnDevice = savingOnDevice,
                        onDownloadAll = folder?.onDownload?.let { download -> { download(songs) } },
                        onDownloadList = onDownloadList,
                        onStopDownload = onStopDownload,
                        onDeleteListDownload = onDeleteListDownload,
                        onMixFrame = { mixFrame = it },
                    )
                }
            }

            if (searching) {
                item(key = "search") {
                    DetailSearchField(
                        query = query,
                        onQueryChange = { query = it },
                        onClose = closeSearch,
                        autoFocus = focusSearch,
                        onFocused = { focusSearch = false },
                        palette = palette,
                        type = page.type,
                    )
                }
            }

            val description = page.description

            if (songs.isNotEmpty() && isArtist) {
                item(key = "actions") {
                    EnteringRow("actions", 2) { OnPageBackdrop(backdrop) { ActionRow(
                        onPlay = { onPlayAll?.invoke(songs) ?: onSongClick(songs, 0) },
                        onShuffle = { onShuffle(songs) },
                        subscription = page.subscription?.takeIf { onToggleSubscription != null },
                        onToggleSubscription = onToggleSubscription,
                        bottomSpace = 22.dp,
                        playColor = appleArt?.keyColor?.let { Color(it) },
                    ) } }
                }
            }

            // The first release on the shelves below, pulled out as a card of its own.
            val topRelease = if (isArtist) page.sections.topRelease() else null
            if (topRelease != null) {
                item(key = "top-release") {
                    EnteringRow("top-release", 3) { OnPageBackdrop(backdrop) { TopReleaseCard(
                        item = topRelease,
                        palette = palette,
                        onClick = { onSectionItemClick(topRelease) },
                        onLongPress = onSectionItemLongPress?.let { { it(topRelease) } },
                        saved = topRelease.browseId?.let { releaseLibrary[it]?.saved },
                        onToggleSaved = onToggleReleaseLibrary?.let { toggle ->
                            topRelease.browseId?.let { id -> { toggle(id) } }
                        },
                    ) } }
                }
            }

            // YouTube's own editorial blurb — an album or an artist only, per
            // [DetailPage.description]. A playlist never carries one, and the
            // section is skipped for it even on the rare response that does.
            //
            // On an artist page it closes the page, after the shelves, rather
            // than sitting between the action row and the songs.
            // The artist's counts close it, under the text, so a page whose blurb is
            // empty still gets the section for them.
            val hasStats = isArtist &&
                (page.subscriberCountText != null || page.monthlyListenerCount != null)
            // The header holds Apple's logo here, so the ink goes at the foot of the page instead.
            val aboutSignature = if (isArtist && appleArt?.logoUrl != null) signature else null
            val ownPlaylist = page.browseId.startsWith("local:playlist:") || page.browseId.startsWith("local:offline:")
            val showAbout = (!description.isNullOrBlank() &&
                (page.type == BrowseType.ALBUM || isArtist)) || hasStats || aboutSignature != null
            fun LazyListScope.aboutItem() {
                if (!showAbout) return
                item(key = "about") {
                    // Clear of the last shelf above it.
                    Box(Modifier.entrance("about", if (isArtist) 12 else 4).padding(top = if (isArtist) 28.dp else 0.dp)) {
                    AboutSection(
                        title = stringResource(
                            when {
                                isArtist -> R.string.about_artist
                                ownPlaylist -> R.string.about_playlist
                                else -> R.string.about_album
                            },
                        ),
                        text = description?.takeIf { it.isNotBlank() },
                        palette = palette,
                        horizontalPadding = if (isArtist) ARTIST_CONTENT_GUTTER else ABOUT_GUTTER,
                        stats = if (hasStats) {
                            {
                                ArtistStatsRow(
                                    subscriberCountText = page.subscriberCountText,
                                    monthlyListenerCount = page.monthlyListenerCount,
                                    palette = palette,
                                )
                            }
                        } else {
                            null
                        },
                        footer = aboutSignature?.let { sig ->
                            {
                                AboutSignature(
                                    signature = sig,
                                    name = page.title,
                                    palette = palette,
                                    horizontalPadding = ARTIST_CONTENT_GUTTER,
                                )
                            }
                        },
                    )
                    }
                }
            }
            if (!isArtist) aboutItem()

            when (val state = page.songs) {
                is UiState.Loading -> detailSkeleton(isArtist)
                is UiState.Error -> item { MessageState(state.message) }
                is UiState.Success -> if (folder != null && folderState != null) {
                    localFolderItems(
                        folder = folder,
                        state = folderState,
                        songs = queue,
                        groups = folderGroups,
                        query = query,
                        columns = gridColumns,
                        palette = palette,
                        currentSong = currentSong,
                        isPlaying = isPlaying,
                        onSongClick = onSongClick,
                        onSongLongPress = onSongLongPress,
                        onSongSwipe = onSongSwipe,
                    )
                } else if (isArtist) {
                    // An artist's full song list would bury the album shelves, so
                    // it pages sideways four at a time and stops at twenty.
                    item {
                        val top = state.data.filterNot(::leftOut).take(MAX_ARTIST_SONGS)
                        val isCurrentRow = playingRowMatcher(top, currentSong)
                        EnteringRow("songs", 4) { SectionHeading(
                            title = stringResource(if (LocalGroups.isArtist(page.browseId)) R.string.downloaded_songs else R.string.top_songs),
                            palette = palette,
                            horizontalPadding = ARTIST_CONTENT_GUTTER,
                        ) }
                        BoxWithConstraints {
                            val columnWidth = trackColumnWidth(maxWidth)
                            val topSongsState = rememberLazyListState()
                            LazyRow(
                                state = topSongsState,
                                contentPadding = PaddingValues(horizontal = ARTIST_CONTENT_GUTTER),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                flingBehavior = rememberSnapFlingBehavior(lazyListState = topSongsState),
                            ) {
                                items(top.chunked(SONGS_PER_COLUMN)) { column ->
                                    Column(Modifier.width(columnWidth)) {
                                        column.forEachIndexed { row, song ->
                                            EnteringRow("songs", 5 + row) { CompactSongRow(
                                                song = song,
                                                palette = palette,
                                                onClick = { onSongClick(top, top.indexOf(song)) },
                                                onLongPress = { onSongLongPress(song) },
                                                downloadedTint = downloadedTint,
                                                isCurrent = isCurrentRow(song),
                                                isPlaying = isCurrentRow(song) && isPlaying,
                                            ) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Every row on an album carries the same sleeve, which is
                    // already the largest thing on the page — Apple Music
                    // numbers those rows instead, and so does this.
                    val numbered = page.type == BrowseType.ALBUM
                    val isCurrentRow = playingRowMatcher(matches.map { it.value }, currentSong)
                    if (matches.isEmpty() && state.data.isNotEmpty() && query.isNotBlank()) {
                        item(key = "no-matches") {
                            MessageState(stringResource(R.string.nothing_matches, query))
                        }
                    }
                    itemsIndexed(
                        items = matches,
                        key = { _, entry -> "${entry.index}_${entry.value.videoId}" },
                    ) { position, entry ->
                        val song = entry.value
                        val isCurrent = isCurrentRow(song)
                        EnteringRow("songs", 5 + position) {
                        // The first row has its line above it too, as every other has: without it the row reads as
                        // sitting lower than the rest.
                        if (position == 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = PAGE_GUTTER, end = PAGE_GUTTER),
                                thickness = 0.5.dp,
                                color = palette.divider,
                            )
                        }
                        SongRow(
                            song = if (numbered) {
                                song
                            } else {
                                song.copy(thumbnailUrl = song.thumbnailUrl ?: page.thumbnailUrl)
                            },
                            onClick = {
                                onSongClick(queue, position)
                            },
                            onLongPress = { onSongLongPress(song) },
                            onSwipeToQueue = { onSongSwipe(song) },
                            rowBackground = Color.Transparent,
                            // The track's place on the release, not its place in
                            // what the filter — or a sort — left standing.
                            trackNumber = originalTrackNumbers[song.videoId].takeIf { numbered },
                            subtitleColor = palette.onBackgroundVariant,
                            downloadedTint = downloadedTint,
                            isCurrent = isCurrent,
                            isPlaying = isCurrent && isPlaying,
                            activeTint = palette.accent,
                            searchPlayingStyle = true,
                        )
                        if (position < matches.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(
                                    start = if (numbered) NUMBERED_ROW_DIVIDER_INSET else ROW_DIVIDER_INSET,
                                    end = PAGE_GUTTER,
                                ),
                                thickness = 0.5.dp,
                                color = palette.divider,
                            )
                        }
                        }
                    }
                }
            }

            // Tracks YouTube offers to round the playlist out, never folded
            // into the list above — see [DetailPage.suggestedSongs].
            if (suggested.isNotEmpty()) {
                item(key = "suggested-heading") {
                    EnteringRow("suggested", 5 + matches.size) { SectionHeading(stringResource(R.string.suggested), palette) }
                }
                val isSuggestedCurrent = playingRowMatcher(suggested, currentSong)
                itemsIndexed(
                    suggested,
                    key = { _, song -> "suggested-${song.videoId}" },
                ) { index, song ->
                    EnteringRow("suggested", 6 + matches.size + index) {
                    SuggestedSongRow(
                        song = song,
                        palette = palette,
                        onClick = { onSongClick(suggested, index) },
                        onLongPress = { onSongLongPress(song) },
                        onAdd = { onAddSuggested(song) },
                        downloadedTint = downloadedTint,
                        isCurrent = isSuggestedCurrent(song),
                        isPlaying = isSuggestedCurrent(song) && isPlaying,
                    )
                    if (index < suggested.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = ROW_DIVIDER_INSET, end = PAGE_GUTTER),
                            thickness = 0.5.dp,
                            color = palette.divider,
                        )
                    }
                    }
                }
            }

            // Albums / Singles & EPs carousels (artist pages).
            itemsIndexed(page.sections) { at, shelf ->
                val canShowAll = shelf.items.size > ARTIST_ROW_MAX_ITEMS
                val displayItems = remember(shelf.items) {
                    if (canShowAll) shelf.items.take(ARTIST_ROW_MAX_ITEMS) else shelf.items
                }
                Column(Modifier.entrance("shelves", 9 + at).padding(top = 22.dp)) {
                    SectionHeading(
                        title = shelf.title,
                        palette = palette,
                        onShowAll = if (canShowAll) { { onActiveShelfChange(shelf) } } else null,
                        horizontalPadding = ARTIST_CONTENT_GUTTER,
                    )
                    val carouselState = rememberLazyListState()
                    LazyRow(
                        state = carouselState,
                        contentPadding = PaddingValues(horizontal = ARTIST_CONTENT_GUTTER),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        flingBehavior = rememberSnapFlingBehavior(lazyListState = carouselState),
                    ) {
                        items(displayItems) { item ->
                            SectionCard(
                                item = item,
                                palette = palette,
                                onClick = { onSectionItemClick(item) },
                                onLongPress = onSectionItemLongPress?.let { { it(item) } },
                                modifier = Modifier.width(if (item.isVideo) VIDEO_CARD_WIDTH else SHELF_CARD_WIDTH),
                            )
                        }
                    }
                }
            }
            if (isArtist) aboutItem()
        }

    }
} else {
    ArtistShelfGridPage(
        shelf = targetShelf,
        palette = palette,
        onItemClick = onSectionItemClick,
        onItemLongPress = onSectionItemLongPress,
        contentPadding = contentPadding,
    )
}
}
}
}

/**
 * An album or playlist, laid out as Apple Music does: the sleeve framed in the
 * middle of the page, the title, credit and meta under it, then Shuffle, a
 * labelled Play pill and Add to Library across one row.
 *
 * One flat page colour behind all of it — the sleeve is a picture *on* the
 * page, not the page's top edge, so there is nothing to blend into and no
 * layer drawn behind the list. Search, sort and the overflow menu are the top
 * bar's, not this header's.
 */
@Composable
private fun ReleaseHeader(
    page: DetailPage,
    palette: ArtworkPalette,
    sleeveSize: Dp,
    /**
     * Runs the sleeve the page's width off the top of the screen, dissolving
     * into the page colour like the player's banner, in place of the framed
     * one. Everything under it is unchanged.
     */
    fullBleed: Boolean,
    /** How far the page is pulled down past its top, which a [fullBleed] sleeve grows by. */
    pull: () -> Float,
    canvas: CanvasArtwork?,
    songs: List<Song>,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    onArtistClick: ((String, String) -> Unit)?,
    onToggleLibrary: (() -> Unit)?,
    onToggleDevice: (() -> Unit)?,
    savedOnDevice: Boolean,
    savingOnDevice: Boolean,
    /** The Cached songs folder's: saves every track on it to Downloads. Null hides it. */
    onDownloadAll: (() -> Unit)? = null,
    onDownloadList: ((List<Song>) -> Unit)? = null,
    onStopDownload: ((List<String>) -> Unit)? = null,
    onDeleteListDownload: ((List<Song>) -> Unit)? = null,
    /** A list made each day hands up a small copy of its cover as it plays: what the page is tinted by. */
    onMixFrame: (ImageBitmap) -> Unit = {},
) {
    val (credit, meta) = page.headerLines(songs.size, songs.playtime())
    val ownList = page.browseId.startsWith("local:playlist:") || page.browseId.startsWith("local:offline:")
    // Every row on a release carries the same credit — see [pageCredit] — so
    // the first one speaks for the whole page, the same source the rows'
    // own long-press "Open artist" already reads from.
    val artist = songs.firstOrNull()
    var artFailed by remember(page.thumbnailUrl) { mutableStateOf(false) }
    // A placeholder is a sleeve or it is nothing, as on the player: blown out
    // to the page's width it would only tint the top of the screen.
    // A device folder has no picture but its generated cover, which runs the page's width the same way.
    val folderCover = page.thumbnailUrl == null && folderCoverStyle(page.browseId) != null
    // A list made each day: its moving cover runs the page's width and dissolves into the continuation, as a sleeve does.
    val mixKind = com.music.bitchord.ui.screens.mixKindOf(page.browseId)
    val mix = remember(page.browseId) { dev.auden.home.GeneratedMixes.get(page.browseId) }
    // A recent Top Pick can carry the song thumbnail it was last opened from; its generated cover still belongs to the list.
    val mixCover = mixKind != null
    val bleed = fullBleed && ((page.thumbnailUrl != null && !artFailed) || folderCover || mixCover)
    val motion = LocalCoverMotion.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            // Clear of the floating bar, which only a full-bleed sleeve runs under.
            .padding(top = if (bleed) 0.dp else topBarContentPadding(), bottom = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (bleed) {
            Box(
                Modifier
                    .fillMaxWidth()
                    // Laid out shorter than it draws, so the title rides up into
                    // the dissolve rather than starting under a band of page
                    // colour where the sleeve has already gone.
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val height = (placeable.height - FULL_BLEED_TITLE_OVERLAP.roundToPx()).coerceAtLeast(0)
                        layout(placeable.width, height) { placeable.place(0, 0) }
                    }
                    .aspectRatio(1f)
                    // After the ratio, so that a flight measures the whole square and not the shortened layout.
                    .pageCover(page.browseId)
                    // From its foot, which goes down with the list: its top stays at the top of the screen.
                    .grownBy(pull, from = 1f),
            ) {
                var clipCover by remember(canvas?.url) { mutableFloatStateOf(0f) }
                val dissolve = Modifier
                    .matchParentSize()
                    // The mask below erases part of what this layer drew,
                    // which it can only do in a buffer of its own.
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                        alpha = stillUnderClip(clipCover)
                    }
                    .drawWithContent {
                        drawContent()
                        // The player banner's dissolve, along smootherstep so
                        // neither end of it shows as a line. Less of it near the card.
                        val foot = motion.foot()
                        drawRect(
                            brush = Brush.verticalGradient(
                                colorStops = Array(FADE_CURVE_STOPS + 1) { i ->
                                    val t = i / FADE_CURVE_STOPS.toFloat()
                                    t to Color.Black.copy(alpha = 1f - smootherStep(t) * foot)
                                },
                                startY = size.height * (1f - FULL_BLEED_FADE_FRACTION),
                                endY = size.height,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                if (mixCover && mixKind != null) {
                    CapturedMixCover(page.browseId, mixKind, mix?.images.orEmpty(), mix?.title.orEmpty(), dissolve, onMixFrame, bottomFade = FULL_BLEED_FADE_FRACTION)
                } else if (folderCover) {
                    FolderCover(browseId = page.browseId, modifier = dissolve)
                } else {
                    SleevePicture(
                        url = page.thumbnailUrl.artworkAt(HEADER_ART_PX),
                        cardUrl = page.thumbnailUrl.artworkAt(CARD_ART_PX),
                        modifier = dissolve.background(palette.elevated),
                        onState = { artFailed = it is AsyncImagePainter.State.Error },
                    )
                }
                // Beside the still rather than inside its layer: a clip's
                // TextureView takes no Compose mask, so it dissolves itself.
                canvas?.let { clip ->
                    val arrival = rememberClipArrival(clip.url)
                    CanvasArtworkPlayer(
                        canvas = clip,
                        isPlaying = true,
                        onRenderedChanged = { arrival.rendered = it },
                        onCoverChanged = { clipCover = it.coerceIn(0f, 1f) },
                        bottomFade = FULL_BLEED_FADE_FRACTION,
                        presentationAlpha = { motion.videoAlpha() * arrival.amount.value },
                        modifier = Modifier.matchParentSize().clipRise(arrival),
                    )
                }
            }
        } else Box(
            Modifier
                .size(sleeveSize)
                .pageCover(page.browseId)
                .shadow(SLEEVE_SHADOW, SLEEVE_SHAPE)
                .background(palette.elevated)
                .thumbnailBorder(SLEEVE_SHAPE),
        ) {
            // A cover that isn't there, or wouldn't load — a device folder, a
            // playlist with nothing on it yet, files with no picture — gets a
            // placeholder sleeve rather than an empty square. Not shown while a
            // real one is still on its way, so a loading cover doesn't flash
            // a glyph first.
            if (page.thumbnailUrl == null || artFailed) {
                if (folderCoverStyle(page.browseId) != null) {
                    // A device folder opens on the cover its card on the Library has.
                    FolderCover(browseId = page.browseId, modifier = Modifier.matchParentSize())
                } else {
                    CoverPlaceholder(
                        icon = page.placeholderIcon(),
                        base = palette.elevated,
                        tint = palette.onBackgroundVariant,
                        modifier = Modifier.matchParentSize(),
                    )
                }
            }
            // A list Auden made draws its own cover below; its still picture under a turning one would show through.
            if (mixKind == null) SleevePicture(
                url = page.thumbnailUrl.artworkAt(HEADER_ART_PX),
                cardUrl = page.thumbnailUrl.artworkAt(CARD_ART_PX),
                modifier = Modifier.matchParentSize(),
                onState = { artFailed = it is AsyncImagePainter.State.Error },
            )
            // One of the lists Auden makes each day: the same moving cover its card on Home has.
            if (mixKind != null) {
                CapturedMixCover(page.browseId, mixKind, mix?.images.orEmpty(), mix?.title.orEmpty(), Modifier.matchParentSize(), onMixFrame)
            }
            // Animated cover art, inside the same frame. Always running:
            // unlike the player's sleeve there is no transport here to follow,
            // and the page is only up while it's being read.
            canvas?.let { clip ->
                val arrival = rememberClipArrival(clip.url)
                CanvasArtworkPlayer(
                    canvas = clip,
                    isPlaying = true,
                    onRenderedChanged = { arrival.rendered = it },
                    presentationAlpha = { motion.videoAlpha() * arrival.amount.value },
                    modifier = Modifier.matchParentSize().clipRise(arrival),
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        val nowPlaying = com.music.bitchord.ui.components.LocalNowPlayingList.current
        Row(
            modifier = Modifier
                // It rides up over the sleeve's foot, which on the card has nothing written on it.
                .graphicsLayer { alpha = motion.headline() }
                .entrance("title", 0)
                .padding(horizontal = HEADER_GUTTER),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Text(
                text = page.title,
                style = MaterialTheme.typography.headlineMedium,
                color = palette.onBackground,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            // The list that is playing: the bars beside its name, in the page's own text colour.
            if (nowPlaying.matches(page.browseId)) {
                Spacer(Modifier.width(10.dp))
                com.music.bitchord.ui.components.NowPlayingBars(playing = nowPlaying.playing, color = palette.onBackground)
            }
        }
        if (credit.isNotBlank()) {
            Spacer(Modifier.height(2.dp))
            // "[logo] Synced with Spotify" on a copy of another service's playlist: the logo is
            // drawn in the text's own colour, at the mark the page's subtitle carries.
            val syncLogo = if (credit.contains("\uFFFC")) {
                when (dev.auden.library.LocalPlaylists.get(page.browseId)?.sourceId) {
                    null -> null
                    else -> if (dev.auden.library.LocalPlaylists.get(page.browseId)?.sourceId
                            ?.startsWith(com.music.bitchord.data.spotify.SPOTIFY_PAGE_PREFIX) == true
                    ) Res.drawable.spotify_logo else Res.drawable.ytmusic_logo
                }
            } else {
                null
            }
            val creditStyle = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Normal,
                fontSize = 19.sp,
            )
            Text(
                text = if (syncLogo != null) {
                    androidx.compose.ui.text.buildAnnotatedString {
                        append(credit.substringBefore("\uFFFC"))
                        appendInlineContent("platform", "[logo]")
                        append(credit.substringAfter("\uFFFC"))
                    }
                } else {
                    androidx.compose.ui.text.AnnotatedString(credit)
                },
                inlineContent = if (syncLogo != null) {
                    mapOf(
                        "platform" to androidx.compose.foundation.text.InlineTextContent(
                            androidx.compose.ui.text.Placeholder(creditStyle.fontSize, creditStyle.fontSize, androidx.compose.ui.text.PlaceholderVerticalAlign.TextCenter),
                        ) {
                            Icon(
                                painter = org.jetbrains.compose.resources.painterResource(syncLogo),
                                contentDescription = null,
                                tint = palette.onBackgroundVariant,
                                modifier = Modifier.fillMaxSize().padding(end = 3.dp),
                            )
                        },
                    )
                } else {
                    emptyMap()
                },
                style = creditStyle,
                color = palette.onBackgroundVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .entrance("credit", 1)
                    .padding(horizontal = HEADER_GUTTER)
                    .let { m ->
                        val id = artist?.artistId
                        if (id == null || onArtistClick == null) {
                            m
                        } else {
                            m.clip(RoundedCornerShape(6.dp))
                                .clickable { onArtistClick(id, artist.artist) }
                        }
                    },
            )
        }
        if (meta.isNotBlank()) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = meta,
                style = MaterialTheme.typography.labelMedium,
                color = palette.onBackgroundVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.entrance("meta", 2).padding(horizontal = HEADER_GUTTER),
            )
        }

        if (songs.isNotEmpty()) {
            // Only where YouTube said the release can be saved and the caller
            // is willing to take the write — see [onToggleLibrary].
            val library = page.library?.takeIf { onToggleLibrary != null }
            // A playlist's buttons are a compact group in the middle, not a bar across the page.
            val listPage = page.type == BrowseType.PLAYLIST || ownList || (onDownloadList != null && page.browseId.startsWith("local:"))
            val side = if (listPage) PLAYLIST_SIDE_BUTTON else RELEASE_SIDE_BUTTON
            Spacer(Modifier.height(18.dp))
            // Two pills, each as wide as a playlist's Play pill.
            val twoButtons = page.browseId.startsWith("local:") && onDownloadList == null && onDownloadAll == null
            Row(
                modifier = Modifier
                    .entrance("actions", 3)
                    .asWideAs(
                        when {
                            twoButtons -> PLAYLIST_PLAY_WIDTH * 2 + RELEASE_ACTION_GAP + HEADER_GUTTER * 2
                            listPage || page.browseId.startsWith("local:") -> PLAYLIST_ACTIONS_MAX_WIDTH
                            else -> RELEASE_ACTIONS_MAX_WIDTH
                        },
                    )
                    .padding(horizontal = HEADER_GUTTER),
                horizontalArrangement = Arrangement.spacedBy(RELEASE_ACTION_GAP),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onDownloadList != null && page.browseId.startsWith("local:")) {
                    // A list of the library: the three buttons a list outside it has, with Download where Add was — it
                    // is already added.
                    CircleIconButton(
                        icon = BitChordIcons.Shuffle,
                        contentDescription = stringResource(R.string.shuffle),
                        onClick = onShuffle,
                        haptic = Haptic.Resume,
                        size = side,
                    )
                    ActionPill(
                        icon = BitChordIcons.Play,
                        label = stringResource(R.string.play),
                        onClick = onPlay,
                        filled = true,
                        size = side,
                        modifier = Modifier.weight(1f),
                    )
                    ListDownloadButton(
                        pickId = page.browseId.takeIf { dev.auden.toppicks.TopPickSync.isPick(it) },
                        songs = songs,
                        onDownload = { onDownloadList(songs) },
                        onStop = { ids -> onStopDownload?.invoke(ids) },
                        onDelete = { onDeleteListDownload?.invoke(songs) },
                        size = side,
                    )
                    return@Row
                }
                if (page.browseId.startsWith("local:")) {
                    // Already on this device — a folder, a download, a local
                    // playlist — so there is no library to add it to, and a
                    // greyed-out plus would only promise one. Apple Music's
                    // own pair for that case: Play and Shuffle, side by side.
                    ActionPill(
                        icon = BitChordIcons.Play,
                        label = stringResource(R.string.play),
                        onClick = onPlay,
                        filled = true,
                        size = side,
                        modifier = Modifier.weight(1f),
                    )
                    ActionPill(
                        icon = BitChordIcons.Shuffle,
                        label = stringResource(R.string.shuffle),
                        onClick = onShuffle,
                        filled = false,
                        size = side,
                        modifier = Modifier.weight(1f),
                    )
                    // The song cache's copies, saved to Downloads in one go —
                    // from disk, so it works offline. See [LocalFolder.onDownload].
                    onDownloadAll?.let {
                        CircleIconButton(
                            icon = Icons.Rounded.Download,
                            contentDescription = stringResource(R.string.download_all),
                            onClick = it,
                            size = side,
                        )
                    }
                    return@Row
                }
                CircleIconButton(
                    icon = BitChordIcons.Shuffle,
                    contentDescription = stringResource(R.string.shuffle),
                    onClick = onShuffle,
                    haptic = Haptic.Resume,
                    size = side,
                )
                ActionPill(
                    icon = BitChordIcons.Play,
                    label = stringResource(R.string.play),
                    onClick = onPlay,
                    filled = true,
                    size = side,
                    modifier = Modifier.weight(1f),
                )
                if (library != null) {
                    CircleIconButton(
                        // A tick, not a filled-in plus: the pair reads as
                        // "not yet / done", which is what the state is.
                        icon = if (library.saved) BitChordIcons.Check else BitChordIcons.Plus,
                        contentDescription = if (library.saved) {
                            stringResource(R.string.remove_from_library)
                        } else {
                            stringResource(R.string.add_to_library)
                        },
                        onClick = { onToggleLibrary?.invoke() },
                        haptic = if (library.saved) Haptic.ToggleOff else Haptic.ToggleOn,
                        size = side,
                    )
                } else if (onToggleDevice != null) {
                    // No account to save to: the release goes to this device's
                    // own library instead, which needs none.
                    if (savingOnDevice) {
                        // Being copied: the circle holds its place and shows it is working.
                        Box(Modifier.size(side), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(
                                strokeWidth = 2.5.dp,
                                color = palette.onBackground,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    } else {
                        CircleIconButton(
                            icon = if (savedOnDevice) BitChordIcons.Check else BitChordIcons.Plus,
                            contentDescription = stringResource(
                                if (savedOnDevice) R.string.remove_from_device else R.string.save_to_device,
                            ),
                            onClick = onToggleDevice,
                            haptic = if (savedOnDevice) Haptic.ToggleOff else Haptic.ToggleOn,
                            size = side,
                        )
                    }
                } else {
                    // Shown but greyed out where nothing can take it, rather than leaving a hole beside Play.
                    CircleIconButton(
                        icon = BitChordIcons.Plus,
                        contentDescription = stringResource(R.string.add_to_library),
                        onClick = {},
                        size = side,
                        enabled = false,
                    )
                }
            }
            // A Top pick changes by the day: this keeps today's as a playlist.
            if (dev.auden.toppicks.TopPickSync.isPick(page.browseId)) {
                Spacer(Modifier.height(10.dp))
                val context = androidx.compose.ui.platform.LocalContext.current
                ActionPill(
                    icon = BitChordIcons.Plus,
                    label = stringResource(R.string.top_pick_save_playlist),
                    onClick = { dev.auden.library.CloudSaver.save(context, page.browseId, page.title, page.thumbnailUrl) },
                    filled = false,
                    size = side,
                    modifier = Modifier.widthIn(min = PLAYLIST_PLAY_WIDTH),
                )
            }
            // What is written about a playlist — by the listener for one of their own, by YouTube or whoever made it for
            // a list from the catalogue — sits right under its buttons, rather than at the foot of the page.
            val about = page.description?.takeIf { (listPage || page.browseId.startsWith("local:mix:")) && it.isNotBlank() }
            if (about != null) {
                Spacer(Modifier.height(18.dp))
                Text(
                    text = about,
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.onBackgroundVariant,
                    textAlign = TextAlign.Start,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.entrance("about", 4).fillMaxWidth().padding(horizontal = PAGE_GUTTER),
                )
            }
        }
    }
}

/**
 * The filter box, shown under the header while the top bar's search button is on.
 *
 * Live rather than submit-on-enter, and for the same reason the Local Music
 * one is (see `LocalSearchField`): the list it narrows is already in memory, so
 * there is nothing for a submit action to wait for.
 *
 * Glass rather than a filled field — it is one of the header's controls that
 * happens to be typed into, and it sits close enough to the circles that a
 * Material text field beside them would read as a different app's furniture.
 */
@Composable
private fun DetailSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    autoFocus: Boolean,
    onFocused: () -> Unit,
    palette: ArtworkPalette,
    type: BrowseType,
) {
    // Opened by a tap on a button, which is as clear a statement of intent as
    // the keyboard is going to get — so it comes up with the field rather than
    // making the tap land twice. Once only: see [autoFocus]'s owner.
    val focus = remember { FocusRequester() }
    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            focus.requestFocus()
            onFocused()
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HEADER_GUTTER)
            .padding(bottom = 10.dp)
            .height(40.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f))
            .border(0.5.dp, Color.White.copy(alpha = 0.10f), CircleShape)
            .padding(start = 14.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = BitChordIcons.Search,
            contentDescription = null,
            tint = palette.onBackground,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = stringResource(R.string.search_this_list),
                    style = MaterialTheme.typography.bodyLarge,
                    color = palette.onBackgroundVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = palette.onBackground),
                cursorBrush = SolidColor(palette.accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus),
            )
        }
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                // Clearing and closing are the same gesture: an empty filter
                // showing an unfiltered list is a row of furniture with nothing
                // left to do.
                .clickable { if (query.isEmpty()) onClose() else onQueryChange("") },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = stringResource(
                    if (query.isEmpty()) R.string.close_search else R.string.clear_search,
                ),
                tint = palette.onBackgroundVariant,
                modifier = Modifier.size(17.dp),
            )
        }
        val dictate = com.music.bitchord.ui.components.LocalVoiceDictation.current
        if (dictate != null) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .clickable { dictate { heard -> onQueryChange(heard) } },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Mic,
                    contentDescription = stringResource(R.string.voice_search),
                    tint = palette.onBackground,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * When each row went into the playlist [browseId] is, as a key that sorts oldest first — or null for a page that
 * is not a playlist kept on this device, whose rows are dated by their files instead.
 *
 * A playlist's "Date added" is when a song was added *to it*, not when its file was: a song downloaded months
 * ago and added today belongs on top. Sorting by the file's date put it among the oldest (issues #30-#32).
 *
 *  - Liked keeps its newest first, so its order is the date.
 *  - Any other device playlist ([OfflinePlaylists]) and a library playlist ([dev.auden.library.LocalPlaylists])
 *    record when each song went in; a song added before that was kept reads 0, ahead of every dated one.
 *
 * Songs with the same key are told apart by [dev.auden.library.PlaylistAddedOrder].
 */
internal fun playlistAddedKey(browseId: String?): ((position: Int, song: Song) -> Long)? {
    if (com.music.bitchord.data.OfflinePlaylists.isOfflinePlaylist(browseId)) {
        return if (com.music.bitchord.data.OfflinePlaylists.isLikedPage(browseId)) {
            { position, _ -> -position.toLong() }
        } else {
            val dates = com.music.bitchord.data.OfflinePlaylists.get(browseId)?.songsAddedAt.orEmpty();
            { _, song -> song.localUri?.let(dates::get) ?: 0L }
        }
    }
    if (browseId?.startsWith("local:playlist:") != true) return null
    val dates = dev.auden.library.LocalPlaylists.get(browseId)?.songsAddedAt ?: return null
    return { _, song -> dates[song.videoId] ?: 0L }
}

internal fun List<Song>.sortedForDetail(sort: SongSort, browseId: String? = null): List<Song> =
    sortedForDetail(sort, playlistAddedKey(browseId)) { song ->
        com.music.bitchord.download.Downloads.dateAddedSeconds(song)
            ?: song.localDateAddedSeconds ?: song.localDateModifiedSeconds
    }

/**
 * [addedKey]: see [playlistAddedKey]; when given, "Date added" reads it rather than the rows' file dates.
 * [ownDate]: the song's file date, which only orders songs that key leaves tied.
 */
internal fun List<Song>.sortedForDetail(
    sort: SongSort,
    addedKey: ((position: Int, song: Song) -> Long)?,
    ownDate: (Song) -> Long? = { it.localDateAddedSeconds ?: it.localDateModifiedSeconds },
): List<Song> {
    val byDate = sort == SongSort.DATE_ADDED_ASC || sort == SongSort.DATE_ADDED_DESC
    if (!byDate || addedKey == null) return sortedByRows(sort)
    val oldestFirst = dev.auden.library.PlaylistAddedOrder.oldestFirst(this, addedKey, ownDate)
    return if (sort == SongSort.DATE_ADDED_DESC) oldestFirst.reversed() else oldestFirst
}

/** Any page's sort, a playlist's "Date added" aside — see [playlistAddedKey]. */
private fun List<Song>.sortedByRows(sort: SongSort): List<Song> = when (sort) {
    SongSort.DEFAULT -> this
    // Untagged rows go after the tagged ones, in the order they already had,
    // rather than interleaving at the head; a page with no tags at all is
    // left exactly as it came.
    SongSort.TRACK_NUMBER -> if (none { it.edited().trackNumber != null }) {
        this
    } else {
        withIndex()
            .sortedWith(
                compareBy<IndexedValue<Song>> { (_, song) -> song.edited().trackNumber ?: Int.MAX_VALUE }
                    .thenBy { (position, _) -> position },
            )
            .map { it.value }
    }
    SongSort.TITLE_ASC -> sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.edited().title })
    SongSort.TITLE_DESC -> sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.edited().title })
    // A catalogue row carries no added date, so its place in the running
    // order stands in for one: a playlist is appended to as songs are added,
    // and reversed that puts the most recent addition on top. Rows that do
    // carry a MediaStore timestamp — device tracks, downloads — are dated
    // properly, with the position order left to break the ties.
    SongSort.DATE_ADDED_ASC -> withIndex()
        .sortedWith(
            compareBy<IndexedValue<Song>> { (_, song) ->
                song.localDateAddedSeconds ?: Long.MAX_VALUE
            }.thenBy { (position, _) -> position },
        )
        .map { it.value }
    SongSort.DATE_ADDED_DESC -> withIndex()
        .sortedWith(
            compareByDescending<IndexedValue<Song>> { (_, song) ->
                song.localDateAddedSeconds ?: Long.MIN_VALUE
            }.thenByDescending { (position, _) -> position },
        )
        .map { it.value }
}

/**
 * The rows a typed query leaves standing, each still carrying its place in the
 * full list — see the track numbers on an album, which are the release's own
 * and not positions in whatever the filter left.
 */
internal fun List<Song>.matching(query: String): List<IndexedValue<Song>> {
    val all = withIndex().toList()
    if (query.isBlank()) return all
    return all.filter { (_, song) -> song.matchesSearch(query) }
}

/**
 * An artist: their name across the foot of the photo [PageBackground] is
 * drawing behind this.
 *
 * The photograph itself is not here — it is pinned behind the list while this
 * scrolls over it. What this item holds in its place is a spacer of exactly
 * the picture's height, which is what keeps the two in step: the list
 * reserves the room, the background fills it.
 */
@Composable
private fun ArtistHeader(
    page: DetailPage,
    palette: ArtworkPalette,
    artHeight: Dp,
    appleArt: AppleArtistArt?,
    signature: ArtistSignature?,
) {
    val motion = LocalCoverMotion.current
    // All of it is written over the photograph, which on the card has nothing on it.
    Box(Modifier.fillMaxWidth().graphicsLayer { alpha = motion.headline() }) {
        Spacer(Modifier.fillMaxWidth().height(artHeight + HEADER_DROP - ARTIST_HEADER_LIFT))
        val logoUrl = appleArt?.logoUrl
        // Secondary provider: drawn only when Apple has no title logo.
        val signatureUrl = signature?.imageUrl.takeIf { logoUrl == null }
        val imageUrl = logoUrl ?: signatureUrl
        // Signature vectors are dark ink on transparency — over a dark artist
        // photo they vanish, so they are tinted white like the web UI's
        // inverted plate. Scanned photos (jpeg/png) keep their own pixels:
        // tinting an opaque light scan would flatten it into a white blob.
        val tint = if (logoUrl == null && signature?.format == "svg") {
            ColorFilter.tint(Color.White)
        } else {
            null
        }
        // Whether the logo has actually been drawn. Until it has — a first fetch
        // of an Apple logo is a few hundred KB the CDN may still be resizing — the
        // name stands in for it, so the header is never left with nothing in it.
        var logoShown by remember(imageUrl) { mutableStateOf(false) }
        if (imageUrl != null) {
            val context = LocalPlatformContext.current
            var attempt by remember(imageUrl) { mutableIntStateOf(0) }
            var failed by remember(imageUrl) { mutableStateOf(false) }
            val isSignatureSvg = logoUrl == null && signature?.format == "svg"
            // Scanned paper (jpeg/png) goes through the ink transformation
            // (white paper to transparency, strokes to white); vectors are
            // tinted at draw time instead.
            val isSignatureScan = logoUrl == null && signature != null && !isSignatureSvg
            val aspect = (if (logoUrl != null) appleArt?.logoAspect else signature?.aspect)
                ?.coerceIn(0.4f, 6f) ?: 1f
            // Remembered, and at the size the URL already names: nothing about the
            // load waits on layout to decide how big to decode, and a recomposition
            // can't hand Coil a new request that cancels the one in flight.
            // Vectors decode small (Charlie Puth's is 213px) and would upscale
            // ~3x into a blur, so SVGs render large; rasters keep ORIGINAL
            // since decoding past their pixels only spends memory.
            val request = remember(imageUrl, attempt) {
                ImageRequest.Builder(context).data(imageUrl).apply {
                    if (isSignatureSvg) {
                        size(SVG_DECODE_WIDTH, (SVG_DECODE_WIDTH / aspect).roundToInt())
                    } else {
                        size(coil3.size.Size.ORIGINAL)
                    }
                    if (isSignatureScan) transformations(SignatureInkTransformation)
                }.build()
            }
            // A dropped fetch gets two more tries before the name is left in place.
            LaunchedEffect(failed) {
                if (failed && attempt < LOGO_RETRIES) {
                    delay(LOGO_RETRY_DELAY_MS)
                    failed = false
                    attempt++
                }
            }
            // Apple's own title logo stands in for the name, laid over its photo.
            // Capped in height as well as width: a logo set on two or three
            // lines is nearly square, and by width alone it would swallow the
            // photograph it is meant to sit on. A signature is a panoramic ink
            // strip and reads best smaller than a title logo.
            val isSignature = logoUrl == null && signature != null
            val sizeFactor = if (isSignature) SIGNATURE_SCALE else 1f
            val maxLogoHeight = artHeight * ARTIST_LOGO_MAX_HEIGHT * sizeFactor
            Column(
                modifier = Modifier.align(Alignment.BottomCenter),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
            AsyncImage(
                model = request,
                contentDescription = page.title,
                contentScale = ContentScale.Fit,
                colorFilter = tint,
                onState = { state ->
                    when (state) {
                        is AsyncImagePainter.State.Success -> logoShown = true
                        is AsyncImagePainter.State.Error -> {
                            val cause = (state as? AsyncImagePainter.State.Error)
                                ?.result?.throwable?.let { "${it.javaClass.simpleName}: ${it.message}" }
                            Log.d("ArtistHeader", "image load failed: $imageUrl attempt $attempt cause=$cause")
                            failed = true
                        }
                        else -> Unit
                    }
                },
                modifier = Modifier
                    .entrance("logo:$imageUrl", 0, ready = logoShown)
                    .padding(top = 14.dp, bottom = if (isSignature) 6.dp else 20.dp)
                    // Sized from the incoming width in layout rather than through a
                    // BoxWithConstraints, which would subcompose the image.
                    .layout { measurable, constraints ->
                        val widest = constraints.maxWidth * ARTIST_LOGO_WIDTH * sizeFactor
                        val height = minOf(widest / aspect, maxLogoHeight.toPx()).roundToInt()
                        val width = (height * aspect).roundToInt()
                        val placeable = measurable.measure(Constraints.fixed(width, height))
                        layout(width, height) { placeable.place(0, 0) }
                    },
            )
            if (isSignature && logoShown) {
                SignedByCaption(
                    name = page.title,
                    palette = palette,
                    modifier = Modifier.entrance("signed", 2).padding(horizontal = HEADER_GUTTER).padding(bottom = 20.dp),
                )
            }
            }
        }
        // The name gives way to the logo that rises over it; on a page come back to, the logo is just there.
        val pageEntrance = LocalPageEntrance.current
        val giveWay = remember(imageUrl) { imageUrl != null && pageEntrance?.plays("logo:$imageUrl") == true }
        val name by animateFloatAsState(
            targetValue = if (logoShown) 0f else 1f,
            animationSpec = if (giveWay) tween(180) else snap(),
            label = "artist name",
        )
        val nameThere by remember { derivedStateOf { name > 0f } }
        if (nameThere) Text(
            text = page.title,
            style = MaterialTheme.typography.displayLarge,
            color = palette.onBackground,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .graphicsLayer { alpha = name }
                .entrance("title", 0)
                // Bottom is half the top inset — the stats pills (or, absent
                // those, the action row) sit closer under the name than the
                // name sits under the artwork.
                .padding(start = HEADER_GUTTER, end = HEADER_GUTTER, top = 14.dp, bottom = 7.dp),
        )
    }
}

/**
 * How much there is of a still under a clip that covers [cover] of it. Both dissolve at their foot, and the still would show
 * through the clip's: it is whole until the clip is well in, and gone once that is all there.
 */
internal fun stillUnderClip(cover: Float): Float {
    val t = ((cover - 0.5f) / 0.5f).coerceIn(0f, 1f)
    return 1f - t * t * (3f - 2f * t)
}

/** A moving cover's entrance over the still one. */
private class ClipArrival(start: Float) {
    val amount = Animatable(start)
    var rendered by mutableStateOf(false)
}

/** Brings the clip at [url] in as a photograph is, once it has a frame to show and the page has opened. */
@Composable
private fun rememberClipArrival(url: String): ClipArrival {
    val pageEntrance = LocalPageEntrance.current
    val group = "video:$url"
    val arrival = remember(url, pageEntrance) { ClipArrival(if (pageEntrance?.plays(group) == true) 0f else 1f) }
    LaunchedEffect(arrival, arrival.rendered) {
        if (!arrival.rendered || arrival.amount.value >= 1f) return@LaunchedEffect
        pageEntrance?.awaitTurn(group, 0)
        arrival.amount.enterAsPhoto()
    }
    return arrival
}

/** Only the slide: a clip's fade is set on its own view, which takes no alpha from a layer over it. */
private fun Modifier.clipRise(arrival: ClipArrival): Modifier =
    graphicsLayer { translationY = (1f - arrival.amount.value.coerceIn(0f, 1f)) * PHOTO_RISE.toPx() }

/** One of the photographs an artist's page goes through: in place from the start when [first], or coming in once [loaded]. */
private class HeroPhoto(val url: String?, val first: Boolean) {
    val arrival = Animatable(if (first) 1f else 0f)
    var loaded by mutableStateOf(false)
}

/**
 * Everything on an artist page that is colour rather than words: the photo,
 * with its foot dissolved into the solid [ArtworkPalette.wash] the page is
 * painted in. A release page has no such layer — its sleeve is framed.
 *
 * A layer of its own so the list can be scrolled over it rather than carry it.
 * It follows the scroll instead of being scrolled: the list owns the gesture
 * and reserves the room, and the picture is offset to follow whatever the list
 * did with item zero. Read in a placement block, so a scroll moves it without
 * recomposing anything.
 *
 * The join used to be hidden by a live blur laid across it, re-run on every
 * frame of every scroll. A blurred copy of the sleeve does the same job here
 * drawn once: nothing about it changes as the page moves, so it is rasterised
 * on the first frame and only composited after that.
 */
@Composable
private fun PageBackground(
    page: DetailPage,
    palette: ArtworkPalette,
    canvas: CanvasArtwork?,
    artHeight: Dp,
    listState: LazyListState,
    pull: () -> Float,
    heroUrl: String? = null,
    onCanvasRenderedChanged: (Boolean) -> Unit = {},
    onCanvasFrameCaptured: (ImageBitmap) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    val foreground = com.music.bitchord.ui.rememberIsForeground()
    val headerVisible = listState.firstVisibleItemIndex == 0
    // It goes as a canvas comes in: a still blurred over the foot of a moving
    // clip would freeze the bottom of the video into the wrong picture.
    val softenFoot = !reduceDynamicBlur &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val motion = LocalCoverMotion.current
    // The page's photograph changes as it loads: its card's, YouTube's, then Apple's. Each comes in over the one before.
    // A page come back to opens with the last of them.
    val pageEntrance = LocalPageEntrance.current
    val own = page.thumbnailUrl.artworkAt(HEADER_ART_PX)
    val target = heroUrl ?: own
    val photos = remember(page.browseId) {
        val known = heroUrl != null && pageEntrance?.plays("photo:$heroUrl") != true
        mutableStateListOf(HeroPhoto(if (known) heroUrl else own, first = true))
    }
    LaunchedEffect(photos, target) {
        if (target != null && photos.last().url != target) photos += HeroPhoto(target, first = false)
    }
    // How much of the clip is over the photograph.
    var clipCover by remember(canvas?.url) { mutableFloatStateOf(0f) }

    Box(modifier.clipToBounds()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(artHeight)
                .offset { IntOffset(0, listState.headerTop(artHeight.toPx()).roundToInt()) }
                // From its top: this is not in the list, and stays where it is.
                .grownBy(pull, from = 0f),
        ) {
            // The photograph dissolves into the continuation below it rather than into a flat tint: the
            // mask erases its foot, which it can only do in a buffer of its own. A clip's TextureView takes
            // no Compose mask, so it dissolves itself.
            Box(
                Modifier
                    .matchParentSize()
                    .pageCover(page.browseId, another = true)
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                        alpha = stillUnderClip(clipCover)
                    }
                    .drawWithContent {
                        drawContent()
                        val foot = motion.foot()
                        drawRect(
                            brush = Brush.verticalGradient(
                                colorStops = Array(FADE_CURVE_STOPS + 1) { i ->
                                    val t = i / FADE_CURVE_STOPS.toFloat()
                                    t to Color.Black.copy(alpha = 1f - smootherStep(t) * foot)
                                },
                                startY = size.height * (1f - FULL_BLEED_FADE_FRACTION),
                                endY = size.height,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            ) {
                for (photo in photos) key(photo) {
                    LaunchedEffect(photo, photo.loaded) {
                        if (photo.first || !photo.loaded) return@LaunchedEffect
                        val group = "photo:${photo.url}"
                        if (pageEntrance?.plays(group) == true) {
                            pageEntrance.awaitTurn(group, 0)
                            photo.arrival.enterAsPhoto()
                        } else {
                            photo.arrival.snapTo(1f)
                        }
                        // Those it covers are done with.
                        val under = photos.indexOf(photo)
                        if (under > 0) photos.removeRange(0, under)
                    }
                    Box(Modifier.matchParentSize().risen(PHOTO_RISE) { photo.arrival.value }) {
                        if (photo.first) {
                            SleevePicture(
                                url = photo.url,
                                cardUrl = page.thumbnailUrl.artworkAt(CARD_ART_PX),
                                modifier = Modifier
                                    .matchParentSize()
                                    .background(palette.elevated),
                            )
                        } else {
                            val context = LocalPlatformContext.current
                            AsyncImage(
                                model = remember(photo) { ImageRequest.Builder(context).data(photo.url).crossfade(false).build() },
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                onState = { if (it is AsyncImagePainter.State.Success) photo.loaded = true },
                                modifier = Modifier.matchParentSize(),
                            )
                        }
                        // The same sleeve, blurred and faded in over the lower half, so the picture loses its
                        // detail before it loses its colour. The same request as the sharp copy, so it is a
                        // memory-cache hit and lands on the same frame.
                        if (softenFoot) {
                            AsyncImage(
                                model = photo.url,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .matchParentSize()
                                    .graphicsLayer {
                                        compositingStrategy = CompositingStrategy.Offscreen
                                        // The card's cover has no soft foot either.
                                        alpha = motion.foot() * (1f - clipCover)
                                    }
                                    .drawWithContent {
                                        drawContent()
                                        drawRect(SOFT_FOOT_MASK, blendMode = BlendMode.DstIn)
                                    }
                                    // Rectangle keeps the edges clamped to the picture's own colour.
                                    .blur(SOFT_FOOT_BLUR, BlurredEdgeTreatment.Rectangle),
                            )
                        }
                    }
                }
            }

            // Above the still art. Always running: unlike the player's sleeve there is no transport here to
            // follow, and the page is only up while it's being read.
            canvas?.let { clip ->
                val arrival = rememberClipArrival(clip.url)
                CanvasArtworkPlayer(
                    canvas = clip,
                    isPlaying = true,
                    onRenderedChanged = {
                        arrival.rendered = it
                        onCanvasRenderedChanged(it)
                    },
                    onCoverChanged = { clipCover = it.coerceIn(0f, 1f) },
                    onFrameCaptured = onCanvasFrameCaptured,
                    refreshFrameEveryMs = 1_000L.takeIf { foreground && headerVisible && !reduceDynamicBlur },
                    frameCapturePx = 64.takeIf { foreground && headerVisible } ?: 0,
                    bottomFade = FULL_BLEED_FADE_FRACTION,
                    presentationAlpha = { motion.videoAlpha() * arrival.amount.value },
                    modifier = Modifier.matchParentSize().clipRise(arrival),
                )
            }
        }
    }
}

/**
 * The page's cover address, changed only when the change can't be seen. A list of the library works its own cover out as it
 * loads, a moment after it opened with its card's: that waits for the page to land, and for the new picture to be in memory.
 */
@Composable
private fun rememberSteadyArtwork(browseId: String, url: String?): String? {
    val context = LocalPlatformContext.current
    val flying = LocalCoverMotion.current.flying
    var shown by remember(browseId) { mutableStateOf(url) }
    LaunchedEffect(browseId, url, flying) {
        if (flying || url == shown) return@LaunchedEffect
        if (url != null && shown != null) {
            coil3.SingletonImageLoader.get(context).execute(ImageRequest.Builder(context).data(url.artworkAt(HEADER_ART_PX)).build())
        }
        shown = url
    }
    return shown
}

/**
 * A page's sleeve picture. Until it has loaded there is always something under it: the picture it replaces, the copy its
 * card holds, or the card's cover itself, so a page flying out of the card has its picture from the first frame. No
 * crossfade: it would show the page's colour between the two.
 */
@Composable
private fun SleevePicture(
    url: String?,
    cardUrl: String?,
    modifier: Modifier,
    onState: (AsyncImagePainter.State) -> Unit = {},
) {
    val context = LocalPlatformContext.current
    val motion = LocalCoverMotion.current
    var loaded by remember(url) { mutableStateOf(false) }
    var last by remember { mutableStateOf<androidx.compose.ui.graphics.painter.Painter?>(null) }
    val sharp = remember(url) { ImageRequest.Builder(context).data(url).crossfade(false).build() }
    // From the caches alone: a page opened from no card has nothing to fetch twice.
    val held = remember(cardUrl) {
        ImageRequest.Builder(context).data(cardUrl)
            .placeholderMemoryCacheKey(cardUrl)
            .networkCachePolicy(CachePolicy.DISABLED)
            .crossfade(false)
            .build()
    }
    Box(modifier) {
        val before = last
        if (!loaded && before != null) {
            androidx.compose.foundation.Image(before, null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        } else if (!loaded) {
            Spacer(Modifier.matchParentSize().drawBehind { motion.drawCard(this) })
            AsyncImage(model = held, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        }
        AsyncImage(
            model = sharp,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onState = {
                loaded = it is AsyncImagePainter.State.Success
                if (it is AsyncImagePainter.State.Success) last = it.painter
                onState(it)
            },
            modifier = Modifier.matchParentSize(),
        )
    }
}

/**
 * The player's still backdrop, for a page: the cover's own colours, reduced to a mesh, hung from [seam] —
 * where the artwork stops — and fading downward into [pageColor] until nothing but that colour is left.
 * Behind the list, scrolling with it. Nothing is drawn for a page with no artwork.
 *
 * Above [seam] the mesh holds the cover's bottom row, so a full-bleed sleeve dissolving into it, or the
 * sides of a framed one, meet exactly the colour the artwork ended on. A veil of the page's colour over
 * all of it keeps the title and rows legible: a light one, and as much more as this cover needs where it is dark under
 * dark text or bright under white.
 */
@Composable
private fun CoverContinuation(
    imageUrl: String?,
    canvasFrame: ImageBitmap? = null,
    /** A device folder, whose cover is generated: its colours stand in for the artwork's. */
    folderId: String? = null,
    /** A cover drawn rather than pictured (a list made each day): its two colours, top and bottom, stand in. */
    gradient: Pair<Color, Color>? = null,
    seam: Dp,
    length: Dp,
    pageColor: Color,
    /** The faintest of the text written on it, which the veil has to leave readable. */
    ink: Color,
    framed: Boolean,
    listState: LazyListState,
    /** How far down it goes with a cover that is growing. */
    pull: () -> Float,
    modifier: Modifier = Modifier,
) {
    val folderStyle = if (imageUrl == null) folderCoverStyle(folderId) else null
    val colors = if (imageUrl == null) gradient ?: folderStyle?.let { it.top to it.bottom } else null
    if (imageUrl == null && colors == null && canvasFrame == null) return
    // The generated cover's gradient, as the one picture the mesh is read from.
    val folderPicture = remember(colors) {
        colors?.let { (top, bottom) ->
            val picture = ImageBitmap(FOLDER_MESH_PX, FOLDER_MESH_PX)
            androidx.compose.ui.graphics.Canvas(picture).also { canvas ->
                val paint = androidx.compose.ui.graphics.Paint().apply {
                    shader = androidx.compose.ui.graphics.LinearGradientShader(
                        androidx.compose.ui.geometry.Offset.Zero,
                        androidx.compose.ui.geometry.Offset(0f, FOLDER_MESH_PX.toFloat()),
                        listOf(top, bottom),
                    )
                }
                canvas.drawRect(0f, 0f, FOLDER_MESH_PX.toFloat(), FOLDER_MESH_PX.toFloat(), paint)
            }
            picture
        }
    }
    val staticMesh = rememberArtworkMesh(
        imageUrl = imageUrl,
        canvasFrame = folderPicture,
        artPx = HEADER_ART_PX,
    )
    val liveMesh = androidx.compose.runtime.key(imageUrl, canvasFrame != null) {
        canvasFrame?.let {
            rememberArtworkMesh(
                imageUrl = null,
                canvasFrame = it,
                artPx = HEADER_ART_PX,
            )
        }
    }
    val mesh = liveMesh ?: staticMesh
    val needed = remember(mesh, pageColor, ink) { mesh?.veil(pageColor, ink, CONTINUATION_VEIL_STOPS) }
    val veil = remember { ContinuationVeil(mesh, needed) }
    // The colours of a moving cover fade from one frame of it to the next, and the veil with them.
    LaunchedEffect(mesh, needed) { veil.goTo(mesh, needed) }
    val total = seam + length
    val seamFraction = (seam / total).coerceIn(0f, 0.95f)
    Box(modifier.clipToBounds()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(total)
                .offset { IntOffset(0, (listState.headerTop(total.toPx()) + pull()).roundToInt()) },
        ) {
            ArtworkMeshBackdrop(
                mesh = mesh,
                seam = { seam },
                fallback = pageColor,
                animated = false,
                darken = false,
            )
            Box(
                Modifier
                    .matchParentSize()
                    .drawWithCache {
                        val needed = veil.now()
                        val brush = Brush.verticalGradient(
                            colorStops = Array(CONTINUATION_VEIL_STOPS + 1) { i ->
                                if (i == 0) {
                                    val top = if (framed) CONTINUATION_TOP_VEIL else CONTINUATION_VEIL
                                    0f to pageColor.copy(alpha = maxOf(top, needed[0]))
                                } else {
                                    val t = (i - 1) / (CONTINUATION_VEIL_STOPS - 1f)
                                    val own = CONTINUATION_VEIL + (1f - CONTINUATION_VEIL) * smootherStep(t)
                                    (seamFraction + (1f - seamFraction) * t) to pageColor.copy(alpha = maxOf(own, needed[i - 1]))
                                }
                            },
                        )
                        onDrawBehind { drawRect(brush) }
                    },
            )
        }
    }
}

/** The veil over a cover's continuation, on its way from what one mesh needs to what the next does. */
private class ContinuationVeil(private var mesh: Any?, needed: FloatArray?) {
    private var from = needed ?: FloatArray(CONTINUATION_VEIL_STOPS)
    private var to by mutableStateOf(from)
    private val way = Animatable(1f)

    fun now(): FloatArray {
        val target = to
        val t = way.value
        return if (t >= 1f) target else FloatArray(target.size) { from[it] + (target[it] - from[it]) * t }
    }

    suspend fun goTo(mesh: Any?, needed: FloatArray?) {
        if (needed == null) return
        val isNewCover = this.mesh != null && this.mesh !== mesh
        // Only the page's own colour has changed, which has a fade of its own.
        val isSettled = way.value >= 1f
        this.mesh = mesh
        if (!isNewCover && isSettled) {
            to = needed
            return
        }
        val shown = now()
        way.snapTo(0f)
        from = shown
        to = needed
        way.animateTo(1f, tween(CONTINUATION_VEIL_MS, easing = FastOutSlowInEasing))
    }
}

private const val CONTINUATION_VEIL_STOPS = 24

/** The mesh's own fade. */
private const val CONTINUATION_VEIL_MS = 900

private const val FOLDER_MESH_PX = 64

/** How much of the screen's height the continuation takes to fade from the cover's colours to the page's own. */
private const val COVER_CONTINUATION_LENGTH = 0.85f

private const val CONTINUATION_VEIL = 0.30f
private const val CONTINUATION_TOP_VEIL = 0.55f

/**
 * Where the top of the artwork currently is.
 *
 * The list is the one being scrolled; the background only has to agree with it.
 * While the header is item zero and on screen, how far it has been scrolled off
 * the top is exactly the offset the picture behind it needs. Once it isn't,
 * there is nothing to agree with, and the picture parks two artwork-heights up
 * — far enough that no part of it comes back down.
 */
private fun LazyListState.headerTop(artHeightPx: Float): Float =
    if (firstVisibleItemIndex == 0) -firstVisibleItemScrollOffset.toFloat() else -artHeightPx * 2f

/** As much taller as [pull], and as much wider in proportion, about the middle of its top (0) or its foot (1). */
private fun Modifier.grownBy(pull: () -> Float, from: Float): Modifier = graphicsLayer {
    val scale = if (size.height > 0f) 1f + pull() / size.height else 1f
    transformOrigin = TransformOrigin(0.5f, from)
    scaleX = scale
    scaleY = scale
}

/** Where the blurred copy starts to show and where it has fully taken over. */
private val SOFT_FOOT_MASK = Brush.verticalGradient(
    0.55f to Color.Transparent,
    0.85f to Color.Black,
)

/**
 * Wide enough that no shapes survive where the blurred copy is at full
 * strength — a blur that leaves them reads as a blurred photograph, and a
 * blurred photograph next to a flat colour is still two surfaces.
 */
private val SOFT_FOOT_BLUR = 48.dp

/**
 * Shuffle • Play • Star — the artist page's action row, as Apple Music lays
 * it out: a large Play circle with a small glass circle either side.
 *
 * The star is the page's existing subscribe toggle. Where the page offers none
 * (a guest) it stays, greyed out and untappable, so Play keeps the middle.
 */
@Composable
private fun ActionRow(
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    bottomSpace: Dp = 22.dp,
    /** The artist header's subscribe state, or null where it isn't offered. */
    subscription: SubscriptionState? = null,
    onToggleSubscription: (() -> Unit)? = null,
    /** Apple's fill for the Play circle; null leaves it white. */
    playColor: Color? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = HEADER_GUTTER),
        horizontalArrangement = Arrangement.spacedBy(ARTIST_ACTION_GAP, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CircleIconButton(
            icon = BitChordIcons.Shuffle,
            contentDescription = stringResource(R.string.shuffle),
            onClick = onShuffle,
            haptic = Haptic.Resume,
            size = ARTIST_SIDE_BUTTON,
        )

        PlayCircle(
            onClick = onPlay,
            size = ARTIST_PLAY_BUTTON,
            iconScale = ARTIST_PLAY_ICON_SCALE,
            containerColor = playColor ?: Color.White,
        )

        if (subscription != null) {
            CircleIconButton(
                icon = if (subscription.subscribed) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                contentDescription = stringResource(
                    if (subscription.subscribed) R.string.unsubscribe else R.string.subscribe,
                ),
                onClick = { onToggleSubscription?.invoke() },
                haptic = if (subscription.subscribed) Haptic.ToggleOff else Haptic.ToggleOn,
                size = ARTIST_SIDE_BUTTON,
            )
        } else {
            CircleIconButton(
                icon = Icons.Rounded.StarBorder,
                contentDescription = stringResource(R.string.subscribe),
                onClick = {},
                size = ARTIST_SIDE_BUTTON,
                enabled = false,
            )
        }
    }
    Spacer(Modifier.height(bottomSpace))
}

/**
 * [usual] wide where there is the room, and as much wider as what is in it needs, up to all of the page: the words on its
 * buttons are as long as the language and the phone's text size make them.
 */
private fun Modifier.asWideAs(usual: Dp): Modifier = layout { measurable, constraints ->
    val needed = measurable.maxIntrinsicWidth(Constraints.Infinity)
    val width = maxOf(usual.roundToPx(), needed).coerceIn(constraints.minWidth, constraints.maxWidth)
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}

/** As large as it is, or drawn as much smaller as it takes to be there whole. */
private fun Modifier.shrunkToFit(): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(Constraints())
    val scale = minOf(
        1f,
        constraints.maxWidth / placeable.width.coerceAtLeast(1).toFloat(),
        constraints.maxHeight / placeable.height.coerceAtLeast(1).toFloat(),
    )
    layout((placeable.width * scale).roundToInt(), (placeable.height * scale).roundToInt()) {
        placeable.placeWithLayer(0, 0) {
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = scale
            scaleY = scale
        }
    }
}

/**
 * A labelled pill in the release page's action row. [filled] is Play: white
 * with black content, so the primary action survives every palette, filling
 * whatever width the row leaves it. Otherwise it is of the glass the circles
 * beside it are — Shuffle, on a page with no Add to sit opposite.
 */
@Composable
private fun ActionPill(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    filled: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 50.dp,
) {
    // Resume rather than a flat tap: both start a queue, and the rising pair
    // says so.
    val haptics = rememberHaptics()
    val color = if (filled) Color.Black else MaterialTheme.colorScheme.onSurface
    val shape = remember { SquirclePillShape() }
    val click = {
        haptics.play(Haptic.Resume)
        onClick()
    }
    val content = @Composable {
        Row(
            // 24dp left "Reproducir" clipped to "Reproduci" beside a second pill on a phone.
            modifier = Modifier.padding(horizontal = 16.dp).shrunkToFit(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                color = color,
                maxLines = 1,
            )
        }
    }
    if (filled) {
        Box(
            modifier = modifier.height(size).clip(shape).background(Color.White).clickable(onClick = click),
            contentAlignment = Alignment.Center,
        ) { content() }
    } else {
        PageGlassButton(onClick = click, shape = shape, modifier = modifier.height(size)) { content() }
    }
}

/**
 * The artist page's Play: a filled circle with the triangle punched out of it,
 * so the page shows through, as Apple's does.
 */
@Composable
private fun PlayCircle(
    onClick: () -> Unit,
    size: Dp,
    iconScale: Float,
    containerColor: Color,
) {
    val haptics = rememberHaptics()
    val description = stringResource(R.string.play)
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .clickable {
                haptics.play(Haptic.Resume)
                onClick()
            }
            // Offscreen so the clear below cuts the circle drawn under it,
            // not whatever the page has behind.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawCircle(containerColor)
                val box = this.size.minDimension * iconScale
                val unit = box / 24f
                val origin = Offset((this.size.width - box) / 2f, (this.size.height - box) / 2f)
                val triangle = androidx.compose.ui.graphics.Path().apply {
                    moveTo(origin.x + 6.8f * unit, origin.y + 4.8f * unit)
                    lineTo(origin.x + 19.2f * unit, origin.y + 12f * unit)
                    lineTo(origin.x + 6.8f * unit, origin.y + 19.2f * unit)
                    close()
                }
                drawPath(triangle, Color.Black, blendMode = BlendMode.Clear)
                // The same round-joined pen the icon is drawn with.
                drawPath(
                    triangle,
                    Color.Black,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(
                        width = 2f * unit,
                        cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        join = androidx.compose.ui.graphics.StrokeJoin.Round,
                    ),
                    blendMode = BlendMode.Clear,
                )
            }
            .semantics { contentDescription = description },
    )
}

/**
 * The library list's Download, in the circle Add has on a list outside the library.
 *
 * Idle it is the arrow; while songs are queued or running the arrow gives way to a ring that fills with the list's real
 * progress, and a tap calls the rest off, keeping what already came; once every song is on the device it is a tick,
 * and a tap asks to delete them all (the caller's dialog).
 */
@Composable
private fun ListDownloadButton(
    /** The Top pick this is the page of, whose download is followed day by day; null on any other list. */
    pickId: String?,
    songs: List<Song>,
    onDownload: () -> Unit,
    onStop: (List<String>) -> Unit,
    onDelete: () -> Unit,
    size: Dp,
) {
    val saved by Downloads.saved.collectAsStateWithLifecycle()
    val active by Downloads.active.collectAsStateWithLifecycle()
    // Which rows are on the device, read off the off-main snapshot once per list and revision, not per song per recompose.
    val linkRevision by dev.auden.library.links.LocalLinks.revision.collectAsStateWithLifecycle()
    val onDevice = remember(songs, linkRevision, saved) { dev.auden.library.links.LocalLinks.idsOnDevice(songs) }
    val collections by Downloads.collections.collectAsStateWithLifecycle()
    val followed = pickId != null && pickId in collections
    val state = remember(songs, saved, active, onDevice, followed) {
        ListDownload.of(songs, saved, active) { it.videoId in onDevice }.let {
            // Songs that are all here for other reasons do not make a Top pick followed: it can still be asked for.
            if (pickId != null && !followed && it.phase == ListDownload.Phase.DONE) it.copy(phase = ListDownload.Phase.IDLE) else it
        }
    }
    val progress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = state.progress,
        animationSpec = androidx.compose.animation.core.spring(dampingRatio = 1f, stiffness = 300f),
        label = "list download progress",
    )
    val haptics = rememberHaptics()
    val running = state.phase == ListDownload.Phase.RUNNING
    val done = state.phase == ListDownload.Phase.DONE
    val enabled = state.phase != ListDownload.Phase.NONE
    val description = stringResource(
        when {
            running -> R.string.downloading
            done -> R.string.downloaded
            else -> R.string.download_all
        },
    )
    PageGlassButton(
        onClick = {
            when {
                running -> {
                    haptics.play(Haptic.ToggleOff)
                    onStop(state.inFlight)
                }
                done -> {
                    haptics.play(Haptic.Tap)
                    onDelete()
                }
                else -> {
                    haptics.play(Haptic.ToggleOn)
                    onDownload()
                }
            }
        },
        shape = CircleShape,
        enabled = enabled,
        modifier = Modifier.size(size).semantics { contentDescription = description },
    ) {
        if (running) {
            // Queued, nothing begun yet: the ring turns on its own until there is a fraction to show.
            if (progress <= 0.005f) {
                CircularProgressIndicator(
                    strokeWidth = 2.5.dp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(size * 0.44f),
                )
            } else {
                CircularProgressIndicator(
                    progress = { progress },
                    strokeWidth = 2.5.dp,
                    color = MaterialTheme.colorScheme.onSurface,
                    trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
                    modifier = Modifier.size(size * 0.44f),
                )
            }
        } else {
            Icon(
                imageVector = if (done) BitChordIcons.Check else com.music.bitchord.ui.icons.SfIcons.ArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(size * 0.44f),
            )
        }
    }
}

/**
 * Small circular icon-only button — Shuffle and its partner either side of
 * Play, on both the release and the artist page.
 */
@Composable
private fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    haptic: Haptic = Haptic.Tap,
    size: Dp = 50.dp,
    /**
     * False greys the button out and stops it taking taps, for an action the
     * page offers but this user can't take — a guest's Add or Subscribe.
     * Dimmed rather than dropped, so the row keeps its shape.
     */
    enabled: Boolean = true,
) {
    val haptics = rememberHaptics()
    PageGlassButton(
        onClick = {
            haptics.play(haptic)
            onClick()
        },
        shape = CircleShape,
        enabled = enabled,
        modifier = Modifier.size(size),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(size * 0.44f),
        )
    }
}

/** "1.2M subscribers" and "3.4M monthly listeners", off the artist header. */
@Composable
private fun ArtistStatsRow(
    subscriberCountText: String?,
    monthlyListenerCount: String?,
    palette: ArtworkPalette,
) {
    // Stacked and left-aligned with the text under it, since this now sits in
    // the About section rather than across the header.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = ARTIST_CONTENT_GUTTER, end = ARTIST_CONTENT_GUTTER, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        // YouTube's own count text already reads "1.2M subscribers" in full,
        // so only the number is kept and the label re-said in the app's own
        // words — the one way to fit both stats on one line on a narrow
        // screen without either wrapping into two.
        subscriberCountText?.let {
            StatChip(
                icon = Icons.Rounded.Person,
                text = stringResource(R.string.subscribers, it.substringBefore(' ')),
                palette = palette,
            )
        }
        monthlyListenerCount?.let {
            StatChip(
                icon = Icons.Rounded.GraphicEq,
                text = stringResource(R.string.monthly_listeners, it.substringBefore(' ')),
                palette = palette,
            )
        }
    }
}

@Composable
private fun StatChip(icon: ImageVector, text: String, palette: ArtworkPalette) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .lightweightLiquidGlass(
                shape = SquirclePillShape(),
                fallbackColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.6f),
            )
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.onBackgroundVariant,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = palette.onBackgroundVariant,
        )
    }
}

/**
 * YouTube's own editorial note for a release or an artist, collapsed to a
 * few lines with a tap to read the rest — the same "About" block Apple
 * Music and YouTube Music itself show under the header.
 *
 * Whether there's anything to expand is only knowable once the text has
 * been laid out at the collapsed line count, so the "More" toggle is held
 * back until that measurement says the clipped text actually lost
 * something — otherwise a two-line bio would show a toggle with nothing
 * behind it to reveal.
 */
/** "Signed by **Name**" — the artist's name in bold, whatever order the language puts it in. */
@Composable
private fun SignedByCaption(
    name: String,
    palette: ArtworkPalette,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Center,
) {
    val signed = stringResource(R.string.signed_by, name)
    val nameAt = signed.indexOf(name)
    Text(
        text = buildAnnotatedString {
            append(signed)
            if (nameAt >= 0) {
                addStyle(SpanStyle(fontWeight = FontWeight.Bold), nameAt, nameAt + name.length)
            }
        },
        style = MaterialTheme.typography.bodyMedium,
        color = palette.onBackground.copy(alpha = 0.8f),
        textAlign = textAlign,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

/**
 * The handwritten signature with its signed-by line, closing the About section of an artist whose
 * header already carries Apple's title logo.
 */
@Composable
private fun AboutSignature(
    signature: ArtistSignature,
    name: String,
    palette: ArtworkPalette,
    horizontalPadding: Dp,
) {
    val context = LocalPlatformContext.current
    val isSvg = signature.format == "svg"
    val aspect = signature.aspect.coerceIn(0.4f, 6f)
    val request = remember(signature.imageUrl) {
        ImageRequest.Builder(context).data(signature.imageUrl).apply {
            if (isSvg) {
                size(SVG_DECODE_WIDTH, (SVG_DECODE_WIDTH / aspect).roundToInt())
            } else {
                size(coil3.size.Size.ORIGINAL)
                transformations(SignatureInkTransformation)
            }
        }.build()
    }
    var loaded by remember(signature.imageUrl) { mutableStateOf(false) }
    Column(
        modifier = Modifier.entrance("ink", 13, ready = loaded).fillMaxWidth().padding(horizontal = horizontalPadding),
        horizontalAlignment = Alignment.Start,
    ) {
        AsyncImage(
            model = request,
            contentDescription = name,
            contentScale = ContentScale.Fit,
            colorFilter = if (isSvg) ColorFilter.tint(Color.White) else null,
            onState = { if (it is AsyncImagePainter.State.Success) loaded = true },
            modifier = Modifier
                .padding(top = 20.dp, bottom = 6.dp)
                .height(ABOUT_LOGO_HEIGHT)
                .aspectRatio(aspect),
        )
        if (loaded) SignedByCaption(name = name, palette = palette, textAlign = TextAlign.Start)
    }
}

@Composable
private fun AboutSection(
    title: String,
    text: String?,
    palette: ArtworkPalette,
    horizontalPadding: Dp = ABOUT_GUTTER,
    /** Drawn under the text. */
    stats: (@Composable () -> Unit)? = null,
    /** Drawn last, under the stats. */
    footer: (@Composable () -> Unit)? = null,
) {
    var expanded by remember(text) { mutableStateOf(false) }
    var clipped by remember(text) { mutableStateOf(false) }
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.onBackground,
            modifier = Modifier.padding(
                start = horizontalPadding,
                end = horizontalPadding,
                top = 2.dp,
                bottom = 6.dp,
            ),
        )
        if (text != null) Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = palette.onBackgroundVariant,
            maxLines = if (expanded) Int.MAX_VALUE else 2,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { result -> if (!expanded) clipped = result.hasVisualOverflow },
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
                .padding(horizontal = horizontalPadding)
                .let { m -> if (clipped || expanded) m.clickable { expanded = !expanded } else m },
        )
        if (clipped || expanded) {
            Text(
                text = stringResource(if (expanded) R.string.less else R.string.more),
                style = MaterialTheme.typography.labelLarge,
                color = palette.accent,
                modifier = Modifier
                    .padding(horizontal = horizontalPadding, vertical = 4.dp)
                    .clickable { expanded = !expanded },
            )
        }
        if (stats != null) {
            Spacer(Modifier.height(if (text != null) 12.dp else 4.dp))
            stats()
        }
        footer?.invoke()
    }
}

@Composable
private fun SectionHeading(
    title: String,
    palette: ArtworkPalette,
    onShowAll: (() -> Unit)? = null,
    horizontalPadding: Dp = PAGE_GUTTER,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = horizontalPadding,
                end = horizontalPadding,
                top = 10.dp,
                bottom = 8.dp,
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = palette.onBackground,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (onShowAll != null) {
            Text(
                text = stringResource(R.string.show_all),
                style = MaterialTheme.typography.titleSmall,
                color = palette.accent,
                modifier = Modifier
                    .clickable(onClick = onShowAll)
                    .padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
            )
        }
    }
}

/** Compact row used inside the artist song grid; no swipe, to keep the
 *  horizontal pager's gestures unambiguous. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CompactSongRow(
    song: Song,
    palette: ArtworkPalette,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    downloadedTint: Color? = null,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
) {
    // As [SongRow] does: a tick box while songs are being picked.
    val selection = LocalSongSelection.current
    val selecting = selection?.selecting == true
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .longPressMenuClickable(
                onClick = if (selecting) ({ selection?.toggle(song); Unit }) else onClick,
                onLongClick = onLongPress.takeUnless { selecting },
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.trackArtSize(48.dp, song.isVideo)) {
            AsyncImage(
                model = song.edited().artworkAt(ROW_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(7.dp))
                    .thumbnailBorder(RoundedCornerShape(7.dp))
                    .background(palette.elevated),
            )
            if (isCurrent && isPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            ExplicitSongTitle(
                song = song,
                style = MaterialTheme.typography.titleMedium,
                color = if (isCurrent) palette.accent else palette.onBackground,
            )
            Text(
                text = song.edited().artist,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.onBackgroundVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (downloadedTint != null) {
            DownloadedBadge(song, downloadedTint)
        }
        if (selecting) {
            SelectionTick(selection?.isSelected(song) == true, palette)
        } else {
            RowMoreButton(onClick = onLongPress, tint = palette.onBackgroundVariant)
        }
    }
}

/** The tick box a row ends on while songs are being picked. */
@Composable
private fun SelectionTick(selected: Boolean, palette: ArtworkPalette) {
    Spacer(Modifier.width(10.dp))
    Icon(
        imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
        contentDescription = if (selected) stringResource(R.string.selected) else null,
        tint = if (selected) palette.accent else palette.onBackgroundVariant,
        modifier = Modifier.size(22.dp),
    )
}

/**
 * A row under "Suggested" — a track YouTube offers to round the playlist
 * out but that was never added. [onAdd] is the point of the row, so it gets
 * the trailing spot a track already on the playlist spends on "more"; the
 * long-press sheet is still one gesture away for anything else.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SuggestedSongRow(
    song: Song,
    palette: ArtworkPalette,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    onAdd: () -> Unit,
    downloadedTint: Color? = null,
    isCurrent: Boolean = false,
    isPlaying: Boolean = false,
) {
    val selection = LocalSongSelection.current
    val selecting = selection?.selecting == true
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .longPressMenuClickable(
                onClick = if (selecting) ({ selection?.toggle(song); Unit }) else onClick,
                onLongClick = onLongPress.takeUnless { selecting },
                liftPadding = PaddingValues(horizontal = PAGE_GUTTER),
            )
            .padding(horizontal = PAGE_GUTTER, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.trackArtSize(52.dp, song.isVideo)) {
            AsyncImage(
                model = song.edited().artworkAt(ROW_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(8.dp))
                    .thumbnailBorder(RoundedCornerShape(8.dp))
                    .background(palette.elevated),
            )
            if (isCurrent && isPlaying) SearchPlayingBars(Modifier.align(Alignment.Center))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            ExplicitSongTitle(
                song = song,
                style = MaterialTheme.typography.titleMedium,
                color = if (isCurrent) palette.accent else palette.onBackground,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = song.edited().artist,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.onBackgroundVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (downloadedTint != null) {
            DownloadedBadge(song, downloadedTint)
        }
        if (selecting) {
            SelectionTick(selection?.isSelected(song) == true, palette)
        } else {
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(palette.accent.copy(alpha = 0.16f))
                    .clickable(onClick = onAdd),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.add_to_playlist),
                    tint = palette.accent,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/**
 * The newest release on an artist's shelves — an album, or a single or EP that
 * came out after it. Playlists, videos and related artists share these shelves
 * and are skipped: only an `MPRE…` browse id is a release.
 *
 * Newest by the year in the card's subtitle, which is all a shelf item says
 * about when. Ties and releases with no year keep YouTube's own order, which
 * lists albums first.
 */
private fun List<HomeShelf>.topRelease(): ShelfItem? =
    asSequence()
        .flatMap { it.items.asSequence() }
        .filter { it.browseId?.startsWith("MPRE") == true }
        .withIndex()
        .maxWithOrNull(
            compareBy<IndexedValue<ShelfItem>> { it.value.releaseYear() ?: 0 }
                .thenByDescending { it.index },
        )?.value

private val RELEASE_YEAR = Regex("""\b(19|20)\d{2}\b""")

private fun ShelfItem.releaseYear(): Int? =
    RELEASE_YEAR.find(subtitle)?.value?.toIntOrNull()

/** "Recent Single" and "Recent EP" where the card says so, otherwise "Recent Album". */
@androidx.annotation.StringRes
private fun ShelfItem.recentLabel(): Int {
    val kind = subtitle.lowercase()
    return when {
        kind.contains("single") -> R.string.recent_single
        Regex("""\bep\b""").containsMatchIn(kind) -> R.string.recent_ep
        else -> R.string.recent_album
    }
}

/**
 * The artist page's top-release card: sleeve, what it is and when, and its
 * title, in a squircle panel the width of the page.
 *
 * Proportioned off Apple Music's: a 24pt continuous corner, a 96pt sleeve 12pt
 * in from the edge, the text 12pt after it, and a 32pt add button 19pt in
 * from the end. The panel and its button are a light veil with a light
 * hairline, as Apple's containers read slightly white against the page.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TopReleaseCard(
    item: ShelfItem,
    palette: ArtworkPalette,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)?,
    /** Whether the album is in the library; null while that is still being read. */
    saved: Boolean?,
    /** Null hides the button. */
    onToggleSaved: (() -> Unit)?,
) {
    val shape = remember { RoundedCornerShape(TOP_RELEASE_CORNER).continuous() }
    // Concentric with the panel: its corner less the inset the sleeve sits at.
    val coverShape = remember { RoundedCornerShape(TOP_RELEASE_CORNER - TOP_RELEASE_INSET).continuous() }
    val haptics = rememberHaptics()
    val hasButton = onToggleSaved != null && saved != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ARTIST_CONTENT_GUTTER)
            .padding(bottom = 22.dp)
            // A light veil rather than the dark glass: Apple's containers read
            // slightly white against the page, and a dark panel reads as a hole.
            .clip(shape)
            .background(Color.White.copy(alpha = LIGHT_FILL_ALPHA), shape)
            .border(1.dp, Color.White.copy(alpha = TOP_RELEASE_EDGE_ALPHA), shape)
            .clip(shape)
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress)
            .padding(
                start = TOP_RELEASE_INSET,
                top = TOP_RELEASE_INSET,
                bottom = TOP_RELEASE_INSET,
                end = if (hasButton) 19.dp else TOP_RELEASE_INSET,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = item.thumbnailUrl.artworkAt(CARD_ART_PX),
            contentDescription = null,
            modifier = Modifier
                .size(96.dp)
                .clip(coverShape)
                .border(1.dp, Color.White.copy(alpha = TOP_RELEASE_COVER_EDGE_ALPHA), coverShape)
                .background(palette.elevated),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            // The lines either side of the title in the player's secondary
            // treatment, the artist line's: the page's own colour, partly
            // transparent.
            val secondary = palette.onBackground.copy(alpha = TOP_RELEASE_SECONDARY_ALPHA)
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // Faded out at the end of its last line, as the player's title is,
            // and set a little tighter than the scale for when it takes two.
            FadingText(
                text = item.title,
                style = MaterialTheme.typography.titleLarge.copy(
                    lineHeight = TOP_RELEASE_TITLE_LINE_HEIGHT,
                    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
                ),
                color = palette.onBackground,
                maxLines = 2,
            )
            Text(
                text = stringResource(item.recentLabel()),
                style = MaterialTheme.typography.bodyMedium,
                color = secondary,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (onToggleSaved != null && saved != null) {
            Spacer(Modifier.width(10.dp))
            PageGlassButton(
                onClick = {
                    haptics.play(if (saved) Haptic.ToggleOff else Haptic.ToggleOn)
                    onToggleSaved()
                },
                shape = CircleShape,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    imageVector = if (saved) Icons.Rounded.Check else Icons.Rounded.Add,
                    contentDescription = stringResource(
                        if (saved) R.string.remove_from_library else R.string.add_to_library,
                    ),
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
    }
}

/** The top-release panel's continuous corner, and the inset its sleeve sits at. */
private val TOP_RELEASE_CORNER = 24.dp
private val TOP_RELEASE_INSET = 12.dp

/** The panel's secondary lines, at the player's artist line's strength. */
private const val TOP_RELEASE_SECONDARY_ALPHA = 0.55f

/** The panel's title on two lines: a little under titleLarge's natural 24sp. */
private val TOP_RELEASE_TITLE_LINE_HEIGHT = 22.sp

/** The white veil under Apple-style containers. */
private const val LIGHT_FILL_ALPHA = 0.07f

/** Brighter than the default 0.15 hairlines, as on Apple Music's own card. */
private const val TOP_RELEASE_EDGE_ALPHA = 0.10f
private const val TOP_RELEASE_COVER_EDGE_ALPHA = 0.215f

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SectionCard(
    item: ShelfItem,
    palette: ArtworkPalette,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.width(SHELF_CARD_WIDTH),
    onLongPress: (() -> Unit)? = null,
) {
    // An artist's Videos shelf: widescreen, as on the web player.
    if (item.isVideo) {
        VideoShelfCard(
            item = item,
            onClick = onClick,
            onLongPress = onLongPress,
            modifier = modifier,
            titleColor = palette.onBackground,
            subtitleColor = palette.onBackgroundVariant,
            placeholderColor = palette.elevated,
        )
        return
    }
    Column(
        modifier = modifier
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress),
    ) {
        AsyncImage(
            model = item.thumbnailUrl.artworkAt(CARD_ART_PX),
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(10.dp))
                .thumbnailBorder(RoundedCornerShape(10.dp))
                .background(palette.elevated),
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleMedium,
            color = palette.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = item.subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = palette.onBackgroundVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ArtistShelfGridPage(
    shelf: HomeShelf,
    palette: ArtworkPalette,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val gridState = rememberLazyGridState()
    BoxWithConstraints(modifier.fillMaxSize().background(palette.background)) {
        val grid = libraryGrid(maxWidth - PAGE_GUTTER * 2)
        LazyVerticalGrid(
            columns = GridCells.Fixed(grid.columns),
            state = gridState,
            contentPadding = PaddingValues(
                top = topBarContentPadding(),
                bottom = contentPadding.calculateBottomPadding() + 16.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = PAGE_GUTTER),
        ) {
            items(shelf.items, key = { it.browseId ?: it.videoId ?: it.title }) { item ->
                SectionCard(
                    item = item,
                    palette = palette,
                    onClick = { onItemClick(item) },
                    onLongPress = onItemLongPress?.let { { it(item) } },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Splits the one subtitle a browse row hands over — "Album • Travis Scott •
 * 2023", or sometimes just "Travis Scott" — into the credit line and the
 * metadata line the header shows separately.
 *
 * Everything is optional, because every caller supplies a different amount of
 * it: the player knows an album's artist but not its year, search knows both,
 * and a home card frequently knows neither.
 */
@Composable
private fun DetailPage.headerLines(trackCount: Int, playtime: String? = null): Pair<String, String> {
    val parts = subtitle.split("•", "·").map { it.trim() }.filter { it.isNotEmpty() }
    val year = parts.lastOrNull { it.length == 4 && it.all(Char::isDigit) }
    val kind = parts.firstOrNull { it.lowercase(Locale.ROOT) in KIND_WORDS }
    val credit = parts.filter { it != year && it != kind }.joinToString(", ")
    // Title case, "Playlist · 2022 · 10 Tracks · 38 min" — except the
    // playtime, whose "min" and "1h 25m" are units, not words.
    // An artist grouped out of a device folder is a plain track list, not an
    // artist page, but it is still billed as the artist it is.
    val localKind = when {
        LocalGroups.isArtist(browseId) -> stringResource(R.string.artist)
        LocalGroups.isGenre(browseId) -> stringResource(R.string.genre)
        LocalGroups.isDirectory(browseId) -> stringResource(R.string.folder)
        else -> null
    }
    val meta = listOfNotNull(
        (kind ?: localKind ?: type.localizedLabel())?.capitalizeWords(),
        year,
        trackCount.takeIf { it > 0 }?.let {
            pluralStringResource(R.plurals.track_count_plural, it, it).capitalizeWords()
        },
        playtime,
    ).joinToString(" · ")
    return credit to meta
}

/** The glyph on a release page's placeholder sleeve: what kind of thing has no cover. */
private fun DetailPage.placeholderIcon(): ImageVector = deviceFolderIcon(browseId) ?: when {
    LocalGroups.isArtist(browseId) -> Icons.Rounded.Person
    LocalGroups.isGenre(browseId) -> Icons.Rounded.Category
    OfflinePlaylists.isLikedPage(browseId) -> Icons.Rounded.Favorite
    LocalGroups.isDirectory(browseId) -> Icons.Rounded.Folder
    type == BrowseType.ALBUM -> Icons.Rounded.Album
    type == BrowseType.PLAYLIST -> Icons.AutoMirrored.Rounded.QueueMusic
    else -> BitChordIcons.MusicNote
}

/** "10 tracks" → "10 Tracks", "playlist" → "Playlist". */
private fun String.capitalizeWords(): String =
    split(' ').joinToString(" ") { word ->
        word.replaceFirstChar { it.titlecase(Locale.getDefault()) }
    }

/** Subtitle words that name what a page *is* rather than who made it. */
private val KIND_WORDS = setOf(
    "album", "single", "ep", "playlist", "artist", "podcast", "episode", "song", "video",
)

@Composable
private fun BrowseType.localizedLabel(): String? = when (this) {
        BrowseType.ALBUM -> stringResource(R.string.album)
        BrowseType.PLAYLIST -> stringResource(R.string.playlist)
        BrowseType.ARTIST -> stringResource(R.string.artist)
        BrowseType.OTHER -> null
    }

/**
 * How long the page plays for — "41 min", "1h 25m" — summed over the rows
 * on it, or null when none of them carry a duration. A playlist still filling
 * in counts up with it, so the figure is never ahead of the list it sits over.
 */
@Composable
private fun List<Song>.playtime(): String? {
    val minutes = sumOf { it.durationMillis() } / 60_000
    return when {
        minutes <= 0 -> null
        minutes < 60 -> stringResource(R.string.minutes_short, minutes.toInt())
        else -> stringResource(R.string.hours_minutes_short, (minutes / 60).toInt(), (minutes % 60).toInt())
    }
}


/**
 * A generated list's cover on its page: the same finished video its card on Home plays, not the scene drawn live,
 * and, as it plays, a 64 px copy of its frame handed to [onFrame]: the page's colour and the blur its cover
 * dissolves into are read from this copy, so they belong to the playlist's cover and not to any one album inside it.
 * Until the video exists (a list opened before Home has filmed it) the cover is held still, on a layer that is read
 * the same way.
 */
@Composable
private fun CapturedMixCover(
    pageId: String,
    kind: com.music.bitchord.data.model.TopPickKind,
    images: List<String>,
    label: String,
    modifier: Modifier,
    onFrame: (ImageBitmap) -> Unit,
    bottomFade: Float = 0f,
) {
    // Opened from its tall card, the page goes on with that card's picture, and shows the square of it that has the scene.
    val shift = remember(pageId) { com.music.bitchord.ui.components.CoverTravel.tallCover(pageId) }
    val square = shift == null
    val placed = if (shift == null) Modifier.fillMaxSize() else Modifier.layout { measurable, constraints ->
        val w = constraints.maxWidth
        val placeable = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(w, (w * com.music.bitchord.ui.screens.MIX_CARD_HEIGHT).roundToInt()))
        layout(w, constraints.maxHeight) { placeable.place(0, -(w * shift).roundToInt()) }
    }
    val url = if (com.music.bitchord.ui.screens.mixCoverPeriodMs(kind) > 0 && com.music.bitchord.ui.screens.LocalArtworkImages.current) {
        com.music.bitchord.ui.screens.LocalMixCoverVideos.current.urlFor(kind, images, label, page = square)
    } else null
    val current by androidx.compose.runtime.rememberUpdatedState(onFrame)
    if (url != null) {
        val canvas = remember(url) { CanvasArtwork(url = url) }
        val poster = com.music.bitchord.ui.screens.rememberMixCoverPoster(url)
        val motion = LocalCoverMotion.current
        // The page's colours come from the video's first frame, once it has been read.
        LaunchedEffect(poster) {
            poster?.let {
                val small = android.graphics.Bitmap.createScaledBitmap(it.asAndroidBitmap().sleeveSquare(shift), FOLDER_MESH_PX, FOLDER_MESH_PX, true)
                current(small.asImageBitmap())
            }
        }
        // While the video is drawing the still is gone: under a cover that turns, it would show through as a faded copy. It is
        // back the moment the video is not, which a surface or a decoder taken away can do at any time.
        var videoShowing by remember(url) { mutableStateOf(false) }
        // The video plays all through a flight, from where the card's was; the card is carried over it until it shows.
        DisposableEffect(pageId, url) {
            com.music.bitchord.ui.components.CoverTravel.reportPageVideo(pageId, false)
            onDispose { com.music.bitchord.ui.components.CoverTravel.reportPageVideo(pageId, null) }
        }
        // Whole at the card, as the still is. In steps: each one is a new effect on the video's view.
        val foot by remember(motion) { androidx.compose.runtime.derivedStateOf { (motion.foot() * 20f).roundToInt() / 20f } }
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val side = constraints.maxWidth.toFloat()
            // A tall picture is whole at the card, and ends where the square does once in place.
            val fadeEnd = if (shift == null) side else {
                val tall = side * com.music.bitchord.ui.screens.MIX_CARD_HEIGHT
                tall + (side * (1f + shift) - tall) * foot
            }
            val fade = if (fadeEnd > 0f) bottomFade * side * (foot * 2f).coerceAtMost(1f) / fadeEnd else 0f
            if (!videoShowing) {
                if (poster != null) {
                    Box(modifier) { androidx.compose.foundation.Image(poster, null, placed, contentScale = ContentScale.Crop) }
                } else {
                    Box(modifier) { com.music.bitchord.ui.screens.TravellingScene(kind, images, label, page = square, modifier = placed) }
                }
            }
            CanvasArtworkPlayer(
                canvas = canvas,
                isPlaying = true,
                modifier = placed,
                revealInstantly = true,
                bottomFade = fade,
                bottomFadeEndPx = fadeEnd.takeIf { bottomFade > 0f },
                offerPosition = { com.music.bitchord.ui.components.CoverTravel.offerPageHead(pageId, it) },
                syncTo = {
                    com.music.bitchord.ui.components.CoverTravel.startFromCard(pageId, com.music.bitchord.ui.screens.mixCoverPeriodMs(kind))
                },
                onCoverChanged = {
                    videoShowing = it >= 0.99f
                    com.music.bitchord.ui.components.CoverTravel.reportPageVideo(pageId, videoShowing)
                },
            )
        }
        return
    }
    // No video yet: the cover held still, read into a picture that travels and that the page's colours come from.
    Box(modifier) { com.music.bitchord.ui.screens.TravellingScene(kind, images, label, page = square, modifier = placed) {
        runCatching {
            val soft = it.asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false)
            current(android.graphics.Bitmap.createScaledBitmap(soft.sleeveSquare(shift), FOLDER_MESH_PX, FOLDER_MESH_PX, true).asImageBitmap())
        }
    } }
}

/** The square of a tall card's picture that its page shows; any other picture as it is. */
private fun android.graphics.Bitmap.sleeveSquare(shift: Float?): android.graphics.Bitmap {
    if (shift == null || height <= width) return this
    return android.graphics.Bitmap.createBitmap(this, 0, (width * shift).roundToInt().coerceIn(0, height - width), width, width)
}

/**
 * A cover's small copy with every row made the colour of its bottom one. The page carries a cover's colours on below it,
 * and a still frame hung up there shows through where the cover dissolves — a copy of a cover that is turning.
 */
private fun flatBottomRow(frame: ImageBitmap): ImageBitmap {
    val source = frame.asAndroidBitmap()
    val rows = 4.coerceAtMost(source.height)
    val width = source.width
    val pixels = IntArray(width * rows)
    source.getPixels(pixels, 0, width, 0, source.height - rows, width, rows)
    var r = 0L; var g = 0L; var b = 0L
    for (px in pixels) { r += android.graphics.Color.red(px); g += android.graphics.Color.green(px); b += android.graphics.Color.blue(px) }
    val n = pixels.size.coerceAtLeast(1)
    val flat = android.graphics.Color.rgb((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
    val out = android.graphics.Bitmap.createBitmap(source.width, source.height, android.graphics.Bitmap.Config.ARGB_8888)
    out.eraseColor(flat)
    return out.asImageBitmap()
}

/** The colours a page takes from a cover's small copy: what it is mostly made of, and its liveliest note. */
private fun coverKeyColors(frame: ImageBitmap): ArtworkKeyColors {
    val bitmap = frame.asAndroidBitmap()
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    var r = 0L; var g = 0L; var b = 0L
    var best = 0f
    var accent = Color.White
    val hsv = FloatArray(3)
    for (px in pixels) {
        r += android.graphics.Color.red(px); g += android.graphics.Color.green(px); b += android.graphics.Color.blue(px)
        android.graphics.Color.colorToHSV(px, hsv)
        val score = hsv[1] * hsv[2]
        if (score > best) { best = score; accent = Color(px) }
    }
    val n = pixels.size.coerceAtLeast(1)
    return ArtworkKeyColors(background = Color((r / n).toInt(), (g / n).toInt(), (b / n).toInt()), accent = accent)
}
