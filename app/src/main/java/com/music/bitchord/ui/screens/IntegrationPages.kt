package com.music.bitchord.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.ui.components.RemoveRed
import com.music.bitchord.R
import com.music.bitchord.data.scrobbling.ResonanceManager
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.components.IosSwitch
import com.music.bitchord.ui.components.ServiceLogo
import com.music.bitchord.ui.icons.SfIcons
import com.music.bitchord.ui.navigation.AppRoute
import dev.auden.library.Service
import dev.auden.transfer.TransferSession
import dev.auden.transfer.services.ServiceConnect
import kotlin.math.roundToInt

/** The services outside Auden that the account can be connected to, in the order the page lists them. */
enum class Integration(internal val service: Service? = null) {
    YT_MUSIC(Service.YT_MUSIC),
    SPOTIFY(Service.SPOTIFY),
    APPLE_MUSIC(Service.APPLE_MUSIC),
    TIDAL(Service.TIDAL),
    DISCORD,
    LASTFM,
    LISTENBRAINZ,
    RESONANCE,
}

/** What the pages ask of the activity, which draws the sign-ins and the alerts over them. */
enum class IntegrationAsk { CONNECT_YT, SWITCH_YT_PROFILE, SIGN_OUT_YT, CONNECT_SPOTIFY, LASTFM, LISTENBRAINZ, RESONANCE }

/** A service as the list shows it: whether there is a session with it, and what is worth saying of that session. */
private class IntegrationState(val connected: Boolean, val note: String? = null)

/** "Account & integrations" and the page of each service, whichever [route] is. */
@Composable
fun IntegrationPages(
    route: AppRoute,
    ytConnected: Boolean,
    ytProfile: String?,
    onOpen: (AppRoute) -> Unit,
    onAsk: (IntegrationAsk) -> Unit,
    contentPadding: PaddingValues,
) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(contentPadding)) {
        if (route == AppRoute.YtMusicSync) {
            SettingsPageTitle(stringResource(R.string.ytsync_header))
            YtMusicSyncOptions()
        } else when (val which = (route as? AppRoute.Integration)?.which) {
            null -> {
                SettingsPageTitle(stringResource(R.string.account_integrations))
                // Who is listening, as Auden knows them: the account here is the Auden profile, not a service's.
                AudenProfileCard()
                IntegrationList(ytConnected, ytProfile, onOpen, onAsk)
            }
            else -> {
                SettingsPageTitle(which.label())
                IntegrationOptions(which, integrationState(which, ytConnected, ytProfile), ytProfile, onOpen, onAsk)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

/** Every service: those connected say so and open their options; the rest connect from here. */
@Composable
private fun IntegrationList(
    ytConnected: Boolean,
    ytProfile: String?,
    onOpen: (AppRoute) -> Unit,
    onAsk: (IntegrationAsk) -> Unit,
) {
    SettingsGroup(header = stringResource(R.string.integrations)) {
        Integration.entries.forEachIndexed { index, which ->
            val state = integrationState(which, ytConnected, ytProfile)
            if (index > 0) RowDivider(start = 66.dp)
            SettingsRow(
                iconContent = { IntegrationMark(which) },
                title = which.label(),
                subtitle = state.note,
                trailing = {
                    if (state.connected) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.connected),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.width(6.dp))
                            Chevron()
                        }
                    } else {
                        Text(
                            stringResource(R.string.transfer_connect),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                                .padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                },
                onClick = { if (state.connected) which.open(onOpen) else which.connect(onOpen, onAsk) },
            )
        }
    }
}

private fun Integration.open(onOpen: (AppRoute) -> Unit) =
    onOpen(if (this == Integration.DISCORD) AppRoute.Discord else AppRoute.Integration(this))

private fun Integration.connect(onOpen: (AppRoute) -> Unit, onAsk: (IntegrationAsk) -> Unit) = when (this) {
    Integration.YT_MUSIC -> onAsk(IntegrationAsk.CONNECT_YT)
    Integration.SPOTIFY -> onAsk(IntegrationAsk.CONNECT_SPOTIFY)
    Integration.APPLE_MUSIC -> ServiceConnect.request(Service.APPLE_MUSIC, thenTransfer = false)
    Integration.TIDAL -> ServiceConnect.request(Service.TIDAL, thenTransfer = false)
    // Its page is where it is connected from, and what it would share is there to read first.
    Integration.DISCORD -> onOpen(AppRoute.Discord)
    Integration.LASTFM -> onAsk(IntegrationAsk.LASTFM)
    Integration.LISTENBRAINZ -> onAsk(IntegrationAsk.LISTENBRAINZ)
    Integration.RESONANCE -> onAsk(IntegrationAsk.RESONANCE)
}

@Composable
internal fun Integration.label(): String = when (this) {
    Integration.DISCORD -> "Discord"
    Integration.LASTFM -> "Last.fm"
    Integration.LISTENBRAINZ -> "ListenBrainz"
    Integration.RESONANCE -> stringResource(R.string.resonance)
    else -> stringResource(com.music.bitchord.ui.components.serviceLabelRes(service!!))
}

/** The service's own mark, in the round every row's has. */
@Composable
private fun IntegrationMark(which: Integration) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
        contentAlignment = Alignment.Center,
    ) {
        val service = which.service
        when {
            service == Service.TIDAL -> Icon(com.music.bitchord.ui.icons.ServiceGlyphs.Tidal, null, Modifier.size(21.dp), MaterialTheme.colorScheme.onSurface)
            service != null -> ServiceLogo(service)
            else -> Icon(
                when (which) {
                    Integration.DISCORD -> ImageVector.vectorResource(R.drawable.ic_discord)
                    Integration.LASTFM -> SfIcons.History
                    Integration.LISTENBRAINZ -> SfIcons.GraphicEq
                    else -> SfIcons.Cloud
                },
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun integrationState(which: Integration, ytConnected: Boolean, ytProfile: String?): IntegrationState = when (which) {
    Integration.YT_MUSIC -> IntegrationState(ytConnected, ytProfile.takeIf { ytConnected })
    Integration.SPOTIFY -> {
        val token by AppSettings.spotifySpdcToken.collectAsStateWithLifecycle()
        IntegrationState(token.isNotBlank())
    }
    Integration.APPLE_MUSIC, Integration.TIDAL -> {
        val connected by ServiceConnect.connected.collectAsStateWithLifecycle()
        IntegrationState(which.service in connected)
    }
    Integration.DISCORD -> {
        val token by AppSettings.discordToken.collectAsStateWithLifecycle()
        val user by AppSettings.discordUsername.collectAsStateWithLifecycle()
        val shares by AppSettings.discordRpcEnabled.collectAsStateWithLifecycle()
        sessionState(token.isNotEmpty(), user.takeIf { it.isNotEmpty() }?.let { "@$it" }, shares)
    }
    Integration.LASTFM -> {
        val key by AppSettings.lastfmSessionKey.collectAsStateWithLifecycle()
        val user by AppSettings.lastfmUsername.collectAsStateWithLifecycle()
        val on by AppSettings.lastfmEnabled.collectAsStateWithLifecycle()
        sessionState(key.isNotBlank(), user, on)
    }
    Integration.LISTENBRAINZ -> {
        val token by AppSettings.listenBrainzToken.collectAsStateWithLifecycle()
        val on by AppSettings.listenBrainzEnabled.collectAsStateWithLifecycle()
        sessionState(token.isNotBlank(), null, on)
    }
    Integration.RESONANCE -> {
        val server by AppSettings.resonanceServer.collectAsStateWithLifecycle()
        val user by AppSettings.resonanceUsername.collectAsStateWithLifecycle()
        val key by AppSettings.resonanceApiKey.collectAsStateWithLifecycle()
        val on by AppSettings.resonanceEnabled.collectAsStateWithLifecycle()
        sessionState(ResonanceManager.isConfigured(server, user, key), user, on)
    }
}

/** A session that can be switched off without ending it says so, in place of whose it is. */
@Composable
private fun sessionState(connected: Boolean, user: String?, on: Boolean): IntegrationState = IntegrationState(
    connected,
    when {
        !connected -> null
        !on -> stringResource(R.string.integration_off)
        else -> user?.takeIf { it.isNotBlank() }
    },
)

@Composable
private fun IntegrationOptions(
    which: Integration,
    state: IntegrationState,
    ytProfile: String?,
    onOpen: (AppRoute) -> Unit,
    onAsk: (IntegrationAsk) -> Unit,
) {
    // Signed out from this very page, it is where to connect again.
    if (!state.connected) {
        SettingsGroup(topSpacing = 0.dp) {
            DestructiveRow(label = stringResource(R.string.transfer_connect)) { which.connect(onOpen, onAsk) }
        }
        return
    }
    when (which) {
        Integration.YT_MUSIC -> {
            YtMusicOptions(onOpen)
            SettingsGroup {
                SettingsRow(
                    icon = SfIcons.SwitchAccount,
                    title = stringResource(R.string.listen_as),
                    subtitle = ytProfile ?: stringResource(R.string.default_youtube_profile),
                    onClick = { onAsk(IntegrationAsk.SWITCH_YT_PROFILE) },
                )
                RowDivider()
                TransferRow(which, onOpen)
            }
            EndSession(stringResource(R.string.sign_out)) { onAsk(IntegrationAsk.SIGN_OUT_YT) }
        }
        Integration.SPOTIFY -> {
            SettingsGroup(topSpacing = 0.dp) { TransferRow(which, onOpen) }
            EndSession(stringResource(R.string.disconnect_service, which.label())) {
                com.music.bitchord.auth.clearSpotifyWebSession()
                AppSettings.setSpotifySpdcToken("")
            }
        }
        Integration.APPLE_MUSIC, Integration.TIDAL -> {
            SettingsGroup(topSpacing = 0.dp) { TransferRow(which, onOpen) }
            EndSession(stringResource(R.string.disconnect_service, which.label())) { ServiceConnect.disconnect(which.service!!) }
        }
        // Discord has a page of its own.
        Integration.DISCORD -> Unit
        Integration.LASTFM -> LastfmOptions()
        Integration.LISTENBRAINZ -> ListenBrainzOptions { onAsk(IntegrationAsk.LISTENBRAINZ) }
        Integration.RESONANCE -> ResonanceOptions()
    }
}

/** What the service holds, to choose from and bring to Auden's library. */
@Composable
private fun TransferRow(which: Integration, onOpen: (AppRoute) -> Unit) {
    SettingsRow(
        icon = SfIcons.Transfer,
        title = stringResource(R.string.transfer_title),
        onClick = {
            TransferSession.open(which.service!!)
            onOpen(AppRoute.Transfer)
        },
    )
}

@Composable
private fun EndSession(label: String, onClick: () -> Unit) {
    SettingsGroup { DestructiveRow(label = label, color = RemoveRed, onClick = onClick) }
}

@Composable
internal fun SwitchRow(title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    SettingsRow(
        title = title,
        subtitle = subtitle,
        trailing = { IosSwitch(checked = checked, onCheckedChange = onChange) },
        onClick = { onChange(!checked) },
    )
}

@Composable
private fun LastfmOptions() {
    val enabled by AppSettings.lastfmEnabled.collectAsStateWithLifecycle()
    val scrobbles by AppSettings.lastfmScrobbleEnabled.collectAsStateWithLifecycle()
    val nowPlaying by AppSettings.lastfmNowPlaying.collectAsStateWithLifecycle()
    val primaryOnly by AppSettings.lastfmPrimaryArtistOnly.collectAsStateWithLifecycle()
    val minDuration by AppSettings.scrobbleMinDuration.collectAsStateWithLifecycle()
    val delayPercent by AppSettings.scrobbleDelayPercent.collectAsStateWithLifecycle()
    val delaySeconds by AppSettings.scrobbleDelaySeconds.collectAsStateWithLifecycle()
    SettingsGroup(topSpacing = 0.dp) {
        SwitchRow(stringResource(R.string.integration_use, "Last.fm"), null, enabled, AppSettings::setLastfmEnabled)
        if (enabled) {
            RowDivider(start = ROW_INSET)
            SwitchRow(stringResource(R.string.scrobble_tracks), stringResource(R.string.scrobble_tracks_subtitle), scrobbles, AppSettings::setLastfmScrobbleEnabled)
            RowDivider(start = ROW_INSET)
            SwitchRow(stringResource(R.string.scrobble_primary_artist_only), stringResource(R.string.scrobble_primary_artist_only_subtitle), primaryOnly, AppSettings::setLastfmPrimaryArtistOnly)
            RowDivider(start = ROW_INSET)
            SwitchRow(stringResource(R.string.now_playing), stringResource(R.string.lastfm_now_playing_subtitle), nowPlaying, AppSettings::setLastfmNowPlaying)
        }
    }
    if (enabled) {
        SettingsGroup(header = stringResource(R.string.scrobble_timing)) {
            SliderRow(
                title = stringResource(R.string.min_song_duration),
                subtitle = stringResource(R.string.min_song_duration_subtitle),
                value = "${minDuration}s",
                sliderValue = minDuration.toFloat(),
                onSliderValue = { AppSettings.setScrobbleMinDuration(it.roundToInt()) },
                valueRange = 15f..120f,
                steps = 20,
            )
            RowDivider(start = ROW_INSET)
            SliderRow(
                title = stringResource(R.string.scrobble_delay),
                subtitle = stringResource(R.string.scrobble_delay_subtitle),
                value = "${(delayPercent * 100).roundToInt()}%",
                sliderValue = delayPercent,
                onSliderValue = { AppSettings.setScrobbleDelayPercent(it) },
                valueRange = 0.1f..1.0f,
                steps = 8,
            )
            RowDivider(start = ROW_INSET)
            SliderRow(
                title = stringResource(R.string.max_delay),
                subtitle = stringResource(R.string.max_delay_subtitle),
                value = "${delaySeconds}s",
                sliderValue = delaySeconds.toFloat(),
                onSliderValue = { AppSettings.setScrobbleDelaySeconds(it.roundToInt()) },
                valueRange = 30f..300f,
                steps = 26,
            )
        }
    }
    EndSession(stringResource(R.string.sign_out)) {
        AppSettings.setLastfmSessionKey("")
        AppSettings.setLastfmUsername("")
        AppSettings.setLastfmEnabled(false)
        AppSettings.setLastfmScrobbleEnabled(false)
        AppSettings.setLastfmNowPlaying(false)
    }
}

@Composable
private fun ListenBrainzOptions(onEditToken: () -> Unit) {
    val enabled by AppSettings.listenBrainzEnabled.collectAsStateWithLifecycle()
    val primaryOnly by AppSettings.listenBrainzPrimaryArtistOnly.collectAsStateWithLifecycle()
    SettingsGroup(topSpacing = 0.dp) {
        SwitchRow(stringResource(R.string.integration_use, "ListenBrainz"), null, enabled, AppSettings::setListenBrainzEnabled)
        if (enabled) {
            RowDivider(start = ROW_INSET)
            SwitchRow(stringResource(R.string.scrobble_primary_artist_only), stringResource(R.string.scrobble_primary_artist_only_subtitle), primaryOnly, AppSettings::setListenBrainzPrimaryArtistOnly)
        }
        RowDivider(start = ROW_INSET)
        SettingsRow(title = stringResource(R.string.integration_change_token), onClick = onEditToken)
    }
    EndSession(stringResource(R.string.disconnect_service, "ListenBrainz")) {
        AppSettings.setListenBrainzEnabled(false)
        AppSettings.setListenBrainzToken("")
    }
}

@Composable
private fun ResonanceOptions() {
    val enabled by AppSettings.resonanceEnabled.collectAsStateWithLifecycle()
    val primaryOnly by AppSettings.resonancePrimaryArtistOnly.collectAsStateWithLifecycle()
    val threshold by AppSettings.resonanceThresholdPercent.collectAsStateWithLifecycle()
    val name = stringResource(R.string.resonance)
    SettingsGroup(topSpacing = 0.dp) {
        SwitchRow(stringResource(R.string.integration_use, name), null, enabled, AppSettings::setResonanceEnabled)
        if (enabled) {
            RowDivider(start = ROW_INSET)
            SwitchRow(stringResource(R.string.scrobble_primary_artist_only), stringResource(R.string.scrobble_primary_artist_only_subtitle), primaryOnly, AppSettings::setResonancePrimaryArtistOnly)
            RowDivider(start = ROW_INSET)
            SliderRow(
                title = stringResource(R.string.resonance_threshold),
                subtitle = stringResource(R.string.resonance_threshold_subtitle),
                value = "$threshold%",
                sliderValue = threshold.toFloat(),
                onSliderValue = { AppSettings.setResonanceThresholdPercent(it.roundToInt()) },
                valueRange = 10f..100f,
                steps = 17,
            )
        }
    }
    EndSession(stringResource(R.string.disconnect_service, name)) { AppSettings.clearResonance() }
}

/** A hairline across the whole card, for setting a destructive row apart from the rows above it. */
@Composable
internal fun FullWidthDivider() {
    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outline)
}
