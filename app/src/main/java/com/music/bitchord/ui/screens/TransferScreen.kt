package com.music.bitchord.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.ui.components.RemoveRed
import com.music.bitchord.ui.components.accentColor
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.spotify_logo
import com.music.bitchord.sharedui.resources.ytmusic_logo
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.icons.SfIcons
import dev.auden.library.Service
import dev.auden.transfer.ImportSelection
import dev.auden.transfer.ImportStep
import dev.auden.transfer.RemoteArtist
import dev.auden.transfer.RemoteCollection
import dev.auden.transfer.Tally
import dev.auden.transfer.TransferMigrations
import dev.auden.transfer.TransferSession
import org.jetbrains.compose.resources.painterResource

/** [TransferScreen] with Spotify's connection read here, so the host page adds as little as it can. */
@Composable
fun TransferPage(
    ytConnected: Boolean,
    ytChannelName: String?,
    onSwitchYtAccount: () -> Unit,
    onSignOutYt: () -> Unit,
    onConnectYt: () -> Unit,
    onConnectSpotify: () -> Unit,
    onOpenImportFlow: () -> Unit,
    contentPadding: PaddingValues,
) {
    val spotify by com.music.bitchord.data.settings.AppSettings.spotifySpdcToken.collectAsStateWithLifecycle()
    TransferScreen(ytConnected, spotify.isNotBlank(), onConnectYt, onConnectSpotify, onOpenImportFlow, contentPadding, ytChannelName = ytChannelName, onSwitchYtAccount = onSwitchYtAccount, onSignOutYt = onSignOutYt)
}

/**
 * "Transfer your music": the one place the other services come in. A source is chosen, what it has is listed, the
 * listener picks what to bring over, and Auden copies it — reading from the service, writing only to Auden. Opened
 * from the account sheet.
 */
@Composable
fun TransferScreen(
    ytConnected: Boolean,
    spotifyConnected: Boolean,
    onConnectYt: () -> Unit,
    onConnectSpotify: () -> Unit,
    onOpenImportFlow: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    ytChannelName: String? = null,
    onSwitchYtAccount: () -> Unit = {},
    onSignOutYt: () -> Unit = {},
) {
    val state by TransferSession.state.collectAsStateWithLifecycle()
    // Leaving the page puts a finished or half-chosen session away; a running import goes on without it.
    DisposableEffect(Unit) {
        TransferSession.pageOpen.value = true
        onDispose {
            TransferSession.pageOpen.value = false
            TransferSession.reset()
        }
    }
    AnimatedContent(
        state,
        // The page reads into the grid it is chosen from, so the two are one.
        contentKey = { if (it is TransferSession.State.Loading) TransferSession.State.Choosing::class else it::class },
        transitionSpec = { fadeIn(transferSpring()) togetherWith fadeOut(transferSpring()) },
        label = "transfer",
        modifier = modifier.fillMaxSize(),
    ) { shown ->
        val offer = shown.offer
        // The grid scrolls on its own and the button stays under it, so this page is not the scrolling column below.
        if (offer != null) {
            TransferChooser(state.offer ?: offer, contentPadding)
            return@AnimatedContent
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(contentPadding)) {
            SettingsPageTitle(stringResource(R.string.transfer_title))
            when (shown) {
                TransferSession.State.Idle -> Sources(ytConnected, spotifyConnected, onConnectYt, onConnectSpotify, onOpenImportFlow, ytChannelName, onSwitchYtAccount, onSignOutYt, com.music.bitchord.ui.components.rememberOffline())
                // Its message is here; the button to try again is the one pinned at the foot (see TransferActionBar).
                is TransferSession.State.Failed -> {
                    TransferSource(shown.service, "", busy = false, Modifier.padding(horizontal = 20.dp))
                    Message(stringResource(R.string.transfer_failed))
                }
                // Live rather than as it was when the page came in.
                is TransferSession.State.Running -> TransferRunning(state as? TransferSession.State.Running ?: shown)
                is TransferSession.State.Done -> {
                    TransferSource(shown.service, stringResource(R.string.transfer_done_title), busy = false, Modifier.padding(start = 20.dp, end = 20.dp, bottom = 14.dp))
                    TransferDone(shown, header = false)
                }
                is TransferSession.State.Loading, is TransferSession.State.Choosing -> Unit
            }
            // Room for the bar pinned at the foot.
            androidx.compose.foundation.layout.Spacer(Modifier.padding(bottom = 140.dp))
        }
    }
}

/** What there is to choose from, whole or still coming in. */
internal val TransferSession.State.offer: TransferSession.Offer?
    get() = when (this) {
        is TransferSession.State.Loading -> offer
        is TransferSession.State.Choosing -> offer
        else -> null
    }

/** Opens the chooser for a connected service, or asks for its sign-in first. */
private fun openWebService(service: Service) {
    if (dev.auden.transfer.services.ServiceConnect.isConnected(service)) TransferSession.open(service)
    else dev.auden.transfer.services.ServiceConnect.request(service)
}

@Composable
private fun Sources(
    ytConnected: Boolean,
    spotifyConnected: Boolean,
    onConnectYt: () -> Unit,
    onConnectSpotify: () -> Unit,
    onOpenImportFlow: () -> Unit,
    ytChannelName: String?,
    onSwitchYtAccount: () -> Unit,
    onSignOutYt: () -> Unit,
    offline: Boolean,
) {
    val likes by TransferMigrations.accountLikes.collectAsStateWithLifecycle()
    val connected = stringResource(R.string.transfer_connected)
    val connect = stringResource(R.string.transfer_connect)
    // Reading another service's library needs the internet; a file on the device does not.
    if (offline) {
        Message(stringResource(R.string.offline_unavailable_sub))
    } else SettingsGroup(
        header = stringResource(R.string.transfer_sources_header),
        footer = stringResource(R.string.transfer_footer),
        topSpacing = 0.dp,
    ) {
        SettingsRow(
            iconPainter = painterResource(Res.drawable.ytmusic_logo),
            title = stringResource(R.string.transfer_yt_music),
            subtitle = if (ytConnected) connected else connect,
            onClick = { if (ytConnected) TransferSession.open(Service.YT_MUSIC) else onConnectYt() },
        )
        if (ytConnected) {
            // Which of the YouTube Music account's profiles is read from, and the way out of the session.
            FullWidthDivider()
            SettingsRow(
                icon = SfIcons.SwitchAccount,
                title = stringResource(R.string.listen_as),
                subtitle = ytChannelName ?: stringResource(R.string.default_youtube_profile),
                onClick = onSwitchYtAccount,
            )
            FullWidthDivider()
            DestructiveRow(label = stringResource(R.string.sign_out), color = RemoveRed, onClick = onSignOutYt)
        }
        FullWidthDivider()
        SettingsRow(
            iconPainter = painterResource(Res.drawable.spotify_logo),
            title = stringResource(R.string.spotify),
            subtitle = if (spotifyConnected) connected else connect,
            onClick = { if (spotifyConnected) TransferSession.open(Service.SPOTIFY) else onConnectSpotify() },
        )
        if (spotifyConnected) {
            FullWidthDivider()
            DestructiveRow(
                label = stringResource(R.string.spotify_disconnect),
                color = RemoveRed,
                onClick = {
                    com.music.bitchord.auth.clearSpotifyWebSession()
                    com.music.bitchord.data.settings.AppSettings.setSpotifySpdcToken("")
                },
            )
        }
        // The services read through their web players: signing in is a sheet over this page, and what it connects goes
        // straight on to the chooser.
        val webConnected by dev.auden.transfer.services.ServiceConnect.connected.collectAsStateWithLifecycle()
        FullWidthDivider()
        SettingsRow(
            iconPainter = androidx.compose.ui.res.painterResource(R.drawable.apple_music_logo),
            title = stringResource(R.string.apple_music),
            subtitle = if (Service.APPLE_MUSIC in webConnected) connected else connect,
            onClick = { openWebService(Service.APPLE_MUSIC) },
        )
        if (Service.APPLE_MUSIC in webConnected) {
            FullWidthDivider()
            DestructiveRow(
                label = stringResource(R.string.disconnect_service, stringResource(R.string.apple_music)),
                color = RemoveRed,
                onClick = { dev.auden.transfer.services.ServiceConnect.disconnect(Service.APPLE_MUSIC) },
            )
        }
        FullWidthDivider()
        SettingsRow(
            icon = com.music.bitchord.ui.icons.ServiceGlyphs.Tidal,
            title = stringResource(R.string.tidal),
            subtitle = if (Service.TIDAL in webConnected) connected else connect,
            onClick = { openWebService(Service.TIDAL) },
        )
        if (Service.TIDAL in webConnected) {
            FullWidthDivider()
            DestructiveRow(
                label = stringResource(R.string.disconnect_service, stringResource(R.string.tidal)),
                color = RemoveRed,
                onClick = { dev.auden.transfer.services.ServiceConnect.disconnect(Service.TIDAL) },
            )
        }
    }
    when (val l = likes) {
        is TransferMigrations.LikesState.Running -> Message(stringResource(R.string.transfer_likes_running), busy = true)
        is TransferMigrations.LikesState.Incomplete -> if (l.gaveUp) Message(stringResource(R.string.transfer_likes_incomplete))
        else -> Unit
    }
    SettingsGroup(header = stringResource(R.string.transfer_more_header)) {
        SettingsRow(
            icon = SfIcons.Download,
            title = stringResource(R.string.transfer_file_or_link),
            subtitle = stringResource(R.string.transfer_file_or_link_sub),
            onClick = onOpenImportFlow,
        )
    }
}

/**
 * What a service holds, as a grid of covers to tick: each playlist, album, artist and show is a tile with a check
 * in its corner, grouped by kind. The button that starts the transfer is pinned under the grid — in view however
 * far it is scrolled, and counting what is ticked.
 */
@Composable
internal fun TransferChooser(offer: TransferSession.Offer, contentPadding: PaddingValues = PaddingValues(), modifier: Modifier = Modifier) {
    val ticked by TransferSession.selection.collectAsStateWithLifecycle()
    val title = com.music.bitchord.ui.components.rememberPageTitle(stringResource(R.string.transfer_title))
    LazyVerticalGrid(
        columns = GridCells.Adaptive(104.dp),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = contentPadding.calculateTopPadding(),
            // Clear of the button pinned over the foot of the page (TransferActionBar) and of the system's bar.
            bottom = androidx.compose.foundation.layout.WindowInsets.Companion.navigationBars.asPaddingValues().calculateBottomPadding() + 120.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "title", span = { GridItemSpan(maxLineSpan) }) {
            Column {
                com.music.bitchord.ui.components.LargePageTitle(title)
                TransferSource(
                    offer.service,
                    stringResource(if (offer.pending.isEmpty()) R.string.setup_transfer_ready else R.string.transfer_loading),
                    busy = offer.pending.isNotEmpty(),
                    Modifier.padding(start = 4.dp, bottom = 6.dp),
                )
            }
        }
        item(key = "likes") {
            SelectTile(
                title = stringResource(R.string.transfer_likes),
                subtitle = null,
                imageUrl = null,
                icon = SfIcons.HeartFill,
                selected = ticked.likes,
                round = false,
                onClick = { TransferSession.toggleLikes() },
            )
        }
        collectionSection("playlists", R.string.transfer_playlists, TransferSession.Kind.PLAYLISTS, offer.playlists, ImportStep.PLAYLIST in offer.unreadable, ticked.playlists, TransferSession.Kind.PLAYLISTS in offer.pending)
        collectionSection("albums", R.string.transfer_albums, TransferSession.Kind.ALBUMS, offer.albums, ImportStep.ALBUM in offer.unreadable, ticked.albums, TransferSession.Kind.ALBUMS in offer.pending)
        artistSection("artists", R.string.transfer_artists, TransferSession.Kind.ARTISTS, offer.artists, ImportStep.ARTISTS in offer.unreadable, ticked.artists, TransferSession.Kind.ARTISTS in offer.pending)
        if (offer.podcasts.isNotEmpty()) {
            artistSection("podcasts", R.string.transfer_podcasts, TransferSession.Kind.PODCASTS, offer.podcasts, false, ticked.podcasts, false)
        }
    }
}

/** A section's heading, with the one tap that ticks everything in it or clears it. */
@Composable
private fun SectionHeader(title: Int, total: Int, chosen: Int, onToggleAll: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(title),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (total > 0) {
            TextButton(onClick = onToggleAll) {
                Text(stringResource(if (chosen == total) R.string.transfer_select_none else R.string.transfer_select_all))
            }
        }
    }
}

private fun LazyGridScope.collectionSection(
    key: String,
    title: Int,
    kind: TransferSession.Kind,
    items: List<RemoteCollection>,
    unreadable: Boolean,
    ticked: Set<String>,
    reading: Boolean,
) {
    item(key = "$key:header", span = { GridItemSpan(maxLineSpan) }) {
        SectionHeader(title, items.size, ticked.size) { TransferSession.toggleAll(kind, items.map { it.sourceId }) }
    }
    if (reading) return skeletons(key, round = false)
    if (items.isEmpty()) {
        item(key = "$key:empty", span = { GridItemSpan(maxLineSpan) }) { EmptyNote(unreadable) }
        return
    }
    items(items, key = { "$key:${it.sourceId}" }) { item ->
        SelectTile(
            title = item.title,
            subtitle = item.subtitle.ifBlank { null },
            imageUrl = item.thumbnailUrl,
            icon = SfIcons.MusicNote,
            selected = item.sourceId in ticked,
            round = false,
            modifier = arriving(),
            onClick = { TransferSession.toggle(kind, item.sourceId) },
        )
    }
}

private fun LazyGridScope.artistSection(
    key: String,
    title: Int,
    kind: TransferSession.Kind,
    items: List<RemoteArtist>,
    unreadable: Boolean,
    ticked: Set<String>,
    reading: Boolean,
) {
    item(key = "$key:header", span = { GridItemSpan(maxLineSpan) }) {
        SectionHeader(title, items.size, ticked.size) { TransferSession.toggleAll(kind, items.map { it.id }) }
    }
    if (reading) return skeletons(key, round = true)
    if (items.isEmpty()) {
        item(key = "$key:empty", span = { GridItemSpan(maxLineSpan) }) { EmptyNote(unreadable) }
        return
    }
    items(items, key = { "$key:${it.id}" }) { item ->
        SelectTile(
            title = item.name,
            subtitle = null,
            imageUrl = item.thumbnailUrl,
            icon = SfIcons.Person,
            selected = item.id in ticked,
            round = kind == TransferSession.Kind.ARTISTS,
            modifier = arriving(),
            onClick = { TransferSession.toggle(kind, item.id) },
        )
    }
}

/** Tiles in the place of what a section will hold, while it is read. */
private fun LazyGridScope.skeletons(key: String, round: Boolean) =
    items(SKELETONS, key = { "$key:waiting:$it" }) { TransferTileSkeleton(round, arriving()) }

private fun LazyGridItemScope.arriving(): Modifier =
    Modifier.animateItem(fadeInSpec = transferSpring(), placementSpec = transferSpring(), fadeOutSpec = transferSpring())

private const val SKELETONS = 6

@Composable
private fun EmptyNote(unreadable: Boolean) {
    Text(
        stringResource(if (unreadable) R.string.transfer_unreadable else R.string.transfer_none),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
    )
}

/** One thing to bring over: its cover, its name, and a check in the corner that fills when it is ticked. */
@Composable
private fun SelectTile(
    title: String,
    subtitle: String?,
    imageUrl: String?,
    icon: ImageVector,
    selected: Boolean,
    round: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val accent = accentColor()
    val shape = if (round) CircleShape else RoundedCornerShape(10.dp)
    val mark by animateFloatAsState(if (selected) 1f else 0f, spring(dampingRatio = 1f, stiffness = 300f), label = "tile-check")
    Column(
        modifier.clickable(indication = null, interactionSource = remember { MutableInteractionSource() }, onClick = onClick),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            Box(
                Modifier.fillMaxSize().clip(shape).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                if (imageUrl != null) {
                    AsyncImage(model = imageUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(34.dp))
                }
            }
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = mark }.border(3.dp, accent, shape))
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(if (selected) accent else Color.Black.copy(alpha = 0.35f))
                    .border(1.5.dp, Color.White, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    SfIcons.Check, null, tint = Color.White,
                    modifier = Modifier.size(14.dp).graphicsLayer { alpha = mark; scaleX = 0.6f + 0.4f * mark; scaleY = 0.6f + 0.4f * mark },
                )
            }
        }
        Text(
            title,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            fontSize = 12.5.sp,
            lineHeight = 15.sp,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = if (round) TextAlign.Center else TextAlign.Start,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
        subtitle?.let {
            Text(
                it,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun TransferDone(state: TransferSession.State.Done, header: Boolean = true) {
    val r = state.report
    SettingsGroup(header = if (header) stringResource(R.string.transfer_done_title) else null, topSpacing = 0.dp) {
        val rows = listOf(
            R.string.transfer_likes to r.likes,
            R.string.transfer_playlists to r.playlists,
            R.string.transfer_albums to r.albums,
            R.string.transfer_artists to r.artists,
        ).filter { (_, t) -> t != Tally() }
        rows.forEachIndexed { index, (label, t) ->
            if (index > 0) FullWidthDivider()
            SettingsRow(title = stringResource(label), subtitle = stringResource(R.string.transfer_done_tally, t.added, t.skipped, t.unmatched))
        }
        if (rows.isEmpty()) {
            Text(
                stringResource(R.string.transfer_none),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            )
        }
    }
    if (!r.complete) Message(stringResource(R.string.transfer_done_incomplete, r.failed.size))
}

@Composable
private fun Message(text: String, busy: Boolean = false) {
    Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
    }
}
