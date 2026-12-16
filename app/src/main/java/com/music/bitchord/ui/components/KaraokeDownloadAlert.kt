package com.music.bitchord.ui.components

import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.playback.karaoke.KaraokeController
import com.music.bitchord.playback.karaoke.KaraokeStatus
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi

/**
 * Raised by the Karaoke button in the lyrics view the first time it is turned on: an object holding the question, as
 * [KaraokeController] has no UI of its own and the root composable is already as large as a method may be.
 */
object KaraokeDownloadAlert {
    var asking by mutableStateOf(false)
}

/**
 * The offer to download Karaoke's model, in the shape of [AutomixEngineAlert]: the size and Download / Cancel; once
 * confirmed, a bar that follows the download with a Close that leaves it running and a Stop that cancels it. It goes
 * away when Karaoke is ready; a failure offers Retry.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun KaraokeDownloadAlertHost(hazeState: HazeState) {
    if (!KaraokeDownloadAlert.asking) return
    val dismiss = { KaraokeDownloadAlert.asking = false }
    // In a window of its own: the lyrics view is in the full player's sheet, which would hide it.
    Dialog(
        onDismissRequest = dismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0f) }
        KaraokeDownloadAlertBody(hazeState, dismiss)
    }
}

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
private fun KaraokeDownloadAlertBody(hazeState: HazeState, onDismiss: () -> Unit) {
    val status by KaraokeController.status.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // The size is what it was when asked: the figure drops to zero as the files arrive.
    var asked by remember { mutableStateOf(0L) }
    (status as? KaraokeStatus.NeedsDownload)?.let { if (it.bytes > 0) asked = it.bytes }
    (status as? KaraokeStatus.Downloading)?.let { if (it.total > 0) asked = it.total }

    // Everything arrived, or the phone cannot run it: nothing left to say.
    if (status == KaraokeStatus.Ready || status == KaraokeStatus.Processing || status is KaraokeStatus.Unavailable) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }

    AlertScaffold(hazeState = hazeState, onDismiss = onDismiss, frosted = false) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 19.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.karaoke_download_title),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.karaoke_download_body),
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.automix_engine_size, Formatter.formatShortFileSize(context, asked)),
                modifier = Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.W600),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            when (val s = status) {
                is KaraokeStatus.Downloading -> {
                    LinearProgressIndicator(
                        progress = { s.fraction },
                        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                    )
                    Text(
                        text = stringResource(
                            R.string.automix_engine_progress,
                            Formatter.formatShortFileSize(context, s.done),
                            Formatter.formatShortFileSize(context, s.total),
                        ),
                        modifier = Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.automix_engine_background),
                        modifier = Modifier.padding(top = 6.dp),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, lineHeight = 16.sp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        textAlign = TextAlign.Center,
                    )
                }
                is KaraokeStatus.Failed -> Text(
                    text = stringResource(R.string.automix_engine_failed, s.reason),
                    modifier = Modifier.padding(top = 10.dp),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp, lineHeight = 16.sp),
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
                else -> Unit
            }
        }
        AlertGap()
        when (status) {
            is KaraokeStatus.Downloading -> {
                AlertAction(label = stringResource(R.string.automix_engine_close), emphasised = true, onClick = animatedExit(onDismiss))
                AlertGap()
                AlertAction(
                    label = stringResource(R.string.automix_engine_stop),
                    emphasised = false,
                    destructive = true,
                    onClick = animatedExit { KaraokeController.disable(); onDismiss() },
                )
            }
            is KaraokeStatus.Failed -> {
                AlertAction(label = stringResource(R.string.retry), emphasised = true, onClick = { KaraokeController.retry() })
                AlertGap()
                AlertAction(label = stringResource(R.string.cancel), emphasised = false, onClick = animatedExit { KaraokeController.disable(); onDismiss() })
            }
            else -> {
                AlertAction(label = stringResource(R.string.automix_engine_download), emphasised = true, onClick = { KaraokeController.enable() })
                AlertGap()
                AlertAction(label = stringResource(R.string.cancel), emphasised = false, onClick = animatedExit(onDismiss))
            }
        }
    }
}
