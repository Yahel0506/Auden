package com.music.bitchord.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.choose_lyrics_provider
import com.music.bitchord.sharedui.resources.lyrics_provider_current
import com.music.bitchord.sharedui.resources.lyrics_provider_download
import com.music.bitchord.sharedui.resources.lyrics_provider_downloaded
import com.music.bitchord.sharedui.resources.lyrics_provider_fetching
import com.music.bitchord.sharedui.resources.lyrics_provider_found
import com.music.bitchord.sharedui.resources.lyrics_provider_not_fetched
import com.music.bitchord.sharedui.resources.lyrics_provider_not_found
import com.music.bitchord.sharedui.resources.lyrics_provider_remove
import com.music.bitchord.ui.LyricsProviderState
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.player.LyricsProviderMenuState
import com.music.bitchord.ui.player.PlayerBackHandler
import dev.auden.library.lyrics.CurrentLyrics
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource as sharedString

private val PROVIDERS_MAX_HEIGHT = 380.dp

/** Concentric with the card: its corner less the inset the rows sit at. */
private val PROVIDER_ROW_CORNER = ALERT_CORNER - ALERT_ACTION_INSET

/**
 * The lyrics provider chooser, as one of the app's alerts ([AlertScaffold]) over the player: one row per
 * provider, each in a box of its own, the current one's lit. The drawer's twin, for a host with glass of its own.
 */
@Composable
fun LyricsProviderAlert(
    hazeState: HazeState,
    state: LyricsProviderMenuState,
    songTitle: String,
    songKey: String?,
    currentSource: LyricsSource?,
    states: Map<LyricsSource, LyricsProviderState>,
    onSelect: (LyricsSource) -> Unit,
) {
    // Held out here, and with the song it was asked for: the picker is another app, and the queue plays on meanwhile.
    var pickingFor by rememberSaveable { mutableStateOf<String?>(null) }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file ->
        val key = pickingFor
        pickingFor = null
        if (file != null && key != null) CurrentLyrics.onOwnFile(key, file.toString())
    }
    if (!state.open) return
    val savedOrder by AppSettings.lyricsSourceOrder.collectAsStateWithLifecycle()
    val sources = remember(savedOrder) { LyricsSource.ordered(savedOrder) }
    val stored by CurrentLyrics.stored.collectAsStateWithLifecycle()
    val downloading by CurrentLyrics.downloading.collectAsStateWithLifecycle()
    val favorites by AppSettings.lyricsFavorites.collectAsStateWithLifecycle()
    val favorite = songKey?.let { favorites[it] }
    val haptics = rememberHaptics()
    var requestedSource by remember(songTitle) { mutableStateOf<LyricsSource?>(null) }
    val dismiss: () -> Unit = { state.open = false }

    AlertScaffold(hazeState = hazeState, onDismiss = dismiss, width = 300.dp) {
        val close = animatedExit(dismiss)
        // Ahead of the player's own back handlers, so back closes this before the lyrics under it.
        PlayerBackHandler(enabled = true, onBack = close)
        LaunchedEffect(currentSource, requestedSource) {
            if (requestedSource != null && currentSource == requestedSource) close()
        }
        val onSurface = MaterialTheme.colorScheme.onSurface

        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = sharedString(Res.string.choose_lyrics_provider),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
                color = onSurface,
                textAlign = TextAlign.Center,
            )
            if (songTitle.isNotBlank()) {
                Text(
                    text = songTitle,
                    modifier = Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                    color = onSurface.copy(alpha = 0.6f),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                // What the title and the buttons leave, on a screen too short for all of it.
                .weight(1f, fill = false)
                .heightIn(max = PROVIDERS_MAX_HEIGHT)
                .padding(horizontal = ALERT_ACTION_INSET)
                .clip(RoundedCornerShape(PROVIDER_ROW_CORNER).continuous())
                .verticalScroll(rememberScrollState())
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            sources.forEach { source ->
                ProviderRow(
                    source = source,
                    state = states[source] ?: LyricsProviderState.NOT_FETCHED,
                    current = source == currentSource,
                    favorite = source == favorite,
                    stored = source in stored,
                    downloading = source in downloading,
                    onDownload = { CurrentLyrics.onDownload(source) },
                    onRemove = { CurrentLyrics.onRemove(source) },
                    onClick = {
                        // Already here, looked up or downloaded: nothing to wait for.
                        val ready = states[source] == LyricsProviderState.FOUND || source in stored
                        requestedSource = source
                        onSelect(source)
                        if (ready) close()
                    },
                )
            }
        }

        Spacer(Modifier.height(8.dp))
        OwnLyricsRow(
            current = currentSource == LyricsSource.OWN_FILE,
            stored = LyricsSource.OWN_FILE in stored,
            enabled = songKey != null,
            onPick = {
                pickingFor = songKey
                // Lyrics files have no type of their own on Android: a filter would gray most of them out.
                runCatching { filePicker.launch(arrayOf("*/*")) }.onFailure { pickingFor = null }
            },
            onSelect = {
                onSelect(LyricsSource.OWN_FILE)
                close()
            },
            onRemove = { CurrentLyrics.onRemove(LyricsSource.OWN_FILE) },
        )

        Spacer(Modifier.height(14.dp))
        val isFavorite = currentSource != null && favorite == currentSource
        AlertAction(
            label = stringResource(if (isFavorite) R.string.lyrics_favorite_remove else R.string.lyrics_favorite_set),
            emphasised = false,
            enabled = songKey != null && currentSource != null,
            onClick = {
                if (songKey != null && currentSource != null) {
                    haptics.play(Haptic.Select)
                    AppSettings.setLyricsFavorite(songKey, currentSource.takeUnless { isFavorite })
                }
            },
        )
        AlertAction(label = stringResource(R.string.done), emphasised = true, onClick = close)
    }
}

/**
 * The listener's own lyrics, under the providers: a file they pick for this song. It stays out of the list that scrolls, so
 * it is there without looking for it, and it has nothing to fetch: with no file yet the row picks one, with one it uses it,
 * and in use it picks another.
 */
@Composable
private fun OwnLyricsRow(
    current: Boolean,
    stored: Boolean,
    enabled: Boolean,
    onPick: () -> Unit,
    onSelect: () -> Unit,
    onRemove: () -> Unit,
) {
    val haptics = rememberHaptics()
    val onSurface = MaterialTheme.colorScheme.onSurface
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val fill by animateColorAsState(
        targetValue = onSurface.copy(alpha = if (current) 0.28f else if (pressed) 0.16f else 0.09f),
        animationSpec = spring(dampingRatio = 1f, stiffness = 300f),
        label = "ownLyricsFill",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ALERT_ACTION_INSET)
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(PROVIDER_ROW_CORNER).continuous())
            .background(fill)
            .clickable(interactionSource = interactionSource, indication = null, enabled = enabled, role = Role.Button) {
                haptics.play(Haptic.Select)
                if (stored && !current) onSelect() else onPick()
            }
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(if (stored) R.string.lyrics_own else R.string.lyrics_own_add),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 16.sp,
                    fontWeight = if (current) FontWeight.W600 else FontWeight.W400,
                ),
                color = onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    when {
                        current -> R.string.lyrics_own_change
                        stored -> R.string.lyrics_own_use
                        else -> R.string.lyrics_own_formats
                    },
                ),
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 15.sp),
                color = onSurface.copy(alpha = if (current) 0.8f else 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = enabled && stored,
                    role = Role.Button,
                ) {
                    haptics.play(Haptic.Tap)
                    onRemove()
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (stored) SfIcons.Trash else SfIcons.Add,
                contentDescription = if (stored) stringResource(R.string.lyrics_own_remove) else null,
                tint = onSurface.copy(alpha = 0.9f),
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun ProviderRow(
    source: LyricsSource,
    state: LyricsProviderState,
    current: Boolean,
    favorite: Boolean,
    stored: Boolean,
    downloading: Boolean,
    onDownload: () -> Unit,
    onRemove: () -> Unit,
    onClick: () -> Unit,
) {
    val haptics = rememberHaptics()
    val onSurface = MaterialTheme.colorScheme.onSurface
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    // Downloaded lyrics need no lookup, so they can be chosen whatever the online state says.
    val available = state != LyricsProviderState.NOT_FOUND || stored
    val status = when {
        current && stored -> sharedString(Res.string.lyrics_provider_current) + " · " +
            sharedString(Res.string.lyrics_provider_downloaded)
        current -> sharedString(Res.string.lyrics_provider_current)
        stored -> sharedString(Res.string.lyrics_provider_downloaded)
        state == LyricsProviderState.FOUND -> sharedString(Res.string.lyrics_provider_found)
        state == LyricsProviderState.NOT_FOUND -> sharedString(Res.string.lyrics_provider_not_found)
        state == LyricsProviderState.FETCHING -> sharedString(Res.string.lyrics_provider_fetching)
        else -> sharedString(Res.string.lyrics_provider_not_fetched)
    }

    val fill by animateColorAsState(
        targetValue = onSurface.copy(
            alpha = when {
                current -> 0.28f
                pressed -> 0.16f
                else -> 0.09f
            },
        ),
        animationSpec = spring(dampingRatio = 1f, stiffness = 300f),
        label = "providerFill",
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 58.dp)
            .clip(RoundedCornerShape(PROVIDER_ROW_CORNER).continuous())
            .background(fill)
            .selectable(
                selected = current,
                interactionSource = interactionSource,
                indication = null,
                enabled = available,
                role = Role.RadioButton,
            ) {
                if (!current) {
                    haptics.play(Haptic.Select)
                    onClick()
                }
            }
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Only the words fade where there is nothing to choose: the box stays as the others are.
        Column(Modifier.weight(1f).alpha(if (available) 1f else 0.4f)) {
            Text(
                text = source.label,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 16.sp,
                    fontWeight = if (current) FontWeight.W600 else FontWeight.W400,
                ),
                color = onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = status,
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 15.sp),
                color = onSurface.copy(alpha = if (current) 0.8f else 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (state == LyricsProviderState.FETCHING && !current && !downloading) {
            CircularProgressIndicator(
                modifier = Modifier.padding(start = 8.dp).size(16.dp),
                color = onSurface.copy(alpha = 0.7f),
                strokeWidth = 1.75.dp,
            )
        }
        AnimatedVisibility(
            visible = favorite,
            enter = scaleIn(spring(dampingRatio = 1f, stiffness = 300f)) +
                fadeIn(spring(dampingRatio = 1f, stiffness = 300f)),
            exit = scaleOut(spring(dampingRatio = 1f, stiffness = 300f)) +
                fadeOut(spring(dampingRatio = 1f, stiffness = 300f)),
        ) {
            Icon(
                imageVector = SfIcons.StarFill,
                contentDescription = stringResource(R.string.lyrics_favorite),
                tint = onSurface.copy(alpha = 0.95f),
                modifier = Modifier.padding(start = 8.dp).size(18.dp),
            )
        }
        // Keeping a provider's lyrics for this song, without having to use them.
        val canDownload = !stored && !downloading && state != LyricsProviderState.NOT_FOUND
        if (stored || downloading || canDownload) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = !downloading,
                        role = Role.Button,
                    ) {
                        haptics.play(Haptic.Tap)
                        if (stored) onRemove() else onDownload()
                    },
                contentAlignment = Alignment.Center,
            ) {
                when {
                    downloading -> CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        color = onSurface.copy(alpha = 0.7f),
                        strokeWidth = 1.75.dp,
                    )
                    stored -> Icon(
                        imageVector = SfIcons.DownloadedFill,
                        contentDescription = sharedString(Res.string.lyrics_provider_remove),
                        tint = onSurface.copy(alpha = 0.95f),
                        modifier = Modifier.size(22.dp),
                    )
                    else -> Icon(
                        imageVector = SfIcons.Download,
                        contentDescription = sharedString(Res.string.lyrics_provider_download),
                        tint = onSurface.copy(alpha = 0.9f),
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }
    }
}
