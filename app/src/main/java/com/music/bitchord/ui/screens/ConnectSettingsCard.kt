package com.music.bitchord.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.music.bitchord.R
import dev.auden.connect.link.LinkedComputer

/**
 * Auden Connect's block at the top of Settings, drawn like the category cards under it: the way into its options, and
 * into the linked devices.
 */
@Composable
internal fun ConnectSettingsCard(computers: List<LinkedComputer>, onOpenOptions: () -> Unit, onOpenDevices: () -> Unit) {
    val linked = when (computers.size) {
        0 -> null
        1 -> stringResource(
            R.string.connect_card_one,
            computers[0].name,
            stringResource(if (computers[0].online) R.string.connected else R.string.link_not_connected),
        )
        else -> stringResource(R.string.connect_card_many, computers.size)
    }
    SettingsGroup {
        SettingsRow(
            title = stringResource(R.string.auden_connect),
            subtitle = stringResource(R.string.connect_card_subtitle),
            // The category rows' tile, so the glyph and the text line up with theirs.
            iconContent = {
                Box(Modifier.size(TILE_SIZE), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = SettingsCategory.CONNECT.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp),
                    )
                }
            },
            onClick = onOpenOptions,
        )
        RowDivider(start = TILE_TEXT_INSET)
        SettingsRow(
            title = stringResource(R.string.link_devices_header),
            subtitle = linked,
            // No glyph, but the same room for one.
            iconContent = { Spacer(Modifier.width(TILE_SIZE)) },
            onClick = onOpenDevices,
        )
    }
}
