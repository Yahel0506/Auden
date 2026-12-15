package com.music.bitchord.ui.screens

import com.music.bitchord.sharedui.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloat
import com.music.bitchord.ui.components.cardCoverSharedElement
import com.music.bitchord.sharedui.resources.library_search
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import com.music.bitchord.ui.components.longPressMenuClickable
import com.music.bitchord.ui.components.thumbnailBorder
import coil3.compose.AsyncImage
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.data.model.CARD_ART_PX
import androidx.compose.foundation.shape.RoundedCornerShape
import com.music.bitchord.ui.components.contextClick
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import androidx.compose.foundation.Image
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import com.music.bitchord.ui.components.ShelfRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.music.bitchord.ui.components.accentColor
import com.music.bitchord.ui.components.NowPlayingBars
import com.music.bitchord.ui.components.LocalNowPlayingList
import com.music.bitchord.ui.components.LocalMarkNowPlaying
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.YtMusicRepository
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.LibraryPage
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.settings.LibraryViewType
import com.music.bitchord.data.model.TopPick
import com.music.bitchord.data.model.UiState
import com.music.bitchord.data.settings.LibrarySort
import com.music.bitchord.ui.AppUi
import com.music.bitchord.ui.icons.BitChordIcons
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInWindow
import com.music.bitchord.ui.components.LIBRARY_GRID_SPACING
import com.music.bitchord.ui.components.MessageState
import com.music.bitchord.ui.components.PAGE_GUTTER
import com.music.bitchord.ui.components.TAB_TITLE_GAP
import com.music.bitchord.ui.components.TAB_TITLE_END_RESERVE
import com.music.bitchord.ui.components.TAB_TITLE_ROW_HEIGHT
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import com.music.bitchord.ui.components.PullToRefresh
import com.music.bitchord.ui.components.SHELF_CARD_WIDTH
import com.music.bitchord.ui.components.libraryGrid
import com.music.bitchord.ui.components.librarySkeleton

/**
 * The signed-in library: the saved collections, as shelves of cards.
 *
 * Deliberately only the collections. This page used to end with two runs of
 * track rows — "Liked Music" and "Songs" — which are two overlapping answers
 * to the same question and read as one list that couldn't make up its mind: a
 * track that stopped being liked didn't leave the page, it moved down it, into
 * a section most people had taken for more of the same. Liked Music is a
 * playlist, and it is reached the way every other playlist here is, by opening
 * its card.
 *
 * The liked list is still fetched — it is what the rest of the app reads a
 * track's rating off (see MainViewModel's `likeStatuses`); it just isn't a
 * second place to browse it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    signedIn: Boolean,
    state: UiState<LibraryPage>,
    listState: LazyListState,
    onShelfItemClick: (ShelfItem) -> Unit,
    onShelfItemLongPress: (ShelfItem) -> Unit,
    /**
     * A shelf's "Show all" — every shelf's row here stops at five cards (see
     * [LibraryGridShelf]), so this is the only way to reach whatever didn't
     * fit.
     */
    onShowAll: (HomeShelf) -> Unit,
    /** The Statistics banner at the very top: Replay's headline, or nothing while there is no listening to show. */
    replay: @Composable () -> Unit = {},
    /** False leaves the banner's place out altogether — not an empty one, whose room would double the gap. */
    showReplay: Boolean = true,
    /** The links the sections mode has unticked: not drawn at rest. */
    hiddenLinks: Set<String> = emptySet(),
    onToggleLink: (String) -> Unit = {},
    /** The links' ids, in the order they were left in. */
    onReorderLinks: (List<String>) -> Unit = {},
    /** Takes a list out of the pinned ones. */
    onUnpin: (String) -> Unit = {},
    /** The grid under the sections: what [recentsMode] says it shows, already in its order. */
    recents: List<ShelfItem> = emptyList(),
    /** What the grid under the sections shows; see [LibraryRecentsMode]. */
    recentsMode: LibraryRecentsMode = LibraryRecentsMode.RECENTS,
    /**
     * Picks what the grid shows, from its title while the sections are edited. Null leaves the grid as it is,
     * hidden while editing, as on a build that offers no choice.
     */
    onRecentsModeChange: ((LibraryRecentsMode) -> Unit)? = null,
    /** Current Top Picks, used to draw their existing cover art in Recents. */
    topPicks: List<TopPick> = emptyList(),
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    pullState: PullToRefreshState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues,
    /**
     * The device's folders — downloads, local files, the remote libraries this
     * build supports — drawn as a list under the Replay cards. Built by the
     * app, since which of those exist is the platform's business.
     */
    links: List<LibraryLink>,
    /**
     * The "On device" shelf under that list: the releases kept on this device
     * whole. Left off the page entirely while there are none.
     */
    deviceItems: List<ShelfItem>,
    /** Lists that can be pinned though they have no card of their own on the page — the Downloads list, a row of its own. */
    pinnableLists: List<ShelfItem> = emptyList(),
    /**
     * The Spotify account's playlists as a row of their own, after the account's own playlists. Left off the page
     * while there are none; its title opens the Spotify page ([onOpenSpotify]).
     */
    spotifyTitle: String = "",
    spotifyPlaylists: List<ShelfItem> = emptyList(),
    onOpenSpotify: (() -> Unit)? = null,
    /** The big "Library" heading; the desktop's pages carry none. */
    showTitle: Boolean = true,
) {
    val pinnedPlaylists by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val editing = LibraryEditing.mode
    // Editing the sections holds the page still (a drag moves a section, not the page): it is brought to its top first,
    // or whoever opened it from further down would be left stuck there.
    androidx.compose.runtime.LaunchedEffect(editing) {
        if (editing == LibraryEditMode.SECTIONS) listState.animateScrollToItem(0)
    }
    // Leaving the page leaves the editing.
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { LibraryEditing.mode = LibraryEditMode.NONE } }
    val onDevice = stringResource(Res.string.on_device)
    val ytMusicTitle = stringResource(Res.string.library_yt_music)
    // The recents are a grid of up to a dozen covers, some of them scenes, below the folders: the page opens with what is
    // at its head first, and the covers follow two at a time, a few frames apart, so no single frame has to compose them all.
    var recentsShown by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val recentsWanted = recents.size
    androidx.compose.runtime.LaunchedEffect(recentsWanted) {
        if (recentsShown == 0) kotlinx.coroutines.delay(250)
        while (recentsShown < recentsWanted) {
            recentsShown = minOf(recentsShown + 2, recentsWanted)
            kotlinx.coroutines.delay(60)
        }
        recentsShown = recentsWanted
    }
    CompositionLocalProvider(
        LocalMarkNowPlaying provides true,
        com.music.bitchord.ui.components.LocalRoundArtists provides true,
    ) {
    PullToRefresh(
        refreshing = refreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = modifier,
        topInset = contentPadding.calculateTopPadding(),
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
            // Editing the sections holds the page still, so dragging a row moves the row and not the page.
            userScrollEnabled = editing != LibraryEditMode.SECTIONS,
        ) {
            if (showTitle) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = TAB_TITLE_GAP)
                            .height(TAB_TITLE_ROW_HEIGHT)
                            .padding(start = PAGE_GUTTER, end = TAB_TITLE_END_RESERVE),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(
                            text = stringResource(Res.string.library),
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (showReplay && editing == LibraryEditMode.NONE) item(key = "replay") { Column(Modifier.padding(top = 8.dp, bottom = 10.dp)) { replay() } }
            // Pinned lists only, at most six, centred when they do not fill a row of three.
            val shelves = (state as? UiState.Success)?.data?.shelves.orEmpty()
            val everyList = deviceItems + pinnableLists + shelves.flatMap { it.items } + spotifyPlaylists
            val pinnedItems = pinnedPlaylists.mapNotNull { id -> everyList.firstOrNull { it.browseId == id } }.take(PINNED_MAX_ITEMS)
            // Editing the sections, the pinned lists step aside — closing up and fading, and opening again after.
            if (pinnedItems.isNotEmpty()) {
                item(key = "pinned") {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = editing != LibraryEditMode.SECTIONS,
                        enter = androidx.compose.animation.expandVertically(spring(dampingRatio = 0.9f, stiffness = 380f)) +
                            androidx.compose.animation.fadeIn(),
                        exit = androidx.compose.animation.shrinkVertically(spring(dampingRatio = 0.9f, stiffness = 380f)) +
                            androidx.compose.animation.fadeOut(),
                    ) {
                        PinnedGrid(
                            items = pinnedItems,
                            onItemClick = if (editing == LibraryEditMode.PINNED) ({ _ -> }) else onShelfItemClick,
                            onItemLongPress = if (editing == LibraryEditMode.PINNED) ({ _ -> }) else onShelfItemLongPress,
                            editing = editing == LibraryEditMode.PINNED,
                            onUnpin = onUnpin,
                        )
                    }
                }
            }
            val shownLinks = links.filter { it.id !in hiddenLinks }
            if (shownLinks.isNotEmpty() || editing == LibraryEditMode.SECTIONS) {
                item(key = "links") {
                    // The sections extend where they stand: every one there is, the unticked among them, opens out of
                    // the list that was there.
                    Column(Modifier.animateContentSize(spring(dampingRatio = 0.9f, stiffness = 380f))) {
                        if (editing == LibraryEditMode.SECTIONS) {
                            SectionsEditor(links = links, hidden = hiddenLinks, onToggle = onToggleLink, onReorder = onReorderLinks)
                        } else {
                            LibraryLinkList(links = shownLinks, onClick = onShelfItemClick)
                        }
                    }
                }
            }
            // What was played lately, as the cards of the lists they were played from — their own cover and name where the
            // Library knows them — in two columns.
            val recentCards = recents.take(recentsShown).map { r -> everyList.firstOrNull { it.browseId == r.browseId } ?: r }
            // Editing the sections, the grid stays — empty too, so a choice that left it empty can be taken back — and
            // its title becomes the choice of what it shows.
            val choosingRecents = editing == LibraryEditMode.SECTIONS && onRecentsModeChange != null
            if ((recents.isNotEmpty() && editing == LibraryEditMode.NONE) || choosingRecents) {
                item(key = "recents") {
                    MyListsGrid(
                        title = recentsMode.label(),
                        items = recentCards,
                        total = recents.size,
                        topPicks = topPicks,
                        // A card is not opened from under the editing, as the pinned lists are not.
                        onItemClick = if (choosingRecents) ({ _ -> }) else onShelfItemClick,
                        onItemLongPress = if (choosingRecents) ({ _ -> }) else onShelfItemLongPress,
                        header = {
                            RecentsHeader(
                                mode = recentsMode,
                                choosing = choosingRecents,
                                onChoose = { onRecentsModeChange?.invoke(it) },
                            )
                        },
                    )
                }
            }
            if (!signedIn) {
                item {
                    MessageState(
                        message = stringResource(Res.string.library_sign_in_description),
                        actionLabel = stringResource(Res.string.sign_in),
                        onAction = onSignIn,
                    )
                }
                return@LazyColumn
            }
            when (state) {
                is UiState.Loading -> librarySkeleton()
                is UiState.Error -> item {
                    MessageState(state.message, actionLabel = stringResource(Res.string.retry), onAction = onRetry)
                }
                is UiState.Success -> {
                    // A fresh account has no Playlists shelf at all, and that
                    // is exactly the account most in need of the button that
                    // makes one — so the row is drawn either way, empty but
                    // for the tile that creates the first playlist.
                    // The playlists have a row of their own among the sections, and Spotify's too; the page is recents.
                    shelves.filter { it.title !in OTHER_SHELVES && it.title != PLAYLISTS }.forEach { shelf ->
                        item(key = "shelf:${shelf.title}") {
                            LibraryGridShelf(
                                shelf = shelf,
                                onItemClick = onShelfItemClick,
                                onItemLongPress = onShelfItemLongPress,
                                onShowAll = { onShowAll(shelf) },
                            )
                        }
                    }
                }
            }
        }
    }
    }
}

/** One of the Library's folder rows: the page [item] opens, behind [icon]. */
/** [logo], when set, is drawn in place of [icon] — a service's own mark. */
data class LibraryLink(
    val item: ShelfItem,
    val icon: ImageVector,
    /** What the link is called in what is kept of the order and of what is hidden. */
    val id: String = item.browseId ?: item.title,
    val logo: DrawableResource? = null,
    /** Set, it runs instead of opening [item]'s page. */
    val onClick: (() -> Unit)? = null,
)

/**
 * The folders as a plain list — icon, name, chevron, hairlines between — the
 * way a music app's library has always opened, rather than as cards that all
 * look alike because none of them has artwork.
 */
@Composable
private fun LibraryLinkList(links: List<LibraryLink>, onClick: (ShelfItem) -> Unit) {
    Column(Modifier.padding(top = 0.dp, bottom = 14.dp)) {
        links.forEachIndexed { index, link ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 49.dp)
                    .clickable { link.onClick?.invoke() ?: onClick(link.item) }
                    .padding(horizontal = PAGE_GUTTER, vertical = 2.dp),
            ) {
                if (link.logo != null) {
                    // A mark, not a glyph: white on dark, black on light, with
                    // its cut-outs left clear.
                    Icon(
                        painter = painterResource(link.logo),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(LINK_ICON_SIZE),
                    )
                } else {
                    Icon(
                        imageVector = link.icon,
                        contentDescription = null,
                        tint = accentColor(),
                        modifier = Modifier.size(LINK_ICON_SIZE),
                    )
                }
                Spacer(Modifier.width(LINK_ICON_GAP))
                val nowPlaying = LocalNowPlayingList.current
                val onAir = nowPlaying.matches(link.item.browseId)
                // The name and, when this folder is playing, its bars take the room the chevron leaves, so the
                // chevrons stay in one column.
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = link.item.title,
                        style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                        color = if (onAir) accentColor() else MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (onAir) {
                        Spacer(Modifier.width(8.dp))
                        NowPlayingBars(playing = nowPlaying.playing, color = accentColor())
                    }
                }
                Icon(
                    imageVector = BitChordIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .6f),
                    modifier = Modifier.size(20.dp),
                )
            }
            if (index < links.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = PAGE_GUTTER + LINK_ICON_SIZE + LINK_ICON_GAP, end = PAGE_GUTTER),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}

/** The blue every row's icon is drawn in. */
private val LINK_ICON_SIZE = 22.dp
private val LINK_ICON_GAP = 14.dp

/**
 * The one shelf on this page that can be written to: it leads with the tile
 * that creates a playlist, and holding a card gets rename and delete on top of
 * the queue actions every other shelf's menu offers.
 */
@Composable
private fun PlaylistShelf(
    shelf: HomeShelf,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onShowAll: () -> Unit,
    pinnedPlaylists: List<String> = emptyList(),
) {
    LibraryGridShelf(
        shelf = shelf,
        onItemClick = onItemClick,
        onItemLongPress = onItemLongPress,
        onShowAll = onShowAll,
        pinnedPlaylists = pinnedPlaylists,
    )
}

/** A Library shelf's preview row never swipes past this many cards. */
private const val LIBRARY_ROW_MAX_ITEMS = 5

/**
 * A Library shelf: a sideways-scrolling row of [SHELF_CARD_WIDTH] cards, the
 * same as every other shelf, but stopped at [LIBRARY_ROW_MAX_ITEMS] rather
 * than left to run the shelf's whole length — with a "Show all" beside the
 * title whenever there's more than that, opening the rest as a
 * vertically-scrolling grid instead. See [LibraryGridPage].
 *
 * [leadingCard], if given, occupies the first slot and counts against that
 * cap — see [PlaylistShelf].
 */
@Composable
internal fun LibraryGridShelf(
    shelf: HomeShelf,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onShowAll: () -> Unit,
    leadingCard: (@Composable () -> Unit)? = null,
    pinnedPlaylists: List<String> = emptyList(),
    /** A row of larger cards, like the one for what is on this device. */
    cardWidth: androidx.compose.ui.unit.Dp = SHELF_CARD_WIDTH,
    /** How many cards the row shows before a "Show all"; every playlist of the Spotify row is on it. */
    maxItems: Int = LIBRARY_ROW_MAX_ITEMS,
    onTitleClick: (() -> Unit)? = null,
) {
    val leadingCount = if (leadingCard != null) 1 else 0
    val visibleItems = shelf.items.take((maxItems - leadingCount).coerceAtLeast(0))
    Column(Modifier.padding(bottom = 26.dp)) {
        SectionHeader(
            title = shelf.title,
            subtitle = shelf.subtitle,
            onShowAll = onShowAll.takeIf { shelf.items.size + leadingCount > maxItems },
            onTitleClick = onTitleClick,
        )
        ShelfRow(
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
        ) {
            leadingCard?.let { card -> item(key = "leading") { card() } }
            items(visibleItems) { item ->
                ShelfCard(
                    coverSection = shelf.title,
                    item = item,
                    onClick = { onItemClick(item) },
                    onLongPress = { onItemLongPress(item) },
                    modifier = Modifier.width(cardWidth),
                    isPinned = item.browseId != null && item.browseId in pinnedPlaylists,
                )
            }
        }
    }
}

/**
 * Everything a Library shelf's "Show all" opens onto — the same cards, at the
 * same [libraryGrid] width, run down the screen instead of stopping at one row.
 */
@Composable
fun LibraryGridPage(
    shelf: HomeShelf,
    gridState: LazyGridState,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    // Re-read live rather than trusting [shelf] to already be sorted: this page
    // is opened from a snapshot (see `AppRoute.LibraryShowAll`), and a
    // pin toggled from this page's own long-press menu must move the card
    // immediately rather than waiting for the row underneath to be revisited.
    val pinnedPlaylists by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val librarySort by AppUi.host.librarySort.collectAsStateWithLifecycle()
    // Pinning wins over the default order, but an explicit sort is a stronger,
    // more deliberate signal than a pin and is left to reorder the whole grid,
    // pinned cards included.
    val sortedShelf = shelf.pinnedFirst(pinnedPlaylists).sortedForLibrary(librarySort)
    BoxWithConstraints(modifier.fillMaxSize()) {
        val grid = libraryGrid(maxWidth - PAGE_GUTTER * 2)
        LazyVerticalGrid(
            columns = GridCells.Fixed(grid.columns),
            state = gridState,
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.padding(horizontal = PAGE_GUTTER),
        ) {
            items(sortedShelf.items, key = { it.browseId ?: it.title }) { item ->
                ShelfCard(
                    coverSection = "grid",
                    item = item,
                    onClick = { onItemClick(item) },
                    onLongPress = { onItemLongPress(item) },
                    modifier = Modifier.fillMaxWidth(),
                    isPinned = item.browseId != null && item.browseId in pinnedPlaylists,
                )
            }
        }
    }
}

/**
 * A Library section — as a list (the cover at the start, the name, a chevron) or, when [viewType] is
 * [LibraryViewType.GRID], as the cards of "Show all" — under its heading and a search field. Newest first, whatever
 * the source of each (the library is Auden's own, so no row carries a mark of where it came from); a star marks the
 * pinned ones.
 */
@Composable
fun LibraryListPage(
    shelf: HomeShelf,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    /** Said under the search when the section holds nothing yet; null says nothing. */
    emptyMessage: String? = null,
    viewType: LibraryViewType = LibraryViewType.LIST,
) {
    val pinnedPlaylists by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val librarySort by AppUi.host.librarySort.collectAsStateWithLifecycle()
    var query by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf("") }
    val sorted = shelf.pinnedFirst(pinnedPlaylists).sortedForLibrary(librarySort)
    val shown = sorted.items.filter { query.isBlank() || it.title.contains(query.trim(), ignoreCase = true) }
    val titleRow: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = TAB_TITLE_GAP)
                .height(TAB_TITLE_ROW_HEIGHT)
                .padding(start = PAGE_GUTTER, end = TAB_TITLE_END_RESERVE),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(
                text = shelf.title,
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    val searchRow: @Composable () -> Unit = {
        com.music.bitchord.ui.components.SearchField(
            query = query,
            onQueryChange = { query = it },
            onSubmit = {},
            placeholder = stringResource(Res.string.library_search),
            modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
        )
    }
    val emptyRow: @Composable () -> Unit = {
        Text(
            text = emptyMessage.orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 18.dp),
        )
    }
    CompositionLocalProvider(
        LocalMarkNowPlaying provides true,
        com.music.bitchord.ui.components.LocalRoundArtists provides true,
    ) {
        if (viewType == LibraryViewType.GRID) {
            BoxWithConstraints(modifier.fillMaxSize()) {
                val grid = libraryGrid(maxWidth - PAGE_GUTTER * 2)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(grid.columns),
                    contentPadding = contentPadding,
                    horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    item(key = "title", span = { GridItemSpan(maxLineSpan) }) { titleRow() }
                    item(key = "search", span = { GridItemSpan(maxLineSpan) }) { searchRow() }
                    if (shelf.items.isEmpty() && emptyMessage != null) {
                        item(key = "empty", span = { GridItemSpan(maxLineSpan) }) { emptyRow() }
                    }
                    items(shown, key = { it.browseId ?: it.title }) { item ->
                        ShelfCard(
                            coverSection = "grid",
                            item = item,
                            onClick = { onItemClick(item) },
                            onLongPress = { onItemLongPress(item) },
                            modifier = Modifier.padding(horizontal = PAGE_GUTTER / 2).fillMaxWidth(),
                            isPinned = item.browseId != null && item.browseId in pinnedPlaylists,
                        )
                    }
                }
            }
        } else {
            LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = contentPadding) {
                item(key = "title") { titleRow() }
                item(key = "search") { searchRow() }
                if (shelf.items.isEmpty() && emptyMessage != null) {
                    item(key = "empty") { emptyRow() }
                }
                items(shown, key = { it.browseId ?: it.title }) { item ->
                    LibraryListRow(
                        item = item,
                        pinned = item.browseId != null && item.browseId in pinnedPlaylists,
                        onClick = { onItemClick(item) },
                        onLongPress = { onItemLongPress(item) },
                    )
                }
            }
        }
    }
}

/** One row of a section: the cover, the name and the mark of its source, a chevron, and a line under it. */
@Composable
private fun LibraryListRow(
    item: ShelfItem,
    pinned: Boolean,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
) {
    val coverToken = com.music.bitchord.ui.components.rememberCoverToken()
    val nowPlaying = LocalNowPlayingList.current
    val onAir = LocalMarkNowPlaying.current && nowPlaying.matches(item.browseId)
    // An artist is their own picture in a circle, whatever else is on the page.
    val shape = if (com.music.bitchord.ui.components.LocalRoundArtists.current && (item.isArtist || com.music.bitchord.ui.components.isArtistBrowseId(item.browseId))) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(8.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .pointerInput(coverToken) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    item.browseId?.let { com.music.bitchord.ui.components.CoverTransitionTarget.key = com.music.bitchord.ui.components.cardCoverKey(it, "list") }
                }
            }
            .longPressMenuClickable(
                onClick = {
                    item.browseId?.let { com.music.bitchord.ui.components.CoverTransitionTarget.key = com.music.bitchord.ui.components.cardCoverKey(it, "list") }
                    onClick()
                },
                onLongClick = onLongPress,
            )
            .contextClick(onLongPress),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The pinned ones carry a star in the margin.
            Box(Modifier.width(PAGE_GUTTER), contentAlignment = Alignment.Center) {
                if (pinned) {
                    Text("★", color = accentColor(), fontSize = 11.sp)
                }
            }
            Box(
                Modifier
                    .cardCoverSharedElement(item.browseId, "list", coverToken)
                    .size(LIST_COVER_SIZE)
                    .clip(shape)
                    .thumbnailBorder(shape)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
            ) {
                if (com.music.bitchord.ui.components.folderCoverStyle(item.browseId) != null) {
                    com.music.bitchord.ui.components.FolderCover(item.browseId, Modifier.fillMaxSize())
                } else {
                    AsyncImage(
                        model = item.thumbnailUrl.artworkAt(CARD_ART_PX),
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            Spacer(Modifier.width(LIST_COVER_GAP))
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp),
                    color = if (onAir) accentColor() else MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (onAir) {
                    Spacer(Modifier.width(8.dp))
                    NowPlayingBars(playing = nowPlaying.playing, color = accentColor())
                }
            }
            Icon(
                imageVector = BitChordIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .6f),
                modifier = Modifier.padding(horizontal = PAGE_GUTTER).size(20.dp),
            )
        }
        HorizontalDivider(
            modifier = Modifier.padding(start = PAGE_GUTTER + LIST_COVER_SIZE + LIST_COVER_GAP, end = PAGE_GUTTER),
            thickness = 0.5.dp,
            color = MaterialTheme.colorScheme.outline,
        )
    }
}

private val LIST_COVER_SIZE = 64.dp
private val LIST_COVER_GAP = 14.dp

/**
 * Moves whichever of this shelf's cards are in [pinned] to the front, in the
 * order they were pinned, leaving everything else in its existing order behind
 * them.
 *
 * A no-op on any shelf that isn't Playlists: [pinned] only ever holds playlist
 * browse ids, so an album or artist shelf never has a card that matches.
 */
private fun HomeShelf.pinnedFirst(pinned: List<String>): HomeShelf {
    if (pinned.isEmpty()) return this
    val byId = items.filter { it.browseId != null }.associateBy { it.browseId }
    val pinnedItems = pinned.mapNotNull { byId[it] }
    if (pinnedItems.isEmpty()) return this
    val pinnedSet = pinnedItems.toSet()
    return copy(items = pinnedItems + items.filter { it !in pinnedSet })
}

/**
 * A card's title is all a Library shelf carries, so [LibrarySort.DEFAULT] is
 * the only option that isn't alphabetical — everything else sorts on it.
 */
private fun HomeShelf.sortedForLibrary(sort: LibrarySort): HomeShelf = when (sort) {
    LibrarySort.DEFAULT -> this
    LibrarySort.TITLE_ASC -> copy(items = items.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }))
    LibrarySort.TITLE_DESC -> copy(
        items = items.sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title }),
    )
}

/** The library feed whose cards are the account's own — see [PlaylistShelf]. */
private const val PLAYLISTS = YtMusicRepository.PLAYLISTS_SHELF

/** The grid under the heading never runs past two rows of three, like Apple Music's pinned lists. */
private const val PINNED_MAX_ITEMS = 6
private const val PINNED_COLUMNS = 3

/** Shelves reached through the "Other" row instead of drawn on the Library page. */
val OTHER_SHELVES = setOf("Artists", "Albums", "Podcasts", "Subscriptions")

@Composable
private fun PinnedGrid(
    items: List<ShelfItem>,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    editing: Boolean = false,
    onUnpin: (String) -> Unit = {},
) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = PAGE_GUTTER).padding(top = 4.dp, bottom = 20.dp)) {
        val cardWidth = (maxWidth - LIBRARY_GRID_SPACING * (PINNED_COLUMNS - 1)) / PINNED_COLUMNS
        Column(verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxWidth()) {
            items.chunked(PINNED_COLUMNS).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING, Alignment.CenterHorizontally),
                ) {
                    rowItems.forEach { item ->
                        // Editing: each card shakes, turning a little to either side, each at a pace of its own.
                        val shake = if (editing) {
                            val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "pinnedShake")
                            val seed = kotlin.math.abs(item.browseId.hashCode()) % 5
                            transition.animateFloat(
                                initialValue = -1.6f,
                                targetValue = 1.6f,
                                animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                                    animation = androidx.compose.animation.core.tween(
                                        durationMillis = 110 + seed * 9,
                                        easing = androidx.compose.animation.core.LinearEasing,
                                    ),
                                    repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
                                ),
                                label = "pinnedShakeAngle",
                            ).value
                        } else {
                            0f
                        }
                        Box(Modifier.width(cardWidth).graphicsLayer { rotationZ = shake }) {
                            ShelfCard(
                                coverSection = "pinned",
                                centerTitle = true,
                                item = item,
                                onClick = { onItemClick(item) },
                                onLongPress = { onItemLongPress(item) },
                                modifier = Modifier.fillMaxWidth(),
                                showSubtitle = false,
                                compactTitle = true,
                            )
                            if (editing) {
                                // The minus that takes the list out of the pinned ones.
                                Box(
                                    Modifier
                                        .align(Alignment.TopStart)
                                        .offset(x = (-6).dp, y = (-6).dp)
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF48484A))
                                        .clickable { item.browseId?.let(onUnpin) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Box(Modifier.size(width = 13.dp, height = 2.dp).background(Color.White))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Every list kept on this device, as a vertical grid of two columns under its own heading. */
@Composable
private fun MyListsGrid(
    title: String,
    items: List<ShelfItem>,
    /** How many cards the grid will hold once they have all been put in: the ones not there yet stand as placeholders. */
    total: Int = items.size,
    topPicks: List<TopPick>,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    /** Drawn in place of the plain [title] heading — the Library's own, which can become a choice. */
    header: (@Composable () -> Unit)? = null,
) {
    Column(Modifier.padding(bottom = 26.dp)) {
        if (header != null) header() else SectionHeader(title = title, onShowAll = null)
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = PAGE_GUTTER),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            items.chunked(2).forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING)) {
                    rowItems.forEach { item ->
                        ShelfCard(
                            coverSection = "recents",
                            item = item,
                            topPick = topPicks.firstOrNull { pick ->
                                pick.kind.isGeneratedList && pick.browseId == item.browseId
                            },
                            onClick = { onItemClick(item) },
                            onLongPress = { onItemLongPress(item) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (rowItems.size < 2) Spacer(Modifier.weight(1f))
                }
            }
            // The cards still to come, held in their places by the same shapes, so the grid grows into the page instead of
            // appearing all at once.
            var pending = total - items.size
            while (pending > 0) {
                val inRow = minOf(2, pending)
                Row(horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING)) {
                    repeat(inRow) { RecentCardSkeleton(Modifier.weight(1f)) }
                    if (inRow < 2) Spacer(Modifier.weight(1f))
                }
                pending -= inRow
            }
        }
    }
}

/** A recent list's card before it is there: its cover, and the two lines under it. */
@Composable
private fun RecentCardSkeleton(modifier: Modifier = Modifier) {
    Column(modifier) {
        com.music.bitchord.ui.components.ShimmerBox(Modifier.fillMaxWidth().aspectRatio(1f), RoundedCornerShape(12.dp))
        Spacer(Modifier.height(10.dp))
        com.music.bitchord.ui.components.ShimmerBox(Modifier.fillMaxWidth(0.72f).height(15.dp), RoundedCornerShape(4.dp))
        Spacer(Modifier.height(6.dp))
        com.music.bitchord.ui.components.ShimmerBox(Modifier.fillMaxWidth(0.42f).height(12.dp), RoundedCornerShape(4.dp))
    }
}

/**
 * The "Other" page: the account's artists, albums and podcasts as rows of cards, the same rows the YT Music and
 * Spotify playlists are drawn in. A row's title or "Show all" opens the whole shelf as a grid.
 */
@Composable
fun LibraryOtherPage(
    shelves: List<HomeShelf>,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onShowAll: (HomeShelf) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val titles = mapOf(
        "Artists" to stringResource(Res.string.artists),
        "Albums" to stringResource(Res.string.albums),
        "Podcasts" to stringResource(Res.string.library_podcasts),
    )
    val ordered = listOf("Artists", "Albums", "Podcasts", "Subscriptions")
        .mapNotNull { name -> shelves.firstOrNull { it.title == name && it.items.isNotEmpty() } }
    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = contentPadding) {
        if (ordered.isEmpty()) {
            item { MessageState(message = stringResource(Res.string.library_other_empty)) }
        }
        items(ordered, key = { it.title }) { shelf ->
            LibraryGridShelf(
                shelf = shelf.copy(title = titles[shelf.title] ?: shelf.title),
                onItemClick = onItemClick,
                onItemLongPress = onItemLongPress,
                onShowAll = { onShowAll(shelf) },
            )
        }
    }
}


/** What the Library's grid under the sections shows, chosen from its title while the sections are edited. */
enum class LibraryRecentsMode {
    /** What was played and what was saved lately, mixed by the later date (the grid as it always was). */
    RECENTS,

    /** Only what was saved to the library lately: lists, albums, followed artists. */
    ADDED,

    /** Only what was played lately, by where it was played from. */
    PLAYED,

    /** Every playlist the Playlists section holds, the most recently played first. */
    PLAYLISTS,
}

@Composable
private fun LibraryRecentsMode.label(): String = stringResource(
    when (this) {
        LibraryRecentsMode.RECENTS -> Res.string.library_recents
        LibraryRecentsMode.ADDED -> Res.string.library_recently_added
        LibraryRecentsMode.PLAYED -> Res.string.library_recently_played
        LibraryRecentsMode.PLAYLISTS -> Res.string.library_my_playlists
    },
)

/**
 * The choice of what the Library's grid shows is asked for from its pill but drawn by the app at its top, as Replay's
 * kind menu is: a glass surface samples the page behind it, and drawn inside the page it would be sampling itself.
 */
object LibraryRecentsMenu {
    class Request(
        /** The pill, in window coordinates: the menu hangs under its left end. */
        val anchor: androidx.compose.ui.geometry.Rect,
        val selected: LibraryRecentsMode,
        /** Every choice with its label, in the order offered. */
        val options: List<Pair<LibraryRecentsMode, String>>,
        val onChoose: (LibraryRecentsMode) -> Unit,
    )

    var request by androidx.compose.runtime.mutableStateOf<Request?>(null)
        private set

    fun open(request: Request) {
        this.request = request
    }

    fun close() {
        request = null
    }

    /**
     * The app's liquid glass for the pill, given its shape and the fill to use where glass is off. Installed by the
     * app; until then the pill is a flat grey.
     */
    var pillGlass: (@Composable (androidx.compose.foundation.shape.CornerBasedShape, Color) -> Modifier)? = null
}

/**
 * The grid's title. At rest, a heading like any other section's; while the sections are edited ([choosing]) it grows
 * and stands in a glass pill with a chevron, and opens the choice of what the grid shows ([LibraryRecentsMenu]).
 *
 * One title throughout, grown rather than swapped, on the spring the app's sheets move on, so it reads as the heading
 * itself becoming a control.
 */
@Composable
private fun RecentsHeader(
    mode: LibraryRecentsMode,
    choosing: Boolean,
    onChoose: (LibraryRecentsMode) -> Unit,
) {
    val grow by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (choosing) 1f else 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 300f),
        label = "recentsHeader",
    )
    val open = LibraryRecentsMenu.request != null && choosing
    // Leaving the editing with the menu up takes the menu with it.
    androidx.compose.runtime.LaunchedEffect(choosing) { if (!choosing) LibraryRecentsMenu.close() }
    val chevronTurn by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (open) 180f else 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 300f),
        label = "recentsChevron",
    )
    val style = androidx.compose.ui.text.lerp(
        MaterialTheme.typography.titleMedium,
        MaterialTheme.typography.headlineSmall,
        grow,
    )
    val options = LibraryRecentsMode.entries.map { it to it.label() }
    var bounds by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val shape = RoundedCornerShape(percent = 50)
    val fallback = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val glass = LibraryRecentsMenu.pillGlass
    val pillInset = 14.dp * grow
    androidx.compose.foundation.layout.Box(
        Modifier
            .padding(start = PAGE_GUTTER - pillInset, end = PAGE_GUTTER, top = 10.dp, bottom = 10.dp)
            .onGloballyPositioned { bounds = it.boundsInWindow() },
    ) {
    // The glass fades in under the title as it grows, rather than appearing whole.
    if (grow > 0f) {
        androidx.compose.foundation.layout.Box(
            Modifier
                .matchParentSize()
                .graphicsLayer { alpha = grow }
                .then(glass?.invoke(shape, fallback) ?: Modifier.background(fallback, shape)),
        )
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(shape)
            .then(
                if (choosing) {
                    Modifier.clickable {
                        LibraryRecentsMenu.open(LibraryRecentsMenu.Request(bounds, mode, options, onChoose))
                    }
                } else {
                    Modifier
                },
            )
            .padding(start = pillInset, end = 12.dp * grow, top = 6.dp * grow, bottom = 6.dp * grow),
    ) {
        Text(
            text = mode.label(),
            style = style,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (grow > 0f) {
            Icon(
                imageVector = BitChordIcons.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .padding(start = 6.dp * grow)
                    .size(22.dp * grow)
                    .graphicsLayer {
                        alpha = grow
                        rotationZ = 90f + chevronTurn
                    },
            )
        }
    }
    }
}

/** What the Library's editing is of: nothing, the pinned lists, or the sections (the folder rows). */
enum class LibraryEditMode { NONE, PINNED, SECTIONS }

/** The Library's editing, held where the top bar's controls and the page can both reach it. */
object LibraryEditing {
    var mode by androidx.compose.runtime.mutableStateOf(LibraryEditMode.NONE)

    /** The menu that offers what to edit, and the ⋯ it hangs off. */
    var optionsOpen by androidx.compose.runtime.mutableStateOf(false)
    var anchor by androidx.compose.runtime.mutableStateOf<androidx.compose.ui.geometry.Rect?>(null)
}

/**
 * The sections as the Library's editing shows them: each with a tick that says whether it is shown, and a handle to
 * drag it to another place. The order is kept as it is let go of.
 */
@Composable
private fun SectionsEditor(
    links: List<LibraryLink>,
    hidden: Set<String>,
    onToggle: (String) -> Unit,
    onReorder: (List<String>) -> Unit,
) {
    val rows = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateListOf<LibraryLink>() }
    androidx.compose.runtime.LaunchedEffect(links.map { it.id }) {
        rows.clear()
        rows.addAll(links)
    }
    var dragging by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    var dragY by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val rowHeight = SECTION_ROW_HEIGHT
    val rowPx = androidx.compose.ui.platform.LocalDensity.current.run { rowHeight.toPx() }
    val accent = accentColor()
    Column(Modifier.padding(top = 4.dp, bottom = 14.dp)) {
        rows.forEach { link ->
            // Keyed by what the row is: moved, its composition goes with it, and the drag in progress on its handle
            // goes on — by position, the next row would take over the composition and the drag would be lost.
            androidx.compose.runtime.key(link.id) {
            val shown = link.id !in hidden
            // The sections that were not on the page open out as it does; those that were stand as they are.
            val appearing = androidx.compose.runtime.remember(link.id) {
                androidx.compose.animation.core.MutableTransitionState(shown).apply { targetState = true }
            }
            androidx.compose.animation.AnimatedVisibility(
                visibleState = appearing,
                enter = androidx.compose.animation.expandVertically(spring(dampingRatio = 0.9f, stiffness = 380f)) +
                    androidx.compose.animation.fadeIn(),
            ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight)
                    .zIndex(if (dragging == link.id) 1f else 0f)
                    .graphicsLayer { translationY = if (dragging == link.id) dragY else 0f }
                    .padding(horizontal = PAGE_GUTTER),
            ) {
                // The tick: filled in the accent while the section is shown.
                Box(
                    Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(if (shown) accent else Color.Transparent)
                        .border(1.5.dp, if (shown) accent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f), CircleShape)
                        .clickable { onToggle(link.id) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (shown) {
                        Icon(
                            imageVector = BitChordIcons.Check,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                if (link.logo != null) {
                    Icon(
                        painter = painterResource(link.logo),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(LINK_ICON_SIZE),
                    )
                } else {
                    Icon(imageVector = link.icon, contentDescription = null, tint = accent, modifier = Modifier.size(LINK_ICON_SIZE))
                }
                Spacer(Modifier.width(LINK_ICON_GAP))
                Text(
                    text = link.item.title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // The handle: dragged, it moves the section through the others.
                // Three lines, as a handle is drawn.
                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .size(36.dp)
                        .pointerInput(link.id) {
                            detectDragGestures(
                                onDragStart = {
                                    dragging = link.id
                                    dragY = 0f
                                },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragY += amount.y
                                    val at = rows.indexOfFirst { it.id == link.id }
                                    val shift = kotlin.math.round(dragY / rowPx).toInt()
                                    val to = (at + shift).coerceIn(0, rows.lastIndex)
                                    if (to != at) {
                                        rows.add(to, rows.removeAt(at))
                                        dragY -= (to - at) * rowPx
                                    }
                                },
                                onDragEnd = {
                                    dragging = null
                                    dragY = 0f
                                    onReorder(rows.map { it.id })
                                },
                                onDragCancel = {
                                    dragging = null
                                    dragY = 0f
                                    onReorder(rows.map { it.id })
                                },
                            )
                        },
                ) {
                    repeat(3) {
                        Box(
                            Modifier
                                .size(width = 18.dp, height = 2.dp)
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)),
                        )
                    }
                }
            }
            }
            }
        }
    }
}

private val SECTION_ROW_HEIGHT = 52.dp
