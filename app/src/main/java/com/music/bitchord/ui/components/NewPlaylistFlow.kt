package com.music.bitchord.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PhoneIphone
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.model.PlaylistPrivacy
import com.music.bitchord.data.model.ROW_ART_PX
import com.music.bitchord.data.model.UserPlaylist
import com.music.bitchord.data.model.artworkAt
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.spotify_logo
import com.music.bitchord.sharedui.resources.ytmusic_logo
import com.music.bitchord.ui.icons.SfIcons
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.vectorResource

/** Where a playlist ends up: kept on this device, or saved to the YouTube Music account. */
enum class PlaylistDestination { DEVICE, YT_MUSIC }

private enum class FlowStep { ROOT, NEW, IMPORT_SOURCE, IMPORT_DESTINATION, PICK_YT }

private enum class ImportSource { FILE, YT_MUSIC, SPOTIFY }

/**
 * Making a playlist, as a few small decisions in the order they are made instead of one list of everything:
 *
 * 1. Make a new one, or bring one in.
 * 2. New: its name, and where to keep it.
 *    Import: from a file, from YouTube Music or from Spotify — then, whichever it was, where to keep the result.
 *
 * Each step is its own card with only its own choices, an icon on every one, and a way back. What leaves the flow is
 * a finished decision — the callbacks below — and the host does the work.
 */
@Composable
fun NewPlaylistFlow(
    hazeState: HazeState,
    signedIn: Boolean,
    /** The account's playlists, for importing one of them. */
    accountPlaylists: List<UserPlaylist>,
    onCreate: (name: String, destination: PlaylistDestination, privacy: PlaylistPrivacy) -> Unit,
    onImportFile: (PlaylistDestination, PlaylistPrivacy) -> Unit,
    onImportSpotify: (PlaylistDestination, PlaylistPrivacy) -> Unit,
    onImportYouTubeMusic: (UserPlaylist, PlaylistDestination, PlaylistPrivacy) -> Unit,
    /** A pasted link, as the page id [youTubeMusicLinkBrowseId] read off it; needs no account. */
    onImportYouTubeLink: (browseId: String, PlaylistDestination, PlaylistPrivacy) -> Unit,
    onDismiss: () -> Unit,
) {
    var step by remember { mutableStateOf(FlowStep.ROOT) }
    var source by remember { mutableStateOf(ImportSource.FILE) }
    var destination by remember { mutableStateOf(PlaylistDestination.DEVICE) }
    var privacy by remember { mutableStateOf(PlaylistPrivacy.PRIVATE) }
    var name by remember { mutableStateOf("") }
    var link by remember { mutableStateOf("") }

    val back: () -> Unit = {
        step = when (step) {
            FlowStep.NEW, FlowStep.IMPORT_SOURCE -> FlowStep.ROOT
            FlowStep.IMPORT_DESTINATION -> FlowStep.IMPORT_SOURCE
            FlowStep.PICK_YT -> FlowStep.IMPORT_DESTINATION
            FlowStep.ROOT -> FlowStep.ROOT
        }
    }

    AlertScaffold(hazeState = hazeState, onDismiss = onDismiss, width = 320.dp) {
        AnimatedContent(
            targetState = step,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "new_playlist_flow",
        ) { current ->
            Column(Modifier.fillMaxWidth()) {
                when (current) {
                    FlowStep.ROOT -> {
                        Header(stringResource(R.string.new_playlist), null)
                        Column(Modifier.fillMaxWidth()) {
                            OptionCard(Icons.Rounded.Add, stringResource(R.string.flow_create_new), stringResource(R.string.flow_create_new_sub)) { step = FlowStep.NEW }
                            OptionDivider()
                            OptionCard(Icons.Rounded.Download, stringResource(R.string.flow_import), stringResource(R.string.flow_import_sub)) { step = FlowStep.IMPORT_SOURCE }
                        }
                        Spacer(Modifier.height(12.dp))
                        AlertGap()
                        AlertAction(label = stringResource(R.string.cancel), emphasised = false, onClick = animatedExit(onDismiss))
                    }

                    FlowStep.NEW -> {
                        Header(stringResource(R.string.flow_create_new), back)
                        Column(Modifier.padding(horizontal = 14.dp)) {
                            PillTextField(
                                value = name,
                                onValueChange = { name = it },
                                placeholder = stringResource(R.string.playlist_name),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = {}),
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        DestinationPicker(signedIn, destination, privacy, { destination = it }, { privacy = it })
                        Spacer(Modifier.height(12.dp))
                        AlertGap()
                        AlertAction(
                            label = stringResource(R.string.create_playlist),
                            emphasised = true,
                            enabled = name.isNotBlank(),
                            onClick = animatedExit { onCreate(name.trim(), destination, privacy); onDismiss() },
                        )
                        AlertGap()
                        AlertAction(label = stringResource(R.string.cancel), emphasised = false, onClick = animatedExit(onDismiss))
                    }

                    FlowStep.IMPORT_SOURCE -> {
                        Header(stringResource(R.string.flow_import_from), back)
                        Column(Modifier.fillMaxWidth()) {
                            OptionCard(Icons.Rounded.Description, stringResource(R.string.flow_src_file), stringResource(R.string.flow_src_file_sub)) {
                                source = ImportSource.FILE; step = FlowStep.IMPORT_DESTINATION
                            }
                            OptionDivider()
                            OptionCard(
                                icon = vectorResource(Res.drawable.ytmusic_logo),
                                title = stringResource(R.string.flow_dest_yt),
                                subtitle = stringResource(if (signedIn) R.string.flow_src_yt_link_sub else R.string.flow_src_yt_link_only_sub),
                            ) { source = ImportSource.YT_MUSIC; step = FlowStep.IMPORT_DESTINATION }
                            OptionDivider()
                            OptionCard(vectorResource(Res.drawable.spotify_logo), stringResource(R.string.flow_src_spotify), stringResource(R.string.flow_src_spotify_sub)) {
                                source = ImportSource.SPOTIFY; step = FlowStep.IMPORT_DESTINATION
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        AlertGap()
                        AlertAction(label = stringResource(R.string.cancel), emphasised = false, onClick = animatedExit(onDismiss))
                    }

                    FlowStep.IMPORT_DESTINATION -> {
                        Header(stringResource(R.string.flow_import_to), back)
                        DestinationPicker(signedIn, destination, privacy, { destination = it }, { privacy = it })
                        Spacer(Modifier.height(12.dp))
                        AlertGap()
                        val importFile = animatedExit { onImportFile(destination, privacy); onDismiss() }
                        val importSpotify = animatedExit { onImportSpotify(destination, privacy); onDismiss() }
                        AlertAction(
                            label = stringResource(R.string.flow_continue),
                            emphasised = true,
                            onClick = {
                                when (source) {
                                    ImportSource.YT_MUSIC -> step = FlowStep.PICK_YT
                                    ImportSource.FILE -> importFile()
                                    ImportSource.SPOTIFY -> importSpotify()
                                }
                            },
                        )
                        AlertGap()
                        AlertAction(label = stringResource(R.string.cancel), emphasised = false, onClick = animatedExit(onDismiss))
                    }

                    FlowStep.PICK_YT -> {
                        Header(stringResource(R.string.flow_pick_playlist), back)
                        val linked = youTubeMusicLinkBrowseId(link)
                        Column(Modifier.padding(horizontal = 14.dp)) {
                            PillTextField(
                                value = link,
                                onValueChange = { link = it },
                                placeholder = stringResource(R.string.flow_paste_link),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(onDone = {}),
                            )
                        }
                        if (signedIn && accountPlaylists.isNotEmpty()) {
                            Text(
                                stringResource(R.string.flow_or_yours).uppercase(),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 18.dp, top = 14.dp, bottom = 4.dp),
                            )
                            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
                                items(accountPlaylists, key = { it.playlistId }) { playlist ->
                                    Row(
                                        Modifier
                                            .fillMaxWidth()
                                            .clickable { onImportYouTubeMusic(playlist, destination, privacy); onDismiss() }
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        AsyncImage(
                                            model = playlist.thumbnailUrl.artworkAt(ROW_ART_PX),
                                            contentDescription = null,
                                            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(7.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                                        )
                                        Column(Modifier.weight(1f)) {
                                            Text(playlist.title, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                                            if (playlist.subtitle.isNotBlank()) {
                                                Text(playlist.subtitle, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        AlertGap()
                        AlertAction(
                            label = stringResource(R.string.flow_import_link),
                            emphasised = true,
                            enabled = linked != null,
                            onClick = animatedExit { linked?.let { onImportYouTubeLink(it, destination, privacy) }; onDismiss() },
                        )
                        AlertGap()
                        AlertAction(label = stringResource(R.string.cancel), emphasised = false, onClick = animatedExit(onDismiss))
                    }
                }
            }
        }
    }
}

/**
 * The page id a pasted YouTube Music (or YouTube) link points at — `list=` playlists, `/browse/` albums, or a bare
 * playlist id — or null when the text is none of them.
 */
fun youTubeMusicLinkBrowseId(text: String): String? {
    val t = text.trim()
    if (t.isEmpty()) return null
    Regex("""[?&]list=([A-Za-z0-9_-]{10,})""").find(t)?.groupValues?.get(1)?.let { return if (it.startsWith("VL")) it else "VL$it" }
    Regex("""/browse/(MPRE[A-Za-z0-9_-]+|VL[A-Za-z0-9_-]+)""").find(t)?.groupValues?.get(1)?.let { return it }
    Regex("""^(PL|OLAK5uy_|RDCLAK|UU|LL)[A-Za-z0-9_-]{8,}$""").find(t)?.let { return "VL$t" }
    Regex("""^(VL|MPREb_)[A-Za-z0-9_-]{8,}$""").find(t)?.let { return t }
    return null
}

/** The title of a step, with the way back to the one before it when there is one. */
@Composable
private fun Header(title: String, onBack: (() -> Unit)?) {
    Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
        Text(
            title,
            modifier = Modifier.padding(horizontal = 48.dp, vertical = 12.dp),
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
        )
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart).padding(start = 4.dp)) {
                Icon(SfIcons.ArrowBack, stringResource(R.string.back), tint = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

/** The hairline between two options, inset to where their words start, as a menu's rows have it. */
@Composable
private fun OptionDivider() {
    AlertRule(start = 58.dp)
}

/**
 * One choice, as a row of the card itself — iOS 26's way — and not a block set into it: its icon at the start, what it
 * is called and one line on what it does, and at the end either a tick when it is the one chosen or a chevron when it
 * leads on.
 */
@Composable
private fun OptionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    enabled: Boolean = true,
    selected: Boolean? = null,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            // A wash over the whole row, as the alert's own answers have it, and no ripple.
            .background(if (pressed) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f) else Color.Transparent)
            .clickable(enabled = enabled, interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (selected == true) {
            Icon(Icons.Rounded.Check, null, tint = accentColor(), modifier = Modifier.size(22.dp))
        } else if (selected == null && enabled) {
            Icon(SfIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
        }
    }
}

/** Where to keep it: on this device or on the account — and, for the account, who can see it. */
@Composable
private fun DestinationPicker(
    signedIn: Boolean,
    destination: PlaylistDestination,
    privacy: PlaylistPrivacy,
    onDestination: (PlaylistDestination) -> Unit,
    onPrivacy: (PlaylistPrivacy) -> Unit,
) {
    Text(
        stringResource(R.string.flow_save_to).uppercase(),
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, bottom = 4.dp),
    )
    Column(Modifier.fillMaxWidth()) {
        OptionCard(
            Icons.Rounded.PhoneIphone, stringResource(R.string.flow_dest_device), stringResource(R.string.flow_dest_device_sub),
            selected = destination == PlaylistDestination.DEVICE,
        ) { onDestination(PlaylistDestination.DEVICE) }
        OptionDivider()
        OptionCard(
            Icons.Rounded.Public, stringResource(R.string.flow_dest_yt),
            stringResource(if (signedIn) R.string.flow_dest_yt_sub else R.string.flow_sign_in_needed),
            enabled = signedIn,
            selected = destination == PlaylistDestination.YT_MUSIC,
        ) { onDestination(PlaylistDestination.YT_MUSIC) }
    }
    if (destination == PlaylistDestination.YT_MUSIC && signedIn) {
        Text(
            stringResource(R.string.who_can_see_it).uppercase(),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 8.dp),
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PlaylistPrivacy.entries.filter { it != PlaylistPrivacy.DEVICE }.forEach { option ->
                val on = option == privacy
                val accent = accentColor()
                Box(
                    Modifier
                        .weight(1f)
                        .clip(SquirclePillShape())
                        .background(if (on) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f))
                        .clickable { onPrivacy(option) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(option.label, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = if (on) (if (accent.luminance() > 0.55f) Color.Black else Color.White) else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}
