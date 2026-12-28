package com.music.bitchord.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.data.NerdStats
import com.music.bitchord.data.model.Song
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.channel_count
import com.music.bitchord.sharedui.resources.hi_res_lossless
import com.music.bitchord.sharedui.resources.high_quality
import com.music.bitchord.sharedui.resources.upgrading_quality
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.stringResource as sharedString

/**
 * What the quality badge under the seek bar turns into: the quality the song is heard in, as measured on the stream being
 * decoded, and nothing else. A figure nobody has stated is left out.
 */
@Composable
internal fun QualityInfoAlert(hazeState: HazeState, song: Song, onDismiss: () -> Unit) {
    // Emptied as the queue moves on, as the badge's is, so never the last song's.
    val measured by NerdStats.current.collectAsStateWithLifecycle()
    val stats = measured
    val racing by NerdStats.racingLossless.collectAsStateWithLifecycle()
    val title = when {
        stats == null || (song.videoId in racing && !stats.isLossless) -> sharedString(Res.string.upgrading_quality)
        stats.isHiRes -> sharedString(Res.string.hi_res_lossless)
        stats.isLossless -> stringResource(R.string.lossless)
        stats.isDolbyAtmos -> "Dolby Atmos"
        stats.isHiQuality -> sharedString(Res.string.high_quality)
        else -> stringResource(R.string.audio_quality)
    }
    AudioPopupCard(
        hazeState = hazeState,
        title = title,
        subtitle = "",
        onDismiss = onDismiss,
        boxed = false,
    ) {
        // Straight on the glass, a hairline between one line and the next.
        Column {
            stats?.rows().orEmpty().forEachIndexed { i, (label, value) ->
                if (i > 0) AlertRule()
                InfoRow(label = label, value = value)
            }
        }
    }
}

/** What is known of the stream, a label and its value each. */
@Composable
private fun NerdStats.Snapshot.rows(): List<Pair<String, String>> {
    val codec = NerdStats.codecLabel(mimeType) ?: mimeType
    // A lossy codec has no depth of its own: the decoder's is not the source's.
    val depth = if (isLossless) bitDepth ?: claimed?.bitDepth else null
    return listOf(
        R.string.pipeline_source to sourceName,
        R.string.pipeline_format to (container?.let { "$codec ($it)" } ?: codec),
        R.string.pipeline_bit_depth to depth?.let { "$it-bit" },
        R.string.pipeline_sample_rate to (sampleRateHz ?: claimed?.sampleRateHz)?.let(::rateText),
        R.string.pipeline_bitrate to bitrateKbps?.let { "$it kbps" },
        R.string.pipeline_channels to when (val count = channels) {
            null -> null
            1 -> stringResource(R.string.mono)
            2 -> stringResource(R.string.stereo)
            else -> sharedString(Res.string.channel_count, count)
        },
    ).mapNotNull { (label, value) -> value?.let { stringResource(label) to it } }
}
