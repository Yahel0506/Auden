package com.music.bitchord.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.music.bitchord.R
import com.music.bitchord.data.listentogether.PartyMember
import com.music.bitchord.data.settings.MixChoice
import com.music.bitchord.data.settings.MixMenu
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.listen_together_manage
import com.music.bitchord.sharedui.resources.lyrics_offset_all_songs
import com.music.bitchord.sharedui.resources.lyrics_offset_description
import com.music.bitchord.sharedui.resources.lyrics_offset_reset
import com.music.bitchord.sharedui.resources.lyrics_offset_this_song
import com.music.bitchord.sharedui.resources.mix_transition
import com.music.bitchord.sharedui.resources.video_quality
import com.music.bitchord.sharedui.resources.video_quality_auto
import com.music.bitchord.ui.components.AlertAction
import com.music.bitchord.ui.components.AlertBody
import com.music.bitchord.ui.components.AlertBox
import com.music.bitchord.ui.components.AlertGap
import com.music.bitchord.ui.components.AlertHeader
import com.music.bitchord.ui.components.AlertRow
import com.music.bitchord.ui.components.AlertScaffold
import com.music.bitchord.ui.components.GlassStepper
import com.music.bitchord.ui.components.PillSegmentedControl
import com.music.bitchord.ui.components.animatedExit
import dev.auden.library.lyrics.SongLyricsOffset
import dev.chrisbanes.haze.HazeState
import java.util.Locale
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource as sharedString

/*
 * The player's small questions, as the app's alerts over it. The desktop, which has no such glass, keeps the drawers these
 * stand for: see [PlayerHost.VideoQuality], [PlayerHost.LyricsOffset] and [PlayerHost.PartyMembers].
 */

@Composable
private fun PlayerAlert(hazeState: HazeState, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AlertScaffold(hazeState = hazeState, onDismiss = onDismiss, width = 300.dp, fitScreen = true, overPlayerLive = true) {
        // Ahead of the player's own back handlers, so back closes this before what is under it.
        PlayerBackHandler(enabled = true, onBack = animatedExit(onDismiss))
        content()
    }
}

/** Auto, then every height this video offers: picking one holds it, for the next video too. */
@Composable
internal fun VideoQualityAlert(hazeState: HazeState, host: PlayerHost, onDismiss: () -> Unit) {
    val quality by host.musicVideoQuality.collectAsStateWithLifecycle()
    val selected = quality.selected()
    PlayerAlert(hazeState, onDismiss) {
        val close = animatedExit(onDismiss)
        AlertHeader(sharedString(Res.string.video_quality))
        AlertBody {
            AlertRow(
                label = sharedString(Res.string.video_quality_auto),
                detail = if (quality.held == null) selected?.let(::videoQualityLabel) else null,
                selected = quality.held == null,
                onClick = {
                    host.setMusicVideoQuality(null)
                    close()
                },
            )
            quality.heights.forEach { height ->
                val label = videoQualityLabel(height)
                AlertRow(
                    label = label,
                    detail = "${height}p".takeIf { it != label },
                    selected = quality.held != null && selected == height,
                    onClick = {
                        host.setMusicVideoQuality(height)
                        close()
                    },
                )
            }
        }
        AlertAction(label = stringResource(R.string.cancel), emphasised = false, onClick = close)
    }
}

/** The transitions there are for the next pair of songs, straight on the glass: choosing one goes back to the mix view. */
@Composable
internal fun MixChoiceAlert(
    hazeState: HazeState,
    menu: MixMenu,
    chosen: MixChoice,
    onChoose: (MixChoice) -> Unit,
    onDismiss: () -> Unit,
) = PlayerAlert(hazeState, onDismiss) {
    val close = animatedExit(onDismiss)
    AlertHeader(sharedString(Res.string.mix_transition))
    Box(Modifier.weight(1f, fill = false).heightIn(max = 480.dp).verticalScroll(rememberScrollState())) {
        MixChoiceList(menu, chosen, onChoose = { onChoose(it); close() })
    }
    AlertGap()
    AlertAction(label = stringResource(R.string.cancel), emphasised = false, onClick = close)
}

/** How much earlier or later the lyrics go, of this song or of all of them. */
@Composable
internal fun LyricsOffsetAlert(hazeState: HazeState, settings: PlayerSettingsSource, onDismiss: () -> Unit) {
    val offsetMs by SongLyricsOffset.effective.collectAsStateWithLifecycle()
    val perSong by SongLyricsOffset.perSong.collectAsStateWithLifecycle()
    val onSurface = MaterialTheme.colorScheme.onSurface
    val steps = MIN_LYRICS_OFFSET_MS / OFFSET_STEP_MS..MAX_LYRICS_OFFSET_MS / OFFSET_STEP_MS
    PlayerAlert(hazeState, onDismiss) {
        AlertHeader(stringResource(R.string.lyrics_offset), sharedString(Res.string.lyrics_offset_description))
        AlertBody {
            PillSegmentedControl(
                options = listOf(sharedString(Res.string.lyrics_offset_this_song), sharedString(Res.string.lyrics_offset_all_songs)),
                selectedIndex = if (perSong) 0 else 1,
                onSelect = { settings.setLyricsOffsetPerSong(it == 0) },
            )
            AlertBox {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = String.format(Locale.getDefault(), "%+.1f s", offsetMs / 1_000f),
                        fontSize = 24.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    GlassStepper(
                        value = (offsetMs.toFloat() / OFFSET_STEP_MS).roundToInt(),
                        range = steps,
                        onChange = { settings.setLyricsOffsetMs(it * OFFSET_STEP_MS) },
                    )
                }
                ThinSlider(
                    value = (offsetMs - MIN_LYRICS_OFFSET_MS).toFloat() / (MAX_LYRICS_OFFSET_MS - MIN_LYRICS_OFFSET_MS),
                    onValueChange = {
                        val raw = MIN_LYRICS_OFFSET_MS + it.coerceIn(0f, 1f) * (MAX_LYRICS_OFFSET_MS - MIN_LYRICS_OFFSET_MS)
                        settings.setLyricsOffsetMs((raw / OFFSET_STEP_MS).roundToInt() * OFFSET_STEP_MS)
                    },
                    activeColor = onSurface.copy(alpha = 0.92f),
                    inactiveColor = onSurface.copy(alpha = 0.26f),
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            }
        }
        AlertAction(label = stringResource(R.string.done), emphasised = true, onClick = animatedExit(onDismiss))
        AlertAction(
            label = sharedString(Res.string.lyrics_offset_reset),
            emphasised = false,
            enabled = offsetMs != 0,
            onClick = { settings.setLyricsOffsetMs(0) },
        )
    }
}

private const val OFFSET_STEP_MS = 100

/** Who is in the party right now, and the way to its page. */
@Composable
internal fun PartyMembersAlert(hazeState: HazeState, host: PlayerHost, onDismiss: () -> Unit, onManage: () -> Unit) {
    val party by host.party.collectAsStateWithLifecycle()
    PlayerAlert(hazeState, onDismiss) {
        AlertHeader(
            stringResource(R.string.listen_together),
            party.code?.let { stringResource(R.string.listen_together_in_party, it) },
        )
        AlertBody {
            party.members.forEach { member ->
                val you = member.memberId == party.you?.memberId
                AlertRow(
                    label = member.displayName,
                    detail = when {
                        member.isHost && (you || member.connected) -> stringResource(R.string.listen_together_host)
                        you -> stringResource(R.string.listen_together_you)
                        // Away and not gone: their slot is held for them a while.
                        !member.connected -> stringResource(R.string.listen_together_away)
                        else -> null
                    },
                    selected = you,
                    onClick = null,
                    leading = { MemberFace(member) },
                )
            }
        }
        AlertAction(label = stringResource(R.string.done), emphasised = true, onClick = animatedExit(onDismiss))
        AlertAction(label = sharedString(Res.string.listen_together_manage), emphasised = false, onClick = animatedExit(onManage))
    }
}

@Composable
private fun MemberFace(member: PartyMember) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        if (member.avatarUrl != null) {
            AsyncImage(model = member.avatarUrl, contentDescription = null, modifier = Modifier.size(36.dp))
        } else {
            Text(member.displayName.take(1).uppercase(), fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}
