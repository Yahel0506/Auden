package com.music.bitchord.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import com.music.bitchord.ui.icons.SfIcons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import com.music.bitchord.data.OfflinePlaylists
import com.music.bitchord.ui.MainViewModel
import dev.auden.library.LocalPlaylists
import dev.auden.library.PlaylistCovers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.music.bitchord.R
import com.music.bitchord.data.model.PlaylistPrivacy
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.UserPlaylist
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.ui.components.thumbnailBorder
import com.music.bitchord.ui.icons.BitChordIcons
import java.util.Locale
import kotlinx.coroutines.launch

/**
 * Where a track goes: one of the account's playlists, or a new one.
 *
 * Two panels in one sheet rather than a sheet that opens a dialog. Creating a
 * playlist here is nearly always in service of adding the track that opened
 * this — so the form comes back to the same place, and the create request
 * carries the track with it instead of leaving a new empty playlist behind
 * for the user to add to a second time. The sheet is full height from the
 * start, so swapping panels never moves the window.
 *
 * [song] is null when the flow started from the Library tab rather than from a
 * track, which is the one case where the header has no track to draw and
 * "New playlist" is the whole point of the sheet.
 *
 * Playlists are ticked rather than picked: one track often belongs in more
 * than one list, and a sheet that closed on the first tap meant opening it
 * again for each. [onAdd] gets every ticked playlist at once.
 *
 * [offline] is the same sheet over the device's own playlists, for a track
 * that is a file on it: nothing is saved to the account, so the new-playlist
 * form says where it goes instead and has no visibility to pick.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistPickerSheet(
    playlists: List<UserPlaylist>,
    loading: Boolean,
    /** What the listener left ticked beyond what was already there, and what they unticked. */
    onApply: (add: List<UserPlaylist>, remove: List<UserPlaylist>) -> Unit,
    onCreate: (String, PlaylistPrivacy) -> Unit,
    onDismiss: () -> Unit,
    song: Song? = null,
    /**
     * A whole selection being filed instead of one [song]. A playlist then starts ticked only when
     * it holds every one of them ([present]), ticking it adds the ones it lacks, and unticking it
     * takes them all out.
     */
    songs: List<Song> = emptyList(),
    startCreating: Boolean = false,
    /** Signed out, a playlist can only live on this device. */
    signedIn: Boolean = true,
    /** Ids of the playlists that already hold [song]; they start ticked. */
    present: Set<String> = emptySet(),
    /** Ids of the playlists still being read, whose row can't be answered yet. */
    checking: Set<String> = emptySet(),
    offline: Boolean = false,
    /**
     * Where a new playlist may live, when the listener already chose (the Library tile asks first): only
     * [PlaylistPrivacy.DEVICE], or only the YouTube Music ones. Null offers every option the account allows.
     */
    privacyOptions: List<PlaylistPrivacy>? = null,
) {
    var creating by remember { mutableStateOf(startCreating) }
    // By id rather than by value: the list is re-fetched under an open sheet,
    // and a refreshed row must stay ticked.
    var choices by remember(song?.videoId, songs.size) { mutableStateOf(emptyMap<String, Boolean>()) }
    val filing = song != null || songs.isNotEmpty()
    val ticked: (UserPlaylist) -> Boolean = { choices[it.playlistId] ?: (it.playlistId in present) }
    // Find a playlist: narrows the list as it's typed. Ticks on playlists it hides are kept, so a search
    // can't quietly drop one already chosen. Each new query starts the list from its top.
    var query by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    LaunchedEffect(query) { listState.scrollToItem(0) }
    val toAdd = playlists.filter { ticked(it) && it.playlistId !in present }
    val toRemove = playlists.filter { !ticked(it) && it.playlistId in present }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    // Once only: the sheet is still up, and tappable, while it slides away, and
    // a second tap on the tick would file the track a second time.
    var closing by remember { mutableStateOf(false) }
    val closeAfter: (() -> Unit) -> Unit = { action ->
        if (!closing) {
            closing = true
            action()
            scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // It reaches the top of the screen, where corners would only cut two
        // notches out of the status bar's background.
        shape = RectangleShape,
        containerColor = MaterialTheme.colorScheme.background,
        dragHandle = null,
        contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
        // Back is this sheet's to carry out, below: left to M3 it closes the whole
        // sheet from either panel, and takes the ticks with it.
        properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
    ) {
        BackHandler {
            if (creating && !startCreating) creating = false else closeAfter {}
        }

        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding(),
        ) {
            if (creating) {
                NewPlaylistForm(
                    // Nowhere to go back to when the sheet opened straight onto
                    // the form, so that bar closes it instead.
                    onBack = if (startCreating) null else ({ creating = false }),
                    onClose = { closeAfter {} },
                    onCreate = { name, privacy -> closeAfter { onCreate(name, privacy) } },
                    offline = offline,
                    // A new playlist is Auden's own, kept on this device; YouTube Music is an export.
                    options = listOf(PlaylistPrivacy.DEVICE),
                )
            } else {
                SheetTopBar(
                    leadingIcon = SfIcons.Close,
                    leadingDescription = stringResource(R.string.close),
                    onLeading = { closeAfter {} },
                    confirmDescription = when {
                        toAdd.isNotEmpty() && toRemove.isNotEmpty() -> stringResource(R.string.update_playlists)
                        toAdd.isNotEmpty() ->
                            pluralStringResource(R.plurals.add_to_playlists_count, toAdd.size, toAdd.size)
                        toRemove.isNotEmpty() -> stringResource(R.string.remove_from_playlists_count, toRemove.size)
                        else -> stringResource(R.string.add_to_playlist)
                    },
                    confirmEnabled = toAdd.isNotEmpty() || toRemove.isNotEmpty(),
                    onConfirm = { closeAfter { onApply(toAdd, toRemove) } },
                )
                if (songs.size > 1) {
                    SheetSelectionHeader(songs)
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
                } else (song ?: songs.singleOrNull())?.let {
                    SheetTrackHeader(it)
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
                }
                SheetHeading(
                    stringResource(if (filing) R.string.add_to_playlist else R.string.your_playlists)
                        .uppercase(Locale.getDefault()),
                )

                ActionRow(
                    icon = BitChordIcons.Plus,
                    label = stringResource(R.string.new_playlist),
                    onClick = { creating = true },
                )

                when {
                    // Only while there is nothing to show: re-fetching under a
                    // list that is already up would replace it with a spinner
                    // for no gain.
                    loading && playlists.isEmpty() -> Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(26.dp),
                        )
                    }

                    playlists.isEmpty() -> Text(
                        text = stringResource(R.string.no_playlists_yet),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
                    )

                    else -> {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 6.dp),
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.outline,
                        )
                        PlaylistSearchField(query = query, onQueryChange = { query = it })
                        val shown = remember(playlists, query) { filterPlaylists(playlists, query) { it.title } }
                        if (shown.isEmpty()) {
                            Text(
                                text = stringResource(R.string.no_playlists_match, query.trim()),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 22.dp, vertical = 18.dp),
                            )
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.weight(1f),
                            contentPadding = WindowInsets.navigationBars.asPaddingValues(),
                        ) {
                            items(shown, key = { it.playlistId }) { playlist ->
                                val busy = playlist.playlistId in checking
                                PlaylistRow(
                                    playlist = playlist,
                                    selected = ticked(playlist),
                                    busy = busy,
                                    onClick = {
                                        if (!busy) choices = choices + (playlist.playlistId to !ticked(playlist))
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Find a playlist: the search box over the picker's list. */
@Composable
private fun PlaylistSearchField(query: String, onQueryChange: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 22.dp, vertical = 8.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(11.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Box(Modifier.weight(1f)) {
            if (query.isEmpty()) {
                Text(
                    text = stringResource(R.string.find_a_playlist),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onBackground),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }, modifier = Modifier.size(24.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.clear),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/**
 * A selection at the head of the picker, where one track's cover and title go: the first covers,
 * fanned, and how many songs are being filed.
 */
@Composable
private fun SheetSelectionHeader(songs: List<Song>) {
    val covers = remember(songs) {
        songs.mapNotNull { it.thumbnailUrl?.takeIf(String::isNotBlank) }.distinct().take(3)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 52.dp + 10.dp * (covers.size - 1).coerceAtLeast(0), height = 52.dp)) {
            if (covers.isEmpty()) {
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
            }
            // Last first, so the first cover is the one on top.
            covers.indices.reversed().forEach { index ->
                AsyncImage(
                    model = covers[index].artworkAt(ROW_ART_PX),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier
                        .padding(start = 10.dp * index)
                        .size(52.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .thumbnailBorder(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = pluralStringResource(R.plurals.songs_selected_count, songs.size, songs.size),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = songs.take(3).joinToString(", ") { it.title },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Way out on the left, tick on the right, and whatever the panel wants to say
 * in between: the sheet's two panels share these, so the tick stays put when
 * one swaps for the other.
 */
@Composable
private fun SheetTopBar(
    leadingIcon: ImageVector,
    leadingDescription: String,
    onLeading: () -> Unit,
    confirmDescription: String,
    confirmEnabled: Boolean,
    onConfirm: () -> Unit,
    title: @Composable RowScope.() -> Unit = { Spacer(Modifier.weight(1f)) },
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onLeading) {
            Icon(
                leadingIcon,
                contentDescription = leadingDescription,
                tint = MaterialTheme.colorScheme.onBackground,
            )
        }
        title()
        IconButton(onClick = onConfirm, enabled = confirmEnabled) {
            Icon(
                SfIcons.Check,
                contentDescription = confirmDescription,
                tint = if (confirmEnabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                },
            )
        }
    }
}

/**
 * The cover the Library shows for this list: a library playlist resolves through [PlaylistCovers.coverFor] (the
 * listener's own cover, else the mosaic), read off the main thread and again when a mosaic lands; the offline
 * Liked list gets the heart tile; an account playlist keeps its own thumbnail.
 */
@Composable
private fun PlaylistRowCover(playlist: UserPlaylist) {
    val shape = RoundedCornerShape(7.dp)
    val context = LocalContext.current
    val revision by PlaylistCovers.revision.collectAsState()
    val libraryId = playlist.playlistId.removePrefix(MainViewModel.DEVICE_PLAYLIST_PREFIX)
    val cover by produceState(playlist.thumbnailUrl, playlist.playlistId, playlist.thumbnailUrl, revision) {
        value = withContext(Dispatchers.IO) {
            LocalPlaylists.get(libraryId)?.let { PlaylistCovers.coverFor(context, it) }
        } ?: playlist.thumbnailUrl
    }
    val modifier = Modifier
        .size(44.dp)
        .clip(shape)
        .thumbnailBorder(shape)
        .background(MaterialTheme.colorScheme.surfaceVariant)
    if (playlist.playlistId == OfflinePlaylists.LIKED_ID && cover == null) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Icon(SfIcons.HeartFill, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        }
    } else {
        AsyncImage(model = cover.artworkAt(ROW_ART_PX), contentDescription = null, modifier = modifier)
    }
}

@Composable
private fun PlaylistRow(playlist: UserPlaylist, selected: Boolean, busy: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PlaylistRowCover(playlist)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = playlist.title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (playlist.subtitle.isNotBlank()) {
                Text(
                    text = playlist.subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        if (busy) {
            // Still reading what is in this playlist: the tick can't be trusted yet.
            CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
        } else {
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/**
 * Name and visibility, and nothing else. YouTube also takes a description,
 * which nobody fills in from a phone at the moment of saving a song.
 */
@Composable
private fun NewPlaylistForm(
    onBack: (() -> Unit)?,
    onClose: () -> Unit,
    onCreate: (String, PlaylistPrivacy) -> Unit,
    offline: Boolean,
    options: List<PlaylistPrivacy>,
) {
    var name by remember { mutableStateOf("") }
    var privacy by remember { mutableStateOf(options.first()) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    // The form exists to be typed into; opening it with the keyboard already
    // up saves the tap that would otherwise always follow.
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val submit: () -> Unit = {
        if (name.isNotBlank()) {
            focusManager.clearFocus()
            onCreate(name, privacy)
        }
    }

    Column(Modifier.fillMaxWidth()) {
        SheetTopBar(
            leadingIcon = if (onBack != null) SfIcons.ArrowBack else SfIcons.Close,
            leadingDescription = stringResource(if (onBack != null) R.string.back else R.string.close),
            onLeading = {
                focusManager.clearFocus()
                (onBack ?: onClose)()
            },
            confirmDescription = stringResource(R.string.create_playlist),
            confirmEnabled = name.isNotBlank(),
            onConfirm = submit,
            title = {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.new_playlist),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = stringResource(
                            if (offline || privacy == PlaylistPrivacy.DEVICE) R.string.saved_on_this_device else R.string.saved_to_youtube_music_account,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
        )
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 16.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(11.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (name.isEmpty()) {
                    Text(
                        text = stringResource(R.string.playlist_name),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                BasicTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onBackground,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )
            }
            if (name.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable { name = "" },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.clear_name),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        // Nothing to choose between when only one place is possible.
        if (options.size > 1) {
            SheetHeading(stringResource(R.string.who_can_see_it).uppercase(Locale.getDefault()))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                options.forEach { option ->
                    PrivacyPill(
                        icon = option.icon,
                        label = option.label,
                        selected = option == privacy,
                        onClick = { privacy = option },
                    )
                }
            }
        }

    }
}

/**
 * Renaming one of the account's playlists: what [BrowseActionsMenu]'s Rename
 * hands on to, raised by the host as a sheet of its own — a text field and its
 * keyboard have no place on a floating menu. Same reason the create form lives
 * inside [PlaylistPickerSheet].
 */
@Composable
internal fun RenamePlaylistForm(
    playlist: UserPlaylist,
    onBack: () -> Unit,
    onRename: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by remember { mutableStateOf(playlist.title) }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    val submit: () -> Unit = {
        if (name.isNotBlank()) {
            focusManager.clearFocus()
            onRename(name)
        }
    }

    // The form opens with the keyboard already up, which on a bottom sheet
    // would otherwise sit over the button the form exists to reach.
    Column(
        modifier
            .fillMaxWidth()
            .imePadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 8.dp, end = 22.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    SfIcons.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onBackground,
                )
            }
            Text(
                text = stringResource(R.string.rename_playlist),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
        }
        HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp, vertical = 16.dp)
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(11.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    color = MaterialTheme.colorScheme.onBackground,
                ),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
            )
        }
        Button(
            onClick = submit,
            enabled = name.isNotBlank() && name != playlist.title,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
        ) {
            Text(stringResource(R.string.save_name))
        }
        Spacer(Modifier.height(28.dp))
    }
}

/**
 * The glyph that says what a visibility actually means — a padlock, a shared
 * link, a globe. Three words that all sound like degrees of the same thing
 * read much faster as three different shapes.
 */
private val PlaylistPrivacy.icon: ImageVector
    get() = when (this) {
        PlaylistPrivacy.PRIVATE -> Icons.Rounded.Lock
        PlaylistPrivacy.UNLISTED -> Icons.Rounded.Link
        PlaylistPrivacy.PUBLIC -> Icons.Rounded.Public
        PlaylistPrivacy.DEVICE -> Icons.Rounded.PhoneIphone
    }

/** The search filters' pill, carrying an icon ahead of its label. */
@Composable
private fun PrivacyPill(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val content = if (selected) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                },
            )
            .clickable(onClick = onClick)
            .padding(start = 11.dp, end = 14.dp, top = 7.dp, bottom = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = content,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = content,
        )
    }
}
