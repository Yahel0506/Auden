package com.music.bitchord.ui.components

import android.text.format.Formatter
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.R
import com.music.bitchord.playback.smart.AutomixEngine
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi

/**
 * The offer to download Automix's engine, which is not in the APK (see [AutomixEngine]).
 *
 * Asked → the version, the size and Download / Cancel. Downloading → a progress bar that follows the download, with a
 * Close that leaves it running. Opened again later, while it still runs, it comes back with the bar where the download
 * has got to; the download belongs to the process, not to this dialog. When it finishes Automix turns on and the alert
 * goes away.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun AutomixEngineAlert(hazeState: HazeState, onDismiss: () -> Unit) {
    // In a window of its own: the switch is also in the full player and the track menu, whose sheets would hide it.
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val window = (androidx.compose.ui.platform.LocalView.current.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
        androidx.compose.runtime.SideEffect { window?.setDimAmount(0f) }
        AutomixEngineAlertBody(hazeState, onDismiss)
    }
}

@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
private fun AutomixEngineAlertBody(hazeState: HazeState, onDismiss: () -> Unit) {
    val state by AutomixEngine.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val version = AutomixEngine.version.orEmpty()
    val remaining = remember(state) { AutomixEngine.bytesToFetch() }

    // Everything arrived: nothing left to say.
    if (state == AutomixEngine.State.Ready) {
        androidx.compose.runtime.LaunchedEffect(Unit) { onDismiss() }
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
                text = stringResource(R.string.automix_engine_title),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.automix_engine_body),
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.automix_engine_version, version) + "  ·  " +
                    stringResource(R.string.automix_engine_size, Formatter.formatShortFileSize(context, if (state is AutomixEngine.State.Downloading) (state as AutomixEngine.State.Downloading).total else remaining)),
                modifier = Modifier.padding(top = 8.dp),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.W600),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            when (val s = state) {
                is AutomixEngine.State.Downloading -> {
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
                is AutomixEngine.State.Failed -> Text(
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
        when (state) {
            is AutomixEngine.State.Downloading -> {
                AlertAction(label = stringResource(R.string.automix_engine_close), emphasised = true, onClick = animatedExit(onDismiss))
                AlertGap()
                AlertAction(
                    label = stringResource(R.string.automix_engine_stop),
                    emphasised = false,
                    destructive = true,
                    onClick = animatedExit { AutomixEngine.cancel(); onDismiss() },
                )
            }
            else -> {
                AlertAction(
                    label = stringResource(if (state is AutomixEngine.State.Failed) R.string.retry else R.string.automix_engine_download),
                    emphasised = true,
                    onClick = { AutomixEngine.start() },
                )
                AlertGap()
                AlertAction(label = stringResource(R.string.cancel), emphasised = false, onClick = animatedExit(onDismiss))
            }
        }
    }
}
