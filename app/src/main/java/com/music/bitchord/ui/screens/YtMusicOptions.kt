package com.music.bitchord.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings

/** What Auden does with the YouTube Music account: shows its library, tells it what is listened to. */
@Composable
internal fun YtMusicOptions() {
    val library by AppSettings.ytMusicLibrary.collectAsStateWithLifecycle()
    val listens by AppSettings.ytMusicListens.collectAsStateWithLifecycle()
    SettingsGroup(topSpacing = 0.dp, footer = stringResource(R.string.ytmusic_options_footer)) {
        SwitchRow(stringResource(R.string.ytmusic_library), stringResource(R.string.ytmusic_library_subtitle), library, AppSettings::setYtMusicLibrary)
        RowDivider(start = ROW_INSET)
        SwitchRow(stringResource(R.string.ytmusic_listens), stringResource(R.string.ytmusic_listens_subtitle), listens, AppSettings::setYtMusicListens)
    }
}
