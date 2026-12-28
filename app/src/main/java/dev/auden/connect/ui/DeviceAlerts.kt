package dev.auden.connect.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import com.music.bitchord.data.connect.ConnectLimits
import com.music.bitchord.ui.components.AlertAction
import com.music.bitchord.ui.components.AlertGap
import com.music.bitchord.ui.components.AlertHeader
import com.music.bitchord.ui.components.AlertScaffold
import com.music.bitchord.ui.components.ConfirmAlert
import com.music.bitchord.ui.components.PillTextField
import com.music.bitchord.ui.components.animatedExit
import dev.auden.connect.link.LinkManager
import dev.chrisbanes.haze.HazeState

/** What kind of device it is, in a word. */
@StringRes
internal fun deviceKind(platform: String): Int = when (platform) {
    "pc" -> R.string.link_kind_computer
    "tv" -> R.string.link_kind_tv
    "web" -> R.string.link_kind_web
    else -> R.string.link_kind_android
}

/** A device's own dialog: its name to change, or taking it out of the network, which is asked again. */
@Composable
internal fun DeviceAlerts(hazeState: HazeState, ask: DeviceAsk) {
    val close = { LinkFlow.asking = null }
    // One dialog after another, each with its own coming and going.
    key(ask.about) {
        when (ask.about) {
            DeviceAsk.About.OPTIONS -> AlertScaffold(hazeState = hazeState, onDismiss = close) {
                AlertHeader(ask.name, stringResource(if (ask.isThis) R.string.link_this_device else deviceKind(ask.platform)))
                AlertAction(
                    label = stringResource(R.string.link_rename),
                    emphasised = true,
                    onClick = animatedExit { LinkFlow.asking = ask.copy(about = DeviceAsk.About.NAME) },
                )
                AlertGap()
                AlertAction(
                    label = stringResource(if (ask.isThis) R.string.link_leave else R.string.link_unlink),
                    emphasised = false,
                    destructive = true,
                    onClick = animatedExit { LinkFlow.asking = ask.copy(about = DeviceAsk.About.REMOVAL) },
                )
                AlertGap()
                AlertAction(label = stringResource(R.string.cancel), emphasised = false, onClick = animatedExit(close))
            }

            DeviceAsk.About.NAME -> NameAlert(hazeState, ask, close)

            DeviceAsk.About.REMOVAL -> ConfirmAlert(
                hazeState = hazeState,
                title = if (ask.isThis) stringResource(R.string.link_leave_title) else stringResource(R.string.link_unlink_title, ask.name),
                message = stringResource(if (ask.isThis) R.string.link_leave_message else R.string.link_unlink_message),
                confirmLabel = stringResource(if (ask.isThis) R.string.link_leave else R.string.link_unlink),
                onConfirm = {
                    if (ask.isThis) LinkManager.leave() else LinkManager.remove(ask.id)
                    close()
                },
                onDismiss = close,
            )
        }
    }
}

@Composable
private fun NameAlert(hazeState: HazeState, ask: DeviceAsk, close: () -> Unit) {
    var name by remember { mutableStateOf(ask.name) }
    val focus = remember { FocusRequester() }
    AlertScaffold(hazeState = hazeState, onDismiss = close, width = 320.dp) {
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        val save = animatedExit {
            if (name.isNotBlank()) LinkManager.rename(ask.id, name)
            close()
        }
        AlertHeader(stringResource(R.string.link_name_label), stringResource(R.string.link_name_message))
        Column(Modifier.padding(horizontal = 14.dp)) {
            PillTextField(
                value = name,
                onValueChange = { name = it.take(ConnectLimits.MAX_DEVICE_NAME) },
                placeholder = stringResource(R.string.link_name_label),
                modifier = Modifier.focusRequester(focus),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { save() }),
            )
        }
        Spacer(Modifier.height(14.dp))
        AlertAction(label = stringResource(R.string.save), emphasised = true, enabled = name.isNotBlank(), onClick = save)
        AlertGap()
        AlertAction(label = stringResource(R.string.cancel), emphasised = false, onClick = animatedExit(close))
    }
}
