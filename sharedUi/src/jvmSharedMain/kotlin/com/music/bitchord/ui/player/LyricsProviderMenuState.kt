package com.music.bitchord.ui.player

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The lyrics provider chooser as the host draws it: an alert over the player, in the host's own glass.
 * The player opens it; the host draws and closes it.
 */
@Stable
class LyricsProviderMenuState {
    /** The alert is wanted. */
    var open by mutableStateOf(false)
}
