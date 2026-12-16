package com.music.bitchord.ui.screens.playereditor

import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.translationLanguageName
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.PlayerTheme
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.player.fullBleedArtworkAvailable
import com.music.bitchord.ui.screens.Chevron
import com.music.bitchord.ui.screens.IllustrationCard
import com.music.bitchord.ui.screens.PreviewTiles
import com.music.bitchord.ui.screens.ROW_INSET
import com.music.bitchord.ui.screens.RowDivider
import com.music.bitchord.ui.screens.SettingsGroup
import com.music.bitchord.ui.screens.SettingsRow
import com.music.bitchord.ui.screens.SliderRow
import com.music.bitchord.ui.screens.backdropMotionPreview
import com.music.bitchord.ui.screens.coverModePreview
import com.music.bitchord.ui.screens.localizedLabel
import com.music.bitchord.ui.screens.playerThemePreview
import com.music.bitchord.ui.screens.thumbnailPreview
import java.util.Locale
import kotlin.math.roundToInt

/** The parts of the player the editor lets you open. Also what a search result points at. */
enum class PlayerEditorZone { BACKGROUND, TOP_BAR, COVER, MINI_LYRICS, VOLUME, LYRICS }

@Composable
internal fun PlayerEditorZone.title(): String = stringResource(
    when (this) {
        PlayerEditorZone.BACKGROUND -> R.string.zone_background
        PlayerEditorZone.TOP_BAR -> R.string.zone_top_bar
        PlayerEditorZone.COVER -> R.string.zone_cover
        PlayerEditorZone.MINI_LYRICS -> R.string.zone_mini_lyrics
        PlayerEditorZone.VOLUME -> R.string.zone_volume
        PlayerEditorZone.LYRICS -> R.string.settings_block_lyrics
    },
)

/** What the sheet of a part asks of the page that holds it: leaving for another screen first closes the sheet. */
internal class EditorActions(
    val windowWidth: Dp,
    val onLyricsSources: () -> Unit,
    val onTranslationLanguage: () -> Unit,
    val onSpotifyCanvasAuth: () -> Unit,
)

/**
 * One part's options in a sheet that stops at half the screen and does not dim it, so the preview above shows each
 * change as it is made. [onHeight] says how tall the content is, for the page to keep the part in view above it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ZoneSheet(
    zone: PlayerEditorZone,
    actions: EditorActions,
    onDismiss: () -> Unit,
    onHeight: (Int) -> Unit,
) {
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.5f).dp
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
        scrimColor = Color.Transparent,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .onSizeChanged { onHeight(it.height) },
        ) {
            Text(
                text = zone.title(),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(start = 22.dp, end = 22.dp, bottom = 2.dp),
            )
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                when (zone) {
                    PlayerEditorZone.BACKGROUND -> BackgroundOptions(actions)
                    PlayerEditorZone.TOP_BAR -> TopBarOptions()
                    PlayerEditorZone.COVER -> CoverOptions(actions.windowWidth)
                    PlayerEditorZone.MINI_LYRICS -> MiniLyricsOptions()
                    PlayerEditorZone.VOLUME -> VolumeOptions()
                    PlayerEditorZone.LYRICS -> LyricsOptions(actions)
                }
                Spacer(Modifier.height(16.dp))
                Spacer(Modifier.navigationBarsPadding())
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
) {
    SettingsRow(
        title = title,
        subtitle = subtitle,
        trailing = { IosSwitch(checked = checked, onCheckedChange = onCheckedChange) },
        onClick = { onCheckedChange(!checked) },
    )
}

@Composable
private fun BackgroundOptions(actions: EditorActions) {
    val playerTheme by AppSettings.playerTheme.collectAsStateWithLifecycle()
    val backdropMotion by AppSettings.backdropMotion.collectAsStateWithLifecycle()
    val backgroundVideo by AppSettings.backgroundVideo.collectAsStateWithLifecycle()
    SettingsGroup(topSpacing = 12.dp) {
        SettingsRow(title = stringResource(R.string.player_theme))
        PreviewTiles(
            items = PlayerTheme.entries.toList(),
            selected = playerTheme,
            label = { it.localizedLabel() },
            onSelect = AppSettings::setPlayerTheme,
            ratio = 0.62f,
            preview = { playerThemePreview(it) },
        )
        // Only the Continuation backdrop has colours to move; the others have their own.
        if (playerTheme == PlayerTheme.DEFAULT) {
            RowDivider(start = ROW_INSET)
            SettingsRow(title = stringResource(R.string.backdrop_motion))
            PreviewTiles(
                items = com.music.bitchord.data.settings.BackdropMotion.entries.toList(),
                selected = backdropMotion,
                label = { it.localizedLabel() },
                onSelect = AppSettings::setBackdropMotion,
                ratio = 1.5f,
                preview = { backdropMotionPreview(it) },
            )
        }
    }
    SettingsGroup(topSpacing = 14.dp) {
        SwitchRow(stringResource(R.string.background_video), backgroundVideo, AppSettings::setBackgroundVideo)
        if (backgroundVideo) {
            RowDivider(start = ROW_INSET)
            SettingsRow(
                title = stringResource(R.string.integrate_spotify_canvas),
                trailing = { Chevron() },
                onClick = actions.onSpotifyCanvasAuth,
            )
        }
    }
}

@Composable
private fun TopBarOptions() {
    val hidePlayerHandle by AppSettings.hidePlayerHandle.collectAsStateWithLifecycle()
    val hideSongStatus by AppSettings.hideSongStatus.collectAsStateWithLifecycle()
    val hideStatusBar by AppSettings.hideStatusBarInPlayer.collectAsStateWithLifecycle()
    SettingsGroup(topSpacing = 12.dp) {
        SwitchRow(
            stringResource(R.string.hide_player_handle),
            hidePlayerHandle,
            AppSettings::setHidePlayerHandle,
            subtitle = stringResource(R.string.hide_player_handle_subtitle),
        )
        RowDivider(start = ROW_INSET)
        SwitchRow(stringResource(R.string.hide_song_status), hideSongStatus, AppSettings::setHideSongStatus)
        RowDivider(start = ROW_INSET)
        SwitchRow(stringResource(R.string.hide_status_bar_in_player), hideStatusBar, AppSettings::setHideStatusBarInPlayer)
    }
}

@Composable
private fun CoverOptions(windowWidth: Dp) {
    val fullBleed by AppSettings.fullBleedArtwork.collectAsStateWithLifecycle()
    val animatedCanvas by AppSettings.animatedCanvas.collectAsStateWithLifecycle()
    val squareVideo by AppSettings.squareVideoThumbnails.collectAsStateWithLifecycle()
    val ink = MaterialTheme.colorScheme.onSurface
    val panel = MaterialTheme.colorScheme.surface
    SettingsGroup(topSpacing = 12.dp) {
        // Left out where the player won't honour it — see [fullBleedArtworkAvailable].
        if (fullBleedArtworkAvailable(windowWidth)) {
            SwitchRow(stringResource(R.string.full_screen_cover_art), fullBleed, AppSettings::setFullBleedArtwork)
            IllustrationCard(height = 120.dp) { coverModePreview(fullBleed, ink, panel) }
            RowDivider(start = ROW_INSET)
        }
        SwitchRow(stringResource(R.string.animated_cover_art), animatedCanvas, AppSettings::setAnimatedCanvas)
        RowDivider(start = ROW_INSET)
        SwitchRow(stringResource(R.string.square_video_thumbnails), squareVideo, AppSettings::setSquareVideoThumbnails)
        IllustrationCard(height = 76.dp) { thumbnailPreview(squareVideo, ink) }
    }
}

@Composable
private fun MiniLyricsOptions() {
    val hideMiniLyrics by AppSettings.hideMiniLyrics.collectAsStateWithLifecycle()
    SettingsGroup(topSpacing = 12.dp) {
        SwitchRow(stringResource(R.string.hide_mini_lyrics), hideMiniLyrics, AppSettings::setHideMiniLyrics)
    }
}

@Composable
private fun VolumeOptions() {
    val hideVolumeBar by AppSettings.hideVolumeBar.collectAsStateWithLifecycle()
    SettingsGroup(topSpacing = 12.dp) {
        SwitchRow(stringResource(R.string.hide_volume_bar), hideVolumeBar, AppSettings::setHideVolumeBar)
    }
}

/** The lyrics screen's options: the sheet of its part, and the card under the preview of it. */
@Composable
internal fun LyricsOptions(actions: EditorActions) {
    val syncedLyrics by AppSettings.syncedLyrics.collectAsStateWithLifecycle()
    val lyricsBlur by AppSettings.lyricsBlur.collectAsStateWithLifecycle()
    val lyricsBlurAmount by AppSettings.lyricsBlurAmount.collectAsStateWithLifecycle()
    val lyricsSources by AppSettings.lyricsSources.collectAsStateWithLifecycle()
    val translationLanguage by AppSettings.translationLanguage.collectAsStateWithLifecycle()
    SettingsGroup(topSpacing = 12.dp) {
        SwitchRow(stringResource(R.string.synced_lyrics), syncedLyrics, AppSettings::setSyncedLyrics)
        // Nothing to choose between while the feature is off.
        if (syncedLyrics) {
            RowDivider(start = ROW_INSET)
            SwitchRow(stringResource(R.string.blur_unfocused_lyrics), lyricsBlur, AppSettings::setLyricsBlur)
            // Only while there is a blur to strengthen; the preview answers the slider.
            if (lyricsBlur) {
                SliderRow(
                    title = stringResource(R.string.lyrics_blur_amount),
                    value = "$lyricsBlurAmount%",
                    sliderValue = lyricsBlurAmount.toFloat(),
                    onSliderValue = { AppSettings.setLyricsBlurAmount((it / 5f).roundToInt() * 5) },
                    valueRange = 0f..100f,
                    steps = 19,
                )
            }
            RowDivider(start = ROW_INSET)
            SettingsRow(
                title = stringResource(R.string.lyrics_sources),
                subtitle = lyricsSources
                    .sortedBy { it.ordinal }
                    .joinToString(", ") { it.label }
                    .ifEmpty { stringResource(R.string.no_lyrics_sources_enabled) },
                trailing = { Chevron() },
                onClick = actions.onLyricsSources,
            )
            RowDivider(start = ROW_INSET)
            SettingsRow(
                title = stringResource(R.string.translation_language),
                subtitle = if (translationLanguage.isBlank()) {
                    stringResource(R.string.translation_language_subtitle)
                } else {
                    translationLanguageName(
                        translationLanguage,
                        AppCompatDelegate.getApplicationLocales().get(0) ?: Locale.getDefault(),
                    )
                },
                trailing = { Chevron() },
                onClick = actions.onTranslationLanguage,
            )
        }
    }
}

/** The settings of the player that are not a part of its picture, under the preview of the main screen. */
@Composable
internal fun PlayerOptions() {
    val keepScreenOn by AppSettings.keepScreenOn.collectAsStateWithLifecycle()
    val swipeCover by AppSettings.swipeCoverToSkip.collectAsStateWithLifecycle()
    val animatedCanvas by AppSettings.animatedCanvas.collectAsStateWithLifecycle()
    val backgroundVideo by AppSettings.backgroundVideo.collectAsStateWithLifecycle()
    val canvasOverCellular by AppSettings.canvasOverCellular.collectAsStateWithLifecycle()
    SettingsGroup(header = stringResource(R.string.player_editor_settings)) {
        SwitchRow(
            stringResource(R.string.keep_screen_on),
            keepScreenOn,
            AppSettings::setKeepScreenOn,
            subtitle = stringResource(R.string.keep_screen_on_subtitle),
        )
        RowDivider(start = ROW_INSET)
        SwitchRow(
            stringResource(R.string.swipe_cover_to_skip),
            swipeCover,
            AppSettings::setSwipeCoverToSkip,
            subtitle = stringResource(R.string.swipe_cover_to_skip_subtitle),
        )
        // A clip loops for as long as its track plays; nothing to ask while both kinds are off.
        if (animatedCanvas || backgroundVideo) {
            RowDivider(start = ROW_INSET)
            SwitchRow(stringResource(R.string.animated_cover_cellular), canvasOverCellular, AppSettings::setCanvasOverCellular)
        }
    }
}
