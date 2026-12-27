package com.music.bitchord.ui.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.music.bitchord.R
import com.music.bitchord.data.lyrics.LyricsSource
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.download.DownloadLayout
import com.music.bitchord.ui.components.AlertAction
import com.music.bitchord.ui.components.AlertBody
import com.music.bitchord.ui.components.AlertBox
import com.music.bitchord.ui.components.AlertHeader
import com.music.bitchord.ui.components.AlertRow
import com.music.bitchord.ui.components.AlertWindow
import com.music.bitchord.ui.components.PillTextField
import com.music.bitchord.ui.components.animatedExit

/** The lyrics kept with a download besides the ones it shows: as many providers as wanted. */
@Composable
internal fun LyricsExtrasAlert(chosen: Set<LyricsSource>, onDismiss: () -> Unit) {
    AlertWindow(onDismiss = onDismiss, width = 300.dp) {
        AlertHeader(stringResource(R.string.download_lyrics_extras), stringResource(R.string.download_lyrics_extras_hint))
        AlertBody {
            LyricsSource.offered.forEach { provider ->
                val on = provider in chosen
                AlertRow(
                    label = provider.label,
                    selected = on,
                    ticked = true,
                    role = Role.Checkbox,
                    onClick = { AppSettings.setLyricsDownloadExtras(if (on) chosen - provider else chosen + provider) },
                )
            }
        }
        AlertAction(label = stringResource(R.string.done), emphasised = true, onClick = animatedExit(onDismiss))
    }
}

/**
 * Where a downloaded song is filed: a few layouts that work with any player, and a template for everyone else, with the
 * path it makes shown as it is typed.
 */
@Composable
internal fun DownloadLayoutAlert(selected: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    val presets = DownloadLayout.PRESETS
    val isCustom = selected !in presets
    var custom by remember { mutableStateOf(if (isCustom) selected else "{albumArtist}/{album}/{track} - {title}") }
    var editing by remember { mutableStateOf(isCustom) }
    val valid = DownloadLayout.valid(custom)
    val labels = listOf(
        stringResource(R.string.layout_preset_artist_album),
        stringResource(R.string.layout_preset_album),
        stringResource(R.string.layout_preset_flat),
    )
    AlertWindow(onDismiss = onDismiss, width = 320.dp) {
        AlertHeader(stringResource(R.string.download_folder_structure), stringResource(R.string.layout_applies_to_new))
        AlertBody {
            presets.forEachIndexed { index, template ->
                AlertRow(
                    label = labels[index],
                    detail = stringResource(R.string.layout_example, DownloadLayout.preview(template)),
                    selected = !editing && selected == template,
                    onClick = animatedExit { onSelect(template) },
                )
            }
            AlertRow(
                label = stringResource(R.string.layout_custom),
                detail = stringResource(R.string.layout_example, DownloadLayout.preview(custom)),
                selected = editing,
                onClick = { editing = true },
            )
            if (editing) {
                AlertBox {
                    PillTextField(value = custom, onValueChange = { custom = it }, placeholder = "{artist}/{title}")
                    Text(
                        stringResource(if (valid) R.string.layout_custom_hint else R.string.layout_invalid),
                        modifier = Modifier.padding(top = 8.dp),
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = if (valid) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
        if (editing) {
            AlertAction(label = stringResource(R.string.save), emphasised = true, enabled = valid, onClick = animatedExit { onSelect(custom) })
        }
        AlertAction(label = stringResource(R.string.cancel), emphasised = false, onClick = animatedExit(onDismiss))
    }
}
