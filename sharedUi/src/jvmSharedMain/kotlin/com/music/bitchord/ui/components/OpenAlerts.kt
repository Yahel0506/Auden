package com.music.bitchord.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/** Whether an alert or a sheet is up anywhere in the app, for what must hold still under it. */
object OpenAlerts {
    private var count by mutableIntStateOf(0)

    val any: Boolean get() = count > 0

    /** Called by the alert itself: it counts for as long as it is composed, its way out included. */
    @Composable
    fun Counted() {
        DisposableEffect(Unit) {
            count++
            onDispose { count-- }
        }
    }
}
