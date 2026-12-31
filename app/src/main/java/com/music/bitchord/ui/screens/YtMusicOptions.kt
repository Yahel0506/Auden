package com.music.bitchord.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.navigation.AppRoute
import dev.auden.ytmusic.SyncKind
import dev.auden.ytmusic.YtMusicSync

/** What Auden does with the YouTube Music account: tells it what is listened to, and the way to what else is kept the same. */
@Composable
internal fun YtMusicOptions(onOpen: (AppRoute) -> Unit) {
    val listens by AppSettings.ytMusicListens.collectAsStateWithLifecycle()
    SettingsGroup(topSpacing = 0.dp) {
        SwitchRow(stringResource(R.string.ytmusic_listens), null, listens, AppSettings::setYtMusicListens)
        RowDivider()
        SettingsRow(title = stringResource(R.string.ytsync_header), onClick = { onOpen(AppRoute.YtMusicSync) })
    }
}

/** The page of the library's sync: what is kept the same in both. */
@Composable
internal fun YtMusicSyncOptions() {
    val on by YtMusicSync.on.collectAsStateWithLifecycle()
    val status by YtMusicSync.status.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { YtMusicSync.reload() }
    val all = SyncKind.entries.toSet()
    SettingsGroup(topSpacing = 0.dp) {
        SwitchRow(
            title = stringResource(R.string.ytsync_all),
            // Only while there is something to say of it.
            subtitle = when (status) {
                YtMusicSync.Status.WORKING -> stringResource(R.string.ytsync_working)
                YtMusicSync.Status.FAILED -> stringResource(R.string.ytsync_failed)
                else -> null
            },
            checked = on == all,
            onChange = { YtMusicSync.setOn(all, it) },
        )
    }
    SettingsGroup {
        SyncKind.entries.forEachIndexed { index, kind ->
            if (index > 0) RowDivider()
            val title = when (kind) {
                SyncKind.LIKES -> R.string.ytsync_likes
                SyncKind.PLAYLISTS -> R.string.ytsync_playlists
                SyncKind.ALBUMS -> R.string.ytsync_albums
                SyncKind.ARTISTS -> R.string.ytsync_artists
            }
            SwitchRow(stringResource(title), null, kind in on) { YtMusicSync.setOn(kind, it) }
        }
    }
}
