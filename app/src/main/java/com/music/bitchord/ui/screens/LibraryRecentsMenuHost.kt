package com.music.bitchord.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.music.bitchord.ui.components.IosMenuPopover
import com.music.bitchord.ui.components.MenuChoiceRow
import com.music.bitchord.ui.components.backdrop.Backdrop
import com.music.bitchord.ui.components.lightweightLiquidGlass

/** Gives the Library's grid pill the app's liquid glass. Called once, when the app starts. */
fun installLibraryRecentsGlass() {
    LibraryRecentsMenu.pillGlass = { shape, fallback -> Modifier.lightweightLiquidGlass(shape, fallback) }
}

/**
 * The choice of what the Library's grid shows: the pill it is opened from turns into it. Composed outside the page (see
 * [LibraryRecentsMenu]).
 */
@Composable
fun LibraryRecentsMenuHost(backdrop: Backdrop) {
    val request = LibraryRecentsMenu.request
    IosMenuPopover(
        item = request,
        anchor = request?.anchor,
        onDismiss = LibraryRecentsMenu::close,
        backdrop = backdrop,
    ) { shown ->
        Column(Modifier.padding(vertical = 8.dp)) {
            shown.options.forEach { (mode, label) ->
                MenuChoiceRow(label, selected = mode == shown.selected) {
                    LibraryRecentsMenu.close()
                    if (mode != shown.selected) shown.onChoose(mode)
                }
            }
        }
    }
}
