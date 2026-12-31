package com.music.bitchord.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.ConfirmationAlert
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.components.ModeTransition
import com.music.bitchord.ui.components.glyph
import com.music.bitchord.ui.components.glyphScale
import com.music.bitchord.ui.components.modeName
import dev.auden.dj.voice.OfflineVoice
import dev.auden.profile.DjPhrases
import dev.auden.profile.LyricsLookup
import dev.auden.profile.MusicProfile
import dev.auden.profile.Profiles
import dev.auden.profile.Unavailable
import dev.chrisbanes.haze.HazeState
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * Settings' view of the two modes (see [Profiles]): the selector at the top of the main page, the page of the active
 * one, the two choices that are also reached from Lyrics and Auden DJ, and what is asked about online music.
 * Everything here reads and writes the active mode, and none of it says "profile" or "source" to the listener.
 */

/** A page's title: the mode's own is named by the mode that is on. */
@Composable
internal fun settingsPageTitle(category: SettingsCategory): String {
    if (category != SettingsCategory.PROFILE) return stringResource(category.title)
    val active by Profiles.active.collectAsStateWithLifecycle()
    return stringResource(active.modeName)
}

/** Streaming or Local, what the chosen one is, and the door to its settings. */
@Composable
internal fun ProfileSelector(search: SettingsSearch, onSetUp: () -> Unit) {
    val active by Profiles.active.collectAsStateWithLifecycle()
    // The highlight leaves for the other tile as soon as it is touched, before the mode has changed under the cover.
    val shown = ModeTransition.current?.target ?: active
    SearchableSettingsGroup(search, dividerStart = ROW_INSET, topSpacing = 14.dp) {
        val names = MusicProfile.entries.map {
            stringResource(if (it == MusicProfile.STREAMING) R.string.profile_streaming else R.string.profile_local)
        }
        val abouts = MusicProfile.entries.map {
            stringResource(if (it == MusicProfile.STREAMING) R.string.profile_streaming_about else R.string.profile_local_about)
        }
        row(names[0], names[1], abouts[0], abouts[1], "mode", "offline") { ModeTiles(shown, names, abouts) }
        val setUp = stringResource(if (shown == MusicProfile.STREAMING) R.string.profile_streaming_settings else R.string.profile_local_settings)
        row(setUp, names[0], names[1], "mode") {
            SettingsRow(title = setUp, titleMaxLines = 2, trailing = { Chevron() }, onClick = onSetUp)
        }
    }
}

/** The two tiles, one highlight that slides between them, and the line that says what the chosen one is. */
@Composable
private fun ModeTiles(selected: MusicProfile, names: List<String>, abouts: List<String>) {
    val at = animateFloatAsState(selected.ordinal.toFloat(), spring(dampingRatio = 1f, stiffness = 300f), label = "mode")
    val plate = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.09f)
    val accent = MaterialTheme.colorScheme.primary
    Column(Modifier.fillMaxWidth().padding(horizontal = ROW_INSET - 6.dp, vertical = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().drawBehind {
                val gap = TILE_GAP.toPx()
                val width = (size.width - gap) / 2f
                val place = if (layoutDirection == LayoutDirection.Rtl) 1f - at.value else at.value
                drawRoundRect(plate, Offset(place * (width + gap), 0f), Size(width, size.height), CornerRadius(22.dp.toPx()))
            },
            horizontalArrangement = Arrangement.spacedBy(TILE_GAP),
        ) {
            MusicProfile.entries.forEach { mode ->
                // Where the finger came down, in the window: the change grows from there.
                val touch = remember { arrayOf(Offset.Zero, Offset.Unspecified) }
                val on = mode == selected
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(22.dp))
                        .onGloballyPositioned { touch[0] = it.positionInWindow() }
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                touch[1] = touch[0] + awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial).position
                            }
                        }
                        .selectable(selected = on, role = Role.Tab) { ModeTransition.request(mode, touch[1]) }
                        .padding(vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(Modifier.height(48.dp), contentAlignment = Alignment.Center) {
                        Icon(mode.glyph, contentDescription = null, tint = accent, modifier = Modifier.size(48.dp * mode.glyphScale))
                    }
                    Text(
                        names[mode.ordinal],
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        // Both lines are laid out, one over the other, so the block keeps its height as they cross.
        Box(Modifier.fillMaxWidth().padding(top = 10.dp, start = 6.dp, end = 6.dp)) {
            MusicProfile.entries.forEach { mode ->
                Text(
                    abouts[mode.ordinal],
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer { alpha = (1f - abs(at.value - mode.ordinal)).coerceIn(0f, 1f) }
                        .then(if (mode == selected) Modifier else Modifier.clearAndSetSemantics {}),
                )
            }
        }
    }
}

private val TILE_GAP = 4.dp

/** The mode awaiting a yes before it is put back as it came; asked by [ProfilePrompts]. */
private var resetAsked by mutableStateOf<MusicProfile?>(null)

/** The page of the active mode: blocks headed by the question each answers, every row saying what it does as set. */
@Composable
internal fun ProfileSettingsGroups(search: SettingsSearch, onLocalMusic: () -> Unit) {
    val active by Profiles.active.collectAsStateWithLifecycle()
    val settings by Profiles.settings.collectAsStateWithLifecycle()
    val streaming = active == MusicProfile.STREAMING
    val name = stringResource(active.modeName)

    if (search.inPage) ModeHeading(active)

    if (streaming) {
        SearchableSettingsGroup(search, header = stringResource(R.string.profile_where_online), dividerStart = ROW_INSET) {
            val onlyPhone = stringResource(R.string.profile_only_this_phone)
            val home = stringResource(R.string.home_section)
            val homeOn = stringResource(R.string.profile_online_home)
            row(home, name, homeOn) {
                ModeSwitch(home, if (settings.sourcesInHome) homeOn else onlyPhone, settings.sourcesInHome) { on ->
                    Profiles.update { it.copy(sourcesInHome = on) }
                }
            }
            val searchTitle = stringResource(R.string.search)
            val searchOn = stringResource(R.string.profile_online_search)
            row(searchTitle, name, searchOn) {
                ModeSwitch(searchTitle, if (settings.sourcesInSearch) searchOn else onlyPhone, settings.sourcesInSearch) { on ->
                    Profiles.update { it.copy(sourcesInSearch = on) }
                }
            }
            val library = stringResource(R.string.library)
            val libraryOn = stringResource(R.string.profile_online_library)
            row(library, name, libraryOn) {
                ModeSwitch(library, if (settings.sourcesInLibrary) libraryOn else onlyPhone, settings.sourcesInLibrary) { on ->
                    Profiles.update { it.copy(sourcesInLibrary = on) }
                }
            }
        }
        if (settings.sourcesInHome) SearchableSettingsGroup(search, header = stringResource(R.string.profile_home_mix), dividerStart = ROW_INSET) {
            val fromPhone = stringResource(R.string.profile_from_phone, settings.homeLocalWeight)
            val internet = stringResource(R.string.profile_end_internet)
            val phone = stringResource(R.string.profile_end_phone)
            row(fromPhone, internet, phone, name, "home", "algorithm") {
                HomeMix(fromPhone, internet, phone, settings.homeLocalWeight)
            }
        }
        SearchableSettingsGroup(search, header = stringResource(R.string.profile_without_connection), dividerStart = ROW_INSET) {
            val songs = stringResource(R.string.profile_cant_play)
            row(songs, name, "offline", stringResource(R.string.profile_dimmed), stringResource(R.string.profile_hidden)) {
                UnavailableChoice(songs, settings.unavailable, local = false)
            }
            val recommend = stringResource(R.string.profile_picks_available)
            row(recommend, name, "offline", "top picks") {
                ModeSwitch(
                    recommend,
                    stringResource(if (settings.recommendAvailableOnly) R.string.profile_picks_on else R.string.profile_picks_off),
                    settings.recommendAvailableOnly,
                ) { on -> Profiles.update { it.copy(recommendAvailableOnly = on) } }
            }
        }
    } else {
        // The main page's search finds Local music by its own row.
        if (search.inPage) {
            SearchableSettingsGroup(search, header = stringResource(R.string.profile_what_music), dividerStart = ROW_INSET) {
                val title = stringResource(R.string.local_music_device)
                row(title, name) {
                    SettingsRow(
                        title = title,
                        subtitle = stringResource(R.string.profile_local_music_about),
                        trailing = { Chevron() },
                        onClick = onLocalMusic,
                    )
                }
            }
        }
        SearchableSettingsGroup(search, header = stringResource(R.string.profile_not_on_phone), dividerStart = ROW_INSET) {
            row(name, "offline", stringResource(R.string.profile_dimmed), stringResource(R.string.profile_hidden)) {
                UnavailableChoice(null, settings.unavailable, local = true)
            }
        }
    }

    SearchableSettingsGroup(search, header = stringResource(R.string.profile_looks_up), dividerStart = ROW_INSET) {
        val artwork = stringResource(R.string.profile_artwork)
        row(artwork, name, "artwork", "cover", "metadata", "internet") {
            ModeSwitch(
                artwork,
                stringResource(if (settings.onlineArtwork) R.string.profile_artwork_on else R.string.profile_artwork_off),
                settings.onlineArtwork,
            ) { on -> Profiles.update { it.copy(onlineArtwork = on) } }
        }
        // On the main page's search these two answer from Lyrics and from Auden DJ: once is enough.
        if (search.inPage) {
            val lyrics = stringResource(R.string.profile_lyrics)
            row(lyrics, name, "lyrics", "internet") { LyricsLookupChoice(lyrics) }
            val dj = stringResource(R.string.profile_dj)
            row(dj, name, "dj", "internet") { DjPhrasesChoice(dj, offerDownload = true) }
        }
        val stats = stringResource(R.string.profile_stats)
        row(stats, name, "scrobble", "last.fm", "listenbrainz", "stats", "internet") {
            ModeSwitch(
                stats,
                stringResource(if (settings.statsOnline) R.string.profile_stats_on else R.string.profile_stats_off),
                settings.statsOnline,
            ) { on -> Profiles.update { it.copy(statsOnline = on) } }
        }
    }

    SearchableSettingsGroup(search, dividerStart = ROW_INSET) {
        val reset = stringResource(if (streaming) R.string.profile_reset_streaming else R.string.profile_reset_local)
        row(reset, name, "reset", "mode") {
            DestructiveRow(label = reset, color = MaterialTheme.colorScheme.error, onClick = { resetAsked = active })
        }
    }
}

/** The mode's glyph over its page, and that what follows is its alone. */
@Composable
private fun ModeHeading(mode: MusicProfile) {
    Column(
        Modifier.fillMaxWidth().padding(start = 32.dp, end = 32.dp, top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(mode.glyph, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(56.dp * mode.glyphScale))
        Text(
            stringResource(if (mode == MusicProfile.STREAMING) R.string.profile_only_in_streaming else R.string.profile_only_in_local),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** How much of Home's recommendations are the phone's own music: more of it towards the end of the slider. */
@Composable
private fun HomeMix(value: String, internet: String, phone: String, weight: Int) {
    Column(Modifier.padding(bottom = 10.dp)) {
        SliderRow(
            title = value,
            value = "",
            sliderValue = weight.toFloat(),
            onSliderValue = { next -> Profiles.update { it.copy(homeLocalWeight = (next / 5f).roundToInt() * 5) } },
            valueRange = 0f..100f,
            steps = 19,
        )
        Row(Modifier.fillMaxWidth().padding(horizontal = ROW_INSET), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(internet, phone).forEach {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Dimmed or hidden, as two pictures, and what that means in the mode that is on. */
@Composable
private fun UnavailableChoice(title: String?, selected: Unavailable, local: Boolean) {
    val dimmed = stringResource(R.string.profile_dimmed)
    val hidden = stringResource(R.string.profile_hidden)
    val ink = MaterialTheme.colorScheme.primary
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        if (title != null) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 6.dp),
            )
        }
        PreviewTiles(
            items = listOf(Unavailable.DIM, Unavailable.HIDE),
            selected = selected,
            label = { if (it == Unavailable.DIM) dimmed else hidden },
            onSelect = { choice -> Profiles.update { it.copy(unavailable = choice) } },
            ratio = 1.8f,
        ) { unavailablePreview(it, ink) }
        About(
            stringResource(
                when {
                    selected == Unavailable.DIM -> R.string.profile_dimmed_about
                    local -> R.string.profile_hidden_local_about
                    else -> R.string.profile_hidden_about
                },
            ),
        )
    }
}

/** The line under a choice that says what it does as set. */
@Composable
private fun About(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, bottom = 14.dp),
    )
}

/** Whether lyrics are searched for: the same value on the mode's page and among the lyrics settings. */
@Composable
internal fun LyricsLookupChoice(title: String) {
    val settings by Profiles.settings.collectAsStateWithLifecycle()
    ModeChoice(
        title = title,
        options = listOf(
            stringResource(R.string.profile_lyrics_auto),
            stringResource(R.string.profile_lyrics_ask),
            stringResource(R.string.profile_lyrics_never),
        ),
        selected = settings.lyrics.ordinal,
        about = stringResource(
            when (settings.lyrics) {
                LyricsLookup.AUTO -> R.string.profile_lyrics_auto_about
                LyricsLookup.ON_REQUEST -> R.string.profile_lyrics_ask_about
                LyricsLookup.NEVER -> R.string.profile_lyrics_never_about
            },
        ),
    ) { index -> Profiles.update { it.copy(lyrics = LyricsLookup.entries[index]) } }
}

/**
 * Which DJ speaks: the same value on the mode's page and on Auden DJ's. Downloaded lines with no downloaded voice are
 * a silent DJ, so that is said here, with the way to get it where [offerDownload].
 */
@Composable
internal fun DjPhrasesChoice(title: String, offerDownload: Boolean) {
    val settings by Profiles.settings.collectAsStateWithLifecycle()
    Column {
        ModeChoice(
            title = title,
            options = listOf(stringResource(R.string.profile_dj_ai), stringResource(R.string.profile_dj_downloaded)),
            selected = settings.djPhrases.ordinal,
            about = stringResource(
                if (settings.djPhrases == DjPhrases.AI) R.string.profile_dj_ai_about else R.string.profile_dj_downloaded_about,
            ),
        ) { index -> Profiles.update { it.copy(djPhrases = DjPhrases.entries[index]) } }
        val language by AppSettings.djLanguage.collectAsStateWithLifecycle()
        val revision by OfflineVoice.revision.collectAsStateWithLifecycle()
        val progress by OfflineVoice.progress.collectAsStateWithLifecycle()
        val context = LocalContext.current
        val ready = remember(language, revision, progress.running) { OfflineVoice.ready(context, language) }
        if (settings.djPhrases == DjPhrases.DOWNLOADED && !ready) {
            Text(
                stringResource(R.string.profile_dj_missing),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = ROW_INSET).padding(bottom = if (offerDownload) 0.dp else 12.dp),
            )
            if (offerDownload) OfflineVoiceDownload(language)
        }
    }
}

@Composable
private fun ModeSwitch(title: String, about: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    SettingsRow(
        title = title,
        titleMaxLines = 2,
        subtitle = about,
        trailing = { IosSwitch(checked = checked, onCheckedChange = onChange) },
        onClick = { onChange(!checked) },
    )
}

@Composable
private fun ModeChoice(title: String, options: List<String>, selected: Int, about: String, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
        Column(Modifier.padding(horizontal = ROW_INSET)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            SegmentedControl(
                options = options,
                selectedIndex = selected,
                onSelect = onSelect,
                modifier = Modifier.padding(top = 10.dp),
            )
        }
        Text(
            about,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = ROW_INSET, end = ROW_INSET, top = 10.dp),
        )
    }
}

/** What is asked about the modes: that Streaming needs online music, whether to switch once there is, and a reset. */
@Composable
internal fun ProfilePrompts(hazeState: HazeState, onSources: () -> Unit) {
    val needsSource by Profiles.needsSource.collectAsStateWithLifecycle()
    val ask by Profiles.askStreaming.collectAsStateWithLifecycle()
    if (needsSource) {
        ConfirmationAlert(
            hazeState = hazeState,
            title = stringResource(R.string.profile_no_source_title),
            description = stringResource(R.string.profile_no_source_body),
            confirmLabel = stringResource(R.string.profile_no_source_button),
            onConfirm = {
                Profiles.dismissNeedsSource()
                onSources()
            },
            onDismiss = Profiles::dismissNeedsSource,
        )
    } else if (ask) {
        ConfirmationAlert(
            hazeState = hazeState,
            title = stringResource(R.string.profile_ask_title),
            description = stringResource(R.string.profile_ask_body),
            confirmLabel = stringResource(R.string.profile_ask_confirm),
            onConfirm = {
                Profiles.dismissAskStreaming()
                ModeTransition.request(MusicProfile.STREAMING)
            },
            onDismiss = Profiles::dismissAskStreaming,
        )
    }
    resetAsked?.let { mode ->
        val streaming = mode == MusicProfile.STREAMING
        ConfirmationAlert(
            hazeState = hazeState,
            title = stringResource(if (streaming) R.string.profile_reset_streaming_ask else R.string.profile_reset_local_ask),
            description = stringResource(R.string.profile_reset_body),
            confirmLabel = stringResource(R.string.profile_reset_confirm),
            onConfirm = {
                Profiles.reset(mode)
                resetAsked = null
            },
            onDismiss = { resetAsked = null },
        )
    }
}
