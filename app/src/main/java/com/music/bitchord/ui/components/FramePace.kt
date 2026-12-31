package com.music.bitchord.ui.components

import android.os.Build
import android.view.View
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalView
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.ui.performance.resolvePerformanceRefreshRate
import kotlinx.coroutines.flow.combine

/**
 * Asks for the screen's full pace for the window this is in, while it [moves].
 *
 * With nothing asked for, a window whose only news is a clip of thirty frames a second is run at thirty, its frames queued
 * up behind the screen. The thread that draws is one for the whole app, so an open or a close set off from there waited a
 * thirtieth of a second for every picture, the page's as well as the player's. [atRest] is what it is run at otherwise.
 */
@Composable
internal fun FramePace(atRest: Rest, moves: () -> Boolean) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
    val view = LocalView.current
    LaunchedEffect(view) {
        combine(
            snapshotFlow(moves), AppSettings.highPerformanceMode, AppSettings.performanceRefreshRate, ::Triple,
        ).collect { (moving, full, rate) -> view.pace(moving, if (full) view.display?.resolvePerformanceRefreshRate(rate) else null, atRest) }
    }
}

internal enum class Rest { SYSTEM, SMOOTH }

@RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
private fun View.pace(moving: Boolean, rate: Int?, atRest: Rest) {
    requestedFrameRate = when {
        rate != null -> rate.toFloat()
        moving -> View.REQUESTED_FRAME_RATE_CATEGORY_HIGH
        atRest == Rest.SMOOTH -> View.REQUESTED_FRAME_RATE_CATEGORY_NORMAL
        else -> View.REQUESTED_FRAME_RATE_CATEGORY_DEFAULT
    }
}
