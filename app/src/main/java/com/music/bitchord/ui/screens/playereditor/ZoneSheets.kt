package com.music.bitchord.ui.screens.playereditor

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.BackdropMotion
import com.music.bitchord.data.settings.CoverMode
import com.music.bitchord.data.settings.PlayerTheme
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.icons.BitChordIcons
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.player.fullBleedArtworkAvailable
import com.music.bitchord.ui.screens.Chevron
import com.music.bitchord.ui.screens.localizedLabel

/** The parts of the player the editor lets you open. Also what a search result points at. */
enum class PlayerEditorZone { BACKGROUND, TOP_BAR, COVER, MINI_LYRICS, VOLUME, LYRICS }

/** The cards of the strip under the preview, one per option that is not a part of the player's picture. */
enum class PlayerEditorOption(val onLyrics: Boolean) {
    KEEP_SCREEN_ON(false),
    SWIPE_COVER(false),
    CELLULAR(false),
    SYNCED_LYRICS(true),
    BLUR(true),
    BLUR_AMOUNT(true),
    LYRICS_SOURCES(true),
    TRANSLATION(true),
}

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

@Composable
private fun EditorSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) =
    IosSwitch(checked = checked, onCheckedChange = onCheckedChange, offTrack = EditorOffTrack)

/** A card that shows or hides a part of the player: on shows it, off takes it away. */
@Composable
private fun partCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, shown: Boolean, onShown: (Boolean) -> Unit) =
    OptionCard(null, icon, title, subtitle, onClick = { onShown(!shown) }) { EditorSwitch(shown, onShown) }

/** The options of one part of the player, as the same rows as the list of the others. */
@Composable
internal fun zoneCards(zone: PlayerEditorZone, actions: EditorActions): List<OptionCard> = when (zone) {
    PlayerEditorZone.BACKGROUND -> backgroundCards(actions)
    PlayerEditorZone.TOP_BAR -> topBarCards()
    PlayerEditorZone.COVER -> coverCards(actions.windowWidth)
    PlayerEditorZone.MINI_LYRICS -> {
        val hideMiniLyrics by AppSettings.hideMiniLyrics.collectAsStateWithLifecycle()
        listOf(
            partCard(
                BitChordIcons.LyricsQuote, stringResource(R.string.zone_mini_lyrics),
                stringResource(R.string.element_mini_lyrics_desc), !hideMiniLyrics,
            ) { AppSettings.setHideMiniLyrics(!it) },
        )
    }
    PlayerEditorZone.VOLUME -> {
        val hideVolumeBar by AppSettings.hideVolumeBar.collectAsStateWithLifecycle()
        listOf(
            partCard(
                SfIcons.VolumeUp, stringResource(R.string.zone_volume),
                stringResource(R.string.element_volume_desc), !hideVolumeBar,
            ) { AppSettings.setHideVolumeBar(!it) },
        )
    }
    PlayerEditorZone.LYRICS -> optionCards(lyrics = true, actions = actions)
}

@Composable
private fun backgroundCards(actions: EditorActions): List<OptionCard> {
    val playerTheme by AppSettings.playerTheme.collectAsStateWithLifecycle()
    val backdropMotion by AppSettings.backdropMotion.collectAsStateWithLifecycle()
    val backgroundVideo by AppSettings.backgroundVideo.collectAsStateWithLifecycle()
    val themeLabel: @Composable (PlayerTheme) -> String = { it.localizedLabel() }
    val motionLabel: @Composable (BackdropMotion) -> String = { it.localizedLabel() }
    return buildList {
        add(
            OptionCard(
                null, SfIcons.EdPalette, stringResource(R.string.player_theme),
                choice = { WordChoice(PlayerTheme.entries.toList(), playerTheme, themeLabel, AppSettings::setPlayerTheme) },
            ),
        )
        // Only the Continuation backdrop has colours to move; the others have their own.
        if (playerTheme == PlayerTheme.DEFAULT) {
            add(
                OptionCard(
                    null, SfIcons.EdWind, stringResource(R.string.backdrop_motion),
                    choice = { WordChoice(BackdropMotion.entries.toList(), backdropMotion, motionLabel, AppSettings::setBackdropMotion) },
                ),
            )
        }
        add(
            OptionCard(
                null, SfIcons.EdFilm, stringResource(R.string.background_video), stringResource(R.string.element_bg_video_desc),
                onClick = { AppSettings.setBackgroundVideo(!backgroundVideo) },
            ) { EditorSwitch(backgroundVideo, AppSettings::setBackgroundVideo) },
        )
        if (backgroundVideo) {
            add(
                OptionCard(null, SfIcons.EdLink, stringResource(R.string.integrate_spotify_canvas), onClick = actions.onSpotifyCanvasAuth) {
                    Chevron()
                },
            )
        }
    }
}

@Composable
private fun topBarCards(): List<OptionCard> {
    val hidePlayerHandle by AppSettings.hidePlayerHandle.collectAsStateWithLifecycle()
    val hideSongStatus by AppSettings.hideSongStatus.collectAsStateWithLifecycle()
    val hideStatusBar by AppSettings.hideStatusBarInPlayer.collectAsStateWithLifecycle()
    return listOf(
        partCard(SfIcons.EdMinus, stringResource(R.string.element_handle), stringResource(R.string.element_handle_desc), !hidePlayerHandle) {
            AppSettings.setHidePlayerHandle(!it)
        },
        partCard(SfIcons.EdNoteList, stringResource(R.string.element_song_source), stringResource(R.string.element_song_source_desc), !hideSongStatus) {
            AppSettings.setHideSongStatus(!it)
        },
        partCard(SfIcons.EdClock, stringResource(R.string.element_status_bar), stringResource(R.string.element_status_bar_desc), !hideStatusBar) {
            AppSettings.setHideStatusBarInPlayer(!it)
        },
    )
}

@Composable
private fun coverCards(windowWidth: Dp): List<OptionCard> {
    val coverMode by AppSettings.coverMode.collectAsStateWithLifecycle()
    val coverLabel: @Composable (CoverMode) -> String = { it.localizedLabel() }
    val animatedCanvas by AppSettings.animatedCanvas.collectAsStateWithLifecycle()
    val squareVideo by AppSettings.squareVideoThumbnails.collectAsStateWithLifecycle()
    return buildList {
        // Left out where the player won't honour it — see [fullBleedArtworkAvailable].
        if (fullBleedArtworkAvailable(windowWidth)) {
            add(
                OptionCard(
                    null, SfIcons.EdFullscreen, stringResource(R.string.cover_mode),
                    choice = { WordChoice(CoverMode.entries.toList(), coverMode, coverLabel, AppSettings::setCoverMode) },
                ),
            )
        }
        add(
            OptionCard(
                null, SfIcons.EdPlaySquare, stringResource(R.string.animated_cover_art), stringResource(R.string.element_cover_animated_desc),
                onClick = { AppSettings.setAnimatedCanvas(!animatedCanvas) },
            ) { EditorSwitch(animatedCanvas, AppSettings::setAnimatedCanvas) },
        )
        add(
            OptionCard(
                null, SfIcons.EdCrop, stringResource(R.string.square_video_thumbnails), stringResource(R.string.element_cover_square_desc),
                onClick = { AppSettings.setSquareVideoThumbnails(!squareVideo) },
            ) { EditorSwitch(squareVideo, AppSettings::setSquareVideoThumbnails) },
        )
    }
}

/** A few words to choose between, in a row: the preview above shows what each one does. */
@Composable
internal fun <T> WordChoice(items: List<T>, selected: T, label: @Composable (T) -> String, onSelect: (T) -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 2.dp)
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .background(Color.Black.copy(alpha = 0.3f))
            .padding(3.dp),
    ) {
        items.forEach { item ->
            val on = item == selected
            androidx.compose.foundation.layout.Box(
                Modifier
                    .weight(1f)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(9.dp))
                    .background(if (on) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                    .clickable { onSelect(item) }
                    .padding(vertical = 9.dp),
                contentAlignment = androidx.compose.ui.Alignment.Center,
            ) {
                Text(
                    label(item),
                    color = if (on) Color.White else Color.White.copy(alpha = 0.75f),
                    fontSize = 13.sp,
                    fontWeight = if (on) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
