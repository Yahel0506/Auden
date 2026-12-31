package com.music.bitchord.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.ConfirmationAlert
import com.music.bitchord.ui.components.IosSwitch
import dev.auden.dj.voice.OfflineVoice
import dev.auden.profile.DjPhrases
import dev.auden.profile.LyricsLookup
import dev.auden.profile.MusicProfile
import dev.auden.profile.Profiles
import dev.auden.profile.Unavailable
import dev.chrisbanes.haze.HazeState
import kotlin.math.roundToInt

/*
 * Settings' view of the profiles (see [Profiles]): the selector at the top of the main page, the page that sets up the
 * active one, the two choices that are also reached from Lyrics and Auden DJ, and what is asked about music sources.
 * Everything here reads and writes the active profile.
 */

/** Streaming or Local, as two pictures, and the door to what the chosen one does. */
@Composable
internal fun ProfileSelector(search: SettingsSearch, onSetUp: () -> Unit) {
    val active by Profiles.active.collectAsStateWithLifecycle()
    SearchableSettingsGroup(search, dividerStart = ROW_INSET, topSpacing = 14.dp) {
        val streaming = stringResource(R.string.profile_streaming)
        val local = stringResource(R.string.profile_local)
        row(streaming, local, "profile", "mode", "offline") {
            val ink = MaterialTheme.colorScheme.primary
            Spacer(Modifier.height(12.dp))
            PreviewTiles(
                items = MusicProfile.entries.toList(),
                selected = active,
                label = { if (it == MusicProfile.STREAMING) streaming else local },
                onSelect = Profiles::choose,
                ratio = 1.5f,
            ) { profilePreview(it, ink) }
        }
        val setUp = stringResource(R.string.profile_setup)
        row(setUp, streaming, local, "profile", "mode") {
            SettingsRow(title = setUp, trailing = { Chevron() }, onClick = onSetUp)
        }
    }
}

/** The page of the active profile: what music it uses, what of the internet, and the way back to how it came. */
@Composable
internal fun ProfileSettingsGroups(search: SettingsSearch) {
    val active by Profiles.active.collectAsStateWithLifecycle()
    val settings by Profiles.settings.collectAsStateWithLifecycle()
    val streaming = active == MusicProfile.STREAMING
    val name = stringResource(if (streaming) R.string.profile_streaming else R.string.profile_local)

    SearchableSettingsGroup(search, header = stringResource(R.string.profile_content), dividerStart = ROW_INSET) {
        // Local is the device's music and nothing else: there is nothing to choose about sources.
        if (streaming) {
            val home = stringResource(R.string.profile_sources_home)
            row(home, name, "sources", "streaming") {
                ProfileSwitch(home, settings.sourcesInHome) { on -> Profiles.update { it.copy(sourcesInHome = on) } }
            }
            val searchTitle = stringResource(R.string.profile_sources_search)
            row(searchTitle, name, "sources", "streaming") {
                ProfileSwitch(searchTitle, settings.sourcesInSearch) { on -> Profiles.update { it.copy(sourcesInSearch = on) } }
            }
            val library = stringResource(R.string.profile_sources_library)
            row(library, name, "sources", "streaming") {
                ProfileSwitch(library, settings.sourcesInLibrary) { on -> Profiles.update { it.copy(sourcesInLibrary = on) } }
            }
            val mix = stringResource(R.string.home_mix_title)
            row(mix, name, "home", "local", "library", "algorithm", "shelves") {
                SliderRow(
                    title = mix,
                    value = stringResource(R.string.home_mix_value, settings.homeLocalWeight),
                    sliderValue = settings.homeLocalWeight.toFloat(),
                    onSliderValue = { value -> Profiles.update { it.copy(homeLocalWeight = (value / 5f).roundToInt() * 5) } },
                    valueRange = 0f..100f,
                    steps = 19,
                )
            }
            val recommend = stringResource(R.string.profile_recommend_here)
            row(recommend, name, "offline", "recommended", "top picks") {
                ProfileSwitch(recommend, settings.recommendAvailableOnly) { on -> Profiles.update { it.copy(recommendAvailableOnly = on) } }
            }
        }
        val unavailable = stringResource(R.string.profile_unavailable_songs)
        row(unavailable, name, "offline", "hide", "dim") {
            ProfileChoice(
                title = unavailable,
                options = listOf(stringResource(R.string.profile_hide), stringResource(R.string.profile_dim)),
                selected = settings.unavailable.ordinal,
            ) { index -> Profiles.update { it.copy(unavailable = Unavailable.entries[index]) } }
        }
    }

    SearchableSettingsGroup(search, header = stringResource(R.string.profile_internet), dividerStart = ROW_INSET) {
        val artwork = stringResource(R.string.profile_artwork)
        row(artwork, name, "artwork", "cover", "metadata", "internet") {
            ProfileSwitch(artwork, settings.onlineArtwork) { on -> Profiles.update { it.copy(onlineArtwork = on) } }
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
            ProfileSwitch(stats, settings.statsOnline) { on -> Profiles.update { it.copy(statsOnline = on) } }
        }
    }

    SearchableSettingsGroup(search, dividerStart = ROW_INSET) {
        val reset = stringResource(R.string.profile_reset)
        row(reset, name, "reset", "profile", "mode") {
            DestructiveRow(label = reset, color = MaterialTheme.colorScheme.error, onClick = { Profiles.reset(active) })
        }
    }
}

/** Whether lyrics are searched for: the same value on the profile's page and among the lyrics settings. */
@Composable
internal fun LyricsLookupChoice(title: String) {
    val settings by Profiles.settings.collectAsStateWithLifecycle()
    ProfileChoice(
        title = title,
        options = listOf(
            stringResource(R.string.profile_lyrics_auto),
            stringResource(R.string.profile_lyrics_ask),
            stringResource(R.string.profile_lyrics_never),
        ),
        selected = settings.lyrics.ordinal,
    ) { index -> Profiles.update { it.copy(lyrics = LyricsLookup.entries[index]) } }
}

/**
 * Which DJ speaks: the same value on the profile's page and on Auden DJ's. Downloaded lines with no downloaded voice are
 * a silent DJ, so that is said here, with the way to get it where [offerDownload].
 */
@Composable
internal fun DjPhrasesChoice(title: String, offerDownload: Boolean) {
    val settings by Profiles.settings.collectAsStateWithLifecycle()
    Column {
        ProfileChoice(
            title = title,
            options = listOf(stringResource(R.string.profile_dj_ai), stringResource(R.string.profile_dj_downloaded)),
            selected = settings.djPhrases.ordinal,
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
private fun ProfileSwitch(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    SettingsRow(
        title = title,
        trailing = { IosSwitch(checked = checked, onCheckedChange = onChange) },
        onClick = { onChange(!checked) },
    )
}

@Composable
private fun ProfileChoice(title: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = ROW_INSET, vertical = 14.dp)) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        SegmentedControl(
            options = options,
            selectedIndex = selected,
            onSelect = onSelect,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

/** What is asked about music sources: that Streaming needs one, and, when the first appears, whether to switch. */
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
            onConfirm = { Profiles.answerAskStreaming(true) },
            onDismiss = { Profiles.answerAskStreaming(false) },
        )
    }
}
