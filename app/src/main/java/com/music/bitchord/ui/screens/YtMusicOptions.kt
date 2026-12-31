package com.music.bitchord.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import dev.auden.ytmusic.SyncKind
import dev.auden.ytmusic.YtMusicSync

/** What Auden does with the YouTube Music account: tells it what is listened to, and keeps the library the same in both. */
@Composable
internal fun YtMusicOptions() {
    val listens by AppSettings.ytMusicListens.collectAsStateWithLifecycle()
    SettingsGroup(topSpacing = 0.dp, footer = stringResource(R.string.ytmusic_options_footer)) {
        SwitchRow(stringResource(R.string.ytmusic_listens), stringResource(R.string.ytmusic_listens_subtitle), listens, AppSettings::setYtMusicListens)
    }

    val on by YtMusicSync.on.collectAsStateWithLifecycle()
    val status by YtMusicSync.status.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { YtMusicSync.reload() }
    SettingsGroup(header = stringResource(R.string.ytsync_header), footer = stringResource(R.string.ytsync_footer)) {
        val all = SyncKind.entries.toSet()
        SwitchRow(
            title = stringResource(R.string.ytsync_all),
            subtitle = stringResource(
                when (status) {
                    YtMusicSync.Status.WORKING -> R.string.ytsync_working
                    YtMusicSync.Status.FAILED -> R.string.ytsync_failed
                    else -> R.string.ytsync_all_subtitle
                },
            ),
            checked = on == all,
            onChange = { YtMusicSync.setOn(all, it) },
        )
        SyncKind.entries.forEach { kind ->
            RowDivider()
            val (title, subtitle) = when (kind) {
                SyncKind.LIKES -> R.string.ytsync_likes to R.string.ytsync_likes_subtitle
                SyncKind.PLAYLISTS -> R.string.ytsync_playlists to R.string.ytsync_playlists_subtitle
                SyncKind.ALBUMS -> R.string.ytsync_albums to R.string.ytsync_albums_subtitle
                SyncKind.ARTISTS -> R.string.ytsync_artists to R.string.ytsync_artists_subtitle
            }
            SwitchRow(stringResource(title), stringResource(subtitle), kind in on) { YtMusicSync.setOn(kind, it) }
        }
    }
}
